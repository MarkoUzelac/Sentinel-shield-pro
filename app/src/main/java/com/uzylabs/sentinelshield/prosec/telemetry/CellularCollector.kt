package com.uzylabs.sentinelshield.prosec.telemetry

import android.content.Context
import android.os.Build
import android.telephony.CellInfo
import android.telephony.TelephonyManager
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * Native Android telephony collector module coordinating [TelephonyManager],
 * [SubscriptionIngestionManager], and [CellInfoIngestionEngine] APIs, then transferring
 * verified device observations with provenance metadata over [SecureTelephonyBridge].
 *
 * Strictly zero mocked or synthetic cells are produced.
 */
class CellularCollector(
    context: Context,
    private val repository: CellularRepository = CellularRepository(context.applicationContext),
    val bridge: SecureTelephonyBridge = SecureTelephonyBridge.getInstance(context.applicationContext),
    private val telephonyExecutor: Executor = Executors.newSingleThreadExecutor()
) {
    private val appContext: Context = context.applicationContext

    fun readReadiness(): TelephonyAccessReadiness = repository.evaluateReadiness()

    fun readSubscriptions(): SubscriptionReadResult = repository.getSubscriptionReadResult()

    /**
     * Collects a real synchronous [CellularSnapshot] from [TelephonyManager.getAllCellInfo] and
     * publishes an integrity-sealed [TelephonyObservationEnvelope] to [bridge].
     */
    fun collect(): CellularSnapshot = collectWithEnvelope().first

    /**
     * Collects a real synchronous [CellularSnapshot] alongside its SHA-256-sealed
     * [TelephonyObservationEnvelope] containing full permission and hardware provenance metadata.
     */
    fun collectWithEnvelope(
        collectorNode: String = "CellularCollector",
        dispatchIpcBroadcast: Boolean = false
    ): Pair<CellularSnapshot, TelephonyObservationEnvelope> {
        val readiness = repository.evaluateReadiness()
        val snapshot = repository.getCellularSnapshot()
        val envelope = bridge.publish(
            snapshot = snapshot,
            readiness = readiness,
            collectorNode = collectorNode,
            dispatchIpcBroadcast = dispatchIpcBroadcast
        )
        return snapshot to envelope
    }

    /**
     * Requests a fresh modem scan via [TelephonyManager.requestCellInfoUpdate] on API 29+
     * strictly gated behind hardware, `ACCESS_FINE_LOCATION`, and Location Services checks.
     * Falls back cleanly to synchronous [collectWithEnvelope] with explicit error-code provenance
     * if the modem callback reports an error, times out, or is unsupported on the API level.
     */
    suspend fun collectActiveUpdate(
        timeoutMs: Long = DEFAULT_MODEM_TIMEOUT_MS,
        collectorNode: String = "CellularCollector.requestCellInfoUpdate",
        dispatchIpcBroadcast: Boolean = false
    ): Pair<CellularSnapshot, TelephonyObservationEnvelope> {
        val readiness = repository.evaluateReadiness()
        val tm = appContext.getSystemService(TelephonyManager::class.java)

        if (!readiness.canRequestActiveModemScan || tm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return collectWithEnvelope(
                collectorNode = collectorNode,
                dispatchIpcBroadcast = dispatchIpcBroadcast
            )
        }

        val callbackOutcome: Pair<CellularSnapshot?, String?> = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                try {
                    tm.requestCellInfoUpdate(telephonyExecutor, object : TelephonyManager.CellInfoCallback() {
                        override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                            if (cont.isActive) {
                                val snap = repository.buildSnapshotFromRawCellInfos(
                                    rawCellInfos = cellInfo,
                                    source = "Android TelephonyManager.requestCellInfoUpdate"
                                )
                                cont.resume(snap to null)
                            }
                        }

                        override fun onError(errorCode: Int, detail: Throwable?) {
                            if (cont.isActive) {
                                cont.resume(null to CellInfoIngestionEngine.mapCellInfoUpdateErrorProvenance(errorCode))
                            }
                        }
                    })
                } catch (_: SecurityException) {
                    if (cont.isActive) cont.resume(null to CellInfoIngestionEngine.PROVENANCE_SECURITY_EXCEPTION)
                } catch (_: RuntimeException) {
                    if (cont.isActive) cont.resume(null to CellInfoIngestionEngine.PROVENANCE_READ_ERROR)
                }
            }
        } ?: (null to "cell_info_update_timeout")

        val finalSnapshot = callbackOutcome.first ?: run {
            val fallback = repository.getCellularSnapshot()
            val errorProvenance = callbackOutcome.second
            if (fallback.cells.isEmpty() && errorProvenance != null) {
                fallback.copy(provenance = errorProvenance)
            } else {
                fallback
            }
        }

        val envelope = bridge.publish(
            snapshot = finalSnapshot,
            readiness = repository.evaluateReadiness(),
            collectorNode = collectorNode,
            dispatchIpcBroadcast = dispatchIpcBroadcast
        )
        return finalSnapshot to envelope
    }

    companion object {
        const val DEFAULT_MODEM_TIMEOUT_MS = 3_000L
    }
}
