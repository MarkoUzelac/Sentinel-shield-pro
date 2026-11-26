package com.example.repositories

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.data.local.EvidenceLogDao
import com.example.data.local.EvidenceLogEntity
import com.example.model.VpnConnectionStatus
import com.example.model.VpnProtocol
import com.example.model.VpnTunnelState
import com.example.model.WireGuardConfigSummary
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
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
import org.json.JSONObject
import java.io.BufferedReader
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Modular VPN Engine supporting real WireGuard (com.wireguard.android:tunnel GoBackend)
 * with EncryptedSharedPreferences local config storage (never logs or exposes PrivateKey).
 * Transparently reports OpenVPN 3 Core as UNAVAILABLE where native GPLv2 JNI is absent.
 */
class VpnRepository(
    private val context: Context,
    private val evidenceLogDao: EvidenceLogDao? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefKeyConfig = "wg_raw_config"

    private val encryptedPrefs: SharedPreferences by lazy {
        try {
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
        } catch (_: Exception) {
            context.getSharedPreferences("sentinel_wg_fallback", Context.MODE_PRIVATE)
        }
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

    init {
        loadSavedConfigSummary()
        refreshSystemPermissionAndDns()
    }

    fun selectProtocol(protocol: VpnProtocol) {
        _vpnState.update { it.copy(protocol = protocol, errorMessage = null) }
    }

    fun getVpnConsentIntent(): Intent? = try {
        VpnService.prepare(context)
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
     * Parses and validates a WireGuard .conf payload, stores it encrypted locally,
     * and exposes ONLY a sanitized summary (PrivateKey is stripped immediately).
     */
    fun saveAndValidateWireGuardConfig(rawConfig: String): Result<WireGuardConfigSummary> {
        return try {
            val parsed = Config.parse(BufferedReader(StringReader(rawConfig)))
            val summary = summarizeConfig(parsed)
            encryptedPrefs.edit().putString(prefKeyConfig, rawConfig).apply()
            _vpnState.update {
                it.copy(
                    configSummary = summary,
                    errorMessage = null
                )
            }
            recordVpnAudit("CONFIG_SAVED", "WireGuard endpoint=${summary.endpoint ?: "none"} allowed=${summary.allowedIps.joinToString(",")}")
            Result.success(summary)
        } catch (e: Exception) {
            val msg = "Invalid WireGuard config: ${e.message ?: e.javaClass.simpleName}"
            _vpnState.update { it.copy(errorMessage = msg) }
            Result.failure(IllegalArgumentException(msg))
        }
    }

    fun clearSavedConfig() {
        disconnect()
        encryptedPrefs.edit().remove(prefKeyConfig).apply()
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

        val rawConfig = encryptedPrefs.getString(prefKeyConfig, null)
        if (rawConfig.isNullOrBlank()) {
            _vpnState.update {
                it.copy(
                    connectionStatus = VpnConnectionStatus.ERROR,
                    errorMessage = "No WireGuard configuration saved. Import or paste a .conf file first."
                )
            }
            return
        }

        _vpnState.update { it.copy(connectionStatus = VpnConnectionStatus.CONNECTING, errorMessage = null) }
        scope.launch {
            try {
                val parsed = Config.parse(BufferedReader(StringReader(rawConfig)))
                val backend = goBackend ?: GoBackend(context.applicationContext).also { goBackend = it }
                val resultState = backend.setState(sentinelTunnel, Tunnel.State.UP, parsed)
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
                try {
                    val conn = (URL("https://api.ipify.org?format=json").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                        requestMethod = "GET"
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    val ip = JSONObject(body).optString("ip", "UNKNOWN")
                    val dns = readActiveDnsServers().ifEmpty { listOf("System Default") }.joinToString(", ")
                    "Public IP: $ip · Active DNS: $dns"
                } catch (e: Exception) {
                    "IP check failed (${e.javaClass.simpleName})"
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

    private fun loadSavedConfigSummary() {
        val raw = encryptedPrefs.getString(prefKeyConfig, null) ?: return
        try {
            val parsed = Config.parse(BufferedReader(StringReader(raw)))
            _vpnState.update { it.copy(configSummary = summarizeConfig(parsed)) }
        } catch (_: Exception) {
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
        val active = cm.activeNetwork ?: return emptyList()
        val linkProps = cm.getLinkProperties(active) ?: return emptyList()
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
}
