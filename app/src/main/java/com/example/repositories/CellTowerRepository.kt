package com.example.repositories

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.data.local.CachedCellTowerDao
import com.example.data.local.CachedCellTowerEntity
import com.example.data.local.EvidenceLogDao
import com.example.data.local.EvidenceLogEntity
import com.example.model.CellCoordinates
import com.example.model.CellEvidence
import com.example.model.OpenCellIdConfig
import com.example.model.TowerLocationConfidence
import com.example.telemetry.CellTowerResolver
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
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Context.openCellIdDataStore by preferencesDataStore(name = "sentinel_opencellid_prefs")

/**
 * Stores a user-supplied OpenCellID key with Android Keystore-backed encryption,
 * keeps external lookups disabled until explicit opt-in, and caches registry results locally.
 * Never invents fallback tower coordinates.
 */
class CellTowerRepository(
    private val context: Context,
    private val cachedTowerDao: CachedCellTowerDao,
    private val evidenceLogDao: EvidenceLogDao? = null,
    private val resolver: CellTowerResolver = CellTowerResolver()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val legacyKeyPref = stringPreferencesKey("opencellid_api_key")
    private val externalLookupPref = booleanPreferencesKey("external_lookups_enabled")
    private val encryptedKeyPref = "opencellid_api_key"
    private val encryptedPrefs: SharedPreferences? by lazy {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "sentinel_opencellid_vault",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            null
        }
    }
    private val cacheTtlMs = 7L * 24L * 60L * 60L * 1000L // 7 days

    private val _config = MutableStateFlow(OpenCellIdConfig())
    val config: StateFlow<OpenCellIdConfig> = _config.asStateFlow()

    val verifiedTowers: Flow<List<CachedCellTowerEntity>> = cachedTowerDao.observeVerifiedTowers(200)

    init {
        scope.launch {
            val storedPreferences = context.openCellIdDataStore.data.first()
            val legacyKey = storedPreferences[legacyKeyPref].orEmpty()
            if (legacyKey.isNotBlank()) {
                val secureStore = encryptedPrefs
                if (secureStore != null) {
                    secureStore.edit().putString(encryptedKeyPref, sanitizeApiKey(legacyKey)).commit()
                }
                // Never retain the former plaintext DataStore value, even if secure storage fails.
                context.openCellIdDataStore.edit { it.remove(legacyKeyPref) }
            }
            val keyReady = getSavedApiKey().isNotBlank()
            val externalEnabled = context.openCellIdDataStore.data
                .map { it[externalLookupPref] ?: false }
                .first()
            _config.update {
                it.copy(
                    apiKeyConfigured = keyReady,
                    externalLookupsEnabled = externalEnabled && keyReady,
                    lastSyncStatus = when {
                        encryptedPrefs == null -> "SECURE_STORAGE_UNAVAILABLE"
                        keyReady -> "READY"
                        else -> "API_KEY_REQUIRED"
                    }
                )
            }
            cachedTowerDao.observeLocatedTowerCount().collect { count ->
                _config.update { it.copy(cachedTowerCount = count) }
            }
        }
    }

    suspend fun saveApiKey(apiKey: String) = withContext(Dispatchers.IO) {
        val clean = sanitizeApiKey(apiKey)
        val secureStore = encryptedPrefs
        if (secureStore == null) {
            context.openCellIdDataStore.edit { prefs ->
                prefs.remove(legacyKeyPref)
                prefs[externalLookupPref] = false
            }
            _config.update {
                it.copy(
                    apiKeyConfigured = false,
                    externalLookupsEnabled = false,
                    lastSyncStatus = "SECURE_STORAGE_UNAVAILABLE"
                )
            }
            return@withContext
        }

        if (clean.isBlank()) {
            secureStore.edit().remove(encryptedKeyPref).commit()
            context.openCellIdDataStore.edit { prefs ->
                prefs.remove(legacyKeyPref)
                prefs[externalLookupPref] = false
            }
            _config.update {
                it.copy(
                    apiKeyConfigured = false,
                    externalLookupsEnabled = false,
                    lastSyncStatus = "API_KEY_CLEARED"
                )
            }
        } else {
            val saved = secureStore.edit().putString(encryptedKeyPref, clean).commit()
            context.openCellIdDataStore.edit { it.remove(legacyKeyPref) }
            _config.update {
                it.copy(
                    apiKeyConfigured = saved,
                    externalLookupsEnabled = it.externalLookupsEnabled && saved,
                    lastSyncStatus = if (saved) "API_KEY_SAVED_SECURELY" else "SECURE_STORAGE_WRITE_FAILED"
                )
            }
        }
    }

    suspend fun getSavedApiKey(): String = withContext(Dispatchers.IO) {
        val secureStore = encryptedPrefs
        if (secureStore == null) "" else sanitizeApiKey(secureStore.getString(encryptedKeyPref, null))
    }

    suspend fun setExternalLookupsEnabled(enabled: Boolean) = withContext(Dispatchers.IO) {
        val keyReady = getSavedApiKey().isNotBlank()
        val approved = enabled && keyReady
        context.openCellIdDataStore.edit { prefs ->
            prefs[externalLookupPref] = approved
            prefs.remove(legacyKeyPref)
        }
        _config.update {
            it.copy(
                apiKeyConfigured = keyReady,
                externalLookupsEnabled = approved,
                lastSyncStatus = when {
                    !keyReady -> "API_KEY_REQUIRED"
                    approved -> "EXTERNAL_LOOKUPS_ENABLED"
                    else -> "EXTERNAL_LOOKUPS_DISABLED"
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

        if (!_config.value.externalLookupsEnabled) {
            _config.update { it.copy(lastSyncStatus = "EXTERNAL_LOOKUPS_DISABLED") }
            return null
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
