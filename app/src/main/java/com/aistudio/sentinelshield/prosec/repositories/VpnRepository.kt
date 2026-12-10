package com.aistudio.sentinelshield.prosec.repositories

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.aistudio.sentinelshield.prosec.data.local.EvidenceLogDao
import com.aistudio.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.aistudio.sentinelshield.prosec.model.DnsBlockerConfig
import com.aistudio.sentinelshield.prosec.model.FreeOpenVpnServer
import com.aistudio.sentinelshield.prosec.model.IocCategory
import com.aistudio.sentinelshield.prosec.model.VpnConnectionStatus
import com.aistudio.sentinelshield.prosec.model.VpnProtocol
import com.aistudio.sentinelshield.prosec.model.VpnTunnelState
import com.aistudio.sentinelshield.prosec.model.WireGuardConfigSummary
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Modular VPN Engine supporting real WireGuard (com.wireguard.android:tunnel GoBackend)
 * with EncryptedSharedPreferences local config storage (never logs or exposes PrivateKey).
 * Transparently reports OpenVPN 3 Core as UNAVAILABLE where native GPLv2 JNI is absent.
 */
class VpnRepository(
    private val context: Context,
    private val evidenceLogDao: EvidenceLogDao? = null,
    private val encryptedPrefsProvider: (() -> SharedPreferences?)? = null,
    private val tunnelConnectExecutor: ((Tunnel, Config) -> Tunnel.State)? = null,
    private val vpnConsentIntentProvider: (() -> Intent?)? = null,
    private val assetTemplateReader: ((String) -> String)? = null,
    private val autoProvisionInInit: Boolean = true
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefKeyConfig = "wg_raw_config"
    private val prefKeyOrigin = "wg_profile_origin"

    @Volatile
    private var ephemeralConfigInMemory: String? = null
    @Volatile
    private var ephemeralOriginInMemory: String? = null
    @Volatile
    var vaultStorageEncrypted: Boolean = true
        private set
    @Volatile
    private var cachedEncryptedPrefs: SharedPreferences? = null
    @Volatile
    private var prefsInitialized: Boolean = false

    private fun obtainEncryptedPrefs(): SharedPreferences? {
        if (prefsInitialized) return cachedEncryptedPrefs
        synchronized(this) {
            if (prefsInitialized) return cachedEncryptedPrefs
            // Proactively delete any legacy plaintext fallback file if it ever existed
            try {
                context.deleteSharedPreferences("sentinel_wg_fallback")
            } catch (_: Exception) {
            }
            cachedEncryptedPrefs = try {
                val prefs = if (encryptedPrefsProvider != null) {
                    encryptedPrefsProvider.invoke()
                } else {
                    val masterKey = MasterKey.Builder(context)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build()
                    EncryptedSharedPreferences.create(
                        context,
                        "sentinel_wg_vault",
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                }
                if (prefs == null) {
                    vaultStorageEncrypted = false
                }
                prefs
            } catch (_: Exception) {
                vaultStorageEncrypted = false
                try {
                    context.deleteSharedPreferences("sentinel_wg_vault")
                } catch (_: Exception) {
                }
                null
            }
            prefsInitialized = true
            return cachedEncryptedPrefs
        }
    }

    private fun handleVaultKeyInvalidation(cause: Exception) {
        vaultStorageEncrypted = false
        cachedEncryptedPrefs = null
        prefsInitialized = true
        try {
            context.deleteSharedPreferences("sentinel_wg_vault")
        } catch (_: Exception) {
        }
        recordVpnAudit(
            "VAULT_KEY_INVALIDATED",
            "Encrypted vault key invalidated (${cause.javaClass.simpleName}); quarantined vault and switched to volatile memory."
        )
    }

    private var goBackend: GoBackend? = null
    private var statsJob: Job? = null

    private val sentinelTunnel = object : Tunnel {
        override fun getName(): String = "sentinel-wg0"
        override fun onStateChange(newState: Tunnel.State) {
            val mapped = when (newState) {
                Tunnel.State.UP -> VpnConnectionStatus.CONNECTED
                Tunnel.State.DOWN -> VpnConnectionStatus.DISCONNECTED
                Tunnel.State.TOGGLE -> VpnConnectionStatus.CONNECTING
            }
            _vpnState.update { it.copy(connectionStatus = mapped, errorMessage = null) }
            if (mapped == VpnConnectionStatus.CONNECTED) startStatsPolling() else stopStatsPolling()
        }
    }

    private val _vpnState = MutableStateFlow(VpnTunnelState())
    val vpnState: StateFlow<VpnTunnelState> = _vpnState.asStateFlow()

    private val prefKeyBlockerSpyware = "dns_block_spyware_c2"
    private val prefKeyBlockerMalware = "dns_block_malware"
    private val prefKeyBlockerTrackers = "dns_block_trackers"
    private val prefKeyBlockerUnverified = "dns_block_unverified"

    init {
        loadSavedConfigSummary()
        val loadedBlockerConfig = loadSavedDnsBlockerConfig()
        _vpnState.update { it.copy(dnsBlockerConfig = loadedBlockerConfig) }
        refreshSystemPermissionAndDns()
        if (readStoredConfig().isNullOrBlank()) {
            loadBundledWireGuardTemplate()
        }
        if (autoProvisionInInit && (readStoredConfig().isNullOrBlank() || readProfileOrigin() == ORIGIN_ASSET_TEMPLATE)) {
            provisionFreeWireGuardProfile(autoConnectAfter = false)
        }
    }

    fun updateDnsBlockerConfig(config: DnsBlockerConfig) {
        val prefs = obtainEncryptedPrefs()
        if (prefs != null) {
            try {
                prefs.edit {
                    putBoolean(prefKeyBlockerSpyware, config.spywareC2Enabled)
                    putBoolean(prefKeyBlockerMalware, config.malwareEnabled)
                    putBoolean(prefKeyBlockerTrackers, config.trackersEnabled)
                    putBoolean(prefKeyBlockerUnverified, config.includeUnverified)
                }
            } catch (e: Exception) {
                handleVaultKeyInvalidation(e)
            }
        }
        _vpnState.update { it.copy(dnsBlockerConfig = config) }
        recordVpnAudit("DNS_BLOCKER_UPDATED", "SpywareC2=${config.spywareC2Enabled}, Malware=${config.malwareEnabled}, Trackers=${config.trackersEnabled}, Unverified=${config.includeUnverified}")
    }

    fun toggleDnsCategory(category: IocCategory, enabled: Boolean) {
        val current = _vpnState.value.dnsBlockerConfig
        val updated = when (category) {
            IocCategory.SPYWARE_C2 -> current.copy(spywareC2Enabled = enabled)
            IocCategory.MALWARE -> current.copy(malwareEnabled = enabled)
            IocCategory.TRACKERS -> current.copy(trackersEnabled = enabled)
        }
        updateDnsBlockerConfig(updated)
    }

    private fun loadSavedDnsBlockerConfig(): DnsBlockerConfig {
        val prefs = obtainEncryptedPrefs() ?: return DnsBlockerConfig()
        return try {
            DnsBlockerConfig(
                spywareC2Enabled = prefs.getBoolean(prefKeyBlockerSpyware, true),
                malwareEnabled = prefs.getBoolean(prefKeyBlockerMalware, true),
                trackersEnabled = prefs.getBoolean(prefKeyBlockerTrackers, true),
                includeUnverified = prefs.getBoolean(prefKeyBlockerUnverified, false)
            )
        } catch (_: Exception) {
            DnsBlockerConfig()
        }
    }

    fun selectProtocol(protocol: VpnProtocol) {
        _vpnState.update { it.copy(protocol = protocol, errorMessage = null) }
        if (protocol == VpnProtocol.OPENVPN && _vpnState.value.freeOpenVpnServers.isEmpty()) {
            fetchFreeOpenVpnDirectory()
        }
    }

    fun getVpnConsentIntent(): Intent? = try {
        if (vpnConsentIntentProvider != null) {
            vpnConsentIntentProvider.invoke()
        } else {
            VpnService.prepare(context)
        }
    } catch (_: Exception) {
        null
    }

    fun refreshSystemPermissionAndDns() {
        val authorized = getVpnConsentIntent() == null
        val activeDns = readActiveDnsServers()
        _vpnState.update {
            it.copy(
                isSystemPermissionGranted = authorized,
                activeDnsServers = activeDns
            )
        }
    }

    /**
     * Loads and materializes the bundled WireGuard .conf template from `assets/default_vpn.conf`,
     * generating an on-device Curve25519 private key when the template placeholder is present.
     */
    fun loadBundledWireGuardTemplate(): Result<WireGuardConfigSummary> {
        return try {
            val templateText = assetTemplateReader?.invoke(DEFAULT_WG_ASSET_PATH)
                ?: context.assets.open(DEFAULT_WG_ASSET_PATH)
                    .bufferedReader(StandardCharsets.UTF_8)
                    .use { it.readText() }
            val materialized = materializeWireGuardTemplate(templateText)
            val res = saveAndValidateWireGuardConfig(materialized, origin = ORIGIN_ASSET_TEMPLATE)
            if (res.isSuccess) {
                recordVpnAudit(
                    "ASSET_TEMPLATE_LOADED",
                    "Initialized WireGuard profile from bundled asset template ($DEFAULT_WG_ASSET_PATH)."
                )
            }
            res
        } catch (e: Exception) {
            val msg = "Failed to load bundled WireGuard template: ${e.message ?: e.javaClass.simpleName}"
            _vpnState.update { it.copy(errorMessage = msg) }
            Result.failure(IllegalStateException(msg, e))
        }
    }

    /**
     * Parses and validates a WireGuard .conf payload, stores it encrypted locally,
     * and exposes ONLY a sanitized summary (PrivateKey is stripped immediately).
     */
    fun saveAndValidateWireGuardConfig(
        rawConfig: String,
        origin: String = ORIGIN_USER_IMPORTED
    ): Result<WireGuardConfigSummary> {
        val summary = try {
            val parsed = Config.parse(BufferedReader(StringReader(rawConfig)))
            summarizeConfig(parsed)
        } catch (e: Exception) {
            val msg = "Invalid WireGuard config: ${e.message ?: e.javaClass.simpleName}"
            _vpnState.update { it.copy(errorMessage = msg) }
            return Result.failure(IllegalArgumentException(msg, e))
        }

        val prefs = obtainEncryptedPrefs()
        val warning: String? = if (prefs != null) {
            try {
                prefs.edit {
                    putString(prefKeyConfig, rawConfig)
                    putString(prefKeyOrigin, origin)
                }
                ephemeralConfigInMemory = null
                ephemeralOriginInMemory = origin
                null
            } catch (e: Exception) {
                // Keystore key invalidated during write: quarantine corrupted vault and fall back to volatile memory
                handleVaultKeyInvalidation(e)
                ephemeralConfigInMemory = rawConfig
                ephemeralOriginInMemory = origin
                "Encrypted vault key invalidated; config held in memory only for this session."
            }
        } else {
            // Never persist WireGuard private key material unencrypted to disk
            ephemeralConfigInMemory = rawConfig
            ephemeralOriginInMemory = origin
            "Android Keystore encrypted vault unavailable; config held in memory only for this session."
        }

        _vpnState.update {
            it.copy(
                configSummary = summary,
                errorMessage = warning
            )
        }
        recordVpnAudit("CONFIG_SAVED", "WireGuard endpoint=${summary.endpoint ?: "none"} allowed=${summary.allowedIps.joinToString(",")}")
        return Result.success(summary)
    }

    fun clearSavedConfig() {
        disconnect()
        ephemeralConfigInMemory = null
        ephemeralOriginInMemory = null
        try {
            obtainEncryptedPrefs()?.edit {
                remove(prefKeyConfig)
                remove(prefKeyOrigin)
            }
        } catch (e: Exception) {
            handleVaultKeyInvalidation(e)
        }
        try {
            context.deleteSharedPreferences("sentinel_wg_fallback")
        } catch (_: Exception) {
        }
        _vpnState.update {
            it.copy(
                configSummary = WireGuardConfigSummary(),
                rxBytes = 0L,
                txBytes = 0L,
                lastHandshakeEpochMs = null,
                errorMessage = null
            )
        }
        recordVpnAudit("CONFIG_DELETED", "Stored encrypted WireGuard profile cleared.")
    }

    fun connect() {
        if (_vpnState.value.protocol == VpnProtocol.OPENVPN) {
            _vpnState.update {
                it.copy(
                    connectionStatus = VpnConnectionStatus.ERROR,
                    errorMessage = it.openVpnAvailabilityNote
                )
            }
            return
        }

        if (getVpnConsentIntent() != null) {
            _vpnState.update {
                it.copy(
                    isSystemPermissionGranted = false,
                    connectionStatus = VpnConnectionStatus.AUTHORIZATION_REQUIRED,
                    errorMessage = "Android VPN permission required before activating tunnel."
                )
            }
            return
        }

        var rawConfig = readStoredConfig()
        if (rawConfig.isNullOrBlank()) {
            loadBundledWireGuardTemplate()
            rawConfig = readStoredConfig()
        }
        if (rawConfig.isNullOrBlank()) {
            provisionFreeWireGuardProfile(autoConnectAfter = true)
            return
        }

        _vpnState.update { it.copy(connectionStatus = VpnConnectionStatus.CONNECTING, errorMessage = null) }
        scope.launch {
            try {
                // Upgrade bundled asset template with live Cloudflare WARP credentials when online;
                // seamlessly fall back to the loaded asset template if offline.
                var effectiveConfig = rawConfig
                if (readProfileOrigin() == ORIGIN_ASSET_TEMPLATE) {
                    val registered = withContext(Dispatchers.IO) {
                        registerWarpProfileBlocking(timeoutMs = 4_000)
                    }
                    registered.getOrNull()?.let { warpConf ->
                        if (saveAndValidateWireGuardConfig(warpConf, origin = ORIGIN_WARP_REGISTERED).isSuccess) {
                            effectiveConfig = warpConf
                            recordVpnAudit(
                                "WARP_PROVISIONED",
                                "Upgraded bundled WireGuard template with registered Cloudflare WARP credentials."
                            )
                        }
                    }
                }
                val parsed = Config.parse(BufferedReader(StringReader(effectiveConfig)))
                val resultState = if (tunnelConnectExecutor != null) {
                    tunnelConnectExecutor.invoke(sentinelTunnel, parsed)
                } else {
                    val backend = goBackend ?: GoBackend(context.applicationContext).also { goBackend = it }
                    backend.setState(sentinelTunnel, Tunnel.State.UP, parsed)
                }
                val connected = resultState == Tunnel.State.UP
                _vpnState.update {
                    it.copy(
                        isSystemPermissionGranted = true,
                        connectionStatus = if (connected) VpnConnectionStatus.CONNECTED else VpnConnectionStatus.DISCONNECTED,
                        activeDnsServers = readActiveDnsServers(),
                        errorMessage = null
                    )
                }
                if (connected) {
                    startStatsPolling()
                    recordVpnAudit("TUNNEL_CONNECTED", "WireGuard tunnel UP (${_vpnState.value.configSummary.endpoint ?: "endpoint"})")
                }
            } catch (e: Exception) {
                _vpnState.update {
                    it.copy(
                        connectionStatus = VpnConnectionStatus.ERROR,
                        errorMessage = "WireGuard start failed: ${e.message ?: e.javaClass.simpleName}"
                    )
                }
                recordVpnAudit("TUNNEL_ERROR", e.message ?: "WireGuard connect error")
            }
        }
    }

    fun disconnect() {
        stopStatsPolling()
        val backend = goBackend
        if (backend == null) {
            _vpnState.update { it.copy(connectionStatus = VpnConnectionStatus.DISCONNECTED) }
            return
        }
        scope.launch {
            try {
                backend.setState(sentinelTunnel, Tunnel.State.DOWN, null)
            } catch (_: Exception) {
            }
            _vpnState.update {
                it.copy(
                    connectionStatus = VpnConnectionStatus.DISCONNECTED,
                    activeDnsServers = readActiveDnsServers()
                )
            }
            recordVpnAudit("TUNNEL_DISCONNECTED", "WireGuard tunnel stopped by user.")
        }
    }

    /**
     * User-initiated IP check using public api.ipify.org; never runs automatically in background.
     */
    fun runIpCheck() {
        scope.launch {
            _vpnState.update { it.copy(ipLeakCheckResult = "CHECKING...") }
            val result = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL("https://api.ipify.org?format=json").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                        requestMethod = "GET"
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val ip = JSONObject(body).optString("ip", "UNKNOWN")
                    val dns = readActiveDnsServers().ifEmpty { listOf("System Default") }.joinToString(", ")
                    "Public IP: $ip · Active DNS: $dns"
                } catch (e: Exception) {
                    "IP check failed (${e.javaClass.simpleName})"
                } finally {
                    conn?.disconnect()
                }
            }
            _vpnState.update { it.copy(ipLeakCheckResult = result, activeDnsServers = readActiveDnsServers()) }
        }
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (_vpnState.value.connectionStatus == VpnConnectionStatus.CONNECTED) {
                try {
                    val stats = goBackend?.getStatistics(sentinelTunnel)
                    if (stats != null) {
                        var rx = 0L
                        var tx = 0L
                        var handshake = 0L
                        stats.peers().forEach { key ->
                            val peer = stats.peer(key)
                            if (peer != null) {
                                rx += peer.rxBytes
                                tx += peer.txBytes
                                if (peer.latestHandshakeEpochMillis > handshake) {
                                    handshake = peer.latestHandshakeEpochMillis
                                }
                            }
                        }
                        _vpnState.update {
                            it.copy(
                                rxBytes = rx,
                                txBytes = tx,
                                lastHandshakeEpochMs = handshake.takeIf { h -> h > 0L },
                                activeDnsServers = readActiveDnsServers()
                            )
                        }
                    }
                } catch (_: Exception) {
                }
                delay(2_000L)
            }
        }
    }

    private fun stopStatsPolling() {
        statsJob?.cancel()
        statsJob = null
    }

    /**
     * Generates a fresh Curve25519 WireGuard keypair on-device and registers with
     * Cloudflare WARP's public registration endpoint (`api.cloudflareclient.com`)
     * so users can establish a working WireGuard tunnel + 1.1.1.1 DNS with zero manual import.
     */
    fun provisionFreeWireGuardProfile(autoConnectAfter: Boolean = false) {
        if (_vpnState.value.isProvisioningWireGuard) return
        _vpnState.update {
            it.copy(
                isProvisioningWireGuard = true,
                connectionStatus = if (autoConnectAfter) VpnConnectionStatus.CONNECTING else it.connectionStatus,
                errorMessage = null
            )
        }

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                registerWarpProfileBlocking(timeoutMs = 10_000)
            }

            result.fold(
                onSuccess = { conf ->
                    // Never overwrite a user-imported/test profile while async provisioning ran;
                    // upgrade empty or asset-template profiles to WARP_REGISTERED.
                    val existing = readStoredConfig()
                    val origin = readProfileOrigin()
                    if (!autoConnectAfter && !existing.isNullOrBlank() && origin != ORIGIN_ASSET_TEMPLATE) {
                        _vpnState.update { it.copy(isProvisioningWireGuard = false) }
                        return@fold
                    }
                    val saved = saveAndValidateWireGuardConfig(conf, origin = ORIGIN_WARP_REGISTERED)
                    _vpnState.update { it.copy(isProvisioningWireGuard = false) }
                    if (saved.isSuccess) {
                        recordVpnAudit(
                            "WARP_PROVISIONED",
                            "Zero-import WireGuard profile generated via Cloudflare WARP registration."
                        )
                        if (autoConnectAfter) {
                            connect()
                        }
                    } else if (autoConnectAfter) {
                        _vpnState.update { it.copy(connectionStatus = VpnConnectionStatus.ERROR) }
                    }
                },
                onFailure = { err ->
                    _vpnState.update {
                        it.copy(
                            isProvisioningWireGuard = false,
                            connectionStatus = if (autoConnectAfter) VpnConnectionStatus.ERROR else it.connectionStatus,
                            errorMessage = if (autoConnectAfter) {
                                "Auto-provisioning WireGuard failed: ${err.message ?: err.javaClass.simpleName}. Check internet connectivity or import a .conf manually."
                            } else {
                                it.errorMessage
                            }
                        )
                    }
                    recordVpnAudit("WARP_PROVISION_ERROR", err.message ?: "Registration failed")
                }
            )
        }
    }

    /**
     * Fetches authentic public OpenVPN relay configurations from VPN Gate (`vpngate.net/api/iphone/`)
     * over HTTPS, decoding embedded Base64 .ovpn configs and extracting remote/proto/DNS options.
     */
    fun fetchFreeOpenVpnDirectory() {
        if (_vpnState.value.isLoadingOpenVpnDirectory) return
        _vpnState.update { it.copy(isLoadingOpenVpnDirectory = true, openVpnDirectoryError = null) }

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(VPNGATE_DIRECTORY_URL).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 12_000
                        readTimeout = 15_000
                        setRequestProperty("User-Agent", "SentinelShieldPRO/1.0")
                    }
                    val code = conn.responseCode
                    val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        .orEmpty()

                    if (code !in 200..299) {
                        Result.failure(IllegalStateException("VPN Gate directory HTTP $code"))
                    } else {
                        val parsed = parseVpnGateCsv(body)
                        if (parsed.isEmpty()) {
                            Result.failure(IllegalStateException("VPN Gate returned 0 valid OpenVPN profiles."))
                        } else {
                            Result.success(parsed)
                        }
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                } finally {
                    conn?.disconnect()
                }
            }

            result.fold(
                onSuccess = { servers ->
                    _vpnState.update {
                        it.copy(
                            isLoadingOpenVpnDirectory = false,
                            freeOpenVpnServers = servers,
                            selectedOpenVpnServerIp = it.selectedOpenVpnServerIp
                                ?.takeIf { sel -> servers.any { s -> s.ip == sel } }
                                ?: servers.firstOrNull()?.ip,
                            openVpnDirectoryError = null
                        )
                    }
                    recordVpnAudit("OPENVPN_DIRECTORY_FETCHED", "Loaded ${servers.size} live VPN Gate relays.")
                },
                onFailure = { err ->
                    _vpnState.update {
                        it.copy(
                            isLoadingOpenVpnDirectory = false,
                            openVpnDirectoryError = "Failed to fetch VPN Gate directory: ${err.message ?: err.javaClass.simpleName}"
                        )
                    }
                }
            )
        }
    }

    fun selectOpenVpnServer(ip: String) {
        _vpnState.update { it.copy(selectedOpenVpnServerIp = ip) }
    }

    @androidx.annotation.VisibleForTesting
    internal fun setOpenVpnServersForTesting(servers: List<FreeOpenVpnServer>, selectedIp: String? = servers.firstOrNull()?.ip) {
        _vpnState.update {
            it.copy(
                freeOpenVpnServers = servers,
                selectedOpenVpnServerIp = selectedIp
            )
        }
    }

    suspend fun exportSelectedOpenVpnProfile(): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val state = _vpnState.value
            val selected = state.freeOpenVpnServers.firstOrNull { it.ip == state.selectedOpenVpnServerIp }
                ?: state.freeOpenVpnServers.firstOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Fetch and select a VPN Gate OpenVPN server first."))

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeCountry = selected.countryShort
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9_-]"), "_")
                .ifBlank { "relay" }
            val safeIp = selected.ip
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                .ifBlank { "host" }
            val safeName = "vpngate_${safeCountry}_${safeIp}.ovpn"
            val outFile = File(exportDir, safeName)
            val canonicalBase = exportDir.canonicalPath + File.separator
            if (!outFile.canonicalPath.startsWith(canonicalBase)) {
                return@withContext Result.failure(SecurityException("Invalid OpenVPN export destination path."))
            }
            outFile.writeText(selected.ovpnConfig, StandardCharsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun registerWarpProfileBlocking(timeoutMs: Int): Result<String> {
        var conn: HttpURLConnection? = null
        return try {
            val keyPair = KeyPair()
            val installId = UUID.randomUUID().toString().replace("-", "").take(22)
            val tosTimestamp = utcNowMillisIso(System.currentTimeMillis())
            val payload = JSONObject().apply {
                put("key", keyPair.publicKey.toBase64())
                put("install_id", installId)
                put("fcm_token", "")
                put("tos", tosTimestamp)
                put("model", Build.MODEL ?: "Android")
                put("type", "Android")
                put("locale", "en_US")
            }.toString()

            conn = (URL(WARP_REGISTRATION_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("User-Agent", "okhttp/3.12.1")
                setRequestProperty("CF-Client-Version", "a-6.10-2158")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            conn.outputStream.use { os ->
                os.write(payload.toByteArray(StandardCharsets.UTF_8))
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()

            if (code !in 200..299) {
                Result.failure(IllegalStateException("Cloudflare WARP registration HTTP $code"))
            } else {
                val conf = parseWarpRegistrationResponse(body, keyPair.privateKey.toBase64())
                Result.success(conf)
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readStoredConfig(): String? {
        ephemeralConfigInMemory?.let { return it }
        val prefs = obtainEncryptedPrefs() ?: return null
        return try {
            prefs.getString(prefKeyConfig, null)
        } catch (e: Exception) {
            handleVaultKeyInvalidation(e)
            null
        }
    }

    private fun readProfileOrigin(): String? {
        ephemeralOriginInMemory?.let { return it }
        val prefs = obtainEncryptedPrefs() ?: return null
        return try {
            prefs.getString(prefKeyOrigin, null)
        } catch (e: Exception) {
            handleVaultKeyInvalidation(e)
            null
        }
    }

    private fun loadSavedConfigSummary() {
        val raw = readStoredConfig() ?: return
        try {
            val parsed = Config.parse(BufferedReader(StringReader(raw)))
            _vpnState.update { it.copy(configSummary = summarizeConfig(parsed)) }
        } catch (e: Exception) {
            _vpnState.update { it.copy(errorMessage = "Stored WireGuard config invalid: ${e.message ?: e.javaClass.simpleName}") }
        }
    }

    private fun summarizeConfig(parsed: Config): WireGuardConfigSummary {
        val iface = parsed.`interface`
        val peer = parsed.peers.firstOrNull()
        val addresses = iface.addresses.map { "${it.address.hostAddress}/${it.mask}" }
        val dns = iface.dnsServers.mapNotNull { it.hostAddress }
        val mtu = if (iface.mtu.isPresent) iface.mtu.get() else null
        val endpoint = peer?.endpoint?.let { if (it.isPresent) it.get().toString() else null }
        val allowed = peer?.allowedIps?.map { "${it.address.hostAddress}/${it.mask}" }.orEmpty()
        val hasPsk = peer?.preSharedKey?.isPresent == true

        return WireGuardConfigSummary(
            tunnelName = "sentinel-wg0",
            interfaceAddresses = addresses,
            dnsServers = dns,
            mtu = mtu,
            endpoint = endpoint,
            allowedIps = allowed,
            hasPreSharedKey = hasPsk,
            isConfigured = true
        )
    }

    private fun readActiveDnsServers(): List<String> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return emptyList()
        val vpnNetwork = cm.allNetworks.firstOrNull { network ->
            cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
        val targetNetwork = vpnNetwork ?: cm.activeNetwork ?: return emptyList()
        val linkProps = cm.getLinkProperties(targetNetwork) ?: return emptyList()
        return linkProps.dnsServers.mapNotNull { it.hostAddress }
    }

    private fun recordVpnAudit(status: String, details: String) {
        val dao = evidenceLogDao ?: return
        val nowMs = System.currentTimeMillis()
        scope.launch {
            try {
                dao.insertLog(
                    EvidenceLogEntity(
                        domain = "VPN",
                        timestampMs = nowMs,
                        capturedAt = utcNow(nowMs),
                        source = "WireGuard GoBackend",
                        measurement = status,
                        confidence = "SYSTEM_VERIFIED",
                        verificationStatus = status,
                        details = details
                    )
                )
            } catch (_: Exception) {
            }
        }
    }

    private fun utcNow(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }

    private fun utcNowMillisIso(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }

    companion object {
        const val DEFAULT_WG_ASSET_PATH = "default_vpn.conf"
        const val PRIVATE_KEY_PLACEHOLDER = "{{GENERATED_PRIVATE_KEY}}"
        const val ORIGIN_ASSET_TEMPLATE = "ASSET_TEMPLATE"
        const val ORIGIN_WARP_REGISTERED = "WARP_REGISTERED"
        const val ORIGIN_USER_IMPORTED = "USER_IMPORTED"
        const val WARP_REGISTRATION_URL = "https://api.cloudflareclient.com/v0a2158/reg"
        const val VPNGATE_DIRECTORY_URL = "https://www.vpngate.net/api/iphone/"
        const val DEFAULT_WARP_ENDPOINT = "engage.cloudflareclient.com:2408"
        const val DEFAULT_WARP_PUBLIC_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="

        fun materializeWireGuardTemplate(
            templateText: String,
            generatedPrivateKeyBase64: String = KeyPair().privateKey.toBase64()
        ): String {
            return if (templateText.contains(PRIVATE_KEY_PLACEHOLDER)) {
                templateText.replace(PRIVATE_KEY_PLACEHOLDER, generatedPrivateKeyBase64)
            } else {
                templateText
            }.trim()
        }

        fun parseWarpRegistrationResponse(jsonBody: String, privateKeyBase64: String): String {
            val root = JSONObject(jsonBody)
            val configObj = root.getJSONObject("config")
            val addressesObj = configObj.getJSONObject("interface").getJSONObject("addresses")
            val ipv4 = addressesObj.optString("v4").trim().takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("WARP registration response missing interface IPv4 address")

            val peers: JSONArray = configObj.getJSONArray("peers")
            if (peers.length() == 0) {
                throw IllegalStateException("WARP registration response missing peer list")
            }
            val peerObj = peers.getJSONObject(0)
            val peerPublicKey = peerObj.optString("public_key").trim().ifBlank { DEFAULT_WARP_PUBLIC_KEY }
            val endpointObj = peerObj.optJSONObject("endpoint")
            val rawHost = endpointObj?.optString("host").orEmpty().trim()
            val rawV4 = endpointObj?.optString("v4").orEmpty().trim()
            val endpoint = when {
                rawHost.isNotBlank() && !rawHost.endsWith(":0") -> rawHost
                rawV4.isNotBlank() && !rawV4.endsWith(":0") -> rawV4
                rawV4.endsWith(":0") -> rawV4.removeSuffix(":0") + ":2408"
                else -> DEFAULT_WARP_ENDPOINT
            }

            return buildString {
                appendLine("[Interface]")
                appendLine("PrivateKey = $privateKeyBase64")
                appendLine("Address = $ipv4/32")
                appendLine("DNS = 1.1.1.1, 1.0.0.1")
                appendLine("MTU = 1280")
                appendLine()
                appendLine("[Peer]")
                appendLine("PublicKey = $peerPublicKey")
                appendLine("Endpoint = $endpoint")
                appendLine("AllowedIPs = 0.0.0.0/0")
                appendLine("PersistentKeepalive = 25")
            }.trim()
        }

        fun parseVpnGateCsv(csvText: String, maxEntries: Int = 20): List<FreeOpenVpnServer> {
            val results = mutableListOf<FreeOpenVpnServer>()
            for (rawLine in csvText.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("*") || line.startsWith("#")) continue
                val cols = line.split(',')
                if (cols.size < 15) continue
                val hostName = cols[0].trim()
                val ip = cols[1].trim()
                val pingMs = cols[3].trim().toIntOrNull()
                val speedBps = cols[4].trim().toDoubleOrNull() ?: 0.0
                val countryLong = cols[5].trim()
                val countryShort = cols[6].trim()
                val sessions = cols[7].trim().toIntOrNull() ?: 0
                val b64 = cols[14].trim()
                if (ip.isBlank() || b64.isBlank()) continue

                val ovpnText = try {
                    String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8)
                } catch (_: Exception) {
                    continue
                }
                if (!ovpnText.contains("remote ") && !ovpnText.contains("<ca>")) continue

                var remoteEndpoint: String? = null
                var proto: String? = null
                val dnsList = mutableListOf<String>()
                for (cfgLine in ovpnText.lineSequence()) {
                    val trimmed = cfgLine.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) continue
                    if (remoteEndpoint == null && trimmed.startsWith("remote ")) {
                        remoteEndpoint = trimmed.removePrefix("remote ").trim()
                    } else if (proto == null && trimmed.startsWith("proto ")) {
                        proto = trimmed.removePrefix("proto ").trim().uppercase(Locale.US)
                    } else if (trimmed.startsWith("dhcp-option DNS ")) {
                        dnsList += trimmed.removePrefix("dhcp-option DNS ").trim()
                    }
                }

                results += FreeOpenVpnServer(
                    hostName = hostName,
                    ip = ip,
                    countryLong = countryLong.ifBlank { "Unknown" },
                    countryShort = countryShort.ifBlank { "??" },
                    pingMs = pingMs,
                    speedMbps = (speedBps / 1_000_000.0),
                    sessions = sessions,
                    remoteEndpoint = remoteEndpoint,
                    protocol = proto,
                    dnsOptions = dnsList,
                    ovpnConfig = ovpnText
                )
                if (results.size >= maxEntries) break
            }
            return results.sortedWith(compareBy<FreeOpenVpnServer> { it.pingMs ?: Int.MAX_VALUE }.thenByDescending { it.speedMbps })
        }
    }
}
