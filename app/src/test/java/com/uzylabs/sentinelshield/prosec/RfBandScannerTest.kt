package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.model.BleDeviceItem
import com.uzylabs.sentinelshield.prosec.model.BleEvidence
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.WifiEvidence
import com.uzylabs.sentinelshield.prosec.model.WifiScanItem
import com.uzylabs.sentinelshield.prosec.telemetry.RfBandScannerService
import com.uzylabs.sentinelshield.prosec.telemetry.RfBandSpectrumAnalyzer
import com.uzylabs.sentinelshield.prosec.telemetry.SentinelTelemetryRepository
import com.uzylabs.sentinelshield.prosec.ui.components.RfBandScannerCard
import com.uzylabs.sentinelshield.prosec.ui.components.RfScanReadiness
import com.uzylabs.sentinelshield.prosec.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RfBandScannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun analyzer_countsDistinctPhysicalTowersAndGroupsCellularWifiAndBleBands() {
        // Two LTE sectors on the same eNodeB (0x12345_01 and 0x12345_02 -> same eNodeB 0x12345)
        // plus one distinct 5G NR tower on n78
        val lteSector1 = CellEvidence(
            technology = "LTE",
            registered = true,
            mcc = "310",
            mnc = "260",
            cellId = (0x12345L shl 8) + 1L,
            areaCode = 1001,
            pci = 12,
            signalDbm = -84,
            signalLevel = 4,
            channelNumber = 66786,
            bandwidthKhz = 20_000,
            hardwareBands = listOf(66)
        )
        val lteSector2SameTower = CellEvidence(
            technology = "LTE",
            registered = false,
            mcc = "310",
            mnc = "260",
            cellId = (0x12345L shl 8) + 2L,
            areaCode = 1001,
            pci = 13,
            signalDbm = -92,
            signalLevel = 3,
            channelNumber = 1500
        )
        val nrTower = CellEvidence(
            technology = "NR",
            registered = false,
            mcc = "310",
            mnc = "260",
            cellId = 999888777L,
            areaCode = 1001,
            pci = 44,
            signalDbm = -89,
            signalLevel = 3,
            channelNumber = 640_000,
            hardwareBands = listOf(78)
        )

        val cellular = CellularSnapshot(
            capturedAt = "2026-11-27T01:40:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_cell_info",
            freshnessMs = 500L,
            cells = listOf(lteSector1, lteSector2SameTower, nrTower)
        )
        val wifi = WifiEvidence(
            capturedAt = "2026-11-27T01:40:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_connected_wifi",
            freshnessMs = 0L,
            connectedSsid = "LabNet",
            bssid = "aa:bb:cc:dd:ee:01",
            rssi = -52,
            frequencyMhz = 5180,
            nearbyScans = listOf(
                WifiScanItem("Cafe", "aa:bb:cc:dd:ee:02", -71, 2412, "[WPA2-PSK]")
            )
        )
        val ble = BleEvidence(
            capturedAt = "2026-11-27T01:40:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_ble_scan",
            freshnessMs = 0L,
            isBluetoothEnabled = true,
            isScanning = true,
            devices = listOf(
                BleDeviceItem("SensorA", "00:11:22:33:44:55", -67, "NONE", "LE", 1_700_000_000L)
            )
        )

        val summary = RfBandSpectrumAnalyzer.analyze(
            cellular = cellular,
            wifi = wifi,
            ble = ble,
            scanCount = 1L,
            isScanning = false
        )

        // 2 physical towers (1 LTE eNodeB across 2 sectors + 1 NR tower), 3 observed cells
        assertEquals(EvidenceStatus.ACTIVE, summary.status)
        assertEquals(2, summary.detectedTowerCount)
        assertEquals(3, summary.totalObservedCells)
        assertEquals(6, summary.activeBandCount) // B66, B3, n78, Wi-Fi 5GHz, Wi-Fi 2.4GHz, BLE 2.4GHz
        assertEquals("Band 66 (1700/2100 MHz AWS-3)", summary.servingBandLabel)
        assertTrue(summary.bands.any { it.bandId == "LTE_B66" && it.hasServingCell && it.detectedCount == 1 })
        assertTrue(summary.bands.any { it.bandId == "NR_N78" && it.detectedCount == 1 })
        assertTrue(summary.bands.any { it.bandId == "WIFI_5GHZ" && it.detectedCount == 1 })
        assertTrue(summary.bands.any { it.bandId == "WIFI_2_4GHZ" && it.detectedCount == 1 })
        assertTrue(summary.bands.any { it.bandId == "BLE_2_4GHZ" && it.detectedCount == 1 })
    }

    @Test
    fun analyzer_reportsUnavailableAndZeroTowersWhenPermissionsMissing() {
        val emptyCellular = CellularSnapshot(
            capturedAt = "2026-11-27T01:40:00Z",
            status = EvidenceStatus.UNAVAILABLE,
            provenance = "runtime_permission_missing",
            freshnessMs = null
        )
        val summary = RfBandSpectrumAnalyzer.analyze(
            cellular = emptyCellular,
            wifi = null,
            ble = null,
            diagnosticNote = "Permissions required"
        )
        assertEquals(EvidenceStatus.UNAVAILABLE, summary.status)
        assertEquals(0, summary.detectedTowerCount)
        assertEquals(0, summary.activeBandCount)
        assertTrue(summary.bands.isEmpty())
    }

    @Test
    fun manifestAndService_registerRfBandScannerServiceAndHandleStartStopSafely(): Unit = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val serviceInfo = context.packageManager.getServiceInfo(
            ComponentName(context, RfBandScannerService::class.java),
            0
        )
        assertFalse(serviceInfo.exported)
        assertTrue((serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) != 0)
        assertEquals(0, serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

        // Deny runtime permissions to ensure graceful diagnostic behavior without crashing
        val shadowApp = shadowOf(context as Application)
        shadowApp.denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )

        val scanIntent = Intent(context, RfBandScannerService::class.java).apply {
            action = RfBandScannerService.ACTION_SCAN_ONCE
        }
        val stopIntent = Intent(context, RfBandScannerService::class.java).apply {
            action = RfBandScannerService.ACTION_STOP_SCAN
        }

        val controller = Robolectric.buildService(RfBandScannerService::class.java, scanIntent).create()
        val service = controller.get()
        assertNotNull(service.onBind(scanIntent))

        val summary = service.performSingleBandScan(continuousMode = false)
        assertEquals(0, summary.detectedTowerCount)
        assertEquals(EvidenceStatus.UNAVAILABLE, summary.status)
        assertTrue(SentinelTelemetryRepository.getInstance(context).rfBandScanSummary.value.scanCount >= 1L)

        // Rapid scan -> stop must not crash and must return START_NOT_STICKY
        service.onStartCommand(scanIntent, 0, 1)
        val stopRes = service.onStartCommand(stopIntent, 0, 2)
        assertEquals(Service.START_NOT_STICKY, stopRes)
        val shadow = shadowOf(service)
        assertTrue(shadow.isForegroundStopped)
        assertTrue(shadow.isStoppedBySelf)
        assertEquals(RfBandScannerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        controller.destroy()
    }

    @Test
    fun rfBandScannerCard_rendersDetectedTowerCountAndBandFilters() {
        val cellular = CellularSnapshot(
            capturedAt = "2026-11-27T01:40:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_cell_info",
            freshnessMs = 200L,
            cells = listOf(
                CellEvidence(
                    technology = "LTE",
                    registered = true,
                    mcc = "310",
                    mnc = "410",
                    cellId = 41001L,
                    areaCode = 500,
                    pci = 88,
                    signalDbm = -82,
                    signalLevel = 4,
                    channelNumber = 1500
                )
            )
        )
        val wifi = WifiEvidence(
            capturedAt = "2026-11-27T01:40:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_connected_wifi",
            freshnessMs = 0L,
            frequencyMhz = 5220,
            rssi = -59,
            bssid = "11:22:33:44:55:66"
        )
        val populatedSummary = RfBandSpectrumAnalyzer.analyze(
            cellular = cellular,
            wifi = wifi,
            scanCount = 2L
        )

        composeRule.setContent {
            MyApplicationTheme {
                RfBandScannerCard(
                    summary = populatedSummary,
                    onStartScan = {},
                    onStopScan = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("rf_band_scanner_card").assertIsDisplayed()
        composeRule.onNodeWithTag("rf_band_scan_button")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithTag("rf_detected_tower_count").assertIsDisplayed()
        composeRule.onNodeWithTag("rf_band_row_LTE_B3").assertIsDisplayed()
        composeRule.onNodeWithTag("rf_band_row_WIFI_5GHZ").assertIsDisplayed()

        // Filter to WI-FI only
        composeRule.onNodeWithTag("rf_band_filter_wifi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rf_band_row_WIFI_5GHZ").assertIsDisplayed()

        // Filter to BLE (none observed -> explicit empty state)
        composeRule.onNodeWithTag("rf_band_filter_ble").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rf_band_empty_state").assertIsDisplayed()
    }

    @Test
    fun rfScanReadinessRequiresFineLocationAndEnabledLocationServices() {
        assertFalse(
            RfScanReadiness(
                hasLocationPermission = false,
                isLocationServicesEnabled = true,
                hasTelephonyHardware = true
            ).canStartLocationForegroundScan
        )
        assertFalse(
            RfScanReadiness(
                hasLocationPermission = true,
                isLocationServicesEnabled = false,
                hasTelephonyHardware = true
            ).canStartLocationForegroundScan
        )
        assertFalse(
            RfScanReadiness(
                hasLocationPermission = false,
                isLocationServicesEnabled = false,
                hasTelephonyHardware = true
            ).canStartLocationForegroundScan
        )
        assertTrue(
            RfScanReadiness(
                hasLocationPermission = true,
                isLocationServicesEnabled = true,
                hasTelephonyHardware = true
            ).canStartLocationForegroundScan
        )
    }

}
