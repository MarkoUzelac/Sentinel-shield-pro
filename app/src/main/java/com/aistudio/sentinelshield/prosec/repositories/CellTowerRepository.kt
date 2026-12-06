package com.aistudio.sentinelshield.prosec.repositories

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aistudio.sentinelshield.prosec.BuildConfig
import com.aistudio.sentinelshield.prosec.data.local.CachedCellTowerDao
import com.aistudio.sentinelshield.prosec.data.local.CachedCellTowerEntity
import com.aistudio.sentinelshield.prosec.data.local.EvidenceLogDao
import com.aistudio.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.aistudio.sentinelshield.prosec.model.CellCoordinates
import com.aistudio.sentinelshield.prosec.model.CellEvidence
import com.aistudio.sentinelshield.prosec.model.OpenCellIdConfig
import com.aistudio.sentinelshield.prosec.model.TowerLocationConfidence
import com.aistudio.sentinelshield.prosec.telemetry.CellTowerResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Context.openCellIdDataStore by preferencesDataStore(name = "sentinel_opencellid_prefs")

/**
 * Coordinates OpenCellID API key storage (DataStore override or BuildConfig secret),
 * Room caching, rate-limited tower lookup, and CC BY-SA 4.0 attribution.
 * Never invents fallback tower coordinates.
 */
class CellTowerRepository(
    private val context: Context,
    private val cachedTowerDao: CachedCellTowerDao,
    private val evidenceLogDao: EvidenceLogDao? = null,
    private val resolver: CellTowerResolver = CellTowerResolver()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val keyPref = stringPreferencesKey("opencellid_api_key")
    private val cacheTtlMs = 7L * 24L * 60L * 60L * 1000L // 7 days

    private val _config = MutableStateFlow(OpenCellIdConfig())
    val config: StateFlow<OpenCellIdConfig> = _config.asStateFlow()

    val verifiedTowers: Flow<List<CachedCellTowerEntity>> = cachedTowerDao.observeVerifiedTowers(200)

    init {
        scope.launch {
            val effectiveKey = getSavedApiKey()
            _config.update {
                it.copy(
                    apiKeyConfigured = effectiveKey.isNotBlank(),
                    lastSyncStatus = if (effectiveKey.isNotBlank()) "READY" else "API_KEY_REQUIRED"
                )
            }
            cachedTowerDao.observeLocatedTowerCount().collect { count ->
                _config.update { it.copy(cachedTowerCount = count) }
            }
        }
    }

    suspend fun saveApiKey(apiKey: String) {
        val clean = apiKey.trim()
        context.openCellIdDataStore.edit { prefs ->
            if (clean.isEmpty()) prefs.remove(keyPref) else prefs[keyPref] = clean
        }
        val effectiveKey = if (clean.isNotEmpty()) clean else readBuildConfigApiKey()
        _config.update {
            it.copy(
                apiKeyConfigured = effectiveKey.isNotEmpty(),
                lastSyncStatus = when {
                    clean.isNotEmpty() -> "API_KEY_SAVED"
                    effectiveKey.isNotEmpty() -> "READY"
                    else -> "API_KEY_CLEARED"
                }
            )
        }
    }

    suspend fun getSavedApiKey(): String {
        val localKey = context.openCellIdDataStore.data.map { it[keyPref].orEmpty() }.first().trim()
        return localKey.ifBlank { readBuildConfigApiKey() }
    }

    private fun readBuildConfigApiKey(): String {
        val candidate = runCatching { BuildConfig.OPENCELLID_API_KEY }.getOrDefault("").trim()
        return sanitizeApiKey(candidate)
    }

    companion object {
        private const val PLACEHOLDER_VALUE = "OPENCELLID_API_KEY_DEFAULT_VALUE"

        fun sanitizeApiKey(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            return if (trimmed.isBlank() || trimmed == PLACEHOLDER_VALUE || trimmed.equals("null", ignoreCase = true)) {
                ""
            } else {
                trimmed
            }
        }
    }

    suspend fun resolveAndCache(cellKey: String, cell: CellEvidence): CellCoordinates? {
        val cached = cachedTowerDao.findByCellKey(cellKey)
        val nowMs = System.currentTimeMillis()
        if (cached != null && (nowMs - cached.fetchedAtMs) < cacheTtlMs) {
            if (cached.latitude != null && cached.longitude != null) {
                return CellCoordinates(
                    latitude = cached.latitude,
                    longitude = cached.longitude,
                    accuracyMeters = cached.rangeMeters,
                    provenance = "room_cached_${cached.confidence.lowercase()}",
                    source = "OpenCellID (Local Cache)"
                )
            }
            // Cached negative result within 6 hours -> skip redundant network call
            if ((nowMs - cached.fetchedAtMs) < 6 * 3600_000L) {
                return null
            }
        }

        val apiKey = getSavedApiKey()
        if (apiKey.isBlank()) {
            _config.update { it.copy(apiKeyConfigured = false, lastSyncStatus = "API_KEY_REQUIRED") }
            return null
        }

        val outcome = resolver.resolveWithKey(cell, apiKey)
        _config.update {
            it.copy(
                apiKeyConfigured = true,
                lastSyncStatus = outcome.statusDetail
            )
        }

        val mcc = cell.mcc ?: return null
        val mnc = cell.mnc ?: return null
        val areaCode = cell.areaCode ?: return null
        val cellId = cell.cellId ?: return null

        cachedTowerDao.upsertTower(
            CachedCellTowerEntity(
                cellKey = cellKey,
                mcc = mcc,
                mnc = mnc,
                areaCode = areaCode,
                cellId = cellId,
                technology = cell.technology,
                latitude = outcome.coordinates?.latitude,
                longitude = outcome.coordinates?.longitude,
                rangeMeters = outcome.coordinates?.accuracyMeters,
                samplesCount = outcome.samplesCount,
                confidence = outcome.confidence.name,
                attribution = outcome.attribution,
                fetchedAtMs = nowMs
            )
        )

        if (outcome.coordinates != null) {
            evidenceLogDao?.insertLog(
                EvidenceLogEntity(
                    domain = "CELLULAR",
                    timestampMs = nowMs,
                    capturedAt = utcNow(nowMs),
                    source = "OpenCellID API",
                    measurement = "${cell.technology} CI=$cellId -> ${"%.5f".format(outcome.coordinates.latitude)},${"%.5f".format(outcome.coordinates.longitude)}",
                    confidence = outcome.confidence.name,
                    verificationStatus = if (outcome.confidence == TowerLocationConfidence.VERIFIED_DATABASE_LOCATION) {
                        "VERIFIED"
                    } else {
                        "LIMITED_CONFIDENCE"
                    },
                    details = "MCC=$mcc MNC=$mnc TAC=$areaCode Range=${outcome.coordinates.accuracyMeters ?: "--"}m Samples=${outcome.samplesCount ?: "--"}"
                )
            )
        }
        return outcome.coordinates
    }

    suspend fun clearCache() {
        cachedTowerDao.clearAll()
        _config.update { it.copy(cachedTowerCount = 0, lastSyncStatus = "CACHE_CLEARED") }
    }

    private fun utcNow(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }
}
