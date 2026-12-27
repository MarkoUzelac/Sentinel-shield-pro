package com.uzylabs.sentinelshield.prosec.telemetry

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.uzylabs.sentinelshield.prosec.data.local.CellEntity as RoomCellEntity
import com.uzylabs.sentinelshield.prosec.data.local.CellHistoryRepository
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared thread-safe reactive repository bridging CellTelemetryService,
 * CellTelemetryWorker, CompassSensorCollector, SentinelViewModel, Radar, and Map.
 *
 * Guarantees single source of truth for unified CellEntity state, signal history,
 * coordinate resolution caching, and live Radar <-> Map selection synchronization.
 */
class SentinelTelemetryRepository private constructor(private val appContext: Context) {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database: SentinelDatabase by lazy { SentinelDatabase.getInstance(appContext) }
    val cellTowerRepository: com.uzylabs.sentinelshield.prosec.repositories.CellTowerRepository by lazy {
        com.uzylabs.sentinelshield.prosec.repositories.CellTowerRepository(
            context = appContext,
            cachedTowerDao = database.cachedCellTowerDao(),
            evidenceLogDao = database.evidenceLogDao(),
            resolver = CellTowerResolver()
        )
    }
    private val cellHistoryRepository: CellHistoryRepository by lazy {
        CellHistoryRepository(database.cellDao())
    }
    val telephonyBridge: SecureTelephonyBridge by lazy {
        SecureTelephonyBridge.getInstance(appContext)
    }
    val latestTelephonyEnvelope: StateFlow<TelephonyObservationEnvelope?>
        get() = telephonyBridge.latestEnvelope

    // Cache of verified OpenCellID coordinates + negative-lookup cooldowns (never fabricate coordinates)
    private val coordinateCache = ConcurrentHashMap<String, CellCoordinates>()
    private val lookupTimestamps = ConcurrentHashMap<String, Long>()
    private val lookupCooldownMs = 5 * 60_000L
    @Volatile
    private var lastPersistElapsedMs = 0L
    private val persistDebounceMs = 3_000L

    private val _cellularSnapshot = MutableStateFlow(
        CellularSnapshot(
            capturedAt = formatUtcTimestamp(System.currentTimeMillis()),
            status = EvidenceStatus.UNAVAILABLE,
            provenance = "initializing",
            freshnessMs = null
        )
    )
    val cellularSnapshot: StateFlow<CellularSnapshot> = _cellularSnapshot.asStateFlow()

    private val _cellEntities = MutableStateFlow<List<CellEntity>>(emptyList())
    val cellEntities: StateFlow<List<CellEntity>> = _cellEntities.asStateFlow()

    private val _selectedCellId = MutableStateFlow<String?>(null)
    val selectedCellId: StateFlow<String?> = _selectedCellId.asStateFlow()

    private val _compassEvidence = MutableStateFlow(CompassEvidence())
    val compassEvidence: StateFlow<CompassEvidence> = _compassEvidence.asStateFlow()

    private val _serviceState = MutableStateFlow(TelemetryServiceState())
    val serviceState: StateFlow<TelemetryServiceState> = _serviceState.asStateFlow()

    private val _cellularRadioState = MutableStateFlow(CellularRadioState())
    val cellularRadioState: StateFlow<CellularRadioState> = _cellularRadioState.asStateFlow()

    private val _rfBandScanSummary = MutableStateFlow(RfBandScanSummary())
    val rfBandScanSummary: StateFlow<RfBandScanSummary> = _rfBandScanSummary.asStateFlow()

    @Volatile
    private var lastWifiEvidence: WifiEvidence? = null
    @Volatile
    private var lastBleEvidence: BleEvidence? = null

    val persistedRecordCount: Flow<Int>
        get() = cellHistoryRepository.totalRecordedCount

    fun observeRecentPersistedCells(limit: Int = 200): Flow<List<RoomCellEntity>> =
        cellHistoryRepository.observeRecentTelemetry(limit)

    suspend fun clearPersistedHistory() {
        cellHistoryRepository.clearHistory()
    }

