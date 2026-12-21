package com.uzylabs.sentinelshield.prosec.telemetry

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Runtime health metrics for [SecureTelephonyBridge].
 */
data class TelephonyBridgeMetrics(
    val publishedCount: Long = 0L,
    val verifiedReceivedCount: Long = 0L,
    val rejectedCount: Long = 0L,
    val lastSequenceNumber: Long = 0L,
    val lastRejectionReason: String? = null,
    val activeReceiverCount: Int = 0,
    val lastVerifiedAtUtc: String? = null
) {
    val isReceiverActive: Boolean
        get() = activeReceiverCount > 0
}

/**
 * Secure, typed communication bridge transferring actual device [CellularSnapshot] observations
 * wrapped in SHA-256-sealed [TelephonyObservationEnvelope] payloads with full provenance metadata.
 *
 * Security guarantees:
 * - Zero external export: IPC broadcasts are strictly package-scoped (`setPackage(packageName)`)
 *   and receivers register with [ContextCompat.RECEIVER_NOT_EXPORTED].
 * - Constant-time SHA-256 payload verification via [TelephonyBridgeCodec.decodeAndVerify].
 * - Payload size cap ([TelephonyBridgeCodec.MAX_WIRE_BYTES]) and optional monotonic sequence
 *   checking to reject malformed, tampered, or replayed envelopes.
 */
