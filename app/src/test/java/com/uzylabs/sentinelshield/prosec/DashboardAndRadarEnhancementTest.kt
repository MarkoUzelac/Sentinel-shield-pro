package com.uzylabs.sentinelshield.prosec

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.uzylabs.sentinelshield.prosec.model.BleEvidence
import com.uzylabs.sentinelshield.prosec.model.CellCoordinates
import com.uzylabs.sentinelshield.prosec.model.CellEntity
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.CompassEvidence
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.GpsEvidence
import com.uzylabs.sentinelshield.prosec.model.LocationVerificationStatus
import com.uzylabs.sentinelshield.prosec.model.NetworkEvidence
import com.uzylabs.sentinelshield.prosec.model.SentinelSystemState
import com.uzylabs.sentinelshield.prosec.model.SignalSample
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence
import com.uzylabs.sentinelshield.prosec.model.VpnEvidence
import com.uzylabs.sentinelshield.prosec.model.WifiEvidence
import com.uzylabs.sentinelshield.prosec.ui.screens.DashboardScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.RadarScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.buildRadarObservations
import com.uzylabs.sentinelshield.prosec.ui.screens.selectPlottedRadarTargets
import com.uzylabs.sentinelshield.prosec.ui.theme.MyApplicationTheme
import com.uzylabs.sentinelshield.prosec.viewmodel.RadarObservation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class DashboardAndRadarEnhancementTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboardScreen_rendersMultiSimMetricTiles_andSwitchesLiveRadioMatrixOnTileTap() {
        val ts = "2026-12-15T01:00:00Z"
        val sub1 = SubscriptionEvidence(
            subscriptionId = 1,
            simSlotIndex = 0,
            carrierName = "AlphaTel",
            displayName = "AlphaTel",
            countryIso = "hr",
            isNetworkRoaming = false
        )
        val sub2 = SubscriptionEvidence(
            subscriptionId = 2,
            simSlotIndex = 1,
            carrierName = "Beta5G",
            displayName = "Beta5G",
            countryIso = "hr",
            isNetworkRoaming = true
        )
        val cell1 = CellEvidence(
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            cellId = 111001L,
            areaCode = 10,
            pci = 14,
            signalDbm = -82,
            signalLevel = 4,
            rsrp = -82,
            rsrq = -8,
            sinr = 16,
            rssi = -62,
            channelNumber = 1300,
            subscriptionId = 1
        )
        val cell2 = CellEvidence(
            technology = "NR",
            registered = true,
            mcc = "219",
            mnc = "10",
            cellId = 222002L,
            areaCode = 20,
            pci = 88,
            signalDbm = -95,
            signalLevel = 3,
            rsrp = -95,
            rsrq = -11,
            sinr = 9,
            rssi = -70,
            channelNumber = 640000,
            subscriptionId = 2
        )
        val entity1 = CellEntity(
            id = "LTE_219_01_10_111001_sub1",
            cellId = 111001L,
            eNodeBId = 433L,
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            areaCode = 10,
            pci = 14,
            signalDbm = -82,
            signalLevel = 4,
            rsrp = -82,
            rsrq = -8,
            sinr = 16,
            rssi = -62,
            lastObservationTimestamp = ts,
            provenance = "device_observed_cell_info",
            subscriptionId = 1
        )
        val entity2 = CellEntity(
            id = "NR_219_10_20_222002_sub2",
            cellId = 222002L,
            technology = "NR",
            registered = true,
            mcc = "219",
            mnc = "10",
            areaCode = 20,
            pci = 88,
            signalDbm = -95,
            signalLevel = 3,
            rsrp = -95,
            rsrq = -11,
            sinr = 9,
            rssi = -70,
            lastObservationTimestamp = ts,
            provenance = "device_observed_cell_info",
            subscriptionId = 2
        )

        val state = SentinelSystemState(
            cellular = CellularSnapshot(
                capturedAt = ts,
                status = EvidenceStatus.ACTIVE,
                provenance = "multi_sim_test",
                freshnessMs = 250L,
                subscriptions = listOf(sub1, sub2),
                cells = listOf(cell1, cell2)
            ),
            gps = GpsEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            wifi = WifiEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            ble = BleEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            network = NetworkEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "test", freshnessMs = 250L),
            vpn = VpnEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            lastTelemetryUpdate = ts,
            cellEntities = listOf(entity1, entity2)
        )

        composeRule.setContent {
            MyApplicationTheme {
                DashboardScreen(
                    state = state,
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

        composeRule.onNodeWithTag("dashboard_grant_phone_state_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)

        composeRule.onNodeWithTag("dashboard_sim_tile_1")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("dashboard_sim_tile_2")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithText("219/01", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("219/10", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Live Radio Matrix · SIM 1")
            .performScrollTo()
            .assertIsDisplayed()

        // Tap SIM 2 tile and verify the Live Radio Matrix updates to SIM 2's NR telemetry
        composeRule.onNodeWithTag("dashboard_sim_tile_2")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Live Radio Matrix · SIM 2")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("222002", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("-95", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("-70", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun radarScreen_togglesImmersiveSweepMode_andOpensLiveDetailSheetOnScanDotTap() {
        val ts = "2026-12-15T01:05:00Z"
        val gps = GpsEvidence(
            capturedAt = ts,
            status = EvidenceStatus.ACTIVE,
            provenance = "fused",
            freshnessMs = 300L,
            latitude = 45.8150,
            longitude = 15.9819
        )
        val verifiedCell = CellEntity(
            id = "LTE_219_01_301_445566",
            cellId = 445566L,
            eNodeBId = 1740L,
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            areaCode = 301,
            pci = 77,
            channelNumber = 1850,
            signalDbm = -84,
            signalLevel = 4,
            rsrp = -84,
            rsrq = -9,
            sinr = 14,
            rssi = -65,
            coordinates = CellCoordinates(45.8220, 15.9910, 250f, "verified", "OpenCellID"),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
            lastObservationTimestamp = ts,
            provenance = "device_observed_cell_info",
            confidenceLabel = "VERIFIED_DATABASE_LOCATION",
            signalHistory = listOf(
                SignalSample(ts, 1000L, -88, -88, -10, 12),
                SignalSample(ts, 2000L, -84, -84, -9, 14)
            )
        )
        val state = SentinelSystemState(
            cellular = CellularSnapshot(
                capturedAt = ts,
                status = EvidenceStatus.ACTIVE,
                provenance = "device_observed_cell_info",
                freshnessMs = 300L,
                cells = listOf(verifiedCell.toCellEvidence())
            ),
            gps = gps,
            wifi = WifiEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "wifi", freshnessMs = 300L),
            ble = BleEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "ble", freshnessMs = 300L),
            network = NetworkEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "net", freshnessMs = 300L),
            vpn = VpnEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "vpn", freshnessMs = null),
            cellEntities = listOf(verifiedCell),
            compass = CompassEvidence(
                azimuthDegrees = 35f,
                source = "RotationVector",
                status = EvidenceStatus.ACTIVE,
                provenance = "sensor_active",
                isHardwareSensorAvailable = true
            )
        )

        val observations = buildRadarObservations(
            cellEntities = listOf(verifiedCell),
            wifi = state.wifi,
            ble = state.ble,
            gps = gps
        )
        val target = selectPlottedRadarTargets(observations).single()
        var mapNavigatedCount = 0

        composeRule.setContent {
            var selectedCell by remember { mutableStateOf<CellEntity?>(null) }
            var selectedObs by remember { mutableStateOf<RadarObservation?>(null) }
            MyApplicationTheme {
                RadarScreen(
                    state = state,
                    selectedCellEntity = selectedCell,
                    selectedObservation = selectedObs,
                    activeFilter = "ALL",
                    onSelectCellEntity = { id ->
                        selectedCell = state.cellEntities.firstOrNull { it.id == id }
                    },
                    onSelectObservation = { obs ->
                        selectedObs = obs
                    },
                    onSetFilter = {},
                    onNavigateToMap = { mapNavigatedCount++ },
                    onRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Toggle Immersive Sweep Dialog ON and EXIT cleanly
        composeRule.onNodeWithTag("radar_immersive_toggle_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("radar_immersive_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_immersive_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_immersive_exit_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("radar_immersive_dialog").assertDoesNotExist()

        // 2. Tap exact polar coordinate of the plotted base station dot on radar_canvas
        composeRule.onNodeWithTag("radar_canvas").performTouchInput {
            val marginPx = 20.dp.toPx()
            val maxRadius = (minOf(width, height) / 2f) - marginPx
            val angleDeg = target.angleDegrees!! - 90f
            val rad = Math.toRadians(angleDeg.toDouble()).toFloat()
            val distPx = maxRadius * target.distanceNormalized!!
            val bx = (width / 2f) + (distPx * cos(rad))
            val by = (height / 2f) + (distPx * sin(rad))
            click(Offset(bx, by))
        }
        composeRule.waitForIdle()

        // 3. Verify Live Detail Sheet displays azimuth bearing and cell IDs
        composeRule.onNodeWithTag("radar_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_sheet_azimuth").assertIsDisplayed()

        val expectedBearing = "${target.angleDegrees!!.roundToInt()}°"
        assertTrue(composeRule.onAllNodesWithText(expectedBearing, substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("445566", substring = true).fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithText("219 / 01").assertIsDisplayed()
        composeRule.onNodeWithText("301 · 77").assertIsDisplayed()

        composeRule.onNodeWithTag("radar_sheet_map_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("radar_sheet_close_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("radar_detail_sheet").assertDoesNotExist()
        assertEquals(0, mapNavigatedCount)
    }
}
