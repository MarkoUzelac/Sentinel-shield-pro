package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.model.*
import com.uzylabs.sentinelshield.prosec.telemetry.BleBeaconParser
import com.uzylabs.sentinelshield.prosec.telemetry.BleCollector
import com.uzylabs.sentinelshield.prosec.telemetry.ThreatEngine
import com.uzylabs.sentinelshield.prosec.telemetry.WifiCollector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WifiAndBleCollectorAuditTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun wifiCollector_frequencyToChannel_supports24GHz5GHzAnd6GHz() {
        assertEquals(1, WifiCollector.frequencyToChannel(2412))
        assertEquals(6, WifiCollector.frequencyToChannel(2437))
        assertEquals(14, WifiCollector.frequencyToChannel(2484))
        assertEquals(36, WifiCollector.frequencyToChannel(5180))
        assertEquals(149, WifiCollector.frequencyToChannel(5745))
        assertEquals(2, WifiCollector.frequencyToChannel(5935))
        assertEquals(1, WifiCollector.frequencyToChannel(5955))
        assertEquals(45, WifiCollector.frequencyToChannel(6175))
        assertNull(WifiCollector.frequencyToChannel(900))
    }

    @Test
    fun wifiCollector_classifyCapabilities_distinguishesWpa3OweWpa2WpaWepAndOpen() {
        assertEquals("WPA3", WifiCollector.classifyCapabilities("[SAE-H2E-CCMP][ESS]"))
        assertEquals("OWE", WifiCollector.classifyCapabilities("[OWE][ESS]"))
        assertEquals("WPA2", WifiCollector.classifyCapabilities("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]"))
        assertEquals("WPA", WifiCollector.classifyCapabilities("[WPA-PSK-TKIP][ESS]"))
        assertEquals("WEP", WifiCollector.classifyCapabilities("[WEP][ESS]"))
        assertEquals("OPEN", WifiCollector.classifyCapabilities("[ESS]"))
    }

    @Test
    fun wifiCollector_detectWifiAuditFlags_catchesEvilTwinBssidRoamAndWeakRssi() {
        val nearby = listOf(
            WifiScanItem("CorpNet", "AA:BB:CC:DD:EE:01", -52, 5180, "[WPA2-EAP-CCMP][ESS]"),
            WifiScanItem("CorpNet", "DE:AD:BE:EF:00:99", -44, 2437, "[ESS]")
        )
        val flags = WifiCollector.detectWifiAuditFlags(
            connectedSsid = "CorpNet",
            connectedBssid = "AA:BB:CC:DD:EE:01",
            connectedSecurity = "WPA2-EAP",
            connectedRssi = -85,
            previousBssidForSsid = "AA:BB:CC:DD:EE:00",
            nearbyScans = nearby
        )
        assertTrue("WEAK_SIGNAL_RSSI" in flags)
        assertTrue("BSSID_ROAM_TRANSITION" in flags)
        assertTrue("EVIL_TWIN_MIXED_SECURITY" in flags)
    }

    @Test
    fun bleBeaconParser_decodesIBeaconEddystoneAndTrackerFrames() {
        // iBeacon payload: 0x02, 0x15 + 16B UUID + 2B major + 2B minor + 1B txPower (-59)
        val uuid = UUID.fromString("E2C56DB5-DFFB-48D2-B060-D0F5A71096E0")
        val iBeaconBytes = ByteBuffer.allocate(23).apply {
            put(0x02)
            put(0x15)
            putLong(uuid.mostSignificantBits)
            putLong(uuid.leastSignificantBits)
            putShort(101.toShort())
            putShort(202.toShort())
            put((-59).toByte())
        }.array()

        val iBeacon = BleBeaconParser.parseRaw(
            deviceName = null,
            serviceUuids = emptyList(),
            manufacturerIds = listOf(0x004C),
            manufacturerData = mapOf(0x004C to iBeaconBytes),
            serviceData = emptyMap()
        )
        assertEquals("IBEACON", iBeacon.category)
        assertEquals("iBeacon", iBeacon.protocol)
        assertTrue(iBeacon.identifier.orEmpty().contains("E2C56DB5-DFFB-48D2-B060-D0F5A71096E0"))
        assertTrue(iBeacon.identifier.orEmpty().contains("Maj:101"))
        assertTrue(iBeacon.identifier.orEmpty().contains("Min:202"))
        assertEquals(-59, iBeacon.txPowerDbm)

        // Apple FindMy tracker payload
        val findMy = BleBeaconParser.parseRaw(
            deviceName = null,
            serviceUuids = emptyList(),
            manufacturerIds = listOf(0x004C),
            manufacturerData = mapOf(0x004C to byteArrayOf(0x12, 0x19, 0x10, 0x01, 0x02, 0x03)),
            serviceData = emptyMap()
        )
        assertEquals("TRACKER_FINDMY", findMy.category)
        assertEquals("Apple FindMy", findMy.protocol)
        assertTrue(findMy.identifier.orEmpty().startsWith("FindMy:"))

        // Eddystone-UID payload
        val eddystoneUidBytes = byteArrayOf(
            0x00, (-45).toByte(),
            0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09, 0x0A,
            0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte()
        )
        val eddystoneUid = BleBeaconParser.parseRaw(
            deviceName = null,
            serviceUuids = listOf("0000FEAA-0000-1000-8000-00805F9B34FB"),
            manufacturerIds = emptyList(),
            manufacturerData = emptyMap(),
            serviceData = mapOf("0000FEAA-0000-1000-8000-00805F9B34FB" to eddystoneUidBytes)
        )
        assertEquals("Eddystone-UID", eddystoneUid.protocol)
        assertEquals("NS:0102030405060708090A Inst:AABBCCDDEEFF", eddystoneUid.identifier)
        assertEquals(-45, eddystoneUid.txPowerDbm)

        // Eddystone-URL payload
        val eddystoneUrlBytes = byteArrayOf(0x10, (-50).toByte(), 0x03) +
            "uzylabs".toByteArray(Charsets.US_ASCII) + byteArrayOf(0x07)
        val eddystoneUrl = BleBeaconParser.parseRaw(
            deviceName = null,
            serviceUuids = emptyList(),
            manufacturerIds = emptyList(),
            manufacturerData = emptyMap(),
            serviceData = mapOf("0000FEAA-0000-1000-8000-00805F9B34FB" to eddystoneUrlBytes)
        )
        assertEquals("Eddystone-URL", eddystoneUrl.protocol)
        assertEquals("https://uzylabs.com", eddystoneUrl.identifier)
    }

    @Test
    fun threatEngine_auditsWifiSecurityWithoutWpa3FalsePositiveAndFlagsCloseBleTrackers() {
        val engine = ThreatEngine()
        val cellular = CellularSnapshot(
            capturedAt = "2026-12-14T20:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "test",
            freshnessMs = 0L,
            cells = listOf(
                CellEvidence("NR", true, "310", "260", 12345L, 300, 12, -80, 4)
            )
        )
        val wpa3Wifi = WifiEvidence(
            capturedAt = "2026-12-14T20:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_connected_wifi_api31",
            freshnessMs = 0L,
            connectedSsid = "SecureNet",
            bssid = "11:22:33:44:55:66",
            rssi = -55,
            frequencyMhz = 5955,
            channel = 1,
            security = "WPA3-SAE",
            auditFlags = listOf("EVIL_TWIN_MIXED_SECURITY"),
            nearbyScans = listOf(WifiScanItem("SecureNet", "11:22:33:44:55:66", -55, 5955, "[SAE-H2E-CCMP][ESS]"))
        )
        val bleWithTracker = BleEvidence(
            capturedAt = "2026-12-14T20:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_ble_signals",
            freshnessMs = 0L,
            isBluetoothEnabled = true,
            isScanning = true,
            devices = listOf(
                BleDeviceItem(
                    name = null,
                    address = "DE:AD:CA:FE:11:22",
                    rssi = -62,
                    bondState = "UNBONDED",
                    type = "BLE",
                    timestampMs = 1765742400000L,
                    isRandomizedAddress = true,
                    deviceCategory = "TRACKER_FINDMY",
                    beaconProtocol = "Apple FindMy",
                    beaconIdentifier = "FindMy:0x10:010203"
                )
            )
        )
        val network = NetworkEvidence(
            capturedAt = "2026-12-14T20:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "test",
            freshnessMs = 0L,
            isConnected = true
        )
        val vpn = VpnEvidence(
            capturedAt = "2026-12-14T20:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "test",
            freshnessMs = 0L,
            isVpnActive = true
        )

        val findings = engine.analyze(cellular, wpa3Wifi, network, vpn, bleWithTracker)
        assertFalse(findings.any { it.id == "WIFI_OPEN_NETWORK" })
        assertTrue(findings.any { it.id == "WIFI_EVIL_TWIN_SUSPECTED" })
        assertTrue(findings.any { it.id == "BLE_TRACKER_PROXIMITY" && it.evidenceDetails.contains("FindMy:0x10:010203") })
    }

    @Test
    fun collectors_handleMissingPermissionsGracefullyWithoutCrashing() {
        val shadowApp = shadowOf(context as Application)
        shadowApp.denyPermissions(
            Manifest.permission.ACCESS_WIFI_STATE,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.BLUETOOTH_SCAN
        )

        val wifiCollector = WifiCollector(context)
        val wifiEv = wifiCollector.collect()
        assertEquals(EvidenceStatus.UNAVAILABLE, wifiEv.status)
        assertEquals("runtime_permission_missing", wifiEv.provenance)
        wifiCollector.release()

        val bleCollector = BleCollector(context)
        val bleEv = bleCollector.collect()
        assertEquals(EvidenceStatus.UNAVAILABLE, bleEv.status)
    }
}