class SecureTelephonyBridge internal constructor(
    private val appContext: Context
) {
    private val sequenceCounter = AtomicLong(0L)
    private val lastAcceptedReceiverSequence = AtomicLong(-1L)
    private val registeredReceivers = java.util.Collections.synchronizedSet(mutableSetOf<BroadcastReceiver>())

    private val _envelopeStream = MutableSharedFlow<TelephonyObservationEnvelope>(
        replay = 1,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val envelopeStream: SharedFlow<TelephonyObservationEnvelope> = _envelopeStream.asSharedFlow()

    private val _latestEnvelope = MutableStateFlow<TelephonyObservationEnvelope?>(null)
    val latestEnvelope: StateFlow<TelephonyObservationEnvelope?> = _latestEnvelope.asStateFlow()

    private val _metrics = MutableStateFlow(TelephonyBridgeMetrics())
    val metrics: StateFlow<TelephonyBridgeMetrics> = _metrics.asStateFlow()

    /**
     * Wraps a real device [CellularSnapshot] and its [TelephonyAccessReadiness] into a
     * canonical, SHA-256-sealed [TelephonyObservationEnvelope], emits it on typed flows, and
     * optionally sends an explicit package-scoped internal broadcast.
     */
    fun publish(
        snapshot: CellularSnapshot,
        readiness: TelephonyAccessReadiness,
        collectorNode: String,
        elapsedRealtimeMs: Long = SystemClock.elapsedRealtime(),
        dispatchIpcBroadcast: Boolean = false
    ): TelephonyObservationEnvelope {
        val seq = sequenceCounter.incrementAndGet()
        val envelope = TelephonyBridgeCodec.createEnvelope(
            snapshot = snapshot,
            readiness = readiness,
            sequenceNumber = seq,
            collectorNode = collectorNode,
            elapsedRealtimeMs = elapsedRealtimeMs
        )
        _latestEnvelope.value = envelope
        _envelopeStream.tryEmit(envelope)
        _metrics.update { current ->
            current.copy(
                publishedCount = current.publishedCount + 1L,
                lastSequenceNumber = seq
            )
        }
        if (dispatchIpcBroadcast) {
            dispatchScopedBroadcast(envelope)
        }
        return envelope
    }

    /**
     * Sends an explicit package-scoped broadcast carrying the canonical JSON envelope and digest.
     * Never exported to other apps.
     */
    fun dispatchScopedBroadcast(envelope: TelephonyObservationEnvelope) {
        val intent = Intent(ACTION_TELEPHONY_ENVELOPE).apply {
            setPackage(appContext.packageName)
            putExtra(EXTRA_ENVELOPE_JSON, envelope.toWireJson())
            putExtra(EXTRA_PAYLOAD_SHA256, envelope.payloadSha256)
            putExtra(EXTRA_SEQUENCE_NUMBER, envelope.sequenceNumber)
            putExtra(EXTRA_SCHEMA_VERSION, envelope.schemaVersion)
        }
        runCatching { appContext.sendBroadcast(intent) }
    }

    /**
     * Verifies and decodes an incoming envelope payload, updating bridge verification metrics.
     */
    fun verifyIncomingPayload(
        rawJson: String?,
        declaredSha256: String? = null,
        enforceMonotonicSequence: Boolean = true
    ): BridgeDecodeResult {
        val decoded = TelephonyBridgeCodec.decodeAndVerify(
            rawJson = rawJson,
            lastAcceptedSequence = lastAcceptedReceiverSequence.get(),
            enforceMonotonicSequence = enforceMonotonicSequence
        )
        if (decoded is BridgeDecodeResult.Verified) {
            val env = decoded.envelope
            if (!declaredSha256.isNullOrBlank() &&
                !declaredSha256.equals(env.payloadSha256, ignoreCase = true)
            ) {
                val rejected = BridgeDecodeResult.Rejected("header_digest_mismatch")
                recordRejection(rejected.reason)
                return rejected
            }
            if (enforceMonotonicSequence) {
                updateMaxAcceptedSequence(env.sequenceNumber)
            }
            _metrics.update { current ->
                current.copy(
                    verifiedReceivedCount = current.verifiedReceivedCount + 1L,
                    lastVerifiedAtUtc = env.provenance.capturedAtUtc
                )
            }
        } else if (decoded is BridgeDecodeResult.Rejected) {
            recordRejection(decoded.reason)
        }
        return decoded
    }

    /**
     * Registers a strictly internal (`RECEIVER_NOT_EXPORTED`) BroadcastReceiver that validates
     * every incoming [TelephonyObservationEnvelope] before invoking [onVerified].
     */
    fun registerScopedReceiver(
        context: Context,
        enforceMonotonicSequence: Boolean = true,
        onVerified: (TelephonyObservationEnvelope) -> Unit,
        onRejected: (String) -> Unit = {}
    ): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_TELEPHONY_ENVELOPE) return
                val rawJson = intent.getStringExtra(EXTRA_ENVELOPE_JSON)
                val declaredHash = intent.getStringExtra(EXTRA_PAYLOAD_SHA256)
                when (val result = verifyIncomingPayload(rawJson, declaredHash, enforceMonotonicSequence)) {
                    is BridgeDecodeResult.Verified -> onVerified(result.envelope)
                    is BridgeDecodeResult.Rejected -> onRejected(result.reason)
                }
            }
        }
        val filter = IntentFilter(ACTION_TELEPHONY_ENVELOPE)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        registeredReceivers.add(receiver)
        _metrics.update { it.copy(activeReceiverCount = registeredReceivers.size) }
        return receiver
    }

    /**
     * Safely unregisters a scoped receiver previously returned by [registerScopedReceiver]
     * and updates [TelephonyBridgeMetrics.activeReceiverCount]. Idempotent if called twice.
     */
    fun unregisterScopedReceiver(context: Context, receiver: BroadcastReceiver) {
        if (registeredReceivers.remove(receiver)) {
            runCatching { context.unregisterReceiver(receiver) }
            _metrics.update { it.copy(activeReceiverCount = registeredReceivers.size) }
        }
    }

    fun resetReplayWatermarkForTests() {
        lastAcceptedReceiverSequence.set(-1L)
    }

    private fun updateMaxAcceptedSequence(candidate: Long) {
        while (true) {
            val prev = lastAcceptedReceiverSequence.get()
            if (candidate <= prev) return
            if (lastAcceptedReceiverSequence.compareAndSet(prev, candidate)) return
        }
    }

    private fun recordRejection(reason: String) {
        _metrics.update { current ->
            current.copy(
                rejectedCount = current.rejectedCount + 1L,
                lastRejectionReason = reason
            )
        }
    }

    companion object {
        const val ACTION_TELEPHONY_ENVELOPE =
            "com.uzylabs.sentinelshield.prosec.telemetry.ACTION_TELEPHONY_ENVELOPE"
        const val EXTRA_ENVELOPE_JSON = "extra_telephony_envelope_json"
        const val EXTRA_PAYLOAD_SHA256 = "extra_telephony_payload_sha256"
        const val EXTRA_SEQUENCE_NUMBER = "extra_telephony_sequence_number"
        const val EXTRA_SCHEMA_VERSION = "extra_telephony_schema_version"

        @Volatile
        private var INSTANCE: SecureTelephonyBridge? = null

        fun getInstance(context: Context): SecureTelephonyBridge =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: SecureTelephonyBridge(context.applicationContext).also { INSTANCE = it }
            }
    }
}
