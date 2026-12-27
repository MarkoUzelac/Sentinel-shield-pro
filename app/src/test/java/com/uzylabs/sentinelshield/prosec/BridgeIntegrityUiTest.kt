package com.uzylabs.sentinelshield.prosec

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.uzylabs.sentinelshield.prosec.model.BleEvidence
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.DnsBlockerConfig
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.GpsEvidence
import com.uzylabs.sentinelshield.prosec.model.NetworkEvidence
import com.uzylabs.sentinelshield.prosec.model.OpenCellIdConfig
import com.uzylabs.sentinelshield.prosec.model.PermissionDashboardState
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.model.VpnEvidence
import com.uzylabs.sentinelshield.prosec.model.VpnTunnelState
import com.uzylabs.sentinelshield.prosec.model.WifiEvidence
import com.uzylabs.sentinelshield.prosec.telemetry.CellObservation
import com.uzylabs.sentinelshield.prosec.telemetry.SubscriptionObservation
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyBridgeMetrics
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyObservationEnvelope
import com.uzylabs.sentinelshield.prosec.telemetry.TelephonyProvenance
import com.uzylabs.sentinelshield.prosec.ui.components.BridgeIntegrityCard
import com.uzylabs.sentinelshield.prosec.ui.screens.SignalIntelScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.VpnSettingsScreen
import com.uzylabs.sentinelshield.prosec.ui.theme.MyApplicationTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class BridgeIntegrityUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val sampleEnvelope = TelephonyObservationEnvelope(
        schemaVersion = 1,
        envelopeId = "env-ui-test-123",
        sequenceNumber = 42L,
        provenance = TelephonyProvenance(
            sourceApi = "Android TelephonyManager",
            collectorNode = "UiTestCollector",
            sdkInt = 36,
            capturedAtUtc = "2026-12-21T03:00:00Z",
            elapsedRealtimeMs = 123456L,
            hasTelephonyHardware = true,
            hasLocationPermission = true,
            hasPhoneStatePermission = true,
            isLocationServicesEnabled = true,
            provenanceCode = "live_cellular_snapshot",
            status = EvidenceStatus.ACTIVE
        ),
        subscriptions = listOf(
            SubscriptionObservation(
                subscriptionId = 1,
                simSlotIndex = 0,
                carrierName = "Test Operator",
                displayName = "SIM 1",
                countryIso = "hr",
                isNetworkRoaming = false,
                mcc = "219",
                mnc = "01",
                isEmbedded = false,
                provenance = "sub_mgr"
            )
        ),
        observations = listOf(
            CellObservation(
                technology = "LTE",
                registered = true,
                mcc = "219",
                mnc = "01",
                cellId = 12345L,
                areaCode = 100,
                pci = 42,
                signalDbm = -85,
                signalLevel = 4,
                rsrp = -85,
                rsrq = -10,
                sinr = 15,
                rssi = null,
                channelNumber = 1500,
                bandwidthKhz = 20000,
                hardwareBands = listOf(3),
                timestampElapsedRealtimeMs = 123000L,
                subscriptionId = 1
            )
        ),
        payloadSha256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    )

    private fun baseSystemState(cells: List<CellEvidence>): SentinelSystemState {
        val ts = "2026-12-21T03:00:00Z"
        return SentinelSystemState(
            cellular = CellularSnapshot(
                capturedAt = ts,
                status = if (cells.isEmpty()) EvidenceStatus.UNAVAILABLE else EvidenceStatus.ACTIVE,
                provenance = if (cells.isEmpty()) "runtime_permission_missing_location" else "live_cellular_snapshot",
                freshnessMs = if (cells.isEmpty()) null else 12L,
                subscriptions = emptyList(),
                cells = cells
            ),
            gps = GpsEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            wifi = WifiEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            ble = BleEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            network = NetworkEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "test", freshnessMs = 0L),
            vpn = VpnEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null)
        )
    }

    @Test
    fun bridgeIntegrityCard_awaitingTelemetryState_isTruthful() {
        composeRule.setContent {
            MyApplicationTheme(reducedMotion = true) {
                BridgeIntegrityCard(
                    metrics = TelephonyBridgeMetrics(),
                    latestEnvelope = null,
                    onTriggerActiveScan = {}
                )
            }
        }

        composeRule.onNodeWithTag("bridge_integrity_card").assertIsDisplayed()
        composeRule.onNodeWithText("AWAITING TELEMETRY").assertIsDisplayed()
        composeRule.onNodeWithText("RX STANDBY").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_empty_envelope_state").assertIsDisplayed()
    }

    @Test
    fun bridgeIntegrityCard_publishedUnverifiedState_distinguishesFromVerified() {
        composeRule.setContent {
            MyApplicationTheme(reducedMotion = true) {
                BridgeIntegrityCard(
                    metrics = TelephonyBridgeMetrics(
                        publishedCount = 2L,
                        verifiedReceivedCount = 0L,
                        rejectedCount = 0L,
                        lastSequenceNumber = 2L,
                        activeReceiverCount = 0
                    ),
                    latestEnvelope = sampleEnvelope,
                    onTriggerActiveScan = {}
                )
            }
        }

        composeRule.onNodeWithText("PUBLISHED • UNVERIFIED").assertIsDisplayed()
        composeRule.onNodeWithText("RX STANDBY").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_provenance_chips").assertIsDisplayed()
    }

    @Test
    fun bridgeIntegrityCard_rejectionState_showsIntegrityWarningBanner() {
        composeRule.setContent {
            MyApplicationTheme(reducedMotion = true) {
                BridgeIntegrityCard(
                    metrics = TelephonyBridgeMetrics(
                        publishedCount = 5L,
                        verifiedReceivedCount = 3L,
                        rejectedCount = 2L,
                        lastSequenceNumber = 5L,
                        lastRejectionReason = "sha256_integrity_mismatch",
                        activeReceiverCount = 1
                    ),
                    latestEnvelope = sampleEnvelope,
                    onTriggerActiveScan = {}
                )
            }
        }

        composeRule.onNodeWithText("INTEGRITY WARNINGS").assertIsDisplayed()
        composeRule.onNodeWithText("RX NOT EXPORTED").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_rejection_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Last Rejection: sha256_integrity_mismatch").assertIsDisplayed()
    }

    @Test
    fun bridgeIntegrityCard_liveVerified_displaysMetricsTouchTargetsCopyAndJsonDialog() {
        var scanTriggered = false
        val metrics = TelephonyBridgeMetrics(
            publishedCount = 10L,
            verifiedReceivedCount = 10L,
            rejectedCount = 0L,
            lastSequenceNumber = 42L,
            lastRejectionReason = null,
            activeReceiverCount = 1,
            lastVerifiedAtUtc = "2026-12-21T03:00:00Z"
        )

        composeRule.setContent {
            MyApplicationTheme(reducedMotion = true) {
                BridgeIntegrityCard(
                    metrics = metrics,
                    latestEnvelope = sampleEnvelope,
                    onTriggerActiveScan = { scanTriggered = true },
                    isScanning = false
                )
            }
        }

        composeRule.onNodeWithTag("bridge_integrity_card").assertIsDisplayed()
        composeRule.onNodeWithText("IPC VERIFIED • LIVE").assertIsDisplayed()
        composeRule.onNodeWithText("RX NOT EXPORTED").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_last_verified_text").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_metric_published").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_metric_verified").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_metric_rejected").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_metric_sequence").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_sha256_text").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_provenance_chips").assertIsDisplayed()

        // Enforce 48dp minimum touch targets on interactive controls
        composeRule.onNodeWithTag("copy_sha256_button")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("SHA-256 DIGEST • COPIED").assertIsDisplayed()

        composeRule.onNodeWithTag("view_envelope_json_button")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("copy_json_button")
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText("Copied").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()

        composeRule.onNodeWithTag("trigger_active_scan_button")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(scanTriggered)
    }

    @Test
    fun signalIntelScreen_rendersBridgeIntegrityCardInEmptyAndActiveStates() {
        val emptyState = baseSystemState(cells = emptyList())
        composeRule.setContent {
            MyApplicationTheme(reducedMotion = true) {
                SignalIntelScreen(
                    state = emptyState,
                    onRefresh = {},
                    bridgeMetrics = TelephonyBridgeMetrics(
                        publishedCount = 1L,
                        verifiedReceivedCount = 1L,
                        lastSequenceNumber = 1L,
                        activeReceiverCount = 1
                    ),
                    latestEnvelope = sampleEnvelope
                )
            }
        }

        composeRule.onNodeWithTag("signal_intel_empty_state").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_integrity_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("IPC VERIFIED • LIVE").assertIsDisplayed()
    }

    @Test
    fun signalIntelScreen_rendersBridgeIntegrityCardWithServingCell() {
        val activeState = baseSystemState(
            cells = listOf(
                CellEvidence(
                    technology = "NR",
                    registered = true,
                    mcc = "219",
                    mnc = "01",
                    cellId = 999L,
                    areaCode = 10,
                    pci = 1,
                    signalDbm = -75,
                    signalLevel = 5,
                    rsrp = -75,
                    rsrq = -8,
                    sinr = 20,
                    rssi = null,
                    channelNumber = 632000,
                    bandwidthKhz = 100000,
                    hardwareBands = listOf(78),
                    timestampElapsedRealtimeMs = 1000L,
                    subscriptionId = 1
                )
            )
        )

        composeRule.setContent {
            MyApplicationTheme(reducedMotion = true) {
                SignalIntelScreen(
                    state = activeState,
                    onRefresh = {},
                    bridgeMetrics = TelephonyBridgeMetrics(
                        publishedCount = 5L,
                        verifiedReceivedCount = 5L,
                        lastSequenceNumber = 5L,
                        activeReceiverCount = 1
                    ),
                    latestEnvelope = sampleEnvelope
                )
            }
        }

        composeRule.onNodeWithTag("signal_intel_refresh_button").assertIsDisplayed()
        composeRule.onNodeWithTag("bridge_integrity_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun commandSettingsScreen_rendersBridgeIntegrityCardWithLiveStatus() {
        val state = baseSystemState(cells = emptyList())
        composeRule.setContent {
            MyApplicationTheme(reducedMotion = true) {
                VpnSettingsScreen(
                    state = state,
                    vpnState = VpnTunnelState(dnsBlockerConfig = DnsBlockerConfig()),
                    openCellIdConfig = OpenCellIdConfig(),
                    customSatelliteUrl = "",
                    permissionState = PermissionDashboardState(),
                    onClearTowerCache = {},
                    onSaveSatelliteUrl = {},
                    onSetRefreshInterval = {},
                    onStartService = {},
                    onStopService = {},
                    onToggleWorkManager = {},
                    onToggleDnsCategory = { _, _ -> },
                    onUpdateDnsBlockerConfig = {},
                    onOpenPermissionWizard = {},
                    onOpenNotifications = {},
                    onOpenEvidenceArchive = {},
                    onOpenVpnCenter = {},
                    onRefresh = {},
                    bridgeMetrics = TelephonyBridgeMetrics(
                        publishedCount = 3L,
                        verifiedReceivedCount = 3L,
                        lastSequenceNumber = 3L,
                        activeReceiverCount = 1,
                        lastVerifiedAtUtc = "2026-12-21T03:00:00Z"
                    ),
                    latestEnvelope = sampleEnvelope
                )
            }
        }

        composeRule.onNodeWithTag("bridge_integrity_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("IPC VERIFIED • LIVE").assertIsDisplayed()
        composeRule.onNodeWithText("RX NOT EXPORTED").assertIsDisplayed()
    }
}
