package com.uzylabs.sentinelshield.prosec.repositories

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.uzylabs.sentinelshield.prosec.data.local.CachedCellTowerDao
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.uzylabs.sentinelshield.prosec.data.local.CachedCellTowerEntity
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogDao
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.model.CellCoordinates
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.OpenCellIdConfig
import com.uzylabs.sentinelshield.prosec.model.TowerLocationConfidence
import com.uzylabs.sentinelshield.prosec.telemetry.CellTowerResolver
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Context.openCellIdDataStore by preferencesDataStore(name = "sentinel_opencellid_prefs")

/**
 * Coordinates an optional device-local OpenCellID key override, App Check protected
 * Cloudflare Worker lookups, Room caching, rate limiting, and CC BY-SA 4.0 attribution.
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
    private val lookupConsentPref = booleanPreferencesKey("opencellid_lookup_consent")
    private val cacheTtlMs = 7L * 24L * 60L * 60L * 1000L // 7 days

    private val _config = MutableStateFlow(OpenCellIdConfig())
    val config: StateFlow<OpenCellIdConfig> = _config.asStateFlow()

    val verifiedTowers: Flow<List<CachedCellTowerEntity>> = cachedTowerDao.observeVerifiedTowers(200)

    init {
        scope.launch {
            val preferences = context.openCellIdDataStore.data.first()
            val effectiveKey = sanitizeApiKey(preferences[keyPref])
            val lookupConsent = preferences[lookupConsentPref] ?: false
            _config.update {
                it.copy(
                    apiKeyConfigured = effectiveKey.isNotBlank(),
                    lookupConsentGranted = lookupConsent,
                    lastSyncStatus = when {
                        !lookupConsent -> "LOOKUP_CONSENT_REQUIRED"
                        effectiveKey.isNotBlank() -> "LOCAL_API_KEY_CONFIGURED"
                        else -> "WORKER_LOOKUP_PENDING"
                    }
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
        _config.update {
            it.copy(
                apiKeyConfigured = clean.isNotEmpty(),
                lastSyncStatus = when {
                    !it.lookupConsentGranted -> "LOOKUP_CONSENT_REQUIRED"
                    clean.isNotEmpty() -> "LOCAL_API_KEY_CONFIGURED"
                    else -> "WORKER_LOOKUP_PENDING"
                }
            )
        }
    }

    suspend fun setLookupConsent(granted: Boolean) {
        context.openCellIdDataStore.edit { preferences ->
            preferences[lookupConsentPref] = granted
        }
        val localKeyAvailable = getSavedApiKey().isNotBlank()
        _config.update {
            it.copy(
                lookupConsentGranted = granted,
                lastSyncStatus = when {
                    !granted -> "LOOKUP_CONSENT_REVOKED"
                    localKeyAvailable -> "LOCAL_API_KEY_CONFIGURED"
                    else -> "WORKER_LOOKUP_PENDING"
                }
            )
        }
    }

    suspend fun getSavedApiKey(): String {
        val localKey = context.openCellIdDataStore.data.map { it[keyPref].orEmpty() }.first().trim()
        return sanitizeApiKey(localKey)
    }

    private suspend fun getAppCheckToken(): String? {
        val firebaseApp = FirebaseApp.getApps(context).firstOrNull() ?: return null
        return suspendCancellableCoroutine { continuation ->
            try {
                FirebaseAppCheck.getInstance(firebaseApp).getAppCheckToken(false)
                    .addOnSuccessListener { result ->
                        if (continuation.isActive) continuation.resume(result.token)
                    }
                    .addOnFailureListener {
                        if (continuation.isActive) continuation.resume(null)
                    }
            } catch (_: Exception) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    companion object {
        private const val PLACEHOLDER_VALUE = "OPENCELLID_API_KEY_DEFAULT_VALUE"

        internal fun isExternalLookupAllowed(lookupConsentGranted: Boolean): Boolean =
            lookupConsentGranted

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

        val lookupConsent = context.openCellIdDataStore.data
            .map { preferences -> preferences[lookupConsentPref] ?: false }
            .first()
        if (!isExternalLookupAllowed(lookupConsent)) {
            _config.update {
                it.copy(
                    lookupConsentGranted = false,
                    lastSyncStatus = "LOOKUP_CONSENT_REQUIRED"
                )
            }
            return null
        }
        _config.update { it.copy(lookupConsentGranted = true) }

        val localApiKey = getSavedApiKey()
        val outcome = if (localApiKey.isNotBlank()) {
            resolver.resolveWithKey(cell, localApiKey)
        } else {
            val appCheckToken = getAppCheckToken()
            if (appCheckToken.isNullOrBlank()) {
                _config.update {
                    it.copy(apiKeyConfigured = false, lastSyncStatus = "APP_CHECK_TOKEN_UNAVAILABLE")
                }
                return null
            }
            resolver.resolveViaWorker(cell, appCheckToken)
        }
        _config.update {
            it.copy(
                apiKeyConfigured = localApiKey.isNotBlank(),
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
