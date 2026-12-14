package com.uzylabs.sentinelshield.prosec.telemetry

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.WifiEvidence
import com.uzylabs.sentinelshield.prosec.model.WifiScanItem
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Native Android Wi-Fi Telemetry Collector.
 * Uses ConnectivityManager NetworkCallback (API 31+ with FLAG_INCLUDE_LOCATION_INFO)
 * and WifiManager fallback to observe connected SSID, BSSID, RSSI, security type,
 * 2.4/5/6 GHz channels, Wi-Fi standard, and nearby scan results for security auditing.
 */
class WifiCollector(private val context: Context) {

    @Volatile
    private var callbackWifiInfo: WifiInfo? = null
    @Volatile
    private var callbackRegistered = false
    @Volatile
    private var registeredNetworkCallback: ConnectivityManager.NetworkCallback? = null

    private val observedSsidToBssid = ConcurrentHashMap<String, String>()

    fun collect(): WifiEvidence {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())

        if (!hasWifiPermission()) {
            return WifiEvidence(
                source = "Android WifiManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "runtime_permission_missing",
                freshnessMs = null
            )
        }

        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm == null || !wm.isWifiEnabled) {
            return WifiEvidence(
                source = "Android WifiManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = if (wm == null) "wifi_service_unavailable" else "wifi_adapter_disabled",
                freshnessMs = null
            )
        }

        ensureWifiNetworkCallbackRegistered()
        val info = resolveConnectedWifiInfo(wm)

        val connectedSsid = info?.ssid?.removePrefix("\"")?.removeSuffix("\"")?.takeUnless {
            it == "<unknown ssid>" || it.isEmpty()
        }
        val bssid = info?.bssid?.takeUnless { it == "02:00:00:00:00:00" || it.isEmpty() }
        val rssi = info?.rssi?.takeUnless { it == -127 || it == 0 }
        val freq = info?.frequency?.takeIf { it > 0 }
        val linkSpeed = info?.linkSpeed?.takeIf { it > 0 }
        val ipStr = resolveWifiIpv4(info) ?: resolveConnectivityIpv4()
        val channel = freq?.let { frequencyToChannel(it) }
        val standard = resolveWifiStandard(info)

        val nearbyScans = mutableListOf<WifiScanItem>()
        if (hasFineLocation()) {
            try {
                @Suppress("DEPRECATION")
                val scans = wm.scanResults.orEmpty()
                for (s in scans) {
                    val rawSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        s.wifiSsid?.toString()?.removePrefix("\"")?.removeSuffix("\"")
                    } else {
                        @Suppress("DEPRECATION")
                        s.SSID
                    }
                    val ssidClean = rawSsid?.takeUnless { it.isEmpty() || it == "<unknown ssid>" } ?: "<Hidden SSID>"
                    nearbyScans += WifiScanItem(
                        ssid = ssidClean,
                        bssid = s.BSSID ?: "UNAVAILABLE",
                        rssi = s.level,
                        frequencyMhz = s.frequency,
                        capabilities = s.capabilities ?: "UNKNOWN"
                    )
                }
            } catch (_: SecurityException) {
                // Fine location required for nearby BSSID scan results
            } catch (_: Exception) {
                // Background scan throttling or OEM restriction
            }
        }

        val isConnected = connectedSsid != null || bssid != null
        val status = if (isConnected || nearbyScans.isNotEmpty()) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED
        val provenance = when {
            isConnected && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                "device_observed_connected_wifi_api31"
            isConnected -> "device_observed_connected_wifi"
            else -> "device_observed_wifi_idle"
        }

        val connectedSecurity = resolveConnectedSecurity(info, bssid, nearbyScans)
        val previousBssid = if (!connectedSsid.isNullOrBlank()) observedSsidToBssid[connectedSsid] else null
        if (!connectedSsid.isNullOrBlank() && !bssid.isNullOrBlank()) {
            observedSsidToBssid[connectedSsid] = bssid
        }
        val auditFlags = detectWifiAuditFlags(
            connectedSsid = connectedSsid,
            connectedBssid = bssid,
            connectedSecurity = connectedSecurity,
            connectedRssi = rssi,
            previousBssidForSsid = previousBssid,
            nearbyScans = nearbyScans
        )

        return WifiEvidence(
            source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                "Android WifiManager + ConnectivityManager"
            } else {
                "Android WifiManager"
            },
            capturedAt = capturedAt,
            status = status,
            provenance = provenance,
            freshnessMs = 0L,
            connectedSsid = connectedSsid,
            bssid = bssid,
            rssi = rssi,
            frequencyMhz = freq,
            linkSpeedMbps = linkSpeed,
            ipAddress = ipStr,
            channel = channel,
            security = connectedSecurity,
            wifiStandard = standard,
            auditFlags = auditFlags,
            nearbyScans = nearbyScans
        )
    }

    fun release() {
        val cb = registeredNetworkCallback ?: return
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        runCatching { cm?.unregisterNetworkCallback(cb) }
        registeredNetworkCallback = null
        callbackRegistered = false
        callbackWifiInfo = null
    }

    private fun ensureWifiNetworkCallbackRegistered() {
        if (callbackRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (!hasNetworkStatePermission()) return
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val wifiInfo = networkCapabilities.transportInfo as? WifiInfo
                    if (wifiInfo != null) {
                        callbackWifiInfo = wifiInfo
                    }
                }

                override fun onLost(network: Network) {
                    callbackWifiInfo = null
                }
            }
            cm.registerNetworkCallback(request, callback)
            registeredNetworkCallback = callback
            callbackRegistered = true
        } catch (_: SecurityException) {
            callbackRegistered = false
        } catch (_: Exception) {
            callbackRegistered = false
        }
    }

    private fun resolveConnectedWifiInfo(wm: WifiManager): WifiInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            callbackWifiInfo?.let { return it }
            if (hasNetworkStatePermission()) {
                val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
                val transportInfo = caps?.transportInfo as? WifiInfo
                if (transportInfo != null) return transportInfo
            }
        }
        return try {
            @Suppress("DEPRECATION")
            wm.connectionInfo
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveWifiIpv4(info: WifiInfo?): String? {
        @Suppress("DEPRECATION")
        val ipInt = info?.ipAddress ?: return null
        if (ipInt == 0) return null
        return try {
            val bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(ipInt).array()
            InetAddress.getByAddress(bytes).hostAddress
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveConnectivityIpv4(): String? {
        if (!hasNetworkStatePermission()) return null
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val active = runCatching { cm.activeNetwork }.getOrNull() ?: return null
        val caps = runCatching { cm.getNetworkCapabilities(active) }.getOrNull() ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
        val linkProps = runCatching { cm.getLinkProperties(active) }.getOrNull() ?: return null
        return linkProps.linkAddresses
            .map { it.address }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress
    }

    private fun resolveWifiStandard(info: WifiInfo?): String? {
        if (info == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return wifiStandardLabel(info.wifiStandard)
    }

    private fun resolveConnectedSecurity(
        info: WifiInfo?,
        bssid: String?,
        scans: List<WifiScanItem>
    ): String? {
        if (info == null && bssid == null) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info != null) {
            return when (info.currentSecurityType) {
                WifiInfo.SECURITY_TYPE_OPEN -> "OPEN"
                WifiInfo.SECURITY_TYPE_WEP -> "WEP"
                WifiInfo.SECURITY_TYPE_PSK -> "WPA2-PSK"
                WifiInfo.SECURITY_TYPE_EAP -> "WPA2-EAP"
                WifiInfo.SECURITY_TYPE_SAE -> "WPA3-SAE"
                WifiInfo.SECURITY_TYPE_OWE -> "OWE"
                WifiInfo.SECURITY_TYPE_WAPI_PSK, WifiInfo.SECURITY_TYPE_WAPI_CERT -> "WAPI"
                WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE,
                WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> "WPA3-ENTERPRISE"
                else -> classifyCapabilities(scans.firstOrNull { it.bssid.equals(bssid, ignoreCase = true) }?.capabilities)
            }
        }
        val matchingCap = scans.firstOrNull { it.bssid.equals(bssid, ignoreCase = true) }?.capabilities
        return classifyCapabilities(matchingCap)
    }

    private fun hasWifiPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_WIFI_STATE) == PackageManager.PERMISSION_GRANTED

    private fun hasNetworkStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_NETWORK_STATE) == PackageManager.PERMISSION_GRANTED

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    companion object {
        fun frequencyToChannel(freqMhz: Int): Int? = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5885 -> (freqMhz - 5000) / 5
            freqMhz == 5935 -> 2
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> null
        }

        fun classifyCapabilities(cap: String?): String? {
            if (cap.isNullOrBlank()) return null
            val upper = cap.uppercase(Locale.US)
            return when {
                upper.contains("SAE") || upper.contains("WPA3") -> "WPA3"
                upper.contains("OWE") -> "OWE"
                upper.contains("WPA2") || upper.contains("RSN") -> "WPA2"
                upper.contains("WPA") -> "WPA"
                upper.contains("WEP") -> "WEP"
                else -> "OPEN"
            }
        }

        fun wifiStandardLabel(standard: Int): String? = when (standard) {
            4 -> "802.11n (Wi-Fi 4)"
            5 -> "802.11ac (Wi-Fi 5)"
            6 -> "802.11ax (Wi-Fi 6)"
            8 -> "802.11be (Wi-Fi 7)"
            1 -> "802.11a/b/g"
            else -> null
        }

        fun detectWifiAuditFlags(
            connectedSsid: String?,
            connectedBssid: String?,
            connectedSecurity: String?,
            connectedRssi: Int?,
            previousBssidForSsid: String?,
            nearbyScans: List<WifiScanItem>
        ): List<String> {
            val flags = mutableListOf<String>()
            when (connectedSecurity?.uppercase(Locale.US)) {
                "OPEN" -> flags += "UNENCRYPTED_OPEN_NETWORK"
                "WEP" -> flags += "BROKEN_WEP_CIPHER"
                "WPA" -> flags += "LEGACY_WPA1_TKIP"
            }
            if (connectedRssi != null && connectedRssi <= -82) {
                flags += "WEAK_SIGNAL_RSSI"
            }
            if (!connectedSsid.isNullOrBlank() && !connectedBssid.isNullOrBlank()) {
                if (!previousBssidForSsid.isNullOrBlank() && !previousBssidForSsid.equals(connectedBssid, ignoreCase = true)) {
                    flags += "BSSID_ROAM_TRANSITION"
                }
                val sameSsidDifferentSecurity = nearbyScans.any { scan ->
                    scan.ssid == connectedSsid &&
                        !scan.bssid.equals(connectedBssid, ignoreCase = true) &&
                        classifyCapabilities(scan.capabilities) in setOf("OPEN", "WEP") &&
                        connectedSecurity?.uppercase(Locale.US) !in setOf("OPEN", "WEP", null)
                }
                if (sameSsidDifferentSecurity) {
                    flags += "EVIL_TWIN_MIXED_SECURITY"
                }
            }
            return flags
        }
    }
}
