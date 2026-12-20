package com.uzylabs.sentinelshield.prosec.model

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
    val isNetworkRoaming: Boolean = false,
    val mcc: String? = null,
    val mnc: String? = null,
    val isEmbedded: Boolean = false,
    val provenance: String = "android_subscription_manager"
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
    val hardwareBands: List<Int> = emptyList(),
    val timestampElapsedRealtimeMs: Long? = null,
    val coordinates: CellCoordinates? = null,
    val subscriptionId: Int? = null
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
    val wifiStandard: String? = null,
    val auditFlags: List<String> = emptyList(),
    val nearbyScans: List<WifiScanItem> = emptyList()
) : EvidenceRecord

/**
 * Discovered Bluetooth / BLE device item.
 * Never fabricates RSSI for bonded-only entries; keeps rssi = null when not actively observed.
 */
data class BleDeviceItem(
    val name: String?,
    val address: String,
    val rssi: Int?,
    val bondState: String,
    val type: String,
    val timestampMs: Long,
    val firstSeenMs: Long = timestampMs,
    val isRandomizedAddress: Boolean = false,
    val serviceUuids: List<String> = emptyList(),
    val manufacturerIds: List<Int> = emptyList(),
    val deviceCategory: String = "UNCLASSIFIED",
    val beaconProtocol: String? = null,
    val beaconIdentifier: String? = null,
    val txPowerDbm: Int? = null,
    val signalHistory: List<Pair<Long, Int>> = emptyList()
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
 * Location verification status for radio cell entities.
 * Strictly separates verified external tower locations from unlocated observations.
 */
enum class LocationVerificationStatus {
    VERIFIED_EXTERNAL,
    UNVERIFIED_UNKNOWN
}

/**
 * Single historical RF signal measurement for a cell entity.
 */
data class SignalSample(
    val timestamp: String,
    val elapsedRealtimeMs: Long?,
    val signalDbm: Int?,
    val rsrp: Int?,
    val rsrq: Int?,
    val sinr: Int?
)

/**
 * Unified geospatial and cellular telemetry entity shared by Radar, Map, Dashboard,
 * Intelligence views, and CellTelemetryService.
 */
data class CellEntity(
    val id: String,
    val cellId: Long?,
    val eNodeBId: Long? = null,
    val technology: String,
    val registered: Boolean,
    val mcc: String?,
    val mnc: String?,
    val areaCode: Int?,
    val pci: Int?,
    val channelNumber: Int? = null,
    val bandwidthKhz: Int? = null,
    val signalDbm: Int? = null,
    val signalLevel: Int? = null,
    val rsrp: Int? = null,
    val rsrq: Int? = null,
    val sinr: Int? = null,
    val rssi: Int? = null,
    val coordinates: CellCoordinates? = null,
    val locationVerificationStatus: LocationVerificationStatus = LocationVerificationStatus.UNVERIFIED_UNKNOWN,
    val lastObservationTimestamp: String,
    val elapsedRealtimeMs: Long? = null,
    val freshnessMs: Long? = null,
    val provenance: String,
    val dataSource: String = "Android TelephonyManager",
    val confidenceLabel: String = "OBSERVED_UNLOCATED",
    val signalHistory: List<SignalSample> = emptyList(),
    val subscriptionId: Int? = null,
    val isCipheringEncrypted: Boolean = true,
    val cipheringAlgorithm: String? = null
) {
    fun toCellEvidence(): CellEvidence = CellEvidence(
        technology = technology,
        registered = registered,
        mcc = mcc,
        mnc = mnc,
        cellId = cellId,
        areaCode = areaCode,
        pci = pci,
        signalDbm = signalDbm,
        signalLevel = signalLevel,
        rsrp = rsrp,
        rsrq = rsrq,
        sinr = sinr,
        rssi = rssi,
        channelNumber = channelNumber,
        bandwidthKhz = bandwidthKhz,
        timestampElapsedRealtimeMs = elapsedRealtimeMs,
        coordinates = coordinates,
        subscriptionId = subscriptionId
    )
}

/**
 * Smart GPS / Sensor Compass heading evidence.
 */
data class CompassEvidence(
    val azimuthDegrees: Float? = null,
    val source: String = "Android SensorManager",
    val status: EvidenceStatus = EvidenceStatus.UNAVAILABLE,
    val provenance: String = "sensor_not_started",
    val isHardwareSensorAvailable: Boolean = false
)

/**
 * Real device battery status from Android BatteryManager.
 */
data class BatteryEvidence(
    val levelPercent: Int? = null,
    val isCharging: Boolean = false,
    val isPowerSaveMode: Boolean = false,
    val status: EvidenceStatus = EvidenceStatus.UNAVAILABLE
)

/**
 * Real-time signal metric extracted from TelephonyManager SignalStrength callbacks (LTE, 5G NR, WCDMA).
 */
data class CellSignalMetric(
    val technology: String,
    val dbm: Int?,
    val level: Int,
    val rsrp: Int? = null,
    val rsrq: Int? = null,
    val sinr: Int? = null
)

/**
 * Real-time cellular network service state & display info from TelephonyManager.
 */
data class CellularRadioState(
    val serviceStateLabel: String = "UNKNOWN",
    val isRoaming: Boolean = false,
    val operatorAlpha: String? = null,
    val overrideNetworkType: String = "NONE",
    val liveSignalMetrics: List<CellSignalMetric> = emptyList(),
    val updatedAt: String? = null
)

/**
 * Runtime state of CellTelemetryService and background WorkManager collector.
 */
data class TelemetryServiceState(
    val isForegroundRunning: Boolean = false,
    val lastCallbackAt: String? = null,
    val callbackCount: Long = 0L,
    val batteryMode: String = "ADAPTIVE_EVENT_DRIVEN",
    val workManagerScheduled: Boolean = false,
    val activeTechnologies: List<String> = emptyList(),
    val lastBroadcastTimestamp: String? = null,
    val radioState: String? = null,
    val overrideNetworkType: String? = null
)

/**
 * Real-time multi-domain RF signal observation captured from native Android collectors.
 * Null values indicate an unavailable or disconnected radio interface.
 */
data class SignalTelemetrySample(
    val timestampMs: Long,
    val capturedAt: String,
    val cellularDbm: Int? = null,
    val wifiRssi: Int? = null,
    val blePeakRssi: Int? = null,
    val technology: String = "UNAVAILABLE"
)

/**
 * Observed RF frequency band summary aggregated from real Cellular, Wi-Fi, or BLE telemetry.
 */
data class RfFrequencyBandSummary(
    val bandId: String,
    val domain: String, // CELLULAR, WIFI, BLE
    val bandName: String,
    val frequencyLabel: String,
    val technology: String,
    val channelNumber: Int? = null,
    val bandwidthKhz: Int? = null,
    val detectedCount: Int = 0, // Distinct towers for cellular; APs/devices for Wi-Fi/BLE
    val peakSignalDbm: Int? = null,
    val hasServingCell: Boolean = false
)

/**
 * Output of RfBandScannerService / RfBandSpectrumAnalyzer leveraging existing telemetry collectors.
 */
data class RfBandScanSummary(
    val status: EvidenceStatus = EvidenceStatus.UNAVAILABLE,
    val isScanning: Boolean = false,
    val detectedTowerCount: Int = 0,
    val totalObservedCells: Int = 0,
    val cumulativeObservedTowers: Int = 0,
    val servingBandLabel: String? = null,
    val activeBandCount: Int = 0,
    val bands: List<RfFrequencyBandSummary> = emptyList(),
    val lastScanAt: String? = null,
    val scanCount: Long = 0L,
    val source: String = "RfBandScannerService",
    val provenance: String = "not_scanned",
    val diagnosticNote: String? = null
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
    val lastTelemetryUpdate: String? = null,
    val cellEntities: List<CellEntity> = emptyList(),
    val compass: CompassEvidence = CompassEvidence(),
    val battery: BatteryEvidence = BatteryEvidence(),
    val serviceState: TelemetryServiceState = TelemetryServiceState(),
    val signalTimeline: List<SignalTelemetrySample> = emptyList(),
    val rfBandScan: RfBandScanSummary = RfBandScanSummary()
)
