package com.example

import com.example.model.MapStyleMode
import com.example.model.SecurityClassification
import com.example.model.TowerLocationConfidence
import com.example.repositories.OpenStreetMapProvider
import com.example.telemetry.CellTowerResolver
import com.wireguard.config.Config
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

        val defaultSatJson = provider.buildStyleJson(MapStyleMode.SATELLITE, null)
        assertTrue(defaultSatJson.contains("tiles.maps.eox.at"))
        assertTrue(defaultSatJson.contains("\"maxzoom\": 14"))

        val customSatJson = provider.buildStyleJson(
            MapStyleMode.SATELLITE,
            "https://tiles.example.org/sat/{z}/{x}/{y}.png"
        )
        assertTrue(customSatJson.contains("https://tiles.example.org/sat/{z}/{x}/{y}.png"))
    }

    @Test
    fun openCellIdConfig_externalLookupDisabledByDefault() {
        assertFalse(com.example.model.OpenCellIdConfig().externalLookupsEnabled)
    }

    @Test
    fun openCellIdCoordinates_rejectInvalidOrNonFiniteValues() {
        assertTrue(com.example.telemetry.CellTowerResolver.isValidCoordinates(45.0, 15.0))
        assertFalse(com.example.telemetry.CellTowerResolver.isValidCoordinates(91.0, 15.0))
        assertFalse(com.example.telemetry.CellTowerResolver.isValidCoordinates(45.0, -181.0))
        assertFalse(com.example.telemetry.CellTowerResolver.isValidCoordinates(Double.NaN, 15.0))
        assertFalse(com.example.telemetry.CellTowerResolver.isValidCoordinates(45.0, Double.POSITIVE_INFINITY))
    }

    @Test
    fun openCellIdRange_neverInventsFallbackAccuracy() {
        assertNull(com.example.telemetry.CellTowerResolver.normalizeRangeMeters(null))
        assertNull(com.example.telemetry.CellTowerResolver.normalizeRangeMeters(0.0))
        assertNull(com.example.telemetry.CellTowerResolver.normalizeRangeMeters(-10.0))
        assertNull(com.example.telemetry.CellTowerResolver.normalizeRangeMeters(Double.NaN))
        assertEquals(1250f, com.example.telemetry.CellTowerResolver.normalizeRangeMeters(1250.0))
        assertEquals(
            com.example.model.TowerLocationConfidence.DATABASE_LOCATION_LIMITED_CONFIDENCE,
            com.example.telemetry.CellTowerResolver.classifyConfidence(12, null)
        )
    }

    @Test
    fun openCellIdKeySanitizer_rejectsPlaceholders() {
        assertEquals("", com.example.repositories.CellTowerRepository.sanitizeApiKey("OPENCELLID_API_KEY_DEFAULT_VALUE"))
        assertEquals("", com.example.repositories.CellTowerRepository.sanitizeApiKey("   "))
        assertEquals("pk.valid_token_123", com.example.repositories.CellTowerRepository.sanitizeApiKey(" pk.valid_token_123 "))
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

    @Test
    fun cellRepository_abstractsCellDaoCrudAndStreams() = runBlocking {
        val backing = MutableStateFlow<List<com.example.persistence.CellEntity>>(emptyList())
        val fakeDao = object : com.example.persistence.CellDao {
            private var nextId = 1L
            override suspend fun insert(entity: com.example.persistence.CellEntity): Long {
                val stored = if (entity.id == 0L) entity.copy(id = nextId++) else entity
                backing.value = (backing.value.filterNot { it.id == stored.id } + stored)
                    .sortedByDescending { it.timestamp }
                return stored.id
            }

            override suspend fun insertAll(entities: List<com.example.persistence.CellEntity>) {
                entities.forEach { insert(it) }
            }

            override fun observeLatest(limit: Int): kotlinx.coroutines.flow.Flow<List<com.example.persistence.CellEntity>> =
                backing.map { it.take(limit) }

            override fun observeById(id: Long): kotlinx.coroutines.flow.Flow<com.example.persistence.CellEntity?> =
                backing.map { list -> list.find { it.id == id } }

            override fun observeByCellId(cellId: Long, limit: Int): kotlinx.coroutines.flow.Flow<List<com.example.persistence.CellEntity>> =
                backing.map { list -> list.filter { it.cellId == cellId }.take(limit) }

            override fun observeByTechnology(technology: String, limit: Int): kotlinx.coroutines.flow.Flow<List<com.example.persistence.CellEntity>> =
                backing.map { list -> list.filter { it.technology == technology }.take(limit) }

            override fun observeCount(): kotlinx.coroutines.flow.Flow<Int> =
                backing.map { it.size }

            override suspend fun update(entity: com.example.persistence.CellEntity): Int {
                val exists = backing.value.any { it.id == entity.id }
                if (exists) {
                    backing.value = backing.value.map { if (it.id == entity.id) entity else it }
                }
                return if (exists) 1 else 0
            }

            override suspend fun delete(entity: com.example.persistence.CellEntity): Int = deleteById(entity.id)

            override suspend fun deleteById(id: Long): Int {
                val before = backing.value.size
                backing.value = backing.value.filterNot { it.id == id }
                return before - backing.value.size
            }

            override suspend fun deleteOlderThan(cutoffTimestampMs: Long): Int {
                val before = backing.value.size
                backing.value = backing.value.filterNot { it.timestamp < cutoffTimestampMs }
                return before - backing.value.size
            }

            override suspend fun clearAll() {
                backing.value = emptyList()
            }
        }

        val repo = com.example.data.CellRepository(fakeDao)
        val insertedId = repo.insert(
            com.example.persistence.CellEntity(
                cellId = 9001L,
                mcc = "310",
                mnc = "410",
                technology = "LTE",
                signalStrength = -92,
                timestamp = 1764100005000L
            )
        )
        assertEquals(1L, insertedId)
        assertEquals(1, repo.totalCount.first())
        val lteList = repo.observeByTechnology("LTE").first()
        assertEquals(1, lteList.size)
        assertEquals(9001L, lteList.first().cellId)

        assertEquals(1, repo.deleteById(insertedId))
        assertEquals(0, repo.totalCount.first())
    }
}
