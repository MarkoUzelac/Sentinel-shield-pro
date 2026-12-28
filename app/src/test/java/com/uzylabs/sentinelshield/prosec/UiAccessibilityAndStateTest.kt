package com.uzylabs.sentinelshield.prosec

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.uzylabs.sentinelshield.prosec.model.*
import com.uzylabs.sentinelshield.prosec.ui.screens.*
import com.uzylabs.sentinelshield.prosec.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class UiAccessibilityAndStateTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun emptySystemState(isRefreshing: Boolean = false): SentinelSystemState {
        val ts = "2026-11-26T00:00:00Z"
        return SentinelSystemState(
            cellular = CellularSnapshot(
                capturedAt = ts,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "unit_test",
                freshnessMs = null
            ),
            gps = GpsEvidence(
                capturedAt = ts,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "unit_test",
                freshnessMs = null
            ),
            wifi = WifiEvidence(
                capturedAt = ts,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "unit_test",
                freshnessMs = null
            ),
            ble = BleEvidence(
                capturedAt = ts,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "unit_test",
                freshnessMs = null
            ),
            network = NetworkEvidence(
                capturedAt = ts,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "unit_test",
                freshnessMs = null
            ),
            vpn = VpnEvidence(
                capturedAt = ts,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "unit_test",
                freshnessMs = null
            ),
            threats = emptyList(),
            isRefreshing = isRefreshing
        )
    }

    private fun emptyDeviceSecurity() = DeviceSecuritySnapshot(
        androidVersion = "16",
        apiLevel = 36,
        securityPatchLevel = "2026-11-01",
        isDeveloperOptionsEnabled = false,
        canInstallUnknownPackages = false,
        hardwareBackedKeystoreAvailable = true,
        sensitiveAppsAudit = emptyList(),
        capturedAt = "2026-11-26T00:00:00Z"
    )

    @Test
    fun dashboardScreen_enforcesTouchTargets_andRendersLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                DashboardScreen(
                    state = emptySystemState(isRefreshing = true),
                    onRefresh = {},
                    onStartService = {},
                    onStopService = {},
                    onNavigateToTowers = {},
                    onNavigateToRadar = {},
                    onNavigateToMap = {},
                    onNavigateToNetwork = {},
                    onNavigateToSecurity = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_loading_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_refresh_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("dashboard_service_toggle_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("dashboard_cellular_empty_state")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_action_radar")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun radarScreen_enforcesTouchTargets_andRendersLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                RadarScreen(
                    state = emptySystemState(isRefreshing = true),
                    selectedCellEntity = null,
                    selectedObservation = null,
                    activeFilter = "ALL",
                    onSelectCellEntity = {},
                    onSelectObservation = {},
                    onSetFilter = {},
                    onNavigateToMap = {},
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()

        listOf(
            "radar_heading_mode_button",
            "radar_recenter_button",
            "radar_refresh_button",
            "radar_filter_all",
            "radar_filter_cellular"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
        }
        composeRule.onNodeWithTag("radar_loading_state").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_empty_state").assertIsDisplayed()
    }

    @Test
    fun wifiScreen_enforcesTouchTargets_andRendersLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                WifiAnalysisScreen(
                    wifi = emptySystemState().wifi,
                    isRefreshing = true,
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wifi_refresh_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("wifi_loading_state").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi_empty_state")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun gnssScreen_enforcesTouchTargets_andRendersLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                GnssMonitorScreen(
                    gps = emptySystemState().gps,
                    gnss = GnssEvidence(),
                    isRefreshing = true,
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gnss_refresh_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("gnss_location_settings_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("gnss_loading_state").assertIsDisplayed()
        composeRule.onNodeWithTag("gnss_empty_state")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun bleDiscoveryScreen_enforcesTouchTargets_andRendersLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                BleDiscoveryScreen(
                    ble = emptySystemState().ble.copy(isBluetoothEnabled = true, isScanning = false),
                    isRefreshing = true,
                    onStartOrRefreshScan = {},
                    onStopScan = {},
                    onClearDiscovered = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ble_clear_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("ble_refresh_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("ble_loading_state").assertIsDisplayed()
        composeRule.onNodeWithTag("ble_empty_state").assertIsDisplayed()
    }

    @Test
    fun cellTowersAndSignalIntelScreens_renderLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                CellTowersScreen(
                    state = emptySystemState(isRefreshing = true),
                    selectedCell = null,
                    onSelectCell = {},
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("towers_refresh_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("towers_loading_state").assertIsDisplayed()
        composeRule.onNodeWithTag("towers_empty_state").assertIsDisplayed()
    }

    @Test
    fun signalIntelScreen_rendersLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                SignalIntelScreen(
                    state = emptySystemState(isRefreshing = true),
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("signal_intel_refresh_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("signal_intel_loading_state").assertIsDisplayed()
        composeRule.onNodeWithTag("signal_intel_empty_state").assertIsDisplayed()
    }

    @Test
    fun securityCenterAndThreatCenter_renderLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                SecurityCenterScreen(
                    state = emptySystemState(isRefreshing = true),
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("security_refresh_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("security_loading_state").assertIsDisplayed()
        composeRule.onNodeWithTag("security_empty_state").assertIsDisplayed()
    }

    @Test
    fun threatCenterScreen_rendersLoadingAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                ThreatCenterScreen(
                    securityEvents = emptyList(),
                    deviceSecurity = emptyDeviceSecurity(),
                    lastLinkInspection = null,
                    onInspectUrl = {},
                    onRefresh = {},
                    isRefreshing = true,
                    aiAnalysisAvailable = true
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("threat_center_refresh_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("threat_center_loading_state").assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_analyze_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("threat_center_empty_state").assertIsDisplayed()
    }

    @Test
    fun threatCenterScreen_hidesAiAnalysisWhenTheBuildCannotRunIt() {
        composeRule.setContent {
            MyApplicationTheme {
                ThreatCenterScreen(
                    securityEvents = emptyList(),
                    deviceSecurity = emptyDeviceSecurity(),
                    lastLinkInspection = null,
                    onInspectUrl = {},
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("threat_center_empty_state").assertIsDisplayed()
        composeRule.onNodeWithTag("gemini_analyze_button").assertDoesNotExist()
    }

    @Test
    fun evidenceAndNotificationsAndVpnScreens_enforceTouchTargetsAndEmptyStates() {
        composeRule.setContent {
            MyApplicationTheme {
                EvidenceReportsScreen(
                    logs = emptyList(),
                    activeDomain = "ALL",
                    searchQuery = "",
                    onFilterChanged = { _, _ -> },
                    onDeleteLog = {},
                    onClearAll = {},
                    onExportCsv = {},
                    onExportPdf = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_csv_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("export_pdf_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("evidence_empty_state").assertIsDisplayed()
    }

    @Test
    fun notificationSettingsScreen_enforcesTouchTargetsAndEmptyState() {
        composeRule.setContent {
            MyApplicationTheme {
                NotificationSettingsScreen(
                    prefs = NotificationPreferences(),
                    history = emptyList(),
                    onUpdatePrefs = {},
                    onSendTestAlert = {},
                    onClearHistory = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notif_test_alert_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("notifications_list").performScrollToNode(hasTestTag("notifications_empty_state"))
        composeRule.onNodeWithTag("notifications_empty_state").assertIsDisplayed()
    }

    @Test
    fun privacyPolicyIsAvailableBeforeRequestingPermissions() {
        composeRule.setContent {
            MyApplicationTheme {
                PermissionSetupWizard(
                    permissionState = PermissionDashboardState(),
                    vpnConsentIntent = null,
                    onPermissionsUpdated = {},
                    onContinue = {}
                )
            }
        }
        composeRule.onNodeWithTag("privacy_policy").performClick()
        composeRule.onNodeWithTag("privacy_notice").assertIsDisplayed()
        composeRule.onNodeWithText("Storage and deletion", substring = true).assertExists()
        composeRule.onNodeWithTag("privacy_close").performClick()
        composeRule.onNodeWithTag("privacy_notice").assertDoesNotExist()
    }

    @Test
    fun setupAndConnectionRequireSeparatePositiveActionsEvenWhenAndroidAlreadyAllowsVpn() {
        val state = mutableStateOf(VpnTunnelState())
        var registrations = 0
        var connections = 0
        composeRule.setContent {
            MyApplicationTheme {
                VpnCenterScreen(
                    vpnState = state.value,
                    getConsentIntent = { null },
                    onSelectProtocol = {},
                    onSaveWireGuardConfig = { Result.success(Unit) },
                    onProvisionFreeWireGuard = { registrations++ },
                    onClearConfig = {},
                    onConnect = { connections++ },
                    onDisconnect = {},
                    onRefreshPermissionAndDns = {},
                    onRunIpLeakCheck = {}
                )
            }
        }
        val connect = composeRule.onNodeWithTag("vpn_connect_toggle_button")
        val cancel = composeRule.onNodeWithTag("vpn_disclosure_cancel")
        val accept = composeRule.onNodeWithTag("vpn_disclosure_accept")
        composeRule.onNodeWithTag("vpn_provision_warp_button").performScrollTo().performClick()
        cancel.performClick()
        assertEquals(0, registrations)
        connect.performScrollTo().performClick()
        accept.performClick()
        assertEquals(1, registrations)
        assertEquals(0, connections)
        state.value = VpnTunnelState(configSummary = WireGuardConfigSummary(isConfigured = true))
        connect.performScrollTo().performClick()
        cancel.performClick()
        assertEquals(0, connections)
        connect.performScrollTo().performClick()
        accept.performClick()
        assertEquals(1, connections)
        assertEquals(1, registrations)
    }

    @Test
    fun vpnCenterScreen_enforcesTouchTargetsAndOpenVpnEmptyState() {
        composeRule.setContent {
            MyApplicationTheme {
                VpnCenterScreen(
                    vpnState = VpnTunnelState(protocol = VpnProtocol.OPENVPN),
                    getConsentIntent = { null },
                    onSelectProtocol = {},
                    onSaveWireGuardConfig = { Result.success(Unit) },
                    onClearConfig = {},
                    onConnect = {},
                    onDisconnect = {},
                    onRefreshPermissionAndDns = {},
                    onRunIpLeakCheck = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vpn_protocol_wireguard").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("vpn_protocol_openvpn").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("vpn_fetch_vpngate_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("vpn_openvpn_empty_state")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("vpn_connect_toggle_button")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
    }
}