    /**
     * Ingests a freshly captured CellularSnapshot from TelephonyCallback,
     * CellTelemetryService, CellTelemetryWorker, or manual ViewModel scan.
     */
    @Synchronized
    fun ingestCellSnapshot(
        snapshot: CellularSnapshot,
        fromServiceCallback: Boolean = false
    ) {
        val (finalSnapshot, mergedEntities) = prepareAndUpdateSnapshotState(snapshot, fromServiceCallback)

        // Persist captured cellular telemetry to Room database on Dispatchers.IO (debounced for battery/flash efficiency)
        val nowElapsed = SystemClock.elapsedRealtime()
        if (mergedEntities.isNotEmpty() && (fromServiceCallback || nowElapsed - lastPersistElapsedMs >= persistDebounceMs)) {
            lastPersistElapsedMs = nowElapsed
            val wallTimeMs = System.currentTimeMillis()
            val source = if (fromServiceCallback) "CellTelemetryService" else "CellularCollector"
            repoScope.launch {
                persistMergedEntitiesToRoom(
                    mergedEntities = mergedEntities,
                    snapshot = finalSnapshot,
                    wallTimeMs = wallTimeMs,
                    source = source
                )
            }
        }

        // Kick off throttled asynchronous coordinate lookups ONLY for cells lacking coordinates
        scheduleCoordinateLookups(mergedEntities)
    }

    /**
     * Synchronously captures state updates, persists observed cellular telemetry to Room,
     * and resolves missing cell tower coordinates via OpenCellID on [Dispatchers.IO].
     * Used by [CellTelemetryWorker] so WorkManager does not report success before I/O completes.
     */
    suspend fun syncCellularSnapshotAndResolve(
        snapshot: CellularSnapshot,
        sourceTag: String = "CellTelemetryWorker"
    ): Int = withContext(Dispatchers.IO) {
        val (finalSnapshot, mergedEntities) = synchronized(this@SentinelTelemetryRepository) {
            prepareAndUpdateSnapshotState(snapshot, fromServiceCallback = false)
        }
        if (mergedEntities.isEmpty()) return@withContext 0

        val wallTimeMs = System.currentTimeMillis()
        lastPersistElapsedMs = SystemClock.elapsedRealtime()
        persistMergedEntitiesToRoom(
            mergedEntities = mergedEntities,
            snapshot = finalSnapshot,
            wallTimeMs = wallTimeMs,
            source = sourceTag
        )

        val now = SystemClock.elapsedRealtime()
        val consentEnabled = cellTowerRepository.isExternalLookupConsentedAsync()
        val candidates = mergedEntities.filter { cell ->
            cell.coordinates == null &&
                cell.mcc != null &&
                cell.mnc != null &&
                cell.areaCode != null &&
                cell.cellId != null
        }
        for (cell in candidates) {
            if (!consentEnabled) {
                val cached = cellTowerRepository.findCachedCoordinates(cell.id)
                if (cached != null) applyResolvedCoordinates(cell.id, cached)
                continue
            }
            val lastAttempt = lookupTimestamps[cell.id] ?: 0L
            if (now - lastAttempt < lookupCooldownMs) continue
            lookupTimestamps[cell.id] = now
            resolveCellAndUpdateFlows(cell)
        }

        mergedEntities.size
    }

    private fun prepareAndUpdateSnapshotState(
        snapshot: CellularSnapshot,
        fromServiceCallback: Boolean
    ): Pair<CellularSnapshot, List<CellEntity>> {
        val enrichedCells = snapshot.cells.mapIndexed { index, cell ->
            val id = GeospatialEngine.buildCellEntityId(cell, index)
            val cached = coordinateCache[id]
            if (cell.coordinates == null && cached != null) {
                cell.copy(coordinates = cached)
            } else {
                cell
            }
        }
        val finalSnapshot = snapshot.copy(cells = enrichedCells)
        val mergedEntities = GeospatialEngine.mergeCellEntities(
            previous = _cellEntities.value,
            snapshot = finalSnapshot,
            coordinateCache = coordinateCache,
            nowElapsedRealtimeMs = SystemClock.elapsedRealtime()
        )

        _cellularSnapshot.value = finalSnapshot
        _cellEntities.value = mergedEntities

        val currentBandSummary = _rfBandScanSummary.value
        _rfBandScanSummary.value = RfBandSpectrumAnalyzer.analyze(
            cellular = finalSnapshot,
            wifi = lastWifiEvidence,
            ble = lastBleEvidence,
            cumulativeEntities = mergedEntities,
            scanCount = currentBandSummary.scanCount,
            isScanning = currentBandSummary.isScanning,
            source = if (fromServiceCallback) "CellTelemetryService + RfBandSpectrumAnalyzer" else currentBandSummary.source,
            diagnosticNote = currentBandSummary.diagnosticNote
        )

        if (fromServiceCallback) {
            val activeTechs = mergedEntities.map { it.technology }.distinct()
            _serviceState.update { state ->
                state.copy(
                    lastCallbackAt = finalSnapshot.capturedAt,
                    callbackCount = state.callbackCount + 1L,
                    activeTechnologies = activeTechs
                )
            }
        }
        return finalSnapshot to mergedEntities
    }

