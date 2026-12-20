package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.data.local.ForensicExportArtifact
import com.uzylabs.sentinelshield.prosec.model.BleEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.DnsBlockerConfig
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.GpsEvidence
import com.uzylabs.sentinelshield.prosec.model.NetworkEvidence
import com.uzylabs.sentinelshield.prosec.model.OpenCellIdConfig
import com.uzylabs.sentinelshield.prosec.model.PermissionDashboardState
import com.uzylabs.sentinelshield.prosec.model.RfBandScanSummary
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence
import com.uzylabs.sentinelshield.prosec.model.VpnEvidence
import com.uzylabs.sentinelshield.prosec.model.VpnTunnelState
import com.uzylabs.sentinelshield.prosec.model.WifiEvidence
import com.uzylabs.sentinelshield.prosec.ui.components.RfBandScannerCard
import com.uzylabs.sentinelshield.prosec.ui.components.SubscriptionMetadataChips
import com.uzylabs.sentinelshield.prosec.ui.screens.CellTowersScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.EvidenceReportsScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.RadarScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.VpnSettingsScreen
import com.uzylabs.sentinelshield.prosec.ui.theme.MyApplicationTheme
import com.uzylabs.sentinelshield.prosec.ui.theme.SentinelSkin
import com.uzylabs.sentinelshield.prosec.ui.theme.ThemePreferences
import com.uzylabs.sentinelshield.prosec.ui.theme.ThemePreferencesRepository
import com.uzylabs.sentinelshield.prosec.viewmodel.ForensicExportUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ThemeAndForensicUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleEmptyState(
        subscriptions: List<SubscriptionEvidence> = emptyList(),
        provenance: String = "runtime_permission_missing_location"
    ): SentinelSystemState {
        val ts = "2026-12-20T08:00:00Z"
        return SentinelSystemState(
            cellular = CellularSnapshot(
                capturedAt = ts,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = provenance,
                freshnessMs = null,
                subscriptions = subscriptions
            ),
            gps = GpsEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            wifi = WifiEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            ble = BleEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            network = NetworkEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "test", freshnessMs = 0L),
            vpn = VpnEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null)
        )
    }

    @Test
    fun themePreferencesRepository_persistsAllFourSkinsAndReducedMotion() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ThemePreferencesRepository(context)

        SentinelSkin.entries.forEach { skin ->
            repo.saveSkinAndAwait(skin)
            assertEquals(skin, repo.readPersistedPreferences().skin)
        }
        repo.saveReducedMotionAndAwait(true)
        assertTrue(repo.readPersistedPreferences().reducedMotion)
        repo.saveReducedMotionAndAwait(false)
        repo.saveSkinAndAwait(SentinelSkin.PHOSPHOR_MATRIX)
    }

    @Test
    fun vpnSettingsScreen_displaysFourSkinSwatchesAndReducedMotionToggle() {
        var selectedSkin: SentinelSkin? = null
        var reducedMotionToggled: Boolean? = null

        composeRule.setContent {
            MyApplicationTheme(skin = SentinelSkin.PHOSPHOR_MATRIX, reducedMotion = false) {
                VpnSettingsScreen(
                    state = sampleEmptyState(),
                    vpnState = VpnTunnelState(),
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
                    onUpdateDnsBlockerConfig = { _: DnsBlockerConfig -> },
                    onOpenPermissionWizard = {},
                    onOpenNotifications = {},
                    onOpenEvidenceArchive = {},
                    onOpenVpnCenter = {},
                    onRefresh = {},
                    themePrefs = ThemePreferences(SentinelSkin.PHOSPHOR_MATRIX, false),
                    onSelectSkin = { selectedSkin = it },
                    onToggleReducedMotion = { reducedMotionToggled = it }
                )
            }
        }
        composeRule.waitForIdle()

        SentinelSkin.entries.forEach { skin ->
            composeRule.onNodeWithTag("settings_skin_chip_${skin.id}")
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
        }

        composeRule.onNodeWithTag("settings_skin_chip_arctic_cyan")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(SentinelSkin.ARCTIC_CYAN, selectedSkin)

        composeRule.onNodeWithTag("settings_reduced_motion_switch")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(true, reducedMotionToggled)
    }

    @Test
    fun evidenceReportsScreen_rendersProgressVerifiedAndErrorForensicBanners() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val artifactFile = File(context.cacheDir, "sentinel_test.json").apply { writeText("{}") }
        val shaFile = File(context.cacheDir, "sentinel_test.json.sha256").apply { writeText("abc  sentinel_test.json\n") }
        val fakeDigest = "a".repeat(64)
        val fakeArtifact = ForensicExportArtifact(
            file = artifactFile,
            sha256Checksum = fakeDigest,
            format = "JSON",
            telemetryRecordCount = 3,
            cachedTowerCount = 2,
            sha256File = shaFile,
            fileSizeBytes = 128L,
            verified = true
        )

        var dismissed = 0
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
                    onExportPdf = {},
                    forensicExportState = ForensicExportUiState.Success(fakeArtifact, Intent(Intent.ACTION_SEND)),
                    onDismissForensicState = { dismissed++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forensic_export_verified_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("forensic_copy_sha256_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("forensic_share_artifact_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        assertTrue(composeRule.onAllNodesWithText("SHA-256 VERIFIED", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("sentinel_test.json.sha256", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(0, dismissed)
    }

    @Test
    fun evidenceReportsScreen_rendersExportingAndErrorStates() {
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
                    onExportPdf = {},
                    forensicExportState = ForensicExportUiState.Exporting("CSV")
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("forensic_export_progress_banner").assertIsDisplayed()
    }

    @Test
    fun evidenceReportsScreen_rendersErrorBanner() {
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
                    onExportPdf = {},
                    forensicExportState = ForensicExportUiState.Error("JSON", "Disk full")
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("forensic_export_error_banner").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Disk full", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun subscriptionMetadataChips_andEmptyStatePermissionLinksWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context as Application).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        val esimSub = SubscriptionEvidence(
            subscriptionId = 42,
            simSlotIndex = 1,
            carrierName = "TestNet",
            displayName = "eSIM 2",
            countryIso = "HR",
            isNetworkRoaming = true,
            mcc = "219",
            mnc = "01",
            isEmbedded = true,
            provenance = "android_subscription_manager_esim"
        )

        var rfPermsClicked = 0

        composeRule.setContent {
            MyApplicationTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(
                        rememberScrollState()
                    )
                ) {
                    SubscriptionMetadataChips(subscription = esimSub)
                    RfBandScannerCard(
                        summary = RfBandScanSummary(status = EvidenceStatus.UNAVAILABLE),
                        onStartScan = {},
                        onStopScan = {},
                        onOpenPermissions = { rfPermsClicked++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("subscription_chips_42").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("eSIM", substring = false).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("PLMN 219-01", substring = false).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("ROAMING", substring = false).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("SUB_MGR · eSIM", substring = false).fetchSemanticsNodes().isNotEmpty())

        composeRule.onNodeWithTag("rf_band_open_permissions_button")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, rfPermsClicked)
    }

    @Test
    fun cellTowersAndRadarEmptyStates_linkToPermissionsWhenLocationMissing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context as Application).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        var towerPermsClicked = 0
        composeRule.setContent {
            MyApplicationTheme {
                CellTowersScreen(
                    state = sampleEmptyState(),
                    selectedCell = null,
                    onSelectCell = {},
                    onRefresh = {},
                    onOpenPermissions = { towerPermsClicked++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("towers_empty_permissions_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, towerPermsClicked)
    }

    @Test
    fun radarEmptyState_linksToPermissionsWhenLocationMissing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context as Application).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        var radarPermsClicked = 0
        composeRule.setContent {
            MyApplicationTheme {
                RadarScreen(
                    state = sampleEmptyState(),
                    selectedCellEntity = null,
                    selectedObservation = null,
                    activeFilter = "ALL",
                    onSelectCellEntity = {},
                    onSelectObservation = {},
                    onSetFilter = {},
                    onNavigateToMap = {},
                    onRefresh = {},
                    onOpenPermissions = { radarPermsClicked++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("radar_empty_permissions_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, radarPermsClicked)
    }
}
