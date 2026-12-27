package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence
import com.uzylabs.sentinelshield.prosec.telemetry.BridgeDecodeResult
import com.uzylabs.sentinelshield.prosec.telemetry.CellInfoIngestionEngine
import com.uzylabs.sentinelshield.prosec.telemetry.CellularCollector
import com.uzylabs.sentinelshield.prosec.telemetry.SecureTelephonyBridge
import com.uzylabs.sentinelshield.prosec.telemetry.SentinelTelemetryRepository
import com.uzylabs.sentinelshield.prosec.telemetry.TELEPHONY_BRIDGE_SCHEMA_VERSION
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyAccessReadiness
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyBridgeCodec
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyObservationEnvelope
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecureTelephonyBridgeAndCollectorTest {

    private lateinit var context: Context
    private lateinit var bridge: SecureTelephonyBridge

    private val readyReadiness = TelephonyAccessReadiness(
        hasTelephonyHardware = true,
        hasLocationPermissionForCellInfo = true,
        hasPhoneStatePermission = true,
        isLocationServicesEnabled = true,
        hasTelephonyService = true
    )

    private fun sampleSnapshot(): CellularSnapshot = CellularSnapshot(
        source = "Android TelephonyManager.requestCellInfoUpdate",
        capturedAt = "2026-12-20T18:00:00Z",
        status = EvidenceStatus.ACTIVE,
        provenance = "live_modem_callback",
        freshnessMs = 42L,
        subscriptions = listOf(
            SubscriptionEvidence(
                subscriptionId = 3,
                simSlotIndex = 0,
                carrierName = "HT HR",
                displayName = "",
                countryIso = "hr",
                isNetworkRoaming = true,
                mcc = "219",
                mnc = "01",
                isEmbedded = true,
                provenance = "android_subscription_manager"
            )
        ),
        cells = listOf(
            CellEvidence(
                technology = "NR",
                registered = true,
                mcc = "219",
                mnc = "01",
                cellId = 987654321L,
                areaCode = 1234,
                pci = 312,
                signalDbm = -88,
                signalLevel = 4,
                rsrp = -88,
                rsrq = -10,
                sinr = 14,
                rssi = null,
                channelNumber = 632000,
                bandwidthKhz = 100000,
                hardwareBands = listOf(78),
                timestampElapsedRealtimeMs = 1_000L,
                subscriptionId = 3
            ),
            CellEvidence(
                technology = "LTE",
                registered = false,
                mcc = "219",
                mnc = "01",
                cellId = null,
                areaCode = null,
                pci = 105,
                signalDbm = -102,
                signalLevel = 2,
                rsrp = -102,
                rsrq = -14,
                sinr = null,
                rssi = -79,
                channelNumber = 1300,
                bandwidthKhz = null,
                hardwareBands = emptyList(),
                timestampElapsedRealtimeMs = 950L,
                subscriptionId = null
            )
        )
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        bridge = SecureTelephonyBridge.getInstance(context)
        bridge.resetReplayWatermarkForTests()
    }

    @Test
    fun codec_roundTripsSubscriptionsCellsAndProvenanceWithSha256Verification() {
        val original = sampleSnapshot()
        val envelope = TelephonyBridgeCodec.createEnvelope(
            snapshot = original,
            readiness = readyReadiness,
            sequenceNumber = 7L,
            collectorNode = "UnitTestCollector",
            elapsedRealtimeMs = 1_042L,
            sdkInt = Build.VERSION_CODES.BAKLAVA,
            envelopeId = "env-test-007"
        )

        assertEquals(TELEPHONY_BRIDGE_SCHEMA_VERSION, envelope.schemaVersion)
        assertEquals(64, envelope.payloadSha256.length)
        assertTrue(envelope.verifyIntegrity())

        val decoded = TelephonyBridgeCodec.decodeAndVerify(
            rawJson = envelope.toWireJson(),
            lastAcceptedSequence = 6L,
            enforceMonotonicSequence = true
        )
        assertTrue(decoded is BridgeDecodeResult.Verified)
        val verified = (decoded as BridgeDecodeResult.Verified).envelope
        assertEquals(envelope, verified)

        val rebuilt = verified.toCellularSnapshot()
        assertEquals(original.source, rebuilt.source)
        assertEquals(original.capturedAt, rebuilt.capturedAt)
        assertEquals(original.status, rebuilt.status)
        assertEquals(original.provenance, rebuilt.provenance)
        assertEquals(42L, rebuilt.freshnessMs)
        assertEquals(original.subscriptions, rebuilt.subscriptions)
        assertEquals(original.cells, rebuilt.cells)
    }

    @Test
    fun codec_rejectsTamperedPayloadHeaderMismatchSchemaEmptyAndOversized() {
        val envelope = TelephonyBridgeCodec.createEnvelope(
            snapshot = sampleSnapshot(),
            readiness = readyReadiness,
            sequenceNumber = 10L,
            collectorNode = "UnitTestCollector",
            elapsedRealtimeMs = 2_000L,
            envelopeId = "env-tamper-10"
        )

        // 1. Tampered payload field
        val tampered = JSONObject(envelope.toWireJson())
        tampered.getJSONObject("payload")
            .getJSONArray("observations")
            .getJSONObject(0)
            .put("signalDbm", -40)
        val tamperResult = TelephonyBridgeCodec.decodeAndVerify(tampered.toString())
        assertEquals(BridgeDecodeResult.Rejected("sha256_integrity_mismatch"), tamperResult)

        // 2. Outer header mismatch vs inner payload
        val headerMismatch = JSONObject(envelope.toWireJson()).put("sequenceNumber", 99L)
        val headerResult = TelephonyBridgeCodec.decodeAndVerify(headerMismatch.toString())
        assertEquals(BridgeDecodeResult.Rejected("envelope_header_mismatch"), headerResult)

        // 3. Unsupported schema version
        val badSchema = JSONObject(envelope.toWireJson()).put("schemaVersion", 999)
        val schemaResult = TelephonyBridgeCodec.decodeAndVerify(badSchema.toString())
        assertEquals(BridgeDecodeResult.Rejected("unsupported_schema_version_999"), schemaResult)

        // 4. Empty payload
        assertEquals(
            BridgeDecodeResult.Rejected("empty_payload"),
            TelephonyBridgeCodec.decodeAndVerify("   ")
        )

        // 5. Oversized payload (> MAX_WIRE_BYTES)
        val oversized = "a".repeat(TelephonyBridgeCodec.MAX_WIRE_BYTES + 1)
        assertEquals(
            BridgeDecodeResult.Rejected("payload_exceeds_max_size"),
            TelephonyBridgeCodec.decodeAndVerify(oversized)
        )

        // 6. Malformed digest format
        val badDigest = JSONObject(envelope.toWireJson()).put("payloadSha256", "not-a-hash")
        assertEquals(
            BridgeDecodeResult.Rejected("invalid_digest_format"),
            TelephonyBridgeCodec.decodeAndVerify(badDigest.toString())
        )
    }

    @Test
    fun bridge_enforcesReplayProtectionAndHeaderDigestChecks() {
        val env1 = TelephonyBridgeCodec.createEnvelope(
            snapshot = sampleSnapshot(),
            readiness = readyReadiness,
            sequenceNumber = 100L,
            collectorNode = "ReplayTest",
            elapsedRealtimeMs = 5_000L
        )
        val env2 = TelephonyBridgeCodec.createEnvelope(
            snapshot = sampleSnapshot(),
            readiness = readyReadiness,
            sequenceNumber = 100L,
            collectorNode = "ReplayTest",
            elapsedRealtimeMs = 5_001L
        )

        val beforeMetrics = bridge.metrics.value
        val first = bridge.verifyIncomingPayload(env1.toWireJson(), env1.payloadSha256)
        assertTrue(first is BridgeDecodeResult.Verified)

        val replay = bridge.verifyIncomingPayload(env2.toWireJson(), env2.payloadSha256)
        assertEquals(BridgeDecodeResult.Rejected("replayed_or_stale_sequence_100"), replay)

        val wrongHeaderDigest = bridge.verifyIncomingPayload(
            rawJson = env1.copy(sequenceNumber = 101L).let {
                TelephonyBridgeCodec.createEnvelope(
                    snapshot = sampleSnapshot(),
                    readiness = readyReadiness,
                    sequenceNumber = 101L,
                    collectorNode = "ReplayTest",
                    elapsedRealtimeMs = 5_002L
                ).toWireJson()
            },
            declaredSha256 = "0".repeat(64)
        )
        assertEquals(BridgeDecodeResult.Rejected("header_digest_mismatch"), wrongHeaderDigest)

        val afterMetrics = bridge.metrics.value
        assertEquals(beforeMetrics.verifiedReceivedCount + 1L, afterMetrics.verifiedReceivedCount)
        assertEquals(beforeMetrics.rejectedCount + 2L, afterMetrics.rejectedCount)
        assertEquals("header_digest_mismatch", afterMetrics.lastRejectionReason)
    }

    @Test
    fun bridge_scopedBroadcastAndNotExportedReceiverVerifyAndRejectEnvelopes() {
        val received = mutableListOf<TelephonyObservationEnvelope>()
        val rejected = mutableListOf<String>()
        val receiver = bridge.registerScopedReceiver(
            context = context,
            enforceMonotonicSequence = true,
            onVerified = { received.add(it) },
            onRejected = { rejected.add(it) }
        )

        assertTrue(bridge.metrics.value.isReceiverActive)
        assertEquals(1, bridge.metrics.value.activeReceiverCount)

        try {
            val published = bridge.publish(
                snapshot = sampleSnapshot(),
                readiness = readyReadiness,
                collectorNode = "BroadcastTest",
                dispatchIpcBroadcast = true
            )
            val shadowApp = shadowOf(context as Application)
            val sentIntent = shadowApp.broadcastIntents.lastOrNull {
                it.action == SecureTelephonyBridge.ACTION_TELEPHONY_ENVELOPE
            }
            assertNotNull(sentIntent)
            assertEquals(context.packageName, sentIntent?.`package`)

            // Deliver legitimate internal broadcast
            receiver.onReceive(context, sentIntent)
            assertEquals(1, received.size)
            assertEquals(published.envelopeId, received.first().envelopeId)
            assertEquals(published.provenance.capturedAtUtc, bridge.metrics.value.lastVerifiedAtUtc)
            assertTrue(rejected.isEmpty())

            // Re-deliver same envelope -> replay rejected
            receiver.onReceive(context, sentIntent)
            assertEquals(1, received.size)
            assertEquals(1, rejected.size)
            assertTrue(rejected.first().startsWith("replayed_or_stale_sequence_"))

            // Deliver tampered payload intent -> integrity rejected
            val badIntent = Intent(SecureTelephonyBridge.ACTION_TELEPHONY_ENVELOPE).apply {
                setPackage(context.packageName)
                putExtra(
                    SecureTelephonyBridge.EXTRA_ENVELOPE_JSON,
                    JSONObject(published.toWireJson()).apply {
                        getJSONObject("payload").getJSONObject("provenance").put("sourceApi", "SPOOFED")
                    }.toString()
                )
                putExtra(SecureTelephonyBridge.EXTRA_PAYLOAD_SHA256, published.payloadSha256)
            }
            receiver.onReceive(context, badIntent)
            assertEquals(1, received.size)
            assertEquals(2, rejected.size)
            assertEquals("sha256_integrity_mismatch", rejected.last())
        } finally {
            bridge.unregisterScopedReceiver(context, receiver)
            bridge.unregisterScopedReceiver(context, receiver)
        }
        assertFalse(bridge.metrics.value.isReceiverActive)
        assertEquals(0, bridge.metrics.value.activeReceiverCount)
    }

    @Test
    fun collector_emitsZeroMockCellsAndAccurateProvenanceIntoRepositoryBridge() = runBlocking {
        val shadowApp = shadowOf(context as Application)
        val shadowPm = shadowOf(context.packageManager)

        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS, true)
        shadowApp.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowApp.denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowApp.denyPermissions(Manifest.permission.READ_PHONE_STATE)
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.LOCATION_MODE,
            Settings.Secure.LOCATION_MODE_OFF
        )

        val repo = SentinelTelemetryRepository.getInstance(context)
        val collector = CellularCollector(context, bridge = repo.telephonyBridge)

        val (syncSnapshot, syncEnvelope) = collector.collectWithEnvelope(collectorNode = "CollectorSyncTest")
        assertTrue(syncSnapshot.cells.isEmpty())
        assertEquals(EvidenceStatus.UNAVAILABLE, syncSnapshot.status)
        assertEquals(CellInfoIngestionEngine.PROVENANCE_MISSING_LOCATION, syncSnapshot.provenance)
        assertFalse(syncEnvelope.provenance.hasLocationPermission)
        assertFalse(syncEnvelope.provenance.hasPhoneStatePermission)
        assertFalse(syncEnvelope.provenance.isLocationServicesEnabled)
        assertTrue(syncEnvelope.verifyIntegrity())
        assertEquals(syncEnvelope, repo.latestTelephonyEnvelope.value)

        // Active update must gracefully gate without mock data when permissions/location are missing
        val (activeSnapshot, activeEnvelope) = collector.collectActiveUpdate(collectorNode = "CollectorActiveTest")
        assertTrue(activeSnapshot.cells.isEmpty())
        assertEquals(EvidenceStatus.UNAVAILABLE, activeSnapshot.status)
        assertEquals(CellInfoIngestionEngine.PROVENANCE_MISSING_LOCATION, activeSnapshot.provenance)
        assertTrue(activeEnvelope.verifyIntegrity())
        assertEquals("CollectorActiveTest", activeEnvelope.provenance.collectorNode)
        assertTrue(activeEnvelope.sequenceNumber > syncEnvelope.sequenceNumber)
        assertNull(activeSnapshot.servingCell)
    }
}
