package com.uzylabs.sentinelshield.prosec.model

/**
 * Initialization sequence status codes derived strictly from real device checks.
 */
enum class InitStepStatus {
    INITIALIZING,
    READY,
    PERMISSION_REQUIRED,
    DISABLED,
    UNAVAILABLE,
    HARDWARE_UNSUPPORTED,
    CONNECTION_ERROR
}

data class InitStepItem(
    val code: String,
    val title: String,
    val status: InitStepStatus,
    val detail: String
)

/**
 * Staged Android Permission Dashboard items.
 */
data class PermissionStatusItem(
    val key: String,
    val title: String,
    val statusLabel: String,
    val isGrantedOrEnabled: Boolean,
    val explanation: String,
    val affectedFunctionality: String,
    val canRequestRuntime: Boolean,
    val requiresSystemSettings: Boolean = false,
    val runtimePermissions: List<String> = emptyList()
)

data class PermissionDashboardState(
    val items: List<PermissionStatusItem> = emptyList(),
    val hasCriticalMissing: Boolean = false,
    val allCoreGranted: Boolean = false
)

/**
 * GNSS Satellite Constellation observation.
 */
data class GnssSatelliteItem(
    val svid: Int,
    val constellation: String, // GPS, GALILEO, GLONASS, BEIDOU, QZSS, SBAS, IRNSS, UNKNOWN
    val cn0DbHz: Float?,
    val elevationDeg: Float?,
    val azimuthDeg: Float?,
    val usedInFix: Boolean,
    val hasAlmanac: Boolean,
    val hasEphemeris: Boolean
)

data class GnssEvidence(
    val status: EvidenceStatus = EvidenceStatus.UNAVAILABLE,
    val isGnssEnabled: Boolean = false,
    val isHardwarePresent: Boolean = true,
    val satellitesInView: Int = 0,
    val satellitesUsedInFix: Int = 0,
    val firstFixMillis: Long? = null,
    val averageCn0DbHz: Float? = null,
    val satellites: List<GnssSatelliteItem> = emptyList(),
    val constellationCounts: Map<String, Int> = emptyMap(),
    val source: String = "Android LocationManager/GnssStatus",
    val provenance: String = "not_started",
    val capturedAt: String = ""
)

/**
 * OpenCellID / Cell Tower database confidence classification.
 */
enum class TowerLocationConfidence {
    VERIFIED_DATABASE_LOCATION,
    DATABASE_LOCATION_LIMITED_CONFIDENCE,
    ESTIMATED_LOCATION,
    UNKNOWN_LOCATION
}

enum class MapStyleMode(val label: String) {
    PHOSPHOR_DARK("Dark Matrix"),
    OPEN_STREET("Street OSM"),
    SATELLITE("Satellite")
}

data class OpenCellIdConfig(
    val apiKeyConfigured: Boolean = false,
    val primaryKeyConfigured: Boolean = false,
    val secondaryKeyConfigured: Boolean = false,
    val activeTokenTier: String = "NONE",
    val primaryCooldownRemainingSec: Long = 0L,
    val secondaryCooldownRemainingSec: Long = 0L,
    val lastFailoverTimestamp: Long? = null,
    val failoverCount: Int = 0,
    val externalLookupConsentEnabled: Boolean = false,
    val lastSyncStatus: String = "OPT_IN_DISABLED",
    val cachedTowerCount: Int = 0,
    val preferredKeyTier: String = "AUTO",
    val attribution: String = "Cell data © OpenCelliD (CC BY-SA 4.0) · Base map © OpenStreetMap contributors"
)

/**
 * Evidence-first Security Intelligence & Rogue-Cell / Mobile Threat Protection models.
 */
enum class SecurityClassification {
    NORMAL,
    INFORMATIONAL,
    UNUSUAL,
    SUSPICIOUS,
    CRITICAL,
    UNVERIFIED
}