    private suspend fun persistMergedEntitiesToRoom(
        mergedEntities: List<CellEntity>,
        snapshot: CellularSnapshot,
        wallTimeMs: Long,
        source: String
    ) {
        try {
            cellHistoryRepository.recordSnapshot(mergedEntities, timestampMs = wallTimeMs)
            val serving = mergedEntities.firstOrNull { it.registered } ?: mergedEntities.first()
            database.evidenceLogDao().insertLog(
                com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity(
                    domain = "CELLULAR",
                    timestampMs = wallTimeMs,
                    capturedAt = snapshot.capturedAt,
                    source = source,
                    measurement = "${serving.technology} CI=${serving.cellId ?: "?"} ${serving.signalDbm ?: "--"} dBm",
                    confidence = serving.confidenceLabel,
                    verificationStatus = snapshot.status.name,
                    details = "MCC=${serving.mcc ?: "--"} MNC=${serving.mnc ?: "--"} TAC=${serving.areaCode ?: "--"} PCI=${serving.pci ?: "--"} Neighbors=${mergedEntities.count { !it.registered }}"
                )
            )
        } catch (_: Exception) {
        }
    }

    private fun scheduleCoordinateLookups(entities: List<CellEntity>) {
        val now = SystemClock.elapsedRealtime()
        val candidates = entities.filter { cell ->
            cell.coordinates == null &&
                cell.mcc != null &&
                cell.mnc != null &&
                cell.areaCode != null &&
                cell.cellId != null
        }
        if (candidates.isEmpty()) return

        repoScope.launch {
            val consentEnabled = cellTowerRepository.isExternalLookupConsentedAsync()
            for (cell in candidates) {
                if (!consentEnabled) {
                    val cached = cellTowerRepository.findCachedCoordinates(cell.id)
                    if (cached != null) applyResolvedCoordinates(cell.id, cached)
                    continue
                }
                val lastAttempt = lookupTimestamps[cell.id] ?: 0L
                if (now - lastAttempt < lookupCooldownMs) continue
                lookupTimestamps[cell.id] = now
                resolveCellAndUpdateFlows(cell)
            }
        }
    }

    private suspend fun resolveCellAndUpdateFlows(cell: CellEntity) {
        val resolved = cellTowerRepository.resolveAndCache(cell.id, cell.toCellEvidence()) ?: return
        applyResolvedCoordinates(cell.id, resolved)
    }

    private fun applyResolvedCoordinates(cellId: String, resolved: CellCoordinates) {
        if (!GeospatialEngine.isValidCoordinate(resolved.latitude, resolved.longitude)) return
        coordinateCache[cellId] = resolved
        _cellEntities.update { list ->
            list.map { item ->
                if (item.id == cellId) {
                    item.copy(
                        coordinates = resolved,
                        locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
                        confidenceLabel = if (item.registered) "SERVING_LOCATED_VERIFIED" else "NEIGHBOR_LOCATED_VERIFIED"
                    )
                } else item
            }
        }
        _cellularSnapshot.update { snap ->
            val updatedCells = snap.cells.mapIndexed { idx, c ->
                if (GeospatialEngine.buildCellEntityId(c, idx) == cellId) {
                    c.copy(coordinates = resolved)
                } else c
            }
            snap.copy(cells = updatedCells)
        }
    }

    fun selectCellById(cellId: String?) {
        _selectedCellId.value = cellId
    }

    fun updateServiceRunning(
        isRunning: Boolean,
        batteryMode: String? = null,
        workManagerScheduled: Boolean? = null,
        lastBroadcastTimestamp: String? = null
    ) {
        _serviceState.update { current ->
            current.copy(
                isForegroundRunning = isRunning,
                batteryMode = batteryMode ?: current.batteryMode,
                workManagerScheduled = workManagerScheduled ?: current.workManagerScheduled,
                lastBroadcastTimestamp = lastBroadcastTimestamp ?: current.lastBroadcastTimestamp
            )
        }
    }

