package com.example.model

/**
 * Standard evidence status values representing observation quality and freshness.
 */
enum class EvidenceStatus {
    ACTIVE,
    STALE,
    ACTIVE_UNVERIFIED,
    UNAVAILABLE,
    ERROR
}

/**
 * Common metadata interface for every evidence-backed telemetry item.
 */
interface EvidenceRecord {
    val source: String
    val capturedAt: String
    val status: EvidenceStatus
    val provenance: String
    val freshnessMs: Long?
}

/**
 * Cellular SIM / Subscription evidence.
 */
data class SubscriptionEvidence(
    val subscriptionId: Int,
    val simSlotIndex: Int,
    val carrierName: String?,
    val displayName: String?,
    val countryIso: String?,
    val isNetworkRoaming: Boolean = false
)

/**
 * Geographic coordinates for a cell tower with explicit provenance.
 */
data class CellCoordinates(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float? = null,
    val provenance: String = "externally_resolved",
    val source: String = "OpenCellID/CellRegistry"
)

/**
 * Observed cell information extracted from native Android TelephonyManager.
 * No synthetic cells or random values.
 */
data class CellEvidence(
    val technology: String, // LTE, NR, WCDMA, GSM, TD-SCDMA, CDMA, UNKNOWN
    val registered: Boolean, // Serving cell vs Neighboring cell
    val mcc: String?,
    val mnc: String?,
    val cellId: Long?, // CI or NCI
    val areaCode: Int?, // TAC or LAC
    val pci: Int?, // Physical Cell ID / PSC / BSIC
    val signalDbm: Int?,
    val signalLevel: Int?, // 0 to 4
    val rsrp: Int? = null,
    val rsrq: Int? = null,
    val sinr: Int? = null,
    val rssi: Int? = null,
    val channelNumber: Int? = null, // EARFCN or NRARFCN
    val bandwidthKhz: Int? = null,
    val timestampElapsedRealtimeMs: Long? = null,
    val coordinates: CellCoordinates? = null
)

/**
 * Overall cellular snapshot for the device.
 */
data class CellularSnapshot(
    override val source: String = "Android TelephonyManager/SubscriptionManager",
    override val capturedAt: String,
    override val status: EvidenceStatus,
    override val provenance: String,
    override val freshnessMs: Long?,
    val subscriptions: List<SubscriptionEvidence> = emptyList(),
    val cells: List<CellEvidence> = emptyList()
) : EvidenceRecord {
    val servingCell: CellEvidence? get() = cells.firstOrNull { it.registered }
    val neighborCells: List<CellEvidence> get() = cells.filter { !it.registered }
}

/**
 * GPS / GNSS Location evidence.
 */
data class GpsEvidence(
    override val source: String = "Android LocationManager/FusedLocation",
    override val capturedAt: String,
    override val status: EvidenceStatus,
    override val provenance: String,
    override val freshnessMs: Long?,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val speedMps: Float? = null,
    val bearingDeg: Float? = null,
    val provider: String? = null,
    val satellitesCount: Int? = null
) : EvidenceRecord

/**
 * Nearby Wi-Fi scan observation.
 */
data class WifiScanItem(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val frequencyMhz: Int,
    val capabilities: String
)

/**
 * Wi-Fi Telemetry snapshot.
 */
data class WifiEvidence(
    override val source: String = "Android WifiManager",
    override val capturedAt: String,
    override val status: EvidenceStatus,
    override val provenance: String,
    override val freshnessMs: Long?,
    val connectedSsid: String? = null,
    val bssid: String? = null,
    val rssi: Int? = null,
    val frequencyMhz: Int? = null,
    val linkSpeedMbps: Int? = null,
    val ipAddress: String? = null,
    val channel: Int? = null,
    val security: String? = null,
    val nearbyScans: List<WifiScanItem> = emptyList()
) : EvidenceRecord

/**
 * Discovered Bluetooth / BLE device item.
 */
data class BleDeviceItem(
    val name: String?,
    val address: String,
    val rssi: Int,
    val bondState: String,
    val type: String,
    val timestampMs: Long
)

/**
 * Bluetooth / BLE snapshot.
 */
data class BleEvidence(
    override val source: String = "Android BluetoothLeScanner",
    override val capturedAt: String,
    override val status: EvidenceStatus,
    override val provenance: String,
    override val freshnessMs: Long?,
    val isBluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val devices: List<BleDeviceItem> = emptyList()
) : EvidenceRecord

/**
 * Network connectivity and active transports snapshot.
 */
data class NetworkEvidence(
    override val source: String = "Android ConnectivityManager",
    override val capturedAt: String,
    override val status: EvidenceStatus,
    override val provenance: String,
    override val freshnessMs: Long?,
    val isConnected: Boolean = false,
    val isMetered: Boolean = false,
    val activeTransports: List<String> = emptyList(), // CELLULAR, WIFI, ETHERNET, VPN
    val downstreamKbps: Int? = null,
    val upstreamKbps: Int? = null,
    val dnsServers: List<String> = emptyList(),
    val interfaceNames: List<String> = emptyList(),
    val probeStatus: String = "NOT_RUN",
    val probeLatencyMs: Long? = null,
    val probeTarget: String? = null
) : EvidenceRecord

/**
 * VPN state evidence.
 */
data class VpnEvidence(
    override val source: String = "Android ConnectivityManager/NetworkCapabilities",
    override val capturedAt: String,
    override val status: EvidenceStatus,
    override val provenance: String,
    override val freshnessMs: Long?,
    val isVpnActive: Boolean = false,
    val vpnInterface: String? = null,
    val transportInfo: String? = null,
    val verifiedState: String = "UNVERIFIED"
) : EvidenceRecord

/**
 * Real data transfer speed test snapshot.
 */
data class SpeedTestEvidence(
    val state: String = "IDLE", // IDLE, RUNNING, COMPLETED, FAILED, UNAVAILABLE
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val latencyMs: Long? = null,
    val server: String? = null,
    val error: String? = null,
    val timestamp: String? = null
)

/**
 * Threat detection classifications.
 */
enum class ThreatClassification {
    VERIFIED,
    POTENTIAL_ANOMALY,
    NO_DETECTED_ANOMALY,
    INSUFFICIENT_EVIDENCE,
    UNAVAILABLE
}

/**
 * Anomaly and threat findings with explicit evidence linkage.
 */
data class ThreatFinding(
    val id: String,
    val title: String,
    val classification: ThreatClassification,
    val category: String, // CELLULAR, NETWORK, WIFI, BLUETOOTH, SYSTEM
    val summary: String,
    val evidenceDetails: String,
    val provenance: String,
    val timestamp: String,
    val riskLevel: String // CRITICAL, HIGH, MEDIUM, LOW, INFO
)

/**
 * Unified device state aggregating all evidence domains.
 */
data class SentinelSystemState(
    val cellular: CellularSnapshot,
    val gps: GpsEvidence,
    val wifi: WifiEvidence,
    val ble: BleEvidence,
    val network: NetworkEvidence,
    val vpn: VpnEvidence,
    val speedTest: SpeedTestEvidence = SpeedTestEvidence(),
    val threats: List<ThreatFinding> = emptyList(),
    val isRefreshing: Boolean = false,
    val autoRefreshIntervalSec: Int = 5,
    val lastTelemetryUpdate: String? = null
)