enum class SecuritySeverity {
    INFO,
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

data class SecurityEvent(
    val id: String,
    val timestamp: String,
    val source: String,
    val technicalEvidence: String,
    val severity: SecuritySeverity,
    val classification: SecurityClassification,
    val confidence: String,
    val title: String,
    val explanation: String,
    val recommendedAction: String,
    val category: String, // CELLULAR, ROGUE_CELL, WIFI, BLUETOOTH, DEVICE, LINK
    val targetScreen: String = "THREAT_CENTER"
)

data class AppPermissionAuditItem(
    val packageName: String,
    val appLabel: String,
    val requestedSensitivePermissions: List<String>
)

data class DeviceSecuritySnapshot(
    val androidVersion: String,
    val apiLevel: Int,
    val securityPatchLevel: String,
    val isDeveloperOptionsEnabled: Boolean?,
    val canInstallUnknownPackages: Boolean?,
    val hardwareBackedKeystoreAvailable: Boolean,
    val sensitiveAppsAudit: List<AppPermissionAuditItem> = emptyList(),
    val capturedAt: String = ""
)

data class LinkInspectionResult(
    val url: String,
    val classification: SecurityClassification,
    val warnings: List<String>,
    val finalScheme: String?,
    val host: String?,
    val inspectedAt: String
)

/**
 * Real-time Security Notification categories & preferences.
 */
enum class NotificationCategory(val channelId: String, val title: String) {
    CRITICAL_SECURITY("sentinel_critical_security", "Critical Security"),
    NETWORK_ANOMALIES("sentinel_network_anomalies", "Network Anomalies"),
    CELLULAR_CHANGES("sentinel_cellular_changes", "Cellular Changes"),
    DEVICE_SECURITY("sentinel_device_security", "Device Security"),
    SYSTEM_STATUS("sentinel_system_status", "System Status")
}

data class NotificationPreferences(
    val enabledCategories: Set<NotificationCategory> = NotificationCategory.entries.toSet(),
    val minimumSeverity: SecuritySeverity = SecuritySeverity.LOW,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val signalThresholdDbm: Int = -105
)

/**
 * Modular WireGuard + Secondary OpenVPN architectural state.
 */
enum class VpnProtocol(val displayName: String) {
    WIREGUARD("WireGuard (Official Tunnel)"),
    OPENVPN("OpenVPN (VPN Gate Directory)")
}

enum class VpnConnectionStatus {
    DISCONNECTED,
    AUTHORIZATION_REQUIRED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class WireGuardConfigSummary(
    val tunnelName: String = "sentinel-wg0",
    val interfaceAddresses: List<String> = emptyList(),
    val dnsServers: List<String> = emptyList(),
    val mtu: Int? = null,
    val endpoint: String? = null,
    val allowedIps: List<String> = emptyList(),
    val hasPreSharedKey: Boolean = false,
    val isConfigured: Boolean = false,
    val isTemplate: Boolean = false
)

data class FreeOpenVpnServer(
    val hostName: String,
    val ip: String,
    val countryLong: String,
    val countryShort: String,
    val pingMs: Int?,
    val speedMbps: Double,
    val sessions: Int,
    val remoteEndpoint: String?,
    val protocol: String?,
    val dnsOptions: List<String>,
    val ovpnConfig: String
)

enum class IocCategory(val displayName: String, val description: String) {
    SPYWARE_C2("Spyware C2", "Command & Control servers associated with spyware and surveillanceware"),
    MALWARE("Malware", "Malicious domains and payload delivery vectors"),
    TRACKERS("Trackers", "Advertising, telemetry, and tracking networks")
}

data class DnsBlockerConfig(
    val spywareC2Enabled: Boolean = true,
    val malwareEnabled: Boolean = true,
    val trackersEnabled: Boolean = true,
    val includeUnverified: Boolean = false
)

enum class CryptographicHandshakeStatus(val displayName: String) {
    NOT_ATTEMPTED("Not Attempted"),
    INITIATING("Handshake Initiating"),
    ESTABLISHED("Handshake Verified (Active)"),
    STALE("Handshake Stale (>180s)"),
    UNRESPONSIVE("Handshake Unresponsive")
}

data class WireGuardPeerHandshakeStatus(
    val publicKeyBase64: String,
    val endpoint: String? = null,
    val lastHandshakeEpochMs: Long = 0L,
    val elapsedSinceHandshakeSec: Long? = null,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val status: CryptographicHandshakeStatus = CryptographicHandshakeStatus.NOT_ATTEMPTED
)

data class CryptographicHandshakeEvidence(
    val status: CryptographicHandshakeStatus = CryptographicHandshakeStatus.NOT_ATTEMPTED,
    val lastHandshakeEpochMs: Long? = null,
    val elapsedSinceHandshakeSec: Long? = null,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val peerCount: Int = 0,
    val peerEndpoints: List<String> = emptyList(),
    val peers: List<WireGuardPeerHandshakeStatus> = emptyList(),
    val isCryptographicallyVerified: Boolean = false
)

data class VpnTunnelState(
    val protocol: VpnProtocol = VpnProtocol.WIREGUARD,
    val connectionStatus: VpnConnectionStatus = VpnConnectionStatus.DISCONNECTED,
    val isSystemPermissionGranted: Boolean = false,
    val configSummary: WireGuardConfigSummary = WireGuardConfigSummary(),
    val isProvisioningWireGuard: Boolean = false,
    val freeOpenVpnServers: List<FreeOpenVpnServer> = emptyList(),
    val selectedOpenVpnServerIp: String? = null,
    val isLoadingOpenVpnDirectory: Boolean = false,
    val openVpnDirectoryError: String? = null,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val lastHandshakeEpochMs: Long? = null,
    val handshakeStatus: CryptographicHandshakeStatus = CryptographicHandshakeStatus.NOT_ATTEMPTED,
    val handshakeEvidence: CryptographicHandshakeEvidence = CryptographicHandshakeEvidence(),
    val activeDnsServers: List<String> = emptyList(),
    val ipLeakCheckResult: String? = null,
    val errorMessage: String? = null,
    val dnsBlockerConfig: DnsBlockerConfig = DnsBlockerConfig(),
    val openVpnAvailabilityNote: String = "VPN Gate public OpenVPN profiles can be fetched, parsed, and exported to an external OpenVPN client below. In-app OpenVPN packet tunneling requires native C++/SWIG GPLv2 binaries (unavailable without NDK); use WireGuard for native zero-import in-app handshake & DNS."
)

