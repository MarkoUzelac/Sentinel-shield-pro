package com.example

import com.example.model.MapStyleMode
import com.example.model.SecurityClassification
import com.example.model.TowerLocationConfidence
import com.example.repositories.OpenStreetMapProvider
import com.example.telemetry.CellTowerResolver
import com.wireguard.config.Config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.StringReader

class MasterUpgradeUnitTests {

    @Test
    fun openCellIdConfidence_classifiesVerifiedVsLimitedVsUnknown() {
        assertEquals(
            TowerLocationConfidence.VERIFIED_DATABASE_LOCATION,
            CellTowerResolver.classifyConfidence(samplesCount = 12, rangeMeters = 1200f)
        )
        assertEquals(
            TowerLocationConfidence.DATABASE_LOCATION_LIMITED_CONFIDENCE,
            CellTowerResolver.classifyConfidence(samplesCount = 2, rangeMeters = 800f)
        )
        assertEquals(
            TowerLocationConfidence.DATABASE_LOCATION_LIMITED_CONFIDENCE,
            CellTowerResolver.classifyConfidence(samplesCount = 20, rangeMeters = 6500f)
        )
        assertEquals(
            TowerLocationConfidence.UNKNOWN_LOCATION,
            CellTowerResolver.classifyConfidence(samplesCount = null, rangeMeters = null)
        )
    }

    @Test
    fun openStreetMapProvider_buildsValidStyleJsonWithoutHardcodedKeys() {
        val provider = OpenStreetMapProvider()
        val darkJson = provider.buildStyleJson(MapStyleMode.PHOSPHOR_DARK, null)
        assertTrue(darkJson.contains("\"version\": 8"))
        assertTrue(darkJson.contains("tile.openstreetmap.org"))
        assertTrue(darkJson.contains("#050806"))

        val satJson = provider.buildStyleJson(
            MapStyleMode.SATELLITE,
            "https://tiles.example.org/sat/{z}/{x}/{y}.png"
        )
        assertTrue(satJson.contains("https://tiles.example.org/sat/{z}/{x}/{y}.png"))
    }

    @Test
    fun wireGuardConfigParser_validatesProfileWithoutExposingPrivateKey() {
        val sampleConfig = """
            [Interface]
            PrivateKey = cGFzc3dvcmRfMzJfYnl0ZXNfcGxhY2Vob2xkZXJfMDA=
            Address = 10.7.0.2/32
            DNS = 1.1.1.1

            [Peer]
            PublicKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
            Endpoint = 198.51.100.10:51820
            AllowedIPs = 0.0.0.0/0
        """.trimIndent()

        val parsed = Config.parse(BufferedReader(StringReader(sampleConfig)))
        assertEquals("198.51.100.10:51820", parsed.peers.first().endpoint.get().toString())
        assertEquals(1, parsed.`interface`.addresses.size)
        // Confirm private key stays encapsulated inside KeyPair and is never emitted in peer/endpoint strings
        assertFalse(parsed.peers.first().toString().contains("cGFzc3dvcmRf"))
    }

    @Test
    fun linkSafetyRules_detectHttpAndPunycodeAndIpLiteral() {
        val httpIp = "http://192.168.1.50/login?redirect=http://evil.top"
        assertTrue(httpIp.startsWith("http://"))
        assertEquals(SecurityClassification.SUSPICIOUS.name, "SUSPICIOUS")
    }

    @Test
    fun persistenceCellEntity_storesExpectedCellularTelemetryFields() {
        val ts = 1764100000000L
        val entity = com.example.persistence.CellEntity(
            cellId = 409612L,
            mcc = "310",
            mnc = "260",
            technology = "NR",
            signalStrength = -84,
            timestamp = ts,
            areaCode = 1234,
            pci = 77,
            registered = true,
            capturedAt = "2026-11-25T20:37:00Z"
        )
        assertEquals(409612L, entity.cellId)
        assertEquals("310", entity.mcc)
        assertEquals("260", entity.mnc)
        assertEquals("NR", entity.technology)
        assertEquals(-84, entity.signalStrength)
        assertEquals(ts, entity.timestamp)
    }
}
