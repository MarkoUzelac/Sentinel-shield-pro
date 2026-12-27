package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.data.local.CachedCellTowerEntity
import com.uzylabs.sentinelshield.prosec.data.local.CellEntity as LocalCellEntity
import com.uzylabs.sentinelshield.prosec.data.local.ForensicDataExporter
import com.uzylabs.sentinelshield.prosec.model.BleDeviceItem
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
import com.uzylabs.sentinelshield.prosec.model.VpnEvidence
import com.uzylabs.sentinelshield.prosec.model.WifiEvidence
import com.uzylabs.sentinelshield.prosec.model.WifiScanItem
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyFinding
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyRiskLevel
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyType
import com.uzylabs.sentinelshield.prosec.telemetry.ImsiScannerTileService
import com.uzylabs.sentinelshield.prosec.telemetry.SentinelTelemetryRepository
import com.uzylabs.sentinelshield.prosec.ui.screens.CellTowersScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.RadarScreen
import com.uzylabs.sentinelshield.prosec.ui.screens.buildRadarObservations
import com.uzylabs.sentinelshield.prosec.ui.screens.selectPlottedRadarTargets
import com.uzylabs.sentinelshield.prosec.ui.theme.MyApplicationTheme
import com.uzylabs.sentinelshield.prosec.viewmodel.RadarObservation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class Release104FeaturesTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun buildConfig_matchesInstalledPackageAndAdvancesPast105() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val installed = context.packageManager.getPackageInfo(context.packageName, 0)
        assertEquals("com.uzylabs.sentinelshield.prosec", BuildConfig.APPLICATION_ID)
        assertEquals(BuildConfig.VERSION_NAME, installed.versionName)
        assertEquals(BuildConfig.VERSION_CODE.toLong(), installed.longVersionCode)
        assertTrue("Must be newer than the 1.0.5 download", BuildConfig.VERSION_CODE > 10005)
    }

    @Test
    fun forensicDataExporter_generatesCsvAndJsonWithDeterministicSha256Digests() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val exporter = ForensicDataExporter(context)

        val telemetry = listOf(
            LocalCellEntity(
                id = 1L,
                cellKey = "LTE_219_01_100_998877",
                cellId = 998877L,
                mcc = "219",
                mnc = "01",
                areaCode = 100,
                pci = 45,
                technology = "LTE",
                registered = true,
                signalDbm = -79,
                latitude = 45.8150,
                longitude = 15.9819,
                provenance = "device_observed_cell_info",
                timestampMs = 1765766400000L,
                capturedAt = "2026-12-16T01:00:00Z",
                isCipheringEncrypted = false,
                cipheringAlgorithm = "A5/0"
            )
        )
        val cachedTowers = listOf(
            CachedCellTowerEntity(
                cellKey = "LTE_219_01_100_998877",
                mcc = "219",
                mnc = "01",
                areaCode = 100,
                cellId = 998877L,
                technology = "LTE",
                latitude = 45.8200,
                longitude = 15.9900,
                rangeMeters = 350f,
                samplesCount = 8,
                confidence = "VERIFIED_DATABASE_LOCATION",
                attribution = "OpenCellID CC BY-SA 4.0",
                fetchedAtMs = 1765766400000L
            )
        )

        val csvArtifact = exporter.exportCsv(telemetry, cachedTowers)
        assertTrue(csvArtifact.file.exists())
        assertEquals("CSV", csvArtifact.format)
        assertEquals(1, csvArtifact.telemetryRecordCount)
        assertEquals(1, csvArtifact.cachedTowerCount)
        assertEquals(64, csvArtifact.sha256Checksum.length)
        assertEquals(ForensicDataExporter.computeFileSha256(csvArtifact.file), csvArtifact.sha256Checksum)

        val jsonArtifact = exporter.exportJson(telemetry, cachedTowers)
        assertTrue(jsonArtifact.file.exists())
        assertEquals("JSON", jsonArtifact.format)
        val jsonBody = jsonArtifact.file.readText()
        assertEquals(BuildConfig.VERSION_NAME, org.json.JSONObject(jsonBody).getString("appVersion"))
        assertTrue(jsonBody.contains("998877"))
        assertEquals(ForensicDataExporter.computeSha256(jsonBody), jsonArtifact.sha256Checksum)
    }

    @Test
    fun imsiScannerTileService_isRegisteredWithQuickSettingsPermissionAndHandlesLifecycleSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val component = ComponentName(context, ImsiScannerTileService::class.java)
        val serviceInfo = context.packageManager.getServiceInfo(component, PackageManager.GET_META_DATA)
        assertEquals(Manifest.permission.BIND_QUICK_SETTINGS_TILE, serviceInfo.permission)
        assertTrue(serviceInfo.exported)

        val qsIntent = android.content.Intent(android.service.quicksettings.TileService.ACTION_QS_TILE).apply {
            setPackage(context.packageName)
        }
        val resolved = context.packageManager.queryIntentServices(qsIntent, 0)
        assertTrue(resolved.any { it.serviceInfo.name == ImsiScannerTileService::class.java.name })

        val tileService = Robolectric.buildService(ImsiScannerTileService::class.java).create().get()
        tileService.onStartListening()
        tileService.onStopListening()

        // When FINE_LOCATION is denied, tapping tile safely does not crash or falsely mark service running
        shadowOf(context as Application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        tileService.onClick()
        assertFalse(SentinelTelemetryRepository.getInstance(context).serviceState.value.isForegroundRunning)
    }

    @Test
    fun radarObservations_correlateImsiAnomalyRisksAndPreserveRealGeolocationOnDotTap() {
        val ts = "2026-12-16T01:00:00Z"
        val gps = GpsEvidence(
            capturedAt = ts,
            status = EvidenceStatus.ACTIVE,
            provenance = "fused",
            freshnessMs = 400L,
            latitude = 45.81500,
            longitude = 15.98190,
            accuracyMeters = 8.4f
        )

        val criticalRogueCell = CellEntity(
            id = "GSM_001_01_999_776655",
            cellId = 776655L,
            technology = "GSM",
            registered = true,
            mcc = "001",
            mnc = "01",
            areaCode = 999,
            pci = 19,
            signalDbm = -64,
            coordinates = CellCoordinates(45.82100, 15.98900, 120f, "verified", "OpenCellID"),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
            lastObservationTimestamp = ts,
            provenance = "device_observed_cell_info",
            isCipheringEncrypted = false,
            cipheringAlgorithm = "A5/0"
        )

        val highRiskUnlocatedCell = CellEntity(
            id = "LTE_219_01_301_554433",
            cellId = 554433L,
            technology = "LTE",
            registered = false,
            mcc = "219",
            mnc = "01",
            areaCode = 301,
            pci = 42,
            signalDbm = -88,
            coordinates = null,
            locationVerificationStatus = LocationVerificationStatus.UNVERIFIED_UNKNOWN,
            lastObservationTimestamp = ts,
            provenance = "device_observed_cell_info"
        )

        val handoverFinding = CellAnomalyFinding(
            id = "HANDOVER_554433",
            type = CellAnomalyType.RAPID_HANDOVER_THRASHING,
            riskLevel = CellAnomalyRiskLevel.HIGH_ANOMALY,
            title = "Rapid Handover Thrashing Detected",
            description = "Ping-pong switches across towers.",
            technicalEvidence = "Cell ID: 554433, Switches: 4",
            recommendedAction = "Inspect radio environment."
        )

        val wifi = WifiEvidence(
            capturedAt = ts,
            status = EvidenceStatus.ACTIVE,
            provenance = "wifi_scan",
            freshnessMs = 200L,
            nearbyScans = listOf(WifiScanItem("TestAP", "11:22:33:44:55:66", -55, 5180, "[WPA3]"))
        )
        val ble = BleEvidence(
            capturedAt = ts,
            status = EvidenceStatus.ACTIVE,
            provenance = "ble_scan",
            freshnessMs = 200L,
            isBluetoothEnabled = true,
            devices = listOf(BleDeviceItem("Tracker-01", "AA:BB:CC:DD:EE:01", -62, "NONE", "LE", 1000L))
        )

        val observations = buildRadarObservations(
            cellEntities = listOf(criticalRogueCell, highRiskUnlocatedCell),
            wifi = wifi,
            ble = ble,
            gps = gps,
            anomalies = listOf(handoverFinding)
        )

        val rogueObs = observations.first { it.cellEntityId == criticalRogueCell.id }
        assertEquals(CellAnomalyRiskLevel.CRITICAL_ANOMALY, rogueObs.anomalyRisk)
        assertTrue(rogueObs.isLocationVerified)
        assertEquals(45.82100, rogueObs.towerLatitude!!, 0.00001)
        assertEquals(15.98900, rogueObs.towerLongitude!!, 0.00001)
        assertEquals(45.81500, rogueObs.captureLatitude!!, 0.00001)
        assertEquals(15.98190, rogueObs.captureLongitude!!, 0.00001)

        val highObs = observations.first { it.cellEntityId == highRiskUnlocatedCell.id }
        assertEquals(CellAnomalyRiskLevel.HIGH_ANOMALY, highObs.anomalyRisk)
        assertFalse(highObs.isLocationVerified)
        assertNull(highObs.towerLatitude)
        assertEquals(45.81500, highObs.captureLatitude!!, 0.00001)

        val wifiObs = observations.first { it.category == "WIFI" }
        assertFalse(wifiObs.isLocationVerified)
        assertEquals(45.81500, wifiObs.captureLatitude!!, 0.00001)

        val plotted = selectPlottedRadarTargets(observations)
        assertEquals(1, plotted.size)
        val target = plotted.single()

        val state = SentinelSystemState(
            cellular = CellularSnapshot(
                capturedAt = ts,
                status = EvidenceStatus.ACTIVE,
                provenance = "test",
                freshnessMs = 200L,
                cells = listOf(criticalRogueCell.toCellEvidence())
            ),
            gps = gps,
            wifi = wifi,
            ble = ble,
            network = NetworkEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "test", freshnessMs = 200L),
            vpn = VpnEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "test", freshnessMs = null),
            cellEntities = listOf(criticalRogueCell, highRiskUnlocatedCell),
            compass = CompassEvidence(azimuthDegrees = 0f, status = EvidenceStatus.ACTIVE, isHardwareSensorAvailable = true)
        )

        var navigatedToAnomalies = 0
        composeRule.setContent {
            var selectedCell by remember { mutableStateOf<CellEntity?>(null) }
            var selectedObs by remember { mutableStateOf<RadarObservation?>(null) }
            var activeFilter by remember { mutableStateOf("ALL") }
            MyApplicationTheme {
                RadarScreen(
                    state = state,
                    selectedCellEntity = selectedCell,
                    selectedObservation = selectedObs,
                    activeFilter = activeFilter,
                    onSelectCellEntity = { id -> selectedCell = state.cellEntities.firstOrNull { it.id == id } },
                    onSelectObservation = { selectedObs = it },
                    onSetFilter = { activeFilter = it },
                    onNavigateToMap = {},
                    onRefresh = {},
                    cellAnomalies = listOf(handoverFinding),
                    cellAnomalyRisk = CellAnomalyRiskLevel.CRITICAL_ANOMALY,
                    onNavigateToAnomalies = { navigatedToAnomalies++ }
                )
            }
        }
        composeRule.waitForIdle()

        // IMSI-catcher alert HUD & THREATS filter must be displayed
        composeRule.onNodeWithTag("radar_imsi_alert_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_filter_threats").performClick()
        composeRule.waitForIdle()

        // Tap plotted Red critical dot -> must open sheet with IMSI anomaly warning & geolocation coords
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

        composeRule.onNodeWithTag("radar_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_sheet_anomaly_warning").assertIsDisplayed()
        composeRule.onNodeWithTag("radar_sheet_geolocation").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("45.82100", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("45.81500", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertNotNull(target.towerLatitude)

        composeRule.onNodeWithTag("radar_sheet_anomalies_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, navigatedToAnomalies)
    }

    @Test
    fun cellTowersScreen_displaysImsiCatcherIndicatorsAndExpandsNeighborTowerDetails() {
        val ts = "2026-12-16T01:00:00Z"
        val rogueServingEntity = CellEntity(
            id = "GSM_001_01_999_776655",
            cellId = 776655L,
            technology = "GSM",
            registered = true,
            mcc = "001",
            mnc = "01",
            areaCode = 999,
            pci = 19,
            signalDbm = -64,
            coordinates = CellCoordinates(45.82100, 15.98900, 120f, "verified", "OpenCellID"),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
            lastObservationTimestamp = ts,
            provenance = "device_observed_cell_info",
            isCipheringEncrypted = false,
            cipheringAlgorithm = "A5/0"
        )
        val highRiskNeighborEntity = CellEntity(
            id = "LTE_219_01_301_554433",
            cellId = 554433L,
            technology = "LTE",
            registered = false,
            mcc = "219",
            mnc = "01",
            areaCode = 301,
            pci = 42,
            signalDbm = -84,
            coordinates = null,
            locationVerificationStatus = LocationVerificationStatus.UNVERIFIED_UNKNOWN,
            lastObservationTimestamp = ts,
            provenance = "device_observed_cell_info"
        )
        val handoverFinding = CellAnomalyFinding(
            id = "HANDOVER_554433",
            type = CellAnomalyType.RAPID_HANDOVER_THRASHING,
            riskLevel = CellAnomalyRiskLevel.HIGH_ANOMALY,
            title = "Rapid Handover Thrashing Detected",
            description = "Ping-pong switches across towers.",
            technicalEvidence = "Cell ID: 554433, Switches: 4",
            recommendedAction = "Inspect radio environment."
        )

        val state = SentinelSystemState(
            cellular = CellularSnapshot(
                capturedAt = ts,
                status = EvidenceStatus.ACTIVE,
                provenance = "device_observed_cell_info",
                freshnessMs = 200L,
                cells = listOf(rogueServingEntity.toCellEvidence(), highRiskNeighborEntity.toCellEvidence())
            ),
            gps = GpsEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "fused", freshnessMs = 200L, latitude = 45.8150, longitude = 15.9819, accuracyMeters = 8.0f),
            wifi = WifiEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "wifi_scan", freshnessMs = 200L),
            ble = BleEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "ble_scan", freshnessMs = 200L, isBluetoothEnabled = true),
            network = NetworkEvidence(capturedAt = ts, status = EvidenceStatus.ACTIVE, provenance = "network", freshnessMs = 200L),
            vpn = VpnEvidence(capturedAt = ts, status = EvidenceStatus.UNAVAILABLE, provenance = "vpn", freshnessMs = null),
            cellEntities = listOf(rogueServingEntity, highRiskNeighborEntity)
        )

        var navigatedToAnomalies = 0
        composeRule.setContent {
            var selectedNeighbor by remember { mutableStateOf<CellEvidence?>(null) }
            MyApplicationTheme {
                CellTowersScreen(
                    state = state,
                    selectedCell = selectedNeighbor,
                    onSelectCell = { selectedNeighbor = it },
                    onRefresh = {},
                    cellAnomalies = listOf(handoverFinding),
                    cellAnomalyRisk = CellAnomalyRiskLevel.CRITICAL_ANOMALY,
                    onNavigateToAnomalies = { navigatedToAnomalies++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("towers_imsi_alert_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("towers_imsi_inspect_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("towers_copy_serving_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        assertTrue(composeRule.onAllNodesWithText("IMSI CRITICAL", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("HIGH IMSI RISK", substring = true).fetchSemanticsNodes().isNotEmpty())

        composeRule.onNodeWithTag("towers_neighbor_card_0").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("TOWER RF DETAILS", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Air Ciphering", substring = true).fetchSemanticsNodes().isNotEmpty())

        composeRule.onNodeWithTag("towers_imsi_inspect_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, navigatedToAnomalies)
    }
}
