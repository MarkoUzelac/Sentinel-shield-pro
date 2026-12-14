package com.uzylabs.sentinelshield.prosec.vpn

import android.content.Context
import com.uzylabs.sentinelshield.prosec.model.*
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Statistics
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.StringReader

/**
 * Native WireGuard Secure Tunnel Manager for Sentinel Shield PRO.
 * Wraps com.wireguard.android.backend (GoBackend) to manage:
 * - Secure tunnel lifecycle (start, stop, state transitions)
 * - Cryptographic configuration parsing, on-device Curve25519 key generation, and validation
 * - Continuous polling and evaluation of cryptographic handshake health (NoiseIK protocol re-keying within 180s)
 * - Safe sanitization preventing private key leakage in UI or log telemetry
 */
class WireGuardTunnelManager(
    private val context: Context,
    private val customBackend: Backend? = null,
    private val tunnelName: String = DEFAULT_TUNNEL_NAME,
    private val onStateChangedListener: ((Tunnel.State) -> Unit)? = null
) : Tunnel {

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var statsJob: Job? = null

    @Volatile
    private var cachedBackend: Backend? = null

    private val _tunnelState = MutableStateFlow(Tunnel.State.DOWN)
    val tunnelState: StateFlow<Tunnel.State> = _tunnelState.asStateFlow()

    private val _connectionStatus = MutableStateFlow(VpnConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<VpnConnectionStatus> = _connectionStatus.asStateFlow()

    private val _handshakeEvidence = MutableStateFlow(CryptographicHandshakeEvidence())
    val handshakeEvidence: StateFlow<CryptographicHandshakeEvidence> = _handshakeEvidence.asStateFlow()

    override fun getName(): String = tunnelName

    override fun onStateChange(newState: Tunnel.State) {
        _tunnelState.value = newState
        val mapped = when (newState) {
            Tunnel.State.UP -> VpnConnectionStatus.CONNECTED
            Tunnel.State.DOWN -> VpnConnectionStatus.DISCONNECTED
            Tunnel.State.TOGGLE -> VpnConnectionStatus.CONNECTING
        }
        _connectionStatus.value = mapped
        onStateChangedListener?.invoke(newState)
        if (newState == Tunnel.State.UP) {
            startHandshakeMonitoring()
        } else {
            stopHandshakeMonitoring()
            _handshakeEvidence.update {
                it.copy(
                    status = CryptographicHandshakeStatus.NOT_ATTEMPTED,
                    isCryptographicallyVerified = false
                )
            }
        }
    }

    fun getBackend(): Backend {
        customBackend?.let { return it }
        val existing = cachedBackend
        if (existing != null) return existing
        return synchronized(this) {
            cachedBackend ?: GoBackend(context.applicationContext).also { cachedBackend = it }
        }
    }

    suspend fun start(config: Config): Result<Tunnel.State> = withContext(Dispatchers.IO) {
        try {
            val backend = getBackend()
            val state = backend.setState(this@WireGuardTunnelManager, Tunnel.State.UP, config)
            _tunnelState.value = state
            _connectionStatus.value = if (state == Tunnel.State.UP) VpnConnectionStatus.CONNECTED else VpnConnectionStatus.DISCONNECTED
            if (state == Tunnel.State.UP) {
                startHandshakeMonitoring()
            }
            Result.success(state)
        } catch (e: Exception) {
            _tunnelState.value = Tunnel.State.DOWN
            _connectionStatus.value = VpnConnectionStatus.ERROR
            stopHandshakeMonitoring()
            Result.failure(e)
        }
    }

    suspend fun start(rawConfig: String): Result<Tunnel.State> = withContext(Dispatchers.IO) {
        val parsedResult = parseConfig(rawConfig)
        parsedResult.fold(
            onSuccess = { parsedConfig -> start(parsedConfig) },
            onFailure = { err ->
                _connectionStatus.value = VpnConnectionStatus.ERROR
                Result.failure(err)
            }
        )
    }

    suspend fun stop(): Result<Tunnel.State> = withContext(Dispatchers.IO) {
        stopHandshakeMonitoring()
        try {
            val backend = getBackend()
            val state = backend.setState(this@WireGuardTunnelManager, Tunnel.State.DOWN, null)
            _tunnelState.value = state
            _connectionStatus.value = VpnConnectionStatus.DISCONNECTED
            _handshakeEvidence.value = CryptographicHandshakeEvidence(
                status = CryptographicHandshakeStatus.NOT_ATTEMPTED,
                isCryptographicallyVerified = false
            )
            Result.success(state)
        } catch (e: Exception) {
            _tunnelState.value = Tunnel.State.DOWN
            _connectionStatus.value = VpnConnectionStatus.DISCONNECTED
            Result.failure(e)
        }
    }

    fun isUp(): Boolean = _tunnelState.value == Tunnel.State.UP

    fun getStatistics(): Statistics? = try {
        getBackend().getStatistics(this)
    } catch (_: Exception) {
        null
    }

    /**
     * Evaluates cryptographic handshake health across all configured WireGuard peers.
     * WireGuard performs automated NoiseIK rekeying every 120-180 seconds.
     * If the latest handshake timestamp is within 180 seconds, the cryptographic tunnel
     * is classified as ESTABLISHED and cryptographically verified.
     */
    fun evaluateHandshakeStatus(nowEpochMs: Long = System.currentTimeMillis()): CryptographicHandshakeEvidence {
        if (_tunnelState.value != Tunnel.State.UP) {
            return CryptographicHandshakeEvidence(
                status = CryptographicHandshakeStatus.NOT_ATTEMPTED,
                isCryptographicallyVerified = false
            )
        }

        val stats = getStatistics() ?: return CryptographicHandshakeEvidence(
            status = CryptographicHandshakeStatus.INITIATING,
            isCryptographicallyVerified = false
        )

        var totalRx = 0L
        var totalTx = 0L
        var latestHandshake = 0L
        val peerList = mutableListOf<WireGuardPeerHandshakeStatus>()
        val endpoints = mutableListOf<String>()

        stats.peers().forEach { key ->
            val peerStats = stats.peer(key)
            if (peerStats != null) {
                val rx = peerStats.rxBytes
                val tx = peerStats.txBytes
                val hs = peerStats.latestHandshakeEpochMillis
                totalRx += rx
                totalTx += tx
                if (hs > latestHandshake) {
                    latestHandshake = hs
                }

                val elapsedSec = if (hs > 0L) ((nowEpochMs - hs) / 1000L).coerceAtLeast(0L) else null
                val peerStatus = when {
                    hs <= 0L -> CryptographicHandshakeStatus.INITIATING
                    (nowEpochMs - hs) <= HANDSHAKE_HEALTHY_WINDOW_MS -> CryptographicHandshakeStatus.ESTABLISHED
                    (nowEpochMs - hs) <= HANDSHAKE_STALE_WINDOW_MS -> CryptographicHandshakeStatus.STALE
                    else -> CryptographicHandshakeStatus.UNRESPONSIVE
                }

                val keyStr = runCatching { key.toBase64() }.getOrDefault("peer")
                peerList += WireGuardPeerHandshakeStatus(
                    publicKeyBase64 = keyStr,
                    lastHandshakeEpochMs = hs,
                    elapsedSinceHandshakeSec = elapsedSec,
                    rxBytes = rx,
                    txBytes = tx,
                    status = peerStatus
                )
            }
        }

        val elapsedSinceSec = if (latestHandshake > 0L) {
            ((nowEpochMs - latestHandshake) / 1000L).coerceAtLeast(0L)
        } else null

        val overallStatus = when {
            latestHandshake <= 0L -> CryptographicHandshakeStatus.INITIATING
            (nowEpochMs - latestHandshake) <= HANDSHAKE_HEALTHY_WINDOW_MS -> CryptographicHandshakeStatus.ESTABLISHED
            (nowEpochMs - latestHandshake) <= HANDSHAKE_STALE_WINDOW_MS -> CryptographicHandshakeStatus.STALE
            else -> CryptographicHandshakeStatus.UNRESPONSIVE
        }

        val evidence = CryptographicHandshakeEvidence(
            status = overallStatus,
            lastHandshakeEpochMs = latestHandshake.takeIf { it > 0L },
            elapsedSinceHandshakeSec = elapsedSinceSec,
            rxBytes = totalRx,
            txBytes = totalTx,
            peerCount = peerList.size,
            peerEndpoints = endpoints,
            peers = peerList,
            isCryptographicallyVerified = overallStatus == CryptographicHandshakeStatus.ESTABLISHED
        )

        _handshakeEvidence.value = evidence
        return evidence
    }

    fun startHandshakeMonitoring(
        intervalMs: Long = 2_000L,
        onUpdate: ((CryptographicHandshakeEvidence) -> Unit)? = null
    ) {
        statsJob?.cancel()
        statsJob = managerScope.launch {
            while (isActive && isUp()) {
                val evidence = evaluateHandshakeStatus()
                onUpdate?.invoke(evidence)
                delay(intervalMs)
            }
        }
    }

    fun stopHandshakeMonitoring() {
        statsJob?.cancel()
        statsJob = null
    }

    companion object {
        const val DEFAULT_TUNNEL_NAME = "sentinel-wg0"
        const val HANDSHAKE_HEALTHY_WINDOW_MS = 180_000L // 3 minutes per NoiseIK protocol spec
        const val HANDSHAKE_STALE_WINDOW_MS = 300_000L   // 5 minutes
        const val PRIVATE_KEY_PLACEHOLDER = "{{GENERATED_PRIVATE_KEY}}"
        const val DEFAULT_WARP_ENDPOINT = "engage.cloudflareclient.com:2408"
        const val DEFAULT_WARP_PUBLIC_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="

        fun parseConfig(rawConfig: String): Result<Config> = try {
            val parsed = Config.parse(BufferedReader(StringReader(rawConfig)))
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid WireGuard config: ${e.message ?: e.javaClass.simpleName}", e))
        }

        fun summarizeConfig(
            parsed: Config,
            tunnelName: String = DEFAULT_TUNNEL_NAME
        ): WireGuardConfigSummary {
            val iface = parsed.`interface`
            val peer = parsed.peers.firstOrNull()
            val addresses = iface.addresses.map { "${it.address.hostAddress}/${it.mask}" }
            val dns = iface.dnsServers.mapNotNull { it.hostAddress }
            val mtu = if (iface.mtu.isPresent) iface.mtu.get() else null
            val endpoint = peer?.endpoint?.let { if (it.isPresent) it.get().toString() else null }
            val allowed = peer?.allowedIps?.map { "${it.address.hostAddress}/${it.mask}" }.orEmpty()
            val hasPsk = peer?.preSharedKey?.isPresent == true

            return WireGuardConfigSummary(
                tunnelName = tunnelName,
                interfaceAddresses = addresses,
                dnsServers = dns,
                mtu = mtu,
                endpoint = endpoint,
                allowedIps = allowed,
                hasPreSharedKey = hasPsk,
                isConfigured = true
            )
        }

        fun generateKeyPair(): KeyPair = KeyPair()

        fun materializeTemplate(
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
    }
}
