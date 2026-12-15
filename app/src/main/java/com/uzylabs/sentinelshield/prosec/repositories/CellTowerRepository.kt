package com.uzylabs.sentinelshield.prosec.repositories

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.uzylabs.sentinelshield.prosec.BuildConfig
import com.uzylabs.sentinelshield.prosec.data.local.CachedCellTowerDao
import com.uzylabs.sentinelshield.prosec.data.local.CachedCellTowerEntity
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogDao
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.model.CellCoordinates
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.OpenCellIdConfig
import com.uzylabs.sentinelshield.prosec.model.TowerLocationConfidence
import com.uzylabs.sentinelshield.prosec.telemetry.CellTowerResolver
import com.uzylabs.sentinelshield.prosec.telemetry.GeospatialEngine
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
 * explicit revocable user opt-in consent (disabled by default), Room caching,
 * rate-limited tower lookup, and CC BY-SA 4.0 attribution.
 * Never invents fallback tower coordinates and never transmits device GPS or SIM/subscriber IDs.
 */
class CellTowerRepository(
    private val context: Context,
    private val cachedTowerDao: CachedCellTowerDao,
    private val evidenceLogDao: EvidenceLogDao? = null,
    private val resolver: CellTowerResolver = CellTowerResolver()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val keyPref = stringPreferencesKey("opencellid_api_key")
    private val keyPrimaryPref = stringPreferencesKey("opencellid_api_key_primary")
    private val keySecondaryPref = stringPreferencesKey("opencellid_api_key_secondary")
    private val preferredTierPref = stringPreferencesKey("opencellid_preferred_tier")
    private val consentPref = booleanPreferencesKey("opencellid_external_lookup_consent")
    private val cacheTtlMs = 7L * 24L * 60L * 60L * 1000L // 7 days

    @Volatile
    private var primaryCooldownUntilMs: Long = 0L
    @Volatile
    private var secondaryCooldownUntilMs: Long = 0L
    @Volatile
    private var failoverCount: Int = 0
    @Volatile
    private var lastFailoverTimestampMs: Long? = null

    private val _config = MutableStateFlow(OpenCellIdConfig())
    val config: StateFlow<OpenCellIdConfig> = _config.asStateFlow()

    val verifiedTowers: Flow<List<CachedCellTowerEntity>> = cachedTowerDao.observeVerifiedTowers(200)

    init {
        scope.launch {
            updateConfigState()
            cachedTowerDao.observeLocatedTowerCount().collect { count ->
                _config.update { it.copy(cachedTowerCount = count) }
            }
        }
    }

    suspend fun isExternalLookupConsentedAsync(): Boolean =
        context.openCellIdDataStore.data.map { it[consentPref] ?: false }.first()

    fun isExternalLookupConsented(): Boolean = _config.value.externalLookupConsentEnabled

    suspend fun setExternalLookupConsent(enabled: Boolean) {
        context.openCellIdDataStore.edit { prefs ->
            prefs[consentPref] = enabled
        }
        updateConfigState(if (enabled) "READY" else "OPT_IN_REVOKED")
    }

    suspend fun setPreferredKeyTier(tier: String) {
        val clean = tier.uppercase().trim()
        if (clean in listOf("AUTO", "PRIMARY", "SECONDARY")) {
            context.openCellIdDataStore.edit { prefs ->
                prefs[preferredTierPref] = clean
            }
            updateConfigState("TIER_$clean")
        }
    }

    suspend fun saveApiKey(apiKey: String) {
        val clean = apiKey.trim()
        context.openCellIdDataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(keyPref)
                prefs.remove(keyPrimaryPref)
            } else {
                prefs[keyPref] = clean
                prefs[keyPrimaryPref] = clean
            }
        }
        updateConfigState(if (clean.isNotEmpty()) "API_KEY_SAVED" else null)
    }

    suspend fun saveDualApiKeys(primaryKey: String, secondaryKey: String) {
        val cleanPrimary = primaryKey.trim()
        val cleanSecondary = secondaryKey.trim()
        context.openCellIdDataStore.edit { prefs ->
            if (cleanPrimary.isEmpty()) {
                prefs.remove(keyPref)
                prefs.remove(keyPrimaryPref)
            } else {
                prefs[keyPref] = cleanPrimary
                prefs[keyPrimaryPref] = cleanPrimary
            }
            if (cleanSecondary.isEmpty()) {
                prefs.remove(keySecondaryPref)
            } else {
                prefs[keySecondaryPref] = cleanSecondary
            }
        }
        updateConfigState("API_KEYS_UPDATED")
    }

    suspend fun clearApiKeyOverrides() {
        context.openCellIdDataStore.edit { prefs ->
            prefs.remove(keyPref)
            prefs.remove(keyPrimaryPref)
            prefs.remove(keySecondaryPref)
            prefs.remove(preferredTierPref)
        }
        primaryCooldownUntilMs = 0L
        secondaryCooldownUntilMs = 0L
        updateConfigState("OVERRIDES_CLEARED")
    }

    suspend fun getSavedPrimaryApiKey(): String {
        val localPrimary = context.openCellIdDataStore.data.map {
            val p = it[keyPrimaryPref]
            if (!p.isNullOrBlank()) p else it[keyPref].orEmpty()
        }.first().trim()
        return localPrimary.ifBlank { readBuildConfigPrimaryApiKey() }
    }

    suspend fun getSavedSecondaryApiKey(): String {
        val localSecondary = context.openCellIdDataStore.data.map { it[keySecondaryPref].orEmpty() }.first().trim()
        return localSecondary.ifBlank { readBuildConfigSecondaryApiKey() }
    }

    suspend fun getSavedApiKey(): String =
        getSavedPrimaryApiKey().ifBlank { getSavedSecondaryApiKey() }

    private fun readBuildConfigPrimaryApiKey(): String {
        val candidate = runCatching { BuildConfig.OPENCELLID_API_KEY_PRIMARY }.getOrDefault("").trim()
        val clean = sanitizeApiKey(candidate)
        if (clean.isNotEmpty()) return clean
        val legacy = runCatching { BuildConfig.OPENCELLID_API_KEY }.getOrDefault("").trim()
        return sanitizeApiKey(legacy)
    }

    private fun readBuildConfigSecondaryApiKey(): String {
        val candidate = runCatching { BuildConfig.OPENCELLID_API_KEY_SECONDARY }.getOrDefault("").trim()
        return sanitizeApiKey(candidate)
    }

    private suspend fun updateConfigState(statusOverride: String? = null) {
        val primary = getSavedPrimaryApiKey()
        val secondary = getSavedSecondaryApiKey()
        val consentEnabled = isExternalLookupConsentedAsync()
        val preferredTier = context.openCellIdDataStore.data.map { it[preferredTierPref] ?: "AUTO" }.first()
        val now = System.currentTimeMillis()
        val primaryCool = (primaryCooldownUntilMs - now).coerceAtLeast(0L) / 1000L
        val secondaryCool = (secondaryCooldownUntilMs - now).coerceAtLeast(0L) / 1000L

        val hasAnyKey = primary.isNotBlank() || secondary.isNotBlank()
        val tier = when {
            !hasAnyKey -> "NONE"
            primary.isNotBlank() && primaryCool == 0L -> "PRIMARY"
            secondary.isNotBlank() && secondaryCool == 0L -> "SECONDARY"
            primaryCool > 0L && secondaryCool > 0L -> "COOLDOWN_EXHAUSTED"
            primary.isNotBlank() -> "PRIMARY_COOLING_DOWN"
            else -> "SECONDARY"
        }

        _config.update {
            it.copy(
                apiKeyConfigured = hasAnyKey,
                primaryKeyConfigured = primary.isNotBlank(),
                secondaryKeyConfigured = secondary.isNotBlank(),
                activeTokenTier = tier,
                preferredKeyTier = preferredTier,
                primaryCooldownRemainingSec = primaryCool,
                secondaryCooldownRemainingSec = secondaryCool,
                lastFailoverTimestamp = lastFailoverTimestampMs,
                failoverCount = failoverCount,
                externalLookupConsentEnabled = consentEnabled,
                lastSyncStatus = statusOverride ?: when {
                    !consentEnabled -> "OPT_IN_DISABLED"
                    primaryCool > 0L && secondary.isNotBlank() -> "FAILOVER_ACTIVE (SEC_KEY)"
                    primaryCool > 0L -> "PRIMARY_RATE_LIMITED"
                    hasAnyKey -> "READY"
                    else -> "API_KEY_REQUIRED"
                }
            )
        }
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

    /**
     * Reads verified tower coordinates solely from the local Room cache.
     * Remains operational offline and after revoking external lookup consent.
     */
    suspend fun findCachedCoordinates(cellKey: String): CellCoordinates? {
        val cached = cachedTowerDao.findByCellKey(cellKey) ?: return null
        val nowMs = System.currentTimeMillis()
        if ((nowMs - cached.fetchedAtMs) >= cacheTtlMs) return null
        val lat = cached.latitude ?: return null
        val lon = cached.longitude ?: return null
        if (!GeospatialEngine.isValidCoordinate(lat, lon)) return null
        return CellCoordinates(
            latitude = lat,
            longitude = lon,
            accuracyMeters = cached.rangeMeters,
            provenance = "room_cached_${cached.confidence.lowercase()}",
            source = "OpenCellID (Local Cache)"
        )
    }

    suspend fun resolveAndCache(cellKey: String, cell: CellEvidence): CellCoordinates? {
        val cached = cachedTowerDao.findByCellKey(cellKey)
        val nowMs = System.currentTimeMillis()
        if (cached != null && (nowMs - cached.fetchedAtMs) < cacheTtlMs) {
            if (cached.latitude != null && cached.longitude != null &&
                GeospatialEngine.isValidCoordinate(cached.latitude, cached.longitude)
            ) {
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

        // Strict opt-in gate: never perform external lookups unless user explicitly consented.
        val consentEnabled = isExternalLookupConsentedAsync()
        if (!consentEnabled) {
            _config.update {
                it.copy(
                    externalLookupConsentEnabled = false,
                    lastSyncStatus = "OPT_IN_DISABLED"
                )
            }
            return null
        }

        val preferredTier = context.openCellIdDataStore.data.map { it[preferredTierPref] ?: "AUTO" }.first()
        val primaryKey = getSavedPrimaryApiKey()
        val secondaryKey = getSavedSecondaryApiKey()
        if (primaryKey.isBlank() && secondaryKey.isBlank()) {
            updateConfigState("API_KEY_REQUIRED")
            return null
        }

        val isPrimaryCooling = nowMs < primaryCooldownUntilMs
        val skipPrimary = when (preferredTier) {
            "PRIMARY" -> false
            "SECONDARY" -> true
            else -> isPrimaryCooling
        }
        val outcome = resolver.resolveWithDualKeys(
            cell = cell,
            primaryKey = primaryKey,
            secondaryKey = secondaryKey,
            skipPrimary = skipPrimary
        )

        if (outcome.failedOver) {
            primaryCooldownUntilMs = nowMs + 15L * 60L * 1000L
            failoverCount++
            lastFailoverTimestampMs = nowMs
        } else if (CellTowerResolver.isRateLimitOrQuotaExhausted(outcome.statusDetail)) {
            if (outcome.tokenTierUsed == "PRIMARY") {
                primaryCooldownUntilMs = nowMs + 15L * 60L * 1000L
            } else {
                secondaryCooldownUntilMs = nowMs + 15L * 60L * 1000L
            }
        }

        updateConfigState(outcome.statusDetail)

        val mcc = cell.mcc ?: return null
        val mnc = cell.mnc ?: return null
        val areaCode = cell.areaCode ?: return null
        val cellId = cell.cellId ?: return null

        val validatedCoords = outcome.coordinates?.takeIf {
            GeospatialEngine.isValidCoordinate(it.latitude, it.longitude)
        }

        cachedTowerDao.upsertTower(
            CachedCellTowerEntity(
                cellKey = cellKey,
                mcc = mcc,
                mnc = mnc,
                areaCode = areaCode,
                cellId = cellId,
                technology = cell.technology,
                latitude = validatedCoords?.latitude,
                longitude = validatedCoords?.longitude,
                rangeMeters = validatedCoords?.accuracyMeters,
                samplesCount = outcome.samplesCount,
                confidence = outcome.confidence.name,
                attribution = outcome.attribution,
                fetchedAtMs = nowMs
            )
        )

        if (validatedCoords != null) {
            evidenceLogDao?.insertLog(
                EvidenceLogEntity(
                    domain = "CELLULAR",
                    timestampMs = nowMs,
                    capturedAt = utcNow(nowMs),
                    source = "OpenCellID API",
                    measurement = "${cell.technology} CI=$cellId -> ${"%.5f".format(validatedCoords.latitude)},${"%.5f".format(validatedCoords.longitude)}",
                    confidence = outcome.confidence.name,
                    verificationStatus = if (outcome.confidence == TowerLocationConfidence.VERIFIED_DATABASE_LOCATION) {
                        "VERIFIED"
                    } else {
                        "LIMITED_CONFIDENCE"
                    },
                    details = "MCC=$mcc MNC=$mnc TAC=$areaCode Range=${validatedCoords.accuracyMeters ?: "--"}m Samples=${outcome.samplesCount ?: "--"} Token=${outcome.tokenTierUsed}${if (outcome.failedOver) " [FAILOVER]" else ""}"
                )
            )
        }
        return validatedCoords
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
