package com.example.telemetry

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.EvidenceStatus
import com.example.model.WifiEvidence
import com.example.model.WifiScanItem
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Native Android Wi-Fi Telemetry Collector.
 * Extracts authentic connected network parameters and nearby scan observations.
 */
class WifiCollector(private val context: Context) {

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

        val info: WifiInfo? = try {
            @Suppress("DEPRECATION")
            wm.connectionInfo
        } catch (_: Exception) {
            null
        }

        val connectedSsid = info?.ssid?.removePrefix("\"")?.removeSuffix("\"")?.takeUnless {
            it == "<unknown ssid>" || it.isEmpty()
        }
        val bssid = info?.bssid?.takeUnless { it == "02:00:00:00:00:00" || it.isEmpty() }
        val rssi = info?.rssi?.takeUnless { it == -127 || it == 0 }
        val freq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            info?.frequency?.takeIf { it > 0 }
        } else null
        val linkSpeed = info?.linkSpeed?.takeIf { it > 0 }
        val ipStr = info?.ipAddress?.let { ipInt ->
            if (ipInt == 0) null
            else try {
                val bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(ipInt).array()
                InetAddress.getByAddress(bytes).hostAddress
            } catch (_: Exception) { null }
        }

        val channel = freq?.let { f ->
            when {
                f in 2412..2484 -> if (f == 2484) 14 else (f - 2407) / 5
                f in 5170..5825 -> (f - 5000) / 5
                else -> null
            }
        }

        val nearbyScans = mutableListOf<WifiScanItem>()
        if (hasFineLocation()) {
            try {
                @Suppress("DEPRECATION")
                val scans = wm.scanResults.orEmpty()
                for (s in scans) {
                    val ssidClean = s.SSID?.takeUnless { it.isEmpty() } ?: "<Hidden SSID>"
                    nearbyScans += WifiScanItem(
                        ssid = ssidClean,
                        bssid = s.BSSID ?: "UNAVAILABLE",
                        rssi = s.level,
                        frequencyMhz = s.frequency,
                        capabilities = s.capabilities ?: "UNKNOWN"
                    )
                }
            } catch (_: SecurityException) {
                // Location permission required for scan results
            } catch (_: Exception) {
                // OEM throttling or restriction
            }
        }

        val isConnected = connectedSsid != null || bssid != null
        val status = if (isConnected || nearbyScans.isNotEmpty()) EvidenceStatus.ACTIVE else EvidenceStatus.ACTIVE_UNVERIFIED
        val provenance = if (isConnected) "device_observed_connected_wifi" else "device_observed_wifi_idle"

        val connectedSecurity = resolveConnectedSecurity(info, bssid, nearbyScans)

        return WifiEvidence(
            source = "Android WifiManager",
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
            nearbyScans = nearbyScans
        )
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

    private fun classifyCapabilities(cap: String?): String? {
        if (cap.isNullOrBlank()) return null
        val upper = cap.uppercase(Locale.US)
        return when {
            upper.contains("SAE") || upper.contains("WPA3") -> "WPA3"
            upper.contains("WPA2") || upper.contains("RSN") -> "WPA2"
            upper.contains("WPA") -> "WPA"
            upper.contains("WEP") -> "WEP"
            else -> "OPEN"
        }
    }

    private fun hasWifiPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_WIFI_STATE) == PackageManager.PERMISSION_GRANTED

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }
}
