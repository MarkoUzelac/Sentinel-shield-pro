package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.*
import com.example.telemetry.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MapLayerSettings(
    val showServingCell: Boolean = true,
    val showNeighbors: Boolean = true,
    val showNr5g: Boolean = true,
    val showLte4g: Boolean = true,
    val showLegacy2g3g: Boolean = true,
    val showGpsAccuracyRing: Boolean = true,
    val showRangeRings: Boolean = true,
    val showCompassHeading: Boolean = true
)

data class RadarObservation(
    val id: String,
    val cellEntityId: String? = null,
    val label: String,
    val category: String, // CELLULAR, WIFI, BLE
    val technology: String = "UNKNOWN",
    val signalDbm: Int,
    val angleDegrees: Float,
    val distanceNormalized: Float, // 0.0 (near) to 1.0 (far)
    val isLocationVerified: Boolean = false,
    val distanceMeters: Double? = null,
    val details: String,
    val timestamp: String,
    val rawPayload: Any
)

class SentinelViewModel(application: Application) : AndroidViewModel(application) {

    private val sharedRepo = SentinelTelemetryRepository.getInstance(application)
    private val compassCollector = CompassSensorCollector(application, sharedRepo)

    private val cellularCollector = CellularCollector(application)
    private val locationCollector = LocationCollector(application)
    private val wifiCollector = WifiCollector(application)
    private val bleCollector = BleCollector(application)
    private val networkCollector = NetworkCollector(application)
    private val speedTestEngine = SpeedTestEngine()
    private val threatEngine = ThreatEngine()

    private val _systemState = MutableStateFlow(createInitialState())
    val systemState: StateFlow<SentinelSystemState> = _systemState.asStateFlow()

    val selectedCellId: StateFlow<String?> = sharedRepo.selectedCellId

