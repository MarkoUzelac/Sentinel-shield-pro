package com.uzylabs.sentinelshield.prosec.repositories

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogDao
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.model.*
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
 * Evidence-first Security Intelligence, Rogue-Cell Indicator Engine,
 * Device Security Posture Monitor, and User-Initiated Link Safety Inspector.
 *
 * Strictly distinguishes circumstantial RF anomalies from verified interception;
 * never claims certainty without independent verification.
 */
class SecurityRepository(
    private val context: Context,
    private val evidenceLogDao: EvidenceLogDao? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var previousServingTech: String? = null
    private var previousServingTac: Int? = null
    private var previousServingCellId: Long? = null
    private val observedCellIds = linkedSetOf<Long>()

    private val _securityEvents = MutableStateFlow<List<SecurityEvent>>(emptyList())
    val securityEvents: StateFlow<List<SecurityEvent>> = _securityEvents.asStateFlow()

    private val _deviceSecurity = MutableStateFlow(readDeviceSecuritySnapshot())
    val deviceSecurity: StateFlow<DeviceSecuritySnapshot> = _deviceSecurity.asStateFlow()

    private val _lastLinkInspection = MutableStateFlow<LinkInspectionResult?>(null)
    val lastLinkInspection: StateFlow<LinkInspectionResult?> = _lastLinkInspection.asStateFlow()

    fun evaluateTelemetry(
        cellular: CellularSnapshot,
        wifi: WifiEvidence,
        ble: BleEvidence,
        network: NetworkEvidence,
        vpn: VpnEvidence,
        signalThresholdDbm: Int = -105
    ): List<SecurityEvent> {
        val nowMs = System.currentTimeMillis()
        val capturedAt = utcNow(nowMs)
        val events = mutableListOf<SecurityEvent>()

        val serving = cellular.servingCell
        if (serving != null) {
            serving.cellId?.let { observedCellIds.add(it) }

            // 1. Unexpected Tech Downgrade (5G NR / LTE -> GSM / WCDMA)
            val prevTech = previousServingTech
            if (prevTech != null &&
                (prevTech == "NR" || prevTech == "LTE") &&
                (serving.technology == "GSM" || serving.technology == "WCDMA")
            ) {
                events += SecurityEvent(
                    id = "cell_downgrade_${nowMs}",
                    timestamp = capturedAt,
                    source = "Android TelephonyManager",
                    technicalEvidence = "Transition $prevTech -> ${serving.technology}, CellID=${serving.cellId ?: "?"}, TAC/LAC=${serving.areaCode ?: "?"}",
                    severity = SecuritySeverity.HIGH,
                    classification = SecurityClassification.SUSPICIOUS,
                    confidence = "TEMPORAL_OBSERVATION",
                    title = "Cellular Radio Downgrade Observed ($prevTech -> ${serving.technology})",
                    explanation = "Your radio stepped down from modern $prevTech to legacy ${serving.technology}. Legacy 2G/3G protocols have weaker mutual authentication, though normal coverage gaps can also trigger fallback.",
                    recommendedAction = "Verify whether you entered a low-coverage area; disable 2G in Android SIM settings if your carrier permits.",
                    category = "ROGUE_CELL",
                    targetScreen = "THREAT_CENTER"
                )
            } else if (serving.technology == "GSM") {
                events += SecurityEvent(
                    id = "cell_2g_active",
                    timestamp = capturedAt,
                    source = "Android TelephonyManager",
                    technicalEvidence = "Serving technology GSM (2G), MCC=${serving.mcc ?: "--"} MNC=${serving.mnc ?: "--"} LAC=${serving.areaCode ?: "--"}",
                    severity = SecuritySeverity.MEDIUM,
                    classification = SecurityClassification.UNUSUAL,
                    confidence = "DIRECT_MEASUREMENT",
                    title = "Active 2G (GSM) Cellular Connection",
                    explanation = "Connected to a 2G GSM base station. GSM lacks mutual network-to-UE authentication and uses weaker stream ciphers.",
                    recommendedAction = "Enable 'Allow 2G' off in Android Network Settings when voice fallback is unnecessary.",
                    category = "ROGUE_CELL",
                    targetScreen = "THREAT_CENTER"
                )
            }

            // 2. Rapid TAC/LAC shift without matching technology improvement
            val prevTac = previousServingTac
            val prevCell = previousServingCellId
            if (prevTac != null && serving.areaCode != null && prevTac != serving.areaCode && prevCell == serving.cellId) {
                events += SecurityEvent(
                    id = "cell_tac_shift",
                    timestamp = capturedAt,
                    source = "Android TelephonyManager",
                    technicalEvidence = "TAC changed $prevTac -> ${serving.areaCode} while CellID remained ${serving.cellId}",
                    severity = SecuritySeverity.MEDIUM,
                    classification = SecurityClassification.UNUSUAL,
                    confidence = "CIRCUMSTANTIAL",
                    title = "Unexpected Tracking Area Code (TAC) Shift",
                    explanation = "The tracking area code changed for the same reported Cell ID. Could indicate carrier re-homing or irregular cell configuration.",
                    recommendedAction = "Monitor cellular timeline in Evidence Reports for repeated TAC oscillations.",
                    category = "ROGUE_CELL",
                    targetScreen = "THREAT_CENTER"
                )
            }

            // 3. Neighbor list missing when serving cell signal is strong (informational indicator)
            if (cellular.neighborCells.isEmpty() && (serving.signalDbm ?: -120) > -85) {
                events += SecurityEvent(
                    id = "cell_no_neighbors",
                    timestamp = capturedAt,
                    source = "Android TelephonyManager",
                    technicalEvidence = "Serving ${serving.technology} at ${serving.signalDbm} dBm reported 0 neighbor cells.",
                    severity = SecuritySeverity.LOW,
                    classification = SecurityClassification.INFORMATIONAL,
                    confidence = "OS_DEPENDENT",
                    title = "Single-Cell Visibility (0 Neighbors Reported)",
                    explanation = "Only the serving cell was returned by the modem despite strong signal. Many Android devices throttle neighbor updates when idle.",
                    recommendedAction = "Tap Refresh or enable FGS live monitoring before drawing conclusions.",
                    category = "CELLULAR",
                    targetScreen = "SIGNAL"
                )
            }

            // 4. Cellular signal strength drop below user-defined threshold
            val dbm = serving.signalDbm
            if (dbm != null && dbm < signalThresholdDbm) {
                events += SecurityEvent(
                    id = "signal_drop_${nowMs}",
                    timestamp = capturedAt,
                    source = "Android TelephonyManager",
                    technicalEvidence = "Serving ${serving.technology} signal strength $dbm dBm is below user threshold $signalThresholdDbm dBm",
                    severity = SecuritySeverity.MEDIUM,
                    classification = SecurityClassification.UNUSUAL,
                    confidence = "DIRECT_MEASUREMENT",
                    title = "Cellular Signal Strength Below Threshold ($dbm dBm)",
                    explanation = "Your serving cellular signal strength has dropped to $dbm dBm, which is below your configured warning threshold of $signalThresholdDbm dBm.",
                    recommendedAction = "Move to an open area or verify network connectivity.",
                    category = "CELLULAR",
                    targetScreen = "SIGNAL"
                )
            }

            previousServingTech = serving.technology
            previousServingTac = serving.areaCode
            previousServingCellId = serving.cellId
        } else {
            events += SecurityEvent(
                id = "cell_unavailable",
                timestamp = capturedAt,
                source = "Android TelephonyManager",
                technicalEvidence = "No registered serving cell returned (${cellular.provenance}).",
                severity = SecuritySeverity.INFO,
                classification = SecurityClassification.UNVERIFIED,
                confidence = "SYSTEM_STATE",
                title = "Cellular Radio Telemetry Unverified",
                explanation = "No registered cell identity was available from TelephonyManager (airplane mode, missing SIM, or denied permission).",
                recommendedAction = "Grant Fine Location + Phone State permissions in Permission Wizard.",
                category = "CELLULAR",
                targetScreen = "PERMISSIONS"
            )
        }

        // 4. Wi-Fi BSSID, encryption & Evil Twin detection
        if (wifi.security == "OPEN" || wifi.security == "WEP" || wifi.security == "WPA") {
            val isOpenOrWep = wifi.security == "OPEN" || wifi.security == "WEP"
            events += SecurityEvent(
                id = "wifi_insecure_${wifi.bssid ?: "current"}",
                timestamp = capturedAt,
                source = wifi.source,
                technicalEvidence = "SSID=${wifi.connectedSsid ?: "Unknown"} Security=${wifi.security} BSSID=${wifi.bssid ?: "N/A"} RSSI=${wifi.rssi ?: "N/A"} dBm",
                severity = if (isOpenOrWep) SecuritySeverity.HIGH else SecuritySeverity.MEDIUM,
                classification = SecurityClassification.SUSPICIOUS,
                confidence = "DIRECT_MEASUREMENT",
                title = "Insecure Wi-Fi Encryption (${wifi.security})",
                explanation = "Current Wi-Fi access point uses ${wifi.security}, exposing local wireless traffic to passive sniffing or downgrade risks.",
                recommendedAction = "Activate WireGuard VPN immediately or switch to a WPA2/WPA3 network.",
                category = "WIFI",
                targetScreen = "VPN_CENTER"
            )
        }
        if ("EVIL_TWIN_MIXED_SECURITY" in wifi.auditFlags) {
            events += SecurityEvent(
                id = "wifi_evil_twin_${wifi.connectedSsid ?: "ssid"}",
                timestamp = capturedAt,
                source = wifi.source,
                technicalEvidence = "SSID=${wifi.connectedSsid ?: "Unknown"} ConnectedBSSID=${wifi.bssid ?: "N/A"} AuditFlags=${wifi.auditFlags.joinToString()}",
                severity = SecuritySeverity.HIGH,
                classification = SecurityClassification.SUSPICIOUS,
                confidence = "CIRCUMSTANTIAL",
                title = "Potential Evil Twin AP Detected (${wifi.connectedSsid ?: "SSID"})",
                explanation = "A neighboring BSSID is broadcasting the same SSID using unencrypted OPEN or WEP security while you are connected to an encrypted AP.",
                recommendedAction = "Verify BSSID in Wi-Fi Spectrum Audit and route traffic through WireGuard VPN.",
                category = "WIFI",
                targetScreen = "WIFI_SCAN"
            )
        }

        // 5. Network / VPN state
        if (network.isConnected && !vpn.isVpnActive) {
            events += SecurityEvent(
                id = "vpn_inactive",
                timestamp = capturedAt,
                source = "Android ConnectivityManager",
                technicalEvidence = "Transports=${network.activeTransports.joinToString(",")} VPN=INACTIVE",
                severity = SecuritySeverity.INFO,
                classification = SecurityClassification.INFORMATIONAL,
                confidence = "DIRECT_MEASUREMENT",
                title = "Traffic Outside Encrypted VPN Tunnel",
                explanation = "Active data connectivity detected without a system VPN interface.",
                recommendedAction = "Configure and enable WireGuard in VPN Center on untrusted networks.",
                category = "NETWORK",
                targetScreen = "VPN_CENTER"
            )
        }

        // 6. BLE tracker beacons & randomized-burst / high-density observation
        val activeBle = ble.devices.filter { it.rssi != null }
        val closeTrackers = activeBle.filter { dev ->
            (dev.rssi ?: Int.MIN_VALUE) >= -75 &&
                (dev.deviceCategory.startsWith("TRACKER_") ||
                    dev.beaconProtocol in setOf("Apple FindMy", "Tile Tracker", "Samsung SmartTag"))
        }
        if (closeTrackers.isNotEmpty()) {
            val lead = closeTrackers.first()
            events += SecurityEvent(
                id = "ble_tracker_${lead.address}",
                timestamp = capturedAt,
                source = ble.source,
                technicalEvidence = "Count=${closeTrackers.size} Protocol=${lead.beaconProtocol ?: lead.deviceCategory} BeaconId=${lead.beaconIdentifier ?: "N/A"} MAC=${lead.address} RSSI=${lead.rssi} dBm",
                severity = SecuritySeverity.MEDIUM,
                classification = SecurityClassification.UNUSUAL,
                confidence = "DIRECT_MEASUREMENT",
                title = "Close-Range BLE Tracker Beacon (${lead.beaconProtocol ?: "Tracker"})",
                explanation = "Observed ${closeTrackers.size} BLE tracker frame(s) at close range (${lead.rssi} dBm). Verify whether this tag belongs to your belongings.",
                recommendedAction = "Inspect beacon identifier and RSSI sparkline in BLE Discovery.",
                category = "BLUETOOTH",
                targetScreen = "BLE_DISCOVERY"
            )
        }
        if (activeBle.size >= 15) {
            val randomizedCount = activeBle.count { it.isRandomizedAddress }
            events += SecurityEvent(
                id = "ble_density",
                timestamp = capturedAt,
                source = "Android BluetoothLeScanner",
                technicalEvidence = "${activeBle.size} active BLE transmitters ($randomizedCount randomized MACs)",
                severity = SecuritySeverity.LOW,
                classification = SecurityClassification.INFORMATIONAL,
                confidence = "DIRECT_MEASUREMENT",
                title = "High Nearby BLE Beacon Density",
                explanation = "$randomizedCount of ${activeBle.size} nearby Bluetooth LE devices advertise privacy-randomized MAC addresses.",
                recommendedAction = "Inspect service UUIDs and RSSI trends in BLE Discovery if checking for unknown trackers.",
                category = "BLUETOOTH",
                targetScreen = "BLE_DISCOVERY"
            )
        }

        // 7. Device security posture findings
        val dev = readDeviceSecuritySnapshot()
        _deviceSecurity.value = dev
        if (dev.isDeveloperOptionsEnabled == true) {
            events += SecurityEvent(
                id = "dev_mode_enabled",
                timestamp = capturedAt,
                source = "Android Settings.Global",
                technicalEvidence = "DEVELOPMENT_SETTINGS_ENABLED=1",
                severity = SecuritySeverity.LOW,
                classification = SecurityClassification.UNUSUAL,
                confidence = "SYSTEM_SETTING",
                title = "Developer Options Enabled",
                explanation = "Developer Options and potentially ADB debugging are active, expanding physical-access attack surface.",
                recommendedAction = "Disable Developer Options in Android System Settings when diagnostics are complete.",
                category = "DEVICE",
                targetScreen = "DEVICE_PROTECTION"
            )
        }

        if (events.none { it.severity == SecuritySeverity.HIGH || it.severity == SecuritySeverity.CRITICAL }) {
            events += SecurityEvent(
                id = "baseline_normal",
                timestamp = capturedAt,
                source = "Sentinel Security Engine",
                technicalEvidence = "Cellular=${serving?.technology ?: "N/A"}, Wi-Fi=${wifi.security ?: "IDLE"}, DevicePatch=${dev.securityPatchLevel}",
                severity = SecuritySeverity.INFO,
                classification = SecurityClassification.NORMAL,
                confidence = "EVIDENCE_AUDITED",
                title = "No High-Severity Radio or Transport Anomalies Detected",
                explanation = "Observed cellular, Wi-Fi, and device posture checks show no immediate downgrade or plaintext transport threats.",
                recommendedAction = "Keep foreground telemetry active if continuous anomaly logging is required.",
                category = "CELLULAR",
                targetScreen = "THREAT_CENTER"
            )
        }

        val sorted = events.sortedByDescending { it.severity.ordinal }
        _securityEvents.value = sorted
        persistNotableEvents(sorted)
        return sorted
    }

    private fun persistNotableEvents(events: List<SecurityEvent>) {
        val dao = evidenceLogDao ?: return
        val notable = events.filter { it.severity >= SecuritySeverity.MEDIUM }
        if (notable.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        scope.launch {
            notable.forEach { ev ->
                try {
                    dao.insertLog(
                        EvidenceLogEntity(
                            domain = "SECURITY",
                            timestampMs = nowMs,
                            capturedAt = ev.timestamp,
                            source = ev.source,
                            measurement = "${ev.classification.name}: ${ev.title}",
                            confidence = ev.confidence,
                            verificationStatus = ev.severity.name,
                            details = ev.technicalEvidence
                        )
                    )
                } catch (_: Exception) {
                }
            }
        }
    }

    fun refreshDeviceSecurity(): DeviceSecuritySnapshot {
        val snap = readDeviceSecuritySnapshot()
        _deviceSecurity.value = snap
        return snap
    }

    private fun readDeviceSecuritySnapshot(): DeviceSecuritySnapshot {
        val devSettings = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        } catch (_: Exception) {
            null
        }
        val unknownInstalls = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                context.packageManager.canRequestPackageInstalls()
            } catch (_: Exception) {
                null
            }
        } else null

        val hasHardwareKeystore =
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_HARDWARE_KEYSTORE))

        val visibleSensitiveApps = auditVisibleLauncherApps()

        return DeviceSecuritySnapshot(
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            securityPatchLevel = Build.VERSION.SECURITY_PATCH,
            isDeveloperOptionsEnabled = devSettings,
            canInstallUnknownPackages = unknownInstalls,
            hardwareBackedKeystoreAvailable = hasHardwareKeystore,
            sensitiveAppsAudit = visibleSensitiveApps,
            capturedAt = utcNow(System.currentTimeMillis())
        )
    }

    /**
     * Play-policy compliant visible launcher app permission audit (never uses QUERY_ALL_PACKAGES).
     * Queries only packages declared/visible to Android's standard launcher resolution.
     */
    private fun auditVisibleLauncherApps(): List<AppPermissionAuditItem> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val sensitiveWatchlist = buildSet {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_SMS)
        }

        return resolved
            .mapNotNull { it.activityInfo?.packageName }
            .distinct()
            .take(40)
            .mapNotNull { pkg ->
                try {
                    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
                    }
                    val flagsList = (info.requestedPermissionsFlags ?: IntArray(0)).toList()
                    val granted = info.requestedPermissions.orEmpty()
                        .zip(flagsList)
                        .filter { (perm, flags) ->
                            perm in sensitiveWatchlist && (flags and android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                        }
                        .map { it.first.substringAfterLast('.') }
                    if (granted.isEmpty()) null
                    else {
                        val label = info.applicationInfo?.let { pm.getApplicationLabel(it).toString() } ?: pkg
                        AppPermissionAuditItem(pkg, label, granted)
                    }
                } catch (_: Exception) {
                    null
                }
            }
            .sortedByDescending { it.requestedSensitivePermissions.size }
    }

    /**
     * User-initiated URL safety analyzer checking scheme, IP literal hosts, punycode/IDN,
     * suspicious free/abuse-prone TLDs, and redirect query keys.
     */
    fun inspectUrl(rawInput: String): LinkInspectionResult {
        val trimmed = rawInput.trim()
        val parsed = try {
            val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            withScheme.toUri()
        } catch (_: Exception) {
            null
        }

        val warnings = mutableListOf<String>()
        val scheme = parsed?.scheme?.lowercase(Locale.US)
        val host = parsed?.host?.lowercase(Locale.US)

        if (parsed == null || host.isNullOrBlank()) {
            val res = LinkInspectionResult(
                url = trimmed,
                classification = SecurityClassification.UNVERIFIED,
                warnings = listOf("Unable to parse valid URL host."),
                finalScheme = scheme,
                host = host,
                inspectedAt = utcNow(System.currentTimeMillis())
            )
            _lastLinkInspection.value = res
            return res
        }

        if (scheme != "https") {
            warnings += "Unencrypted or non-HTTPS scheme detected ($scheme). Traffic can be intercepted on open networks."
        }
        if (host.startsWith("xn--") || host.contains(".xn--")) {
            warnings += "Punycode internationalized domain (xn--) detected — verify carefully for homoglyph lookalike spoofing."
        }
        val isIpLiteral = isNumericIpLiteral(host)
        if (isIpLiteral) {
            warnings += "Raw IP address host ($host) instead of a verified domain name."
        }
        if (trimmed.contains("@")) {
            warnings += "URL contains '@' userinfo separator which can obscure the actual destination host."
        }
        val suspiciousTlds = listOf(".zip", ".mov", ".tk", ".ml", ".ga", ".cf", ".gq", ".top")
        if (suspiciousTlds.any { host.endsWith(it) }) {
            warnings += "High-abuse top-level domain suffix detected (${host.substringAfterLast('.')})."
        }
        val query = parsed.query.orEmpty().lowercase(Locale.US)
        if (query.contains("redirect=") || query.contains("next=") || query.contains("url=http")) {
            warnings += "Open-redirect query parameter detected; destination may forward to a third-party domain."
        }

        val classification = when {
            warnings.size >= 2 -> SecurityClassification.SUSPICIOUS
            warnings.size == 1 -> SecurityClassification.UNUSUAL
            else -> SecurityClassification.NORMAL
        }

        val result = LinkInspectionResult(
            url = parsed.toString(),
            classification = classification,
            warnings = warnings,
            finalScheme = scheme,
            host = host,
            inspectedAt = utcNow(System.currentTimeMillis())
        )
        _lastLinkInspection.value = result
        return result
    }

    private fun isNumericIpLiteral(rawHost: String): Boolean {
        val host = rawHost.removePrefix("[").removeSuffix("]").substringBefore('%')
        if (host.isBlank()) return false
        if (isValidIpv4(host)) return true
        return isValidIpv6(host)
    }

    private fun isValidIpv4(value: String): Boolean {
        val parts = value.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } && (part.toIntOrNull() in 0..255)
        }
    }

    private fun isValidIpv6(value: String): Boolean {
        if (!value.contains(':')) return false
        val doubleColonCount = value.split("::").size - 1
        if (doubleColonCount > 1) return false

        val halves = value.split("::", limit = 2)
        val leftGroups = if (halves[0].isEmpty()) emptyList() else halves[0].split(':')
        val rightGroupsRaw = if (halves.size == 2 && halves[1].isNotEmpty()) halves[1].split(':') else emptyList()

        // Handle IPv4-mapped suffix such as ::ffff:192.0.2.1
        var ipv4GroupsCount = 0
        val rightGroups = if (rightGroupsRaw.lastOrNull()?.contains('.') == true) {
            if (!isValidIpv4(rightGroupsRaw.last())) return false
            ipv4GroupsCount = 2
            rightGroupsRaw.dropLast(1)
        } else {
            rightGroupsRaw
        }

        val allHextets = leftGroups + rightGroups
        if (allHextets.any { it.isEmpty() || it.length > 4 || !it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }) {
            return false
        }
        val totalGroups = allHextets.size + ipv4GroupsCount
        return if (doubleColonCount == 1) totalGroups < 8 else totalGroups == 8
    }

    private fun utcNow(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }
}