    fun updateCellularRadioState(
        serviceStateLabel: String? = null,
        isRoaming: Boolean? = null,
        operatorAlpha: String? = null,
        overrideNetworkType: String? = null,
        liveSignalMetrics: List<CellSignalMetric>? = null
    ) {
        val now = formatUtcTimestamp(System.currentTimeMillis())
        _cellularRadioState.update { current ->
            current.copy(
                serviceStateLabel = serviceStateLabel ?: current.serviceStateLabel,
                isRoaming = isRoaming ?: current.isRoaming,
                operatorAlpha = operatorAlpha ?: current.operatorAlpha,
                overrideNetworkType = overrideNetworkType ?: current.overrideNetworkType,
                liveSignalMetrics = liveSignalMetrics ?: current.liveSignalMetrics,
                updatedAt = now
            )
        }
        _serviceState.update { state ->
            state.copy(
                radioState = serviceStateLabel ?: state.radioState,
                overrideNetworkType = overrideNetworkType ?: state.overrideNetworkType
            )
        }
    }

    fun updateCompass(compass: CompassEvidence) {
        _compassEvidence.value = compass
    }

    fun setRfBandScanning(isScanning: Boolean, diagnosticNote: String? = null) {
        _rfBandScanSummary.update { current ->
            current.copy(
                isScanning = isScanning,
                diagnosticNote = diagnosticNote ?: current.diagnosticNote
            )
        }
    }