    val persistedRecordCount: StateFlow<Int> = sharedRepo.persistedRecordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val selectedCellEntity: StateFlow<CellEntity?> = combine(
        sharedRepo.cellEntities,
        sharedRepo.selectedCellId
    ) { entities, id ->
        if (id == null) null else entities.find { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val selectedCell: StateFlow<CellEvidence?> = selectedCellEntity
        .map { it?.toCellEvidence() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _selectedRadarObservation = MutableStateFlow<RadarObservation?>(null)
    val selectedRadarObservation: StateFlow<RadarObservation?> = _selectedRadarObservation.asStateFlow()

    private val _radarFilter = MutableStateFlow("ALL") // ALL, CELLULAR, WIFI, BLE
    val radarFilter: StateFlow<String> = _radarFilter.asStateFlow()

    private val _mapLayers = MutableStateFlow(MapLayerSettings())
    val mapLayers: StateFlow<MapLayerSettings> = _mapLayers.asStateFlow()

    private var autoRefreshJob: Job? = null

    init {
        observeSharedRepository()
        refreshAllTelemetry()
        startAutoRefresh()
    }

    private fun observeSharedRepository() {
        viewModelScope.launch {
            combine(
                sharedRepo.cellularSnapshot,
                sharedRepo.cellEntities,
                sharedRepo.compassEvidence,
                sharedRepo.serviceState
            ) { snapshot, entities, compass, serviceState ->
                Tuple4(snapshot, entities, compass, serviceState)
            }.collect { (snapshot, entities, compass, serviceState) ->
                val battery = readBatteryEvidence()
                _systemState.update { current ->
                    val threats = threatEngine.analyze(
                        cellular = snapshot,
                        wifi = current.wifi,
                        network = current.network,
                        vpn = current.vpn
                    )
                    current.copy(
                        cellular = snapshot,
                        cellEntities = entities,
                        compass = compass,
                        battery = battery,
                        serviceState = serviceState,
                        threats = threats,
                        lastTelemetryUpdate = snapshot.capturedAt
                    )
                }
            }
        }
    }

    private fun createInitialState(): SentinelSystemState {
        val captured = formatUtcTimestamp(System.currentTimeMillis())
        return SentinelSystemState(
            cellular = CellularSnapshot(
                capturedAt = captured,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "initializing",
                freshnessMs = null
            ),
            gps = GpsEvidence(
                capturedAt = captured,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "initializing",
                freshnessMs = null
            ),
            wifi = WifiEvidence(
                capturedAt = captured,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "initializing",
                freshnessMs = null
            ),
            ble = BleEvidence(
                capturedAt = captured,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "initializing",
                freshnessMs = null
            ),
            network = NetworkEvidence(
                capturedAt = captured,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "initializing",
                freshnessMs = null
            ),
            vpn = VpnEvidence(
                capturedAt = captured,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "initializing",
                freshnessMs = null
            ),
            speedTest = SpeedTestEvidence(),
            threats = emptyList(),
            lastTelemetryUpdate = captured,
            battery = readBatteryEvidence()
        )
    }

    fun refreshAllTelemetry() {
        viewModelScope.launch {
            _systemState.update { it.copy(isRefreshing = true) }

            val cellularSnapshot = cellularCollector.collect()
            sharedRepo.ingestCellSnapshot(cellularSnapshot, fromServiceCallback = false)

            val gpsEvidence = locationCollector.collect()
            val wifiEvidence = wifiCollector.collect()
            val bleEvidence = bleCollector.collect()
            val netAudit = networkCollector.collect()
            val battery = readBatteryEvidence()

            val latestCellular = sharedRepo.cellularSnapshot.value
            val threats = threatEngine.analyze(
                cellular = latestCellular,
                wifi = wifiEvidence,
                network = netAudit.network,
                vpn = netAudit.vpn
            )

            val nowTimestamp = formatUtcTimestamp(System.currentTimeMillis())
            _systemState.update { current ->
                current.copy(
                    cellular = latestCellular,
                    cellEntities = sharedRepo.cellEntities.value,
                    gps = gpsEvidence,
                    wifi = wifiEvidence,
                    ble = bleEvidence,
                    network = netAudit.network,
                    vpn = netAudit.vpn,
                    battery = battery,
                    compass = sharedRepo.compassEvidence.value,
                    serviceState = sharedRepo.serviceState.value,
                    threats = threats,
                    isRefreshing = false,
                    lastTelemetryUpdate = nowTimestamp
                )
            }
        }
    }

    fun startTelemetryService() {
        CellTelemetryService.start(getApplication())
    }

    fun stopTelemetryService() {
        CellTelemetryService.stop(getApplication())
    }

    fun clearPersistedHistory() {
        viewModelScope.launch {
            sharedRepo.clearPersistedHistory()
        }
    }

    fun setBackgroundWorkerEnabled(enabled: Boolean) {
        if (enabled) {
            CellTelemetryService.scheduleBackgroundWorker(getApplication())
        } else {
            CellTelemetryService.cancelBackgroundWorker(getApplication())
        }
        sharedRepo.updateServiceRunning(
            isRunning = sharedRepo.serviceState.value.isForegroundRunning,
            workManagerScheduled = enabled
        )
    }

    fun startCompass() {
        compassCollector.start()
    }

    fun stopCompass() {
        compassCollector.stop()
    }

    fun runConnectivityProbe() {
        viewModelScope.launch {
            val probeResult = networkCollector.executeProbe()
            _systemState.update { current ->
                val updatedNetwork = current.network.copy(
                    probeStatus = if (probeResult.success) "PROBE_SUCCESS" else "PROBE_FAILED",
                    probeLatencyMs = probeResult.latencyMs,
                    probeTarget = probeResult.target
                )
                current.copy(network = updatedNetwork)
            }
        }
    }

    fun runSpeedTest() {
        viewModelScope.launch {
            _systemState.update { it.copy(speedTest = SpeedTestEvidence(state = "RUNNING")) }
            val result = speedTestEngine.runSpeedTest()
            _systemState.update { it.copy(speedTest = result) }
        }
    }

    fun selectCellEntity(cellId: String?) {
        sharedRepo.selectCellById(cellId)
        if (cellId == null && _selectedRadarObservation.value?.cellEntityId != null) {
            _selectedRadarObservation.value = null
        }
    }

    fun selectCell(cell: CellEvidence?) {
        if (cell == null) {
            sharedRepo.selectCellById(null)
            return
        }
        val match = sharedRepo.cellEntities.value.find {
            it.cellId == cell.cellId && it.technology == cell.technology && it.pci == cell.pci
        } ?: sharedRepo.cellEntities.value.find { it.cellId == cell.cellId }
        sharedRepo.selectCellById(match?.id)
    }

    fun selectRadarObservation(obs: RadarObservation?) {
        _selectedRadarObservation.value = obs
        if (obs?.cellEntityId != null) {
            sharedRepo.selectCellById(obs.cellEntityId)
        } else if (obs == null) {
            sharedRepo.selectCellById(null)
        }
    }

    fun setRadarFilter(filter: String) {
        _radarFilter.value = filter
    }

    fun toggleMapLayer(layer: (MapLayerSettings) -> MapLayerSettings) {
        _mapLayers.update(layer)
    }

    fun setRefreshInterval(seconds: Int) {
        _systemState.update { it.copy(autoRefreshIntervalSec = seconds) }
        startAutoRefresh()
    }

    private fun startAutoRefresh() {
        autoRefreshJob?.cancel()
        val intervalSec = _systemState.value.autoRefreshIntervalSec
        if (intervalSec <= 0) return

        autoRefreshJob = viewModelScope.launch {
            while (true) {
                delay(intervalSec * 1000L)
                refreshAllTelemetry()
            }
        }
    }

    private fun readBatteryEvidence(): BatteryEvidence {
        val ctx = getApplication<Application>()
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIntent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val levelFromIntent = batteryIntent?.let { intent ->
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) (level * 100) / scale else null
        }
        val propLevel = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        val pct = levelFromIntent ?: propLevel

        val statusExtra = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = bm?.isCharging == true ||
            statusExtra == BatteryManager.BATTERY_STATUS_CHARGING ||
            statusExtra == BatteryManager.BATTERY_STATUS_FULL

        val isPowerSave = pm?.isPowerSaveMode == true

        return BatteryEvidence(
            levelPercent = pct,
            isCharging = isCharging,
            isPowerSaveMode = isPowerSave,
            status = if (pct != null) EvidenceStatus.ACTIVE else EvidenceStatus.UNAVAILABLE
        )
    }

    override fun onCleared() {
        super.onCleared()
        autoRefreshJob?.cancel()
        compassCollector.stop()
        bleCollector.stopScan()
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
