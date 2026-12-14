package com.uzylabs.sentinelshield.prosec

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.TowerLocationConfidence
import com.uzylabs.sentinelshield.prosec.repositories.CellTowerRepository
import com.uzylabs.sentinelshield.prosec.telemetry.CellTowerResolver
import com.uzylabs.sentinelshield.prosec.telemetry.TowerLookupOutcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CellTowerDualTokenFailoverTest {

    private lateinit var context: Context
    private lateinit var database: SentinelDatabase

    private val sampleCell = CellEvidence(
        cellId = 12345678L,
        areaCode = 4001,
        mcc = "228",
        mnc = "01",
        pci = 42,
        technology = "LTE",
        signalStrengthDbm = -85
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SentinelDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun isRateLimitOrQuotaExhausted_detectsQuotaExhaustionAndRateLimits() {
        assertTrue(CellTowerResolver.isRateLimitOrQuotaExhausted("HTTP_429"))
        assertTrue(CellTowerResolver.isRateLimitOrQuotaExhausted("429 Too Many Requests"))
        assertTrue(CellTowerResolver.isRateLimitOrQuotaExhausted("Daily rate limit exceeded"))
        assertTrue(CellTowerResolver.isRateLimitOrQuotaExhausted("Quota exhausted for this key"))
        assertTrue(CellTowerResolver.isRateLimitOrQuotaExhausted("balance is zero"))
        assertTrue(CellTowerResolver.isRateLimitOrQuotaExhausted("HTTP_401"))
        assertTrue(CellTowerResolver.isRateLimitOrQuotaExhausted("Invalid key or account suspended"))

        assertFalse(CellTowerResolver.isRateLimitOrQuotaExhausted("VERIFIED_HTTP_200"))
        assertFalse(CellTowerResolver.isRateLimitOrQuotaExhausted("CELL_NOT_IN_OPENCELLID"))
        assertFalse(CellTowerResolver.isRateLimitOrQuotaExhausted("NETWORK_ERROR: SocketTimeoutException"))
    }

    @Test
    fun classifyConfidence_evaluatesSampleCountAndRange() {
        assertEquals(
            TowerLocationConfidence.VERIFIED_DATABASE_LOCATION,
            CellTowerResolver.classifyConfidence(samplesCount = 10, rangeMeters = 1200f)
        )
        assertEquals(
            TowerLocationConfidence.DATABASE_LOCATION_LIMITED_CONFIDENCE,
            CellTowerResolver.classifyConfidence(samplesCount = 2, rangeMeters = 8000f)
        )
        assertEquals(
            TowerLocationConfidence.UNKNOWN_LOCATION,
            CellTowerResolver.classifyConfidence(samplesCount = null, rangeMeters = null)
        )
    }

    @Test
    fun sanitizeApiKey_handlesPlaceholdersAndWhitespace() {
        assertEquals("", CellTowerRepository.sanitizeApiKey("OPENCELLID_API_KEY_DEFAULT_VALUE"))
        assertEquals("", CellTowerRepository.sanitizeApiKey("null"))
        assertEquals("", CellTowerRepository.sanitizeApiKey("NULL"))
        assertEquals("", CellTowerRepository.sanitizeApiKey("   "))
        assertEquals("", CellTowerRepository.sanitizeApiKey(null))
        assertEquals("valid_token_xyz", CellTowerRepository.sanitizeApiKey("  valid_token_xyz  "))
    }

    @Test
    fun resolveWithDualKeys_whenBothKeysBlank_returnsNotConfigured() = runBlocking {
        val resolver = CellTowerResolver()
        val outcome = resolver.resolveWithDualKeys(sampleCell, "", "")
        assertEquals("API_KEY_NOT_CONFIGURED", outcome.statusDetail)
        assertEquals("NONE", outcome.tokenTierUsed)
        assertFalse(outcome.failedOver)
    }

    @Test
    fun resolveWithDualKeys_whenPrimaryFailsWithRateLimit_automaticallyFailsOverToSecondary() = runBlocking {
        val failoverResolver = object : CellTowerResolver() {
            override suspend fun resolveWithKey(cell: CellEvidence, apiKey: String): TowerLookupOutcome {
                return if (apiKey == "primary_exhausted_key") {
                    TowerLookupOutcome(
                        coordinates = null,
                        confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                        samplesCount = null,
                        statusDetail = "HTTP_429"
                    )
                } else if (apiKey == "secondary_working_key") {
                    TowerLookupOutcome(
                        coordinates = com.uzylabs.sentinelshield.prosec.model.CellCoordinates(
                            latitude = 47.3769,
                            longitude = 8.5417,
                            accuracyMeters = 800f,
                            provenance = "opencellid_verified",
                            source = "OpenCellID API"
                        ),
                        confidence = TowerLocationConfidence.VERIFIED_DATABASE_LOCATION,
                        samplesCount = 15,
                        statusDetail = "VERIFIED_HTTP_200"
                    )
                } else {
                    TowerLookupOutcome(
                        coordinates = null,
                        confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                        samplesCount = null,
                        statusDetail = "UNKNOWN_KEY"
                    )
                }
            }
        }

        val outcome = failoverResolver.resolveWithDualKeys(
            cell = sampleCell,
            primaryKey = "primary_exhausted_key",
            secondaryKey = "secondary_working_key"
        )

        assertTrue(outcome.failedOver)
        assertEquals("SECONDARY", outcome.tokenTierUsed)
        assertNotNull(outcome.coordinates)
        assertEquals(47.3769, outcome.coordinates!!.latitude, 0.0001)
        assertEquals(8.5417, outcome.coordinates!!.longitude, 0.0001)
        assertTrue(outcome.statusDetail.contains("FAILOVER_FROM_PRIMARY"))
    }

    @Test
    fun resolveWithDualKeys_whenSkipPrimaryTrue_queriesSecondaryDirectly() = runBlocking {
        var primaryQueried = false
        var secondaryQueried = false

        val testResolver = object : CellTowerResolver() {
            override suspend fun resolveWithKey(cell: CellEvidence, apiKey: String): TowerLookupOutcome {
                if (apiKey == "primary_key") primaryQueried = true
                if (apiKey == "secondary_key") secondaryQueried = true
                return TowerLookupOutcome(
                    coordinates = null,
                    confidence = TowerLocationConfidence.UNKNOWN_LOCATION,
                    samplesCount = null,
                    statusDetail = "HTTP_200"
                )
            }
        }

        testResolver.resolveWithDualKeys(
            cell = sampleCell,
            primaryKey = "primary_key",
            secondaryKey = "secondary_key",
            skipPrimary = true
        )

        assertFalse("Primary key should not be queried when skipPrimary=true", primaryQueried)
        assertTrue("Secondary key should be queried when skipPrimary=true", secondaryQueried)
    }

    @Test
    fun cellTowerRepository_saveDualApiKeys_and_clearOverrides() = runBlocking {
        val repo = CellTowerRepository(
            context = context,
            cachedTowerDao = database.cachedCellTowerDao(),
            evidenceLogDao = database.evidenceLogDao()
        )

        repo.saveDualApiKeys("primary_custom_tok", "secondary_custom_tok")

        val primary = repo.getSavedPrimaryApiKey()
        val secondary = repo.getSavedSecondaryApiKey()
        val effective = repo.getSavedApiKey()

        assertEquals("primary_custom_tok", primary)
        assertEquals("secondary_custom_tok", secondary)
        assertEquals("primary_custom_tok", effective)

        val config = repo.config.first()
        assertTrue(config.apiKeyConfigured)
        assertTrue(config.primaryKeyConfigured)
        assertTrue(config.secondaryKeyConfigured)

        // Clear overrides
        repo.clearApiKeyOverrides()
        val primaryAfterClear = repo.getSavedPrimaryApiKey()
        val secondaryAfterClear = repo.getSavedSecondaryApiKey()

        // Since BuildConfig keys in tests default to empty without secrets file, they should be empty
        assertEquals("", primaryAfterClear)
        assertEquals("", secondaryAfterClear)
    }
}