    fun updateRfBandScanSummary(
        cellular: CellularSnapshot = _cellularSnapshot.value,
        wifi: WifiEvidence? = lastWifiEvidence,
        ble: BleEvidence? = lastBleEvidence,
        isScanning: Boolean = false,
        incrementScanCount: Boolean = false,
        source: String = "RfBandScannerService",
        diagnosticNote: String? = null
    ): RfBandScanSummary {
        if (wifi != null) lastWifiEvidence = wifi
        if (ble != null) lastBleEvidence = ble
        val nextCount = if (incrementScanCount) _rfBandScanSummary.value.scanCount + 1L else _rfBandScanSummary.value.scanCount
        val summary = RfBandSpectrumAnalyzer.analyze(
            cellular = cellular,
            wifi = wifi ?: lastWifiEvidence,
            ble = ble ?: lastBleEvidence,
            cumulativeEntities = _cellEntities.value,
            scanCount = nextCount,
            isScanning = isScanning,
            source = source,
            diagnosticNote = diagnosticNote
        )
        _rfBandScanSummary.value = summary
        return summary
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    companion object {
        @Volatile
        private var INSTANCE: SentinelTelemetryRepository? = null

        fun getInstance(context: Context): SentinelTelemetryRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SentinelTelemetryRepository(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}

/**
 * Lifecycle-aware Smart Compass sensor collector using Android SensorManager.
 * Uses TYPE_ROTATION_VECTOR when present, falling back to Accelerometer + Magnetometer.
 * Reports UNAVAILABLE cleanly if hardware sensors are absent; never fabricates heading.
 */
class CompassSensorCollector(
    private val context: Context,
    private val repository: SentinelTelemetryRepository
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensorLock = Any()

    @Volatile
    private var isRegistered = false

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var gravityValues: FloatArray? = null
    private var geomagneticValues: FloatArray? = null
    private var lastEmitMs = 0L

    fun start() {
        synchronized(sensorLock) {
            if (isRegistered) return
            val sm = sensorManager
            if (sm == null) {
                repository.updateCompass(
                    CompassEvidence(
                        azimuthDegrees = null,
                        source = "Android SensorManager",
                        status = EvidenceStatus.UNAVAILABLE,
                        provenance = "sensor_service_unavailable",
                        isHardwareSensorAvailable = false
                    )
                )
                return
            }

            val rotationSensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            if (rotationSensor != null) {
                val ok = runCatching {
                    sm.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI)
                }.getOrDefault(false)
                if (ok) {
                    isRegistered = true
                    return
                } else {
                    runCatching { sm.unregisterListener(this) }
                    repository.updateCompass(
                        CompassEvidence(
                            azimuthDegrees = null,
                            source = "Android RotationVector Sensor",
                            status = EvidenceStatus.UNAVAILABLE,
                            provenance = "compass_sensor_registration_failed",
                            isHardwareSensorAvailable = false
                        )
                    )
                    return
                }
            }

            val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
            if (accel != null && mag != null) {
                val accelOk = runCatching {
                    sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
                }.getOrDefault(false)
                val magOk = runCatching {
                    sm.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI)
                }.getOrDefault(false)
                if (accelOk && magOk) {
                    isRegistered = true
                    return
                } else {
                    runCatching { sm.unregisterListener(this) }
                    repository.updateCompass(
                        CompassEvidence(
                            azimuthDegrees = null,
                            source = "Android Accel+Mag Compass",
                            status = EvidenceStatus.UNAVAILABLE,
                            provenance = "compass_sensor_registration_failed",
                            isHardwareSensorAvailable = false
                        )
                    )
                    return
                }
            }

            repository.updateCompass(
                CompassEvidence(
                    azimuthDegrees = null,
                    source = "Android SensorManager",
                    status = EvidenceStatus.UNAVAILABLE,
                    provenance = "compass_hardware_sensors_absent",
                    isHardwareSensorAvailable = false
                )
            )
        }
    }

    fun stop() {
        synchronized(sensorLock) {
            if (!isRegistered) return
            runCatching { sensorManager?.unregisterListener(this) }
            isRegistered = false
            gravityValues = null
            geomagneticValues = null
            lastEmitMs = 0L
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val values = event.values ?: return
        if (values.isEmpty() || values.any { !it.isFinite() }) return

        synchronized(sensorLock) {
            if (!isRegistered) return
            val now = SystemClock.elapsedRealtime()
            if (now - lastEmitMs < 120L) return // Smooth ~8 Hz UI update cap to protect battery

            if (event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
                lastEmitMs = now
                repository.updateCompass(
                    CompassEvidence(
                        azimuthDegrees = null,
                        source = "Android SensorManager",
                        status = EvidenceStatus.ACTIVE_UNVERIFIED,
                        provenance = "compass_unreliable_calibration_needed",
                        isHardwareSensorAvailable = true
                    )
                )
                return
            }

            var azimuthDeg: Float? = null
            var sourceLabel = "Android SensorManager"

            when (event.sensor?.type) {
                Sensor.TYPE_ROTATION_VECTOR -> {
                    if (values.size >= 3) {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                        SensorManager.getOrientation(rotationMatrix, orientationAngles)
                        val raw = Math.toDegrees(orientationAngles[0].toDouble())
                        if (raw.isFinite()) {
                            azimuthDeg = (((raw % 360.0) + 360.0) % 360.0).toFloat()
                            sourceLabel = "Android RotationVector Sensor"
                        }
                    }
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    if (values.size >= 3) gravityValues = values.clone()
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    if (values.size >= 3) geomagneticValues = values.clone()
                }
            }

            if (azimuthDeg == null) {
                val g = gravityValues
                val m = geomagneticValues
                if (g != null && m != null && SensorManager.getRotationMatrix(rotationMatrix, null, g, m)) {
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    val raw = Math.toDegrees(orientationAngles[0].toDouble())
                    if (raw.isFinite()) {
                        azimuthDeg = (((raw % 360.0) + 360.0) % 360.0).toFloat()
                        sourceLabel = "Android Accel+Mag Compass"
                    }
                }
            }

            val finalAzimuth = azimuthDeg?.takeIf { it.isFinite() }
            if (finalAzimuth != null) {
                lastEmitMs = now
                repository.updateCompass(
                    CompassEvidence(
                        azimuthDegrees = finalAzimuth,
                        source = sourceLabel,
                        status = EvidenceStatus.ACTIVE,
                        provenance = "hardware_sensor_azimuth",
                        isHardwareSensorAvailable = true
                    )
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            synchronized(sensorLock) {
                if (!isRegistered) return
                repository.updateCompass(
                    CompassEvidence(
                        azimuthDegrees = null,
                        source = "Android SensorManager",
                        status = EvidenceStatus.ACTIVE_UNVERIFIED,
                        provenance = "compass_unreliable_calibration_needed",
                        isHardwareSensorAvailable = true
                    )
                )
            }
        }
    }
}
