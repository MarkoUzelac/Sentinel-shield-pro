package com.aistudio.sentinelshield.prosec.telemetry

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.aistudio.sentinelshield.prosec.model.EvidenceStatus
import com.aistudio.sentinelshield.prosec.model.NetworkEvidence
import com.aistudio.sentinelshield.prosec.model.VpnEvidence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Native Android Connectivity & Network Audit Collector.
 * Extracts authentic transport capabilities, active interfaces, DNS servers, and VPN state.
 */
class NetworkCollector(private val context: Context) {

    data class NetworkAuditResult(
        val network: NetworkEvidence,
        val vpn: VpnEvidence
    )

    fun collect(): NetworkAuditResult {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            val netUnavailable = NetworkEvidence(
                source = "Android ConnectivityManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "connectivity_service_unavailable",
                freshnessMs = null
            )
            val vpnUnavailable = VpnEvidence(
                source = "Android ConnectivityManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "connectivity_service_unavailable",
                freshnessMs = null
            )
            return NetworkAuditResult(netUnavailable, vpnUnavailable)
        }

        val activeNetwork = cm.activeNetwork
        val capabilities = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProperties = activeNetwork?.let { cm.getLinkProperties(it) }

        val isConnected = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isMetered = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true

        val transports = mutableListOf<String>()
        if (capabilities != null) {
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports += "WIFI"
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports += "CELLULAR"
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports += "ETHERNET"
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transports += "VPN"
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) transports += "BLUETOOTH"
        }

        val downKbps = capabilities?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }
        val upKbps = capabilities?.linkUpstreamBandwidthKbps?.takeIf { it > 0 }

        val dnsServers = linkProperties?.dnsServers.orEmpty().mapNotNull { it.hostAddress }
        val ifaceNames = listOfNotNull(linkProperties?.interfaceName)

        val isVpnActive = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true ||
                ifaceNames.any { it.startsWith("tun") || it.startsWith("wg") || it.startsWith("ppp") }

        val netStatus = if (isConnected) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED
        val networkEvidence = NetworkEvidence(
            source = "Android ConnectivityManager",
            capturedAt = capturedAt,
            status = netStatus,
            provenance = if (isConnected) "device_observed_network_capabilities" else "no_active_default_network",
            freshnessMs = 0L,
            isConnected = isConnected,
            isMetered = isMetered,
            activeTransports = transports,
            downstreamKbps = downKbps,
            upstreamKbps = upKbps,
            dnsServers = dnsServers,
            interfaceNames = ifaceNames
        )

        val vpnEvidence = VpnEvidence(
            source = "Android ConnectivityManager/NetworkCapabilities",
            capturedAt = capturedAt,
            status = if (isVpnActive) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED,
            provenance = if (isVpnActive) "transport_vpn_detected" else "transport_vpn_inactive",
            freshnessMs = 0L,
            isVpnActive = isVpnActive,
            vpnInterface = ifaceNames.firstOrNull { it.startsWith("tun") || it.startsWith("wg") },
            transportInfo = if (isVpnActive) "Active Virtual Private Network Interface" else "No VPN route detected",
            verifiedState = if (isVpnActive) "VERIFIED_ACTIVE" else "INACTIVE"
        )

        return NetworkAuditResult(networkEvidence, vpnEvidence)
    }

    /**
     * Executes an authentic HTTPS connectivity probe to measure round-trip latency.
     * Never calculates or generates fake latency.
     */
    suspend fun executeProbe(targetUrl: String = "https://www.google.com/generate_204"): ProbeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        var connection: HttpURLConnection? = null
        try {
            val url = URL(targetUrl)
            if (!url.protocol.equals("https", ignoreCase = true)) {
                return@withContext ProbeResult(
                    success = false,
                    latencyMs = 0L,
                    responseCode = null,
                    target = targetUrl,
                    error = "Only HTTPS probe targets are permitted"
                )
            }
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 4000
            connection.readTimeout = 4000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.requestMethod = "GET"

            val responseCode = connection.responseCode
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

            ProbeResult(
                success = responseCode in 200..399,
                latencyMs = elapsedMs,
                responseCode = responseCode,
                target = targetUrl,
                error = null
            )
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            ProbeResult(
                success = false,
                latencyMs = elapsedMs,
                responseCode = null,
                target = targetUrl,
                error = e.localizedMessage ?: "Connection probe failed"
            )
        } finally {
            connection?.disconnect()
        }
    }

    data class ProbeResult(
        val success: Boolean,
        val latencyMs: Long,
        val responseCode: Int?,
        val target: String,
        val error: String?
    )

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }
}
