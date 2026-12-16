package com.uzylabs.sentinelshield.prosec.repositories

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.VpnService
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogDao
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.model.PermissionDashboardState
import com.uzylabs.sentinelshield.prosec.model.PermissionStatusItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Single source of truth for runtime permission status, system location services,
 * GNSS hardware availability, and VPN system consent.
 */
class PermissionRepository(
    private val context: Context,
    private val evidenceLogDao: EvidenceLogDao? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var previousSnapshotSummary: Map<String, Boolean> = emptyMap()

    private val _dashboardState = MutableStateFlow(evaluatePermissions())
    val dashboardState: StateFlow<PermissionDashboardState> = _dashboardState.asStateFlow()

    fun refresh(): PermissionDashboardState {
        val state = evaluatePermissions()
        _dashboardState.value = state
        logTransitionsIfNeeded(state)
        return state
    }

    fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasCoarseLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isLocationServicesEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    fun isGnssHardwareSupported(): Boolean {
        val pm = context.packageManager
        return pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)
    }

    fun hasBluetoothScan(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED &&
                hasFineLocation()
        }

    fun hasBluetoothConnect(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    @SuppressLint("InlinedApi") // FEATURE_TELEPHONY_RADIO_ACCESS is only read on API 33+ below.
    fun isTelephonyHardwareSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        val pm = context.packageManager
        return if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)
        } else {
            pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        }
    }

    fun hasPhoneState(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    fun hasNotifications(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun isVpnAuthorized(): Boolean =
        try {
            VpnService.prepare(context) == null
        } catch (_: Exception) {
            false
        }

    private fun evaluatePermissions(): PermissionDashboardState {
        val fine = hasFineLocation()
        val locEnabled = isLocationServicesEnabled()
        val gnssSupported = isGnssHardwareSupported()
        val telephonySupported = isTelephonyHardwareSupported()
        val bleScan = hasBluetoothScan()
        val bleConnect = hasBluetoothConnect()
        val phone = hasPhoneState()
        val notif = hasNotifications()
        val vpnAuth = isVpnAuthorized()

        val items = listOf(
            PermissionStatusItem(
                key = "precise_gps",
                title = "Precise GPS & Cell Location",
                statusLabel = if (fine) "Granted" else "Denied",
                isGrantedOrEnabled = fine,
                explanation = "Required by Android to read live GNSS fixes, Wi-Fi scan BSSIDs, and neighboring cellular tower IDs.",
                affectedFunctionality = "Live GPS positioning, GNSS sky-plot, cell tower registration & distance calculation.",
                canRequestRuntime = true,
                requiresSystemSettings = false,
                runtimePermissions = listOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            ),
            PermissionStatusItem(
                key = "location_services",
                title = "Location Services (System)",
                statusLabel = if (locEnabled) "Enabled" else "Disabled",
                isGrantedOrEnabled = locEnabled,
                explanation = "Android's master location toggle must be turned on for GNSS chips and cell/Wi-Fi scans to return fixes.",
                affectedFunctionality = "GNSS fix acquisition, Wi-Fi nearby scan list, and cellular location APIs.",
                canRequestRuntime = false,
                requiresSystemSettings = true
            ),
            PermissionStatusItem(
                key = "gnss_hardware",
                title = "GNSS Satellite Receiver",
                statusLabel = if (gnssSupported) "Available" else "Unavailable",
                isGrantedOrEnabled = gnssSupported,
                explanation = "Reports whether the device declares GPS/GNSS hardware support.",
                affectedFunctionality = "Satellite constellation tracking (GPS, Galileo, GLONASS, BeiDou) and CN0 SNR.",
                canRequestRuntime = false,
                requiresSystemSettings = false
            ),
            PermissionStatusItem(
                key = "ble_scan",
                title = "Bluetooth LE Scan",
                statusLabel = if (bleScan) "Granted" else "Denied",
                isGrantedOrEnabled = bleScan,
                explanation = "Allows passive Bluetooth Low Energy discovery of nearby beacons and advertisement payloads.",
                affectedFunctionality = "Real-time BLE device radar, RSSI tracking, and service UUID inspection.",
                canRequestRuntime = true,
                runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    listOf(Manifest.permission.BLUETOOTH_SCAN)
                } else {
                    listOf(Manifest.permission.ACCESS_FINE_LOCATION)
                }
            ),
            PermissionStatusItem(
                key = "ble_connect",
                title = "Bluetooth Connect",
                statusLabel = if (bleConnect) "Granted" else "Denied",
                isGrantedOrEnabled = bleConnect,
                explanation = "Allows resolving advertised names and bond state of nearby Bluetooth devices.",
                affectedFunctionality = "Displaying device names and bond status in BLE Discovery.",
                canRequestRuntime = true,
                runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    listOf(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    emptyList()
                }
            ),
            PermissionStatusItem(
                key = "telephony_hardware",
                title = "Cellular Radio Hardware",
                statusLabel = if (telephonySupported) "Available" else "Unsupported",
                isGrantedOrEnabled = telephonySupported,
                explanation = "Checks Android telephony radio feature support (FEATURE_TELEPHONY on API 24-32; FEATURE_TELEPHONY_RADIO_ACCESS on API 33+).",
                affectedFunctionality = "CellInfo tower polling, LTE/5G RF band scanning, and SIM/operator inspection.",
                canRequestRuntime = false,
                requiresSystemSettings = false
            ),
            PermissionStatusItem(
                key = "cellular_access",
                title = "SIM & Subscription Metadata (Optional)",
                statusLabel = if (phone) "Granted" else "Denied",
                isGrantedOrEnabled = phone,
                explanation = "Optional permission for SIM card slots, subscription IDs, and operator state callbacks. CellInfo tower radar uses Precise Location.",
                affectedFunctionality = "Multi-SIM subscription details and TelephonyCallback ServiceState updates.",
                canRequestRuntime = true,
                runtimePermissions = listOf(Manifest.permission.READ_PHONE_STATE)
            ),
            PermissionStatusItem(
                key = "notifications",
                title = "Security Notifications",
                statusLabel = if (notif) "Granted" else "Denied",
                isGrantedOrEnabled = notif,
                explanation = "Used to post Foreground Service status and high-priority cellular/security anomaly alerts.",
                affectedFunctionality = "Real-time security alerts and background cellular monitor status.",
                canRequestRuntime = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    emptyList()
                }
            ),
            PermissionStatusItem(
                key = "vpn_auth",
                title = "VPN Tunnel Authorization",
                statusLabel = if (vpnAuth) "Authorized" else "Not authorized",
                isGrantedOrEnabled = vpnAuth,
                explanation = "System consent required by Android VpnService before activating the WireGuard tunnel.",
                affectedFunctionality = "WireGuard VPN tunnel routing and DNS protection.",
                canRequestRuntime = false,
                requiresSystemSettings = false
            )
        )

        val coreMissing = !fine || !locEnabled
        val allCoreGranted = fine && locEnabled && bleScan && notif
        return PermissionDashboardState(
            items = items,
            hasCriticalMissing = coreMissing,
            allCoreGranted = allCoreGranted
        )
    }

    private fun logTransitionsIfNeeded(state: PermissionDashboardState) {
        val dao = evidenceLogDao ?: return
        val currentMap = state.items.associate { it.key to it.isGrantedOrEnabled }
        if (previousSnapshotSummary.isEmpty()) {
            previousSnapshotSummary = currentMap
            return
        }
        val changes = currentMap.filter { (k, v) -> previousSnapshotSummary[k] != v }
        previousSnapshotSummary = currentMap
        if (changes.isEmpty()) return

        val nowMs = System.currentTimeMillis()
        val capturedAt = utcNow(nowMs)
        scope.launch {
            changes.forEach { (key, granted) ->
                try {
                    dao.insertLog(
                        EvidenceLogEntity(
                            domain = "PERMISSIONS",
                            timestampMs = nowMs,
                            capturedAt = capturedAt,
                            source = "PermissionRepository",
                            measurement = "$key=${if (granted) "GRANTED" else "DENIED"}",
                            confidence = "SYSTEM_VERIFIED",
                            verificationStatus = if (granted) "ENABLED" else "DISABLED",
                            details = "Runtime or system setting state transitioned for $key."
                        )
                    )
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun utcNow(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }
}
