package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.*
import com.example.telemetry.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MapLayerSettings(
    val showServingCell: Boolean = true,
    val showNeighbors: Boolean = true,
    val showGpsAccuracyRing: Boolean = true,
    val showRangeRings: Boolean = true
)

data class RadarObservation(
    val id: String,
    val label: String,
    val category: String, // CELLULAR, WIFI, BLE
    val signalDbm: Int,
    val angleDegrees: Float,
    val distanceNormalized: Float, // 0.0 (near) to 1.0 (far)
    val details: String,
    val timestamp: String,
    val rawPayload: Any
)

class SentinelViewModel(application: Application) : AndroidViewModel(application) {

    private val cellularCollector = CellularCollector(application)
    private val locationCollector = LocationCollector(application)
    private val wifiCollector = WifiCollector(application)
    private val bleCollector = BleCollector(application)
    private val networkCollector = NetworkCollector(application)
    private val speedTestEngine = SpeedTestEngine()
    private val threatEngine = ThreatEngine()
    private val cellTowerResolver = CellTowerResolver()

    private val _systemState = MutableStateFlow(createInitialState())
    val systemState: StateFlow<SentinelSystemState> = _systemState.asStateFlow()

    private val _selectedCell = MutableStateFlow<CellEvidence?>(null)
    val selectedCell: StateFlow<CellEvidence?> = _selectedCell.asStateFlow()

    private val _selectedRadarObservation = MutableStateFlow<RadarObservation?>(null)
    val selectedRadarObservation: StateFlow<RadarObservation?> = _selectedRadarObservation.asStateFlow()

    private val _radarFilter = MutableStateFlow("ALL") // ALL, CELLULAR, WIFI, BLE
    val radarFilter: StateFlow<String> = _radarFilter.asStateFlow()

    private val _mapLayers = MutableStateFlow(MapLayerSettings())
    val mapLayers: StateFlow<MapLayerSettings> = _mapLayers.asStateFlow()

    private var autoRefreshJob: Job? = null

    init {
        refreshAllTelemetry()
        startAutoRefresh()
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
            lastTelemetryUpdate = captured
        )
    }

    fun refreshAllTelemetry() {
        viewModelScope.launch {
            _systemState.update { it.copy(isRefreshing = true) }

            val cellularSnapshot = cellularCollector.collect()
            val gpsEvidence = locationCollector.collect()
            val wifiEvidence = wifiCollector.collect()
            val bleEvidence = bleCollector.collect()
            val netAudit = networkCollector.collect()

            // Resolve coordinates for serving cell if not already enriched
            val enrichedCells = cellularSnapshot.cells.map { cell ->
                if (cell.coordinates == null && cell.mcc != null && cell.cellId != null) {
                    val coords = cellTowerResolver.resolveCoordinates(cell)
                    cell.copy(coordinates = coords)
                } else cell
            }
            val finalCellular = cellularSnapshot.copy(cells = enrichedCells)

            val threats = threatEngine.analyze(
                cellular = finalCellular,
                wifi = wifiEvidence,
                network = netAudit.network,
                vpn = netAudit.vpn
            )

            val nowTimestamp = formatUtcTimestamp(System.currentTimeMillis())
            _systemState.update { current ->
                current.copy(
                    cellular = finalCellular,
                    gps = gpsEvidence,
                    wifi = wifiEvidence,
                    ble = bleEvidence,
                    network = netAudit.network,
                    vpn = netAudit.vpn,
                    threats = threats,
                    isRefreshing = false,
                    lastTelemetryUpdate = nowTimestamp
                )
            }

            // Update selected cell if active
            if (_selectedCell.value != null) {
                _selectedCell.value = finalCellular.cells.find { it.cellId == _selectedCell.value?.cellId }
            }
        }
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

    fun selectCell(cell: CellEvidence?) {
        _selectedCell.value = cell
    }

    fun selectRadarObservation(obs: RadarObservation?) {
        _selectedRadarObservation.value = obs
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

    override fun onCleared() {
        super.onCleared()
        autoRefreshJob?.cancel()
        bleCollector.stopScan()
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }
}
