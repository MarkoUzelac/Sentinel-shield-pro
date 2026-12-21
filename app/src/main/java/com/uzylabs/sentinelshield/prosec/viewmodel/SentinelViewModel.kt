package com.uzylabs.sentinelshield.prosec.viewmodel

import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.PowerManager
import android.telephony.TelephonyManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.uzylabs.sentinelshield.prosec.ai.GeminiAnalysisState
import com.uzylabs.sentinelshield.prosec.ai.GeminiApiService
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudAppPreferences
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudAuthState
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudEvidenceLog
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudSecurityFinding
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudStreamState
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudSyncStatus
import com.uzylabs.sentinelshield.prosec.data.cloud.CloudSyncSummary
import com.uzylabs.sentinelshield.prosec.data.cloud.FirestoreSyncRepository
import com.uzylabs.sentinelshield.prosec.data.cloud.GoogleAuthManager
import com.uzylabs.sentinelshield.prosec.data.cloud.authStateFlow
import com.uzylabs.sentinelshield.prosec.data.local.CachedCellTowerEntity
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceExportManager
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.data.local.NotificationLogEntity
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.audio.*
import com.uzylabs.sentinelshield.prosec.model.*
import com.uzylabs.sentinelshield.prosec.repositories.*
import com.uzylabs.sentinelshield.prosec.telemetry.*
import com.uzylabs.sentinelshield.prosec.ui.theme.SentinelSkin
import com.uzylabs.sentinelshield.prosec.ui.theme.ThemePreferences
import com.uzylabs.sentinelshield.prosec.ui.theme.ThemePreferencesRepository
import com.uzylabs.sentinelshield.prosec.data.local.ForensicExportArtifact
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MapLayerSettings(
    val showCellularLayer: Boolean = true,
    val showServingCell: Boolean = true,
    val showNeighbors: Boolean = true,
    val showNr5g: Boolean = true,
    val showLte4g: Boolean = true,
    val showLegacy2g3g: Boolean = true,
    val showBleLayer: Boolean = true,
    val showGnssLayer: Boolean = true,
    val showWifiLayer: Boolean = true,
    val showVerifiedTowersLayer: Boolean = true,
    val showGpsAccuracyRing: Boolean = true,
    val showRangeRings: Boolean = true,
    val showCompassHeading: Boolean = true
)

data class RadarObservation(
    val id: String,
    val cellEntityId: String? = null,
    val label: String,
    val category: String,
    val technology: String = "UNKNOWN",
    val signalDbm: Int,
    val angleDegrees: Float? = null,
    val distanceNormalized: Float? = null,
    val isLocationVerified: Boolean = false,
    val distanceMeters: Double? = null,
    val details: String,
    val timestamp: String,
    val rawPayload: Any,
    val anomalyRisk: CellAnomalyRiskLevel? = null,
    val anomalyFindings: List<String> = emptyList(),
    val towerLatitude: Double? = null,
    val towerLongitude: Double? = null,
    val captureLatitude: Double? = null,
    val captureLongitude: Double? = null,
    val captureAccuracyMeters: Float? = null,
    val cipheringStatus: String? = null
)

sealed class ForensicExportUiState {
    data object Idle : ForensicExportUiState()
    data class Exporting(val format: String) : ForensicExportUiState()
    data class Success(val artifact: ForensicExportArtifact, val shareIntent: Intent) : ForensicExportUiState()
    data class Error(val format: String, val message: String) : ForensicExportUiState()
}

class SentinelViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SentinelDatabase.getInstance(application)
    private val sharedRepo = SentinelTelemetryRepository.getInstance(application)
    private val compassCollector = CompassSensorCollector(application, sharedRepo)

    private val cellularCollector = CellularCollector(application)
    private val locationCollector = LocationCollector(application)
    private val wifiCollector = WifiCollector(application)
    private val bleCollector = BleCollector(application)
    private val networkCollector = NetworkCollector(application)
    private val speedTestEngine = SpeedTestEngine()
    private val threatEngine = ThreatEngine()
    private val exportManager = EvidenceExportManager(application)
    private val forensicExporter = com.uzylabs.sentinelshield.prosec.data.local.ForensicDataExporter(application)

    // Dedicated modular repositories
    val permissionRepository = PermissionRepository(application, database.evidenceLogDao())
    val locationRepository = LocationRepository(locationCollector)
    val gnssRepository = GnssRepository(locationCollector)
    val bluetoothRepository = BluetoothRepository(bleCollector, database.nearbyDeviceDao())
    val wifiRepository = WifiRepository(wifiCollector)
    val cellTowerRepository = sharedRepo.cellTowerRepository
    val mapRepository = MapRepository(application)
    val securityRepository = SecurityRepository(application, database.evidenceLogDao())
    val notificationRepository = NotificationRepository(application, database.notificationLogDao())
    val vpnRepository = VpnRepository(application, database.evidenceLogDao())
    val cellRepository = com.uzylabs.sentinelshield.prosec.data.CellRepository(database.cellDao())
    val audioPreferencesRepository = AudioPreferencesRepository(application)
    val themePreferencesRepository = ThemePreferencesRepository(application)
    val audioManager = SentinelAudioManager.getInstance(application, audioPreferencesRepository)
    val cellAnomalyDetector = CellAnomalyDetector(
        evidenceLogDao = database.evidenceLogDao(),
        coroutineScope = viewModelScope,
        onAnomalyTriggered = { finding ->
            when (finding.riskLevel) {
                CellAnomalyRiskLevel.CRITICAL_ANOMALY -> {
                    if (finding.type == CellAnomalyType.TAC_MUTATION_SAME_CELL) {
                        audioManager.playAnomaly(SentinelSoundEffect.IMSI_WARNING, finding.type.name + finding.technicalEvidence.hashCode())
                    } else {
                        audioManager.playAnomaly(SentinelSoundEffect.DETECTION_CRITICAL, finding.type.name + finding.technicalEvidence.hashCode())
                    }
                }
                CellAnomalyRiskLevel.HIGH_ANOMALY -> {
                    audioManager.playAnomaly(SentinelSoundEffect.CELLULAR_ANOMALY, finding.type.name + finding.technicalEvidence.hashCode())
                }
                else -> {
                    audioManager.playAnomaly(SentinelSoundEffect.DETECTION_LOW, finding.type.name + finding.technicalEvidence.hashCode(), cooldownMs = 120_000L)
                }
            }
        }
    )
    private val geminiApiService = GeminiApiService()
    private val cloudSyncRepository: FirestoreSyncRepository? = FirestoreSyncRepository.createOptional(application)

    private val _cloudAuthState = MutableStateFlow(
        CloudAuthState(firebaseConfigured = GoogleAuthManager.isFirebaseConfigured(application))
    )
    val cloudAuthState: StateFlow<CloudAuthState> = _cloudAuthState.asStateFlow()

    private val _cloudSyncSummary = MutableStateFlow(CloudSyncSummary())
    val cloudSyncSummary: StateFlow<CloudSyncSummary> = _cloudSyncSummary.asStateFlow()

    private val _cloudEvidenceState = MutableStateFlow<CloudStreamState<List<CloudEvidenceLog>>>(CloudStreamState.Success(emptyList()))
    val cloudEvidenceState: StateFlow<CloudStreamState<List<CloudEvidenceLog>>> = _cloudEvidenceState.asStateFlow()

    private val _cloudFindingsState = MutableStateFlow<CloudStreamState<List<CloudSecurityFinding>>>(CloudStreamState.Success(emptyList()))
    val cloudFindingsState: StateFlow<CloudStreamState<List<CloudSecurityFinding>>> = _cloudFindingsState.asStateFlow()

    private var cloudSessionJob: Job? = null
    private var manualCloudSyncJob: Job? = null
    private var activeCloudUid: String? = null

    private val _geminiAnalysisState = MutableStateFlow<GeminiAnalysisState>(GeminiAnalysisState.Idle)
    val geminiAnalysisState: StateFlow<GeminiAnalysisState> = _geminiAnalysisState.asStateFlow()
    private var geminiJob: Job? = null

    private val _systemState = MutableStateFlow(createInitialState())
    val systemState: StateFlow<SentinelSystemState> = _systemState.asStateFlow()

    val permissionState: StateFlow<PermissionDashboardState> = permissionRepository.dashboardState
    val gnssEvidence: StateFlow<GnssEvidence> = gnssRepository.gnssEvidence
    val mapStyleMode: StateFlow<MapStyleMode> = mapRepository.styleMode
    val customSatelliteUrl: StateFlow<String> = mapRepository.customSatelliteUrl
    val openCellIdConfig: StateFlow<OpenCellIdConfig> = cellTowerRepository.config
    val securityEvents: StateFlow<List<SecurityEvent>> = securityRepository.securityEvents
    val deviceSecurity: StateFlow<DeviceSecuritySnapshot> = securityRepository.deviceSecurity
    val lastLinkInspection: StateFlow<LinkInspectionResult?> = securityRepository.lastLinkInspection
    val notificationPrefs: StateFlow<NotificationPreferences> = notificationRepository.preferences
    val notificationHistory: StateFlow<List<NotificationLogEntity>> =
        notificationRepository.recentHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val unreadNotificationCount: StateFlow<Int> =
        notificationRepository.unreadCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val vpnState: StateFlow<VpnTunnelState> = vpnRepository.vpnState
    val verifiedTowers: StateFlow<List<CachedCellTowerEntity>> =
        cellTowerRepository.verifiedTowers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedCellId: StateFlow<String?> = sharedRepo.selectedCellId
    val persistedRecordCount: StateFlow<Int> = sharedRepo.persistedRecordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val persistedCellTelemetry: StateFlow<List<com.uzylabs.sentinelshield.prosec.data.local.CellEntity>> =
        cellRepository.latestTelemetry
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val audioPrefs: StateFlow<AudioPreferences> = audioPreferencesRepository.preferences
    val themePrefs: StateFlow<ThemePreferences> = themePreferencesRepository.preferences
    private val _forensicExportState = MutableStateFlow<ForensicExportUiState>(ForensicExportUiState.Idle)
    val forensicExportState: StateFlow<ForensicExportUiState> = _forensicExportState.asStateFlow()
    val cellAnomalyRisk: StateFlow<CellAnomalyRiskLevel> = cellAnomalyDetector.currentRiskLevel
    val cellAnomalies: StateFlow<List<CellAnomalyFinding>> = cellAnomalyDetector.recentFindings

    val telephonyBridgeMetrics: StateFlow<TelephonyBridgeMetrics> = sharedRepo.telephonyBridge.metrics
    val latestTelephonyEnvelope: StateFlow<TelephonyObservationEnvelope?> = sharedRepo.latestTelephonyEnvelope
    private val _isBridgeScanning = MutableStateFlow(false)
    val isBridgeScanning: StateFlow<Boolean> = _isBridgeScanning.asStateFlow()

    fun triggerActiveModemScan() {
        viewModelScope.launch(Dispatchers.IO) {
            _isBridgeScanning.value = true
            runCatching {
                val (snapshot, _) = cellularCollector.collectActiveUpdate(
                    collectorNode = "SentinelViewModel.triggerActiveModemScan",
                    dispatchIpcBroadcast = true
                )
                sharedRepo.ingestCellSnapshot(snapshot, fromServiceCallback = false)
            }
            _isBridgeScanning.value = false
        }
    }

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

    private val _radarFilter = MutableStateFlow("ALL")
    val radarFilter: StateFlow<String> = _radarFilter.asStateFlow()

    private val _mapLayers = MutableStateFlow(MapLayerSettings())
    val mapLayers: StateFlow<MapLayerSettings> = _mapLayers.asStateFlow()

    // Startup initialization & permission wizard state
    private val _initSteps = MutableStateFlow(buildInitialSequencePlaceholders())
    val initSteps: StateFlow<List<InitStepItem>> = _initSteps.asStateFlow()

    private val _initCompleted = MutableStateFlow(false)
    val initCompleted: StateFlow<Boolean> = _initCompleted.asStateFlow()

    private val _showPermissionWizard = MutableStateFlow(false)
    val showPermissionWizard: StateFlow<Boolean> = _showPermissionWizard.asStateFlow()

    // Evidence log search & filtering
    private val _evidenceDomainFilter = MutableStateFlow("ALL")
    val evidenceDomainFilter: StateFlow<String> = _evidenceDomainFilter.asStateFlow()

    private val _evidenceSearchQuery = MutableStateFlow("")
    val evidenceSearchQuery: StateFlow<String> = _evidenceSearchQuery.asStateFlow()

    val evidenceLogs: StateFlow<List<EvidenceLogEntity>> = combine(
        _evidenceDomainFilter,
        _evidenceSearchQuery
    ) { domain, query -> domain to query }
        .flatMapLatest { (domain, query) ->
            database.evidenceLogDao().searchLogs(domain, query, 500)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var autoRefreshJob: Job? = null
    private var manualScanJob: Job? = null
    private var initAuditJob: Job? = null
    private var bridgeReceiver: android.content.BroadcastReceiver? = null
    @Volatile
    private var isForegroundActive = true

    init {
        bridgeReceiver = runCatching {
            sharedRepo.telephonyBridge.registerScopedReceiver(
                context = getApplication(),
                enforceMonotonicSequence = true,
                onVerified = {}
            )
        }.getOrNull()
        observeReactiveCollectors()
        observeCloudAuthentication()
        syncIdleWorkerOnStartup()
        observeAnomalyAudits()
        runInitializationAudit()
        startAutoRefresh()
    }

    private fun observeAnomalyAudits() {
        viewModelScope.launch {
            cellRepository.latestTelemetry.collectLatest { cells ->
                cellAnomalyDetector.audit(cells)
            }
        }
    }

    private fun syncIdleWorkerOnStartup() {
        val ctx = getApplication<Application>()
        val enabled = CellTelemetryWorker.isIdleSyncEnabled(ctx)
        if (enabled) {
            val scheduled = runCatching { CellTelemetryWorker.schedulePeriodicSync(ctx) }.isSuccess
            sharedRepo.updateServiceRunning(
                isRunning = sharedRepo.serviceState.value.isForegroundRunning,
                workManagerScheduled = scheduled
            )
        }
    }

    private fun observeReactiveCollectors() {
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
                    val threats = threatEngine.analyze(snapshot, current.wifi, current.network, current.vpn, current.ble)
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

        // Live GPS updates directly from active LocationListener / FusedLocation
        viewModelScope.launch {
            locationRepository.gpsEvidence.collect { gps ->
                _systemState.update { it.copy(gps = gps) }
            }
        }

        // Live BLE ScanCallback updates directly from BluetoothRepository
        viewModelScope.launch {
            bluetoothRepository.bleEvidence.collect { ble ->
                _systemState.update { current ->
                    current.copy(
                        ble = ble,
                        threats = threatEngine.analyze(current.cellular, current.wifi, current.network, current.vpn, ble)
                    )
                }
            }
        }
    }

    /**
     * Runs genuine, sequential hardware/OS/permission verification across all 10 subsystems.
     * Never fakes READY status.
     */
    fun runInitializationAudit() {
        if (initAuditJob?.isActive == true) return
        initAuditJob = viewModelScope.launch {
            _initCompleted.value = false
            val ctx = getApplication<Application>()

            // 01 — CORE SYSTEM INITIALIZATION
            updateInitStep("01", InitStepStatus.INITIALIZING, "Initializing Room DB & encrypted prefs...")
            val coreOk = withContext(Dispatchers.IO) {
                runCatching { database.openHelper.writableDatabase.isOpen }.getOrDefault(false)
            }
            updateInitStep(
                "01",
                if (coreOk) InitStepStatus.READY else InitStepStatus.UNAVAILABLE,
                if (coreOk) "Room evidence DB & telemetry pipeline active" else "Database initialization failed"
            )
            delay(120)

            // 02 — ANDROID PERMISSION AUDIT
            updateInitStep("02", InitStepStatus.INITIALIZING, "Auditing runtime permissions...")
            val perms = permissionRepository.refresh()
            val grantedCount = perms.items.count { it.isGrantedOrEnabled }
            updateInitStep(
                "02",
                if (!perms.hasCriticalMissing) InitStepStatus.READY else InitStepStatus.PERMISSION_REQUIRED,
                "$grantedCount/${perms.items.size} permissions/services ready"
            )
            delay(120)

            // 03 — LOCATION SERVICES
            updateInitStep("03", InitStepStatus.INITIALIZING, "Checking Android Location Services...")
            val locStatus = when {
                !permissionRepository.hasFineLocation() && !permissionRepository.hasCoarseLocation() ->
                    InitStepStatus.PERMISSION_REQUIRED to "Location permission denied"
                !permissionRepository.isLocationServicesEnabled() ->
                    InitStepStatus.DISABLED to "System Location Services turned OFF"
                else -> {
                    locationRepository.startTracking()
                    InitStepStatus.READY to "LocationListener & FusedLocation active"
                }
            }
            updateInitStep("03", locStatus.first, locStatus.second)
            delay(120)

            // 04 — GNSS SATELLITE ENGINE
            updateInitStep("04", InitStepStatus.INITIALIZING, "Probing GNSS constellation hardware...")
            val gnssStatus = when {
                !permissionRepository.isGnssHardwareSupported() ->
                    InitStepStatus.HARDWARE_UNSUPPORTED to "No GNSS hardware declared"
                !permissionRepository.hasFineLocation() ->
                    InitStepStatus.PERMISSION_REQUIRED to "ACCESS_FINE_LOCATION required for GnssStatus"
                !permissionRepository.isLocationServicesEnabled() ->
                    InitStepStatus.DISABLED to "Enable system Location Services"
                else -> InitStepStatus.READY to "GnssStatus.Callback registered"
            }
            updateInitStep("04", gnssStatus.first, gnssStatus.second)
            delay(120)

            // 05 — CELLULAR TELEMETRY
            updateInitStep("05", InitStepStatus.INITIALIZING, "Querying TelephonyManager radio...")
            val cellularRepo = CellularRepository(ctx)
            val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val cellSnap = withContext(Dispatchers.IO) {
                cellularCollector.collectWithEnvelope(
                    collectorNode = "SentinelViewModel.initAudit",
                    dispatchIpcBroadcast = true
                ).first
            }
            sharedRepo.ingestCellSnapshot(cellSnap, fromServiceCallback = false)
            val cellStatus = when {
                !cellularRepo.hasTelephonyHardware() || tm == null ->
                    InitStepStatus.HARDWARE_UNSUPPORTED to "Cellular radio hardware unsupported"
                !cellularRepo.hasLocationPermissionForCellInfo() ->
                    InitStepStatus.PERMISSION_REQUIRED to "ACCESS_FINE_LOCATION required for CellInfo"
                cellSnap.cells.isEmpty() ->
                    InitStepStatus.UNAVAILABLE to "No cellular registration (${cellSnap.provenance})"
                else -> InitStepStatus.READY to "${cellSnap.cells.size} cells observed (${cellSnap.servingCell?.technology ?: "IDLE"})"
            }
            updateInitStep("05", cellStatus.first, cellStatus.second)
            delay(120)

            // 06 — BLUETOOTH LE SCANNER
            updateInitStep("06", InitStepStatus.INITIALIZING, "Checking BluetoothLeScanner...")
            val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bm?.adapter
            val bleEv = bluetoothRepository.startOrRefreshScan()
            val bleStatus = when {
                adapter == null -> InitStepStatus.HARDWARE_UNSUPPORTED to "Bluetooth adapter absent"
                !adapter.isEnabled -> InitStepStatus.DISABLED to "Bluetooth radio disabled"
                !permissionRepository.hasBluetoothScan() -> InitStepStatus.PERMISSION_REQUIRED to "BLUETOOTH_SCAN denied"
                else -> InitStepStatus.READY to "BLE scanner active (${bleEv.devices.size} devices cached)"
            }
            updateInitStep("06", bleStatus.first, bleStatus.second)
            delay(120)

            // 07 — MAP ENGINE
            updateInitStep("07", InitStepStatus.INITIALIZING, "Initializing MapLibre OpenGL engine...")
            val netCheck = withContext(Dispatchers.IO) { networkCollector.collect() }
            val mapStatus = if (netCheck.network.isConnected) {
                InitStepStatus.READY to "MapLibre GL Ready (${mapRepository.styleMode.value.label})"
            } else {
                InitStepStatus.CONNECTION_ERROR to "Offline — tile streaming paused until network connects"
            }
            updateInitStep("07", mapStatus.first, mapStatus.second)
            delay(100)

            // 08 — CELL TOWER DATABASE
            updateInitStep("08", InitStepStatus.INITIALIZING, "Checking OpenCellID & local cache...")
            val ocCfg = cellTowerRepository.config.value
            val towerStatus = when {
                !ocCfg.externalLookupConsentEnabled ->
                    InitStepStatus.READY to "${ocCfg.cachedTowerCount} cached towers (external lookup OFF)"
                ocCfg.apiKeyConfigured ->
                    InitStepStatus.READY to "OpenCellID consented & configured (${ocCfg.cachedTowerCount} cached)"
                ocCfg.cachedTowerCount > 0 ->
                    InitStepStatus.READY to "${ocCfg.cachedTowerCount} cached towers (OpenCellID endpoint unconfigured)"
                else -> InitStepStatus.UNAVAILABLE to "OpenCellID consented; server endpoint/key unconfigured"
            }
            updateInitStep("08", towerStatus.first, towerStatus.second)
            delay(100)

            // 09 — SECURITY MONITOR
            updateInitStep("09", InitStepStatus.INITIALIZING, "Auditing RF, Wi-Fi & device security...")
            val wifiEv = withContext(Dispatchers.IO) { wifiRepository.refresh() }
            val secEvents = securityRepository.evaluateTelemetry(
                cellular = cellSnap,
                wifi = wifiEv,
                ble = bleEv,
                network = netCheck.network,
                vpn = netCheck.vpn,
                signalThresholdDbm = notificationRepository.preferences.value.signalThresholdDbm
            )
            updateInitStep("09", InitStepStatus.READY, "${secEvents.size} active posture checks audited")
            delay(100)

            // 10 — VPN ENGINE
            updateInitStep("10", InitStepStatus.INITIALIZING, "Checking WireGuard & VpnService...")
            vpnRepository.refreshSystemPermissionAndDns()
            val vpnSnap = vpnRepository.vpnState.value
            val vpnStatus = when {
                vpnSnap.connectionStatus == VpnConnectionStatus.CONNECTED ->
                    InitStepStatus.READY to "WireGuard tunnel UP"
                !vpnSnap.isSystemPermissionGranted ->
                    InitStepStatus.PERMISSION_REQUIRED to "VpnService consent not yet granted"
                !vpnSnap.configSummary.isConfigured ->
                    InitStepStatus.UNAVAILABLE to "Authorized · import .conf in VPN Center"
                else -> InitStepStatus.READY to "WireGuard ready (${vpnSnap.configSummary.endpoint ?: "configured"})"
            }
            updateInitStep("10", vpnStatus.first, vpnStatus.second)

            _systemState.update {
                it.copy(
                    wifi = wifiEv,
                    network = netCheck.network,
                    vpn = netCheck.vpn
                )
            }
            _initCompleted.value = true
            _showPermissionWizard.value = permissionRepository.refresh().hasCriticalMissing
        }
    }

    fun dismissPermissionWizard() {
        _showPermissionWizard.value = false
    }

    fun openPermissionWizard() {
        permissionRepository.refresh()
        _showPermissionWizard.value = true
    }

    fun refreshPermissions() {
        val state = permissionRepository.refresh()
        if (!state.hasCriticalMissing) {
            locationRepository.startTracking()
        } else {
            locationRepository.refreshSnapshot()
        }
        refreshAllTelemetry()
    }

    fun onAppForegrounded() {
        isForegroundActive = true
        val perms = permissionRepository.refresh()
        if (!perms.hasCriticalMissing) {
            locationRepository.startTracking()
        } else {
            locationRepository.refreshSnapshot()
        }
        startAutoRefresh()
    }

    fun onAppBackgrounded() {
        isForegroundActive = false
        autoRefreshJob?.cancel()
        autoRefreshJob = null
        compassCollector.stop()
        locationRepository.stopTracking()
        bleCollector.stopScan()
    }

    /**
     * Executes a single guarded telemetry refresh. Automatic refreshes are silent;
     * only an explicit user initiated scan plays the scan lifecycle cues.
     */
    fun refreshAllTelemetry(manual: Boolean = false) {
        if (_systemState.value.isRefreshing || manualScanJob?.isActive == true) return
        _systemState.update { it.copy(isRefreshing = true) }
        manualScanJob = viewModelScope.launch {
            try {
                if (manual) audioManager.play(SentinelSoundEffect.SCAN_START)
                permissionRepository.refresh()
                vpnRepository.refreshSystemPermissionAndDns()

                val cellularSnapshot = withContext(Dispatchers.IO) {
                    cellularCollector.collectWithEnvelope(
                        collectorNode = if (manual) "SentinelViewModel.manualRefresh" else "SentinelViewModel.autoRefresh",
                        dispatchIpcBroadcast = true
                    ).first
                }
                sharedRepo.ingestCellSnapshot(cellularSnapshot, fromServiceCallback = false)

                val gpsEvidence = locationRepository.refreshSnapshot()
                val wifiEvidence = withContext(Dispatchers.IO) { wifiRepository.refresh() }
                val bleEvidence = bluetoothRepository.startOrRefreshScan()
                val netAudit = withContext(Dispatchers.IO) { networkCollector.collect() }
                val battery = readBatteryEvidence()

                val latestCellular = sharedRepo.cellularSnapshot.value
                val threats = threatEngine.analyze(latestCellular, wifiEvidence, netAudit.network, netAudit.vpn, bleEvidence)
                val secEvents = securityRepository.evaluateTelemetry(
                    cellular = latestCellular,
                    wifi = wifiEvidence,
                    ble = bleEvidence,
                    network = netAudit.network,
                    vpn = netAudit.vpn,
                    signalThresholdDbm = notificationRepository.preferences.value.signalThresholdDbm
                )
                notificationRepository.dispatchEvents(secEvents)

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
                        lastTelemetryUpdate = nowTimestamp
                    )
                }
                if (manual) audioManager.play(SentinelSoundEffect.SCAN_COMPLETE)
            } catch (security: SecurityException) {
                val nowMs = System.currentTimeMillis()
                database.evidenceLogDao().insertLog(
                    EvidenceLogEntity(
                        domain = "SYSTEM",
                        timestampMs = nowMs,
                        capturedAt = formatUtcTimestamp(nowMs),
                        source = "SentinelViewModel",
                        measurement = "PERMISSION_REVOKED",
                        confidence = "SYSTEM_VERIFIED",
                        verificationStatus = "WARNING",
                        details = "Permission changed during scan: A required Android permission was revoked while telemetry was being collected (${security.message ?: "SecurityException"})."
                    )
                )
            } catch (failure: Exception) {
                val nowMs = System.currentTimeMillis()
                database.evidenceLogDao().insertLog(
                    EvidenceLogEntity(
                        domain = "SYSTEM",
                        timestampMs = nowMs,
                        capturedAt = formatUtcTimestamp(nowMs),
                        source = "SentinelViewModel",
                        measurement = "TELEMETRY_SCAN_FAILED",
                        confidence = "SYSTEM_VERIFIED",
                        verificationStatus = "ERROR",
                        details = failure.javaClass.simpleName + ": " + (failure.message ?: "No details available")
                    )
                )
            } finally {
                _systemState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun startManualScan() = refreshAllTelemetry(manual = true)

    fun playSound(effect: SentinelSoundEffect) = audioManager.play(effect)
    fun updateAudioPrefs(prefs: AudioPreferences) {
        audioPreferencesRepository.updatePreferences(prefs)
        scheduleCloudPreferencesSync()
    }
    fun resetAudioPrefs() {
        audioPreferencesRepository.resetToDefaults()
        scheduleCloudPreferencesSync()
    }
    fun runCellAnomalyAudit() = cellAnomalyDetector.audit(persistedCellTelemetry.value)

    fun startLocationAndGnss() = locationRepository.startTracking()
    fun stopLocationAndGnss() = locationRepository.stopTracking()

    fun setMapStyleMode(mode: MapStyleMode) = mapRepository.setStyleMode(mode)
    fun setSatelliteTileUrl(url: String) = mapRepository.setSatelliteTileUrl(url)
    fun getCurrentMapStyleJson(): String = mapRepository.getCurrentStyleJson()
    fun isLicensedSatelliteConfigured(): Boolean = mapRepository.isLicensedSatelliteConfigured()

    fun setOpenCellIdExternalLookupConsent(enabled: Boolean) {
        viewModelScope.launch {
            cellTowerRepository.setExternalLookupConsent(enabled)
            scheduleCloudPreferencesSync()
        }
    }

    fun saveOpenCellIdKey(key: String) {
        viewModelScope.launch {
            cellTowerRepository.saveApiKey(key)
        }
    }

    fun saveDualOpenCellIdKeys(primary: String, secondary: String, preferredTier: String = "AUTO") {
        viewModelScope.launch {
            cellTowerRepository.saveDualApiKeys(primary, secondary)
            cellTowerRepository.setPreferredKeyTier(preferredTier)
        }
    }

    fun setPreferredKeyTier(tier: String) {
        viewModelScope.launch {
            cellTowerRepository.setPreferredKeyTier(tier)
        }
    }

    fun clearOpenCellIdOverrides() {
        viewModelScope.launch {
            cellTowerRepository.clearApiKeyOverrides()
        }
    }

    fun clearTowerCache() {
        viewModelScope.launch {
            cellTowerRepository.clearCache()
        }
    }

    fun inspectUrl(url: String): LinkInspectionResult = securityRepository.inspectUrl(url)
    fun refreshDeviceSecurity() {
        securityRepository.refreshDeviceSecurity()
    }

    fun updateNotificationPrefs(updated: NotificationPreferences) {
        notificationRepository.updatePreferences(updated)
        scheduleCloudPreferencesSync()
    }
    fun sendTestNotification() = notificationRepository.sendTestAlert()
    fun markNotificationAsRead(id: Long) {
        viewModelScope.launch { notificationRepository.markAsRead(id) }
    }
    fun markAllNotificationsAsRead() {
        viewModelScope.launch { notificationRepository.markAllAsRead() }
    }
    fun deleteNotification(id: Long) {
        viewModelScope.launch { notificationRepository.deleteById(id) }
    }
    fun clearNotificationHistory() {
        viewModelScope.launch { notificationRepository.clearHistory() }
    }

    fun selectVpnProtocol(protocol: VpnProtocol) = vpnRepository.selectProtocol(protocol)
    fun saveWireGuardConfig(raw: String) = vpnRepository.saveAndValidateWireGuardConfig(raw)
    fun provisionFreeWireGuard(autoConnect: Boolean = false) = vpnRepository.provisionFreeWireGuardProfile(autoConnect)
    fun clearWireGuardConfig() = vpnRepository.clearSavedConfig()
    fun connectVpn() = vpnRepository.connect()
    fun disconnectVpn() = vpnRepository.disconnect()
    fun getVpnConsentIntent(): Intent? = vpnRepository.getVpnConsentIntent()
    fun refreshVpnPermissionAndDns() = vpnRepository.refreshSystemPermissionAndDns()
    fun runIpLeakCheck() = vpnRepository.runIpCheck()
    fun fetchFreeOpenVpnDirectory() = vpnRepository.fetchFreeOpenVpnDirectory()
    fun selectOpenVpnServer(ip: String) = vpnRepository.selectOpenVpnServer(ip)
    fun updateDnsBlockerConfig(config: DnsBlockerConfig) {
        vpnRepository.updateDnsBlockerConfig(config)
        scheduleCloudPreferencesSync()
    }
    fun toggleDnsCategory(category: IocCategory, enabled: Boolean) {
        vpnRepository.toggleDnsCategory(category, enabled)
        scheduleCloudPreferencesSync()
    }
    fun exportSelectedOpenVpnProfile(onReady: (Result<android.net.Uri>) -> Unit) {
        viewModelScope.launch {
            onReady(vpnRepository.exportSelectedOpenVpnProfile())
        }
    }

    fun setEvidenceFilter(domain: String, query: String) {
        _evidenceDomainFilter.value = domain
        _evidenceSearchQuery.value = query
    }

    fun deleteEvidenceEntry(id: Long) {
        viewModelScope.launch { database.evidenceLogDao().deleteById(id) }
    }

    fun clearAllEvidence() {
        viewModelScope.launch { database.evidenceLogDao().clearAll() }
    }

    fun exportEvidenceCsv(onExportReady: (Intent) -> Unit) {
        viewModelScope.launch {
            val snapshot = database.evidenceLogDao().getSnapshotLogs(1000)
            val file: File = exportManager.exportToCsv(snapshot)
            onExportReady(exportManager.buildShareIntent(file, "text/csv", "Sentinel Shield Evidence CSV"))
        }
    }

    fun exportEvidencePdf(onExportReady: (Intent) -> Unit) {
        viewModelScope.launch {
            val snapshot = database.evidenceLogDao().getSnapshotLogs(500)
            val file: File = exportManager.exportToPdf(snapshot)
            onExportReady(exportManager.buildShareIntent(file, "application/pdf", "Sentinel Shield Audit Report PDF"))
        }
    }

    fun setAppSkin(skin: SentinelSkin) = themePreferencesRepository.setSkin(skin)
    fun setReducedMotion(enabled: Boolean) = themePreferencesRepository.setReducedMotion(enabled)
    fun dismissForensicExportState() { _forensicExportState.value = ForensicExportUiState.Idle }

    fun exportForensics(format: String, onExportReady: (Intent) -> Unit) {
        val normalizedFormat = if (format.equals("JSON", ignoreCase = true)) "JSON" else "CSV"
        _forensicExportState.value = ForensicExportUiState.Exporting(normalizedFormat)
        viewModelScope.launch {
            runCatching {
                val telemetryLogs = database.cellDao().getRecentCellsSnapshot(1000)
                val cachedTowers = database.cachedCellTowerDao().getCachedTowersSnapshot(500)
                val artifact = if (normalizedFormat == "JSON") {
                    forensicExporter.exportJson(telemetryLogs, cachedTowers)
                } else {
                    forensicExporter.exportCsv(telemetryLogs, cachedTowers)
                }
                val mime = if (normalizedFormat == "JSON") "application/json" else "text/csv"
                val title = if (normalizedFormat == "JSON") "Sentinel Shield Forensic JSON" else "Sentinel Shield Forensic CSV"
                val shareIntent = exportManager.buildShareIntent(artifact.file, mime, title).apply {
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Sentinel Shield PRO Forensic Export (${artifact.format})\n" +
                            "Telemetry records: ${artifact.telemetryRecordCount} | Verified towers: ${artifact.cachedTowerCount}\n" +
                            "File: ${artifact.file.name} (${artifact.fileSizeBytes} bytes)\n" +
                            "SHA-256: ${artifact.sha256Checksum}\n" +
                            "Checksum Manifest: ${artifact.sha256File?.name ?: "N/A"}\n" +
                            "Integrity Verified: ${if (artifact.verified) "PASS" else "FAILED"}"
                    )
                }
                artifact to shareIntent
            }.onSuccess { (artifact, shareIntent) ->
                _forensicExportState.value = ForensicExportUiState.Success(artifact, shareIntent)
                onExportReady(shareIntent)
            }.onFailure { err ->
                _forensicExportState.value = ForensicExportUiState.Error(
                    format = normalizedFormat,
                    message = err.localizedMessage ?: "Failed to generate forensic export."
                )
            }
        }
    }

    fun startTelemetryService() = CellTelemetryService.start(getApplication())
    fun stopTelemetryService() = CellTelemetryService.stop(getApplication())
    fun startRfBandScan(continuous: Boolean = false) = RfBandScannerService.startScan(getApplication(), continuous)
    fun stopRfBandScan() = RfBandScannerService.stop(getApplication())
    fun clearPersistedHistory() { viewModelScope.launch { sharedRepo.clearPersistedHistory() } }

    fun setBackgroundWorkerEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        if (enabled) CellTelemetryWorker.schedulePeriodicSync(ctx)
        else CellTelemetryWorker.cancelPeriodicSync(ctx)
        sharedRepo.updateServiceRunning(
            isRunning = sharedRepo.serviceState.value.isForegroundRunning,
            workManagerScheduled = enabled
        )
    }

    fun startCompass() = compassCollector.start()
    fun stopCompass() = compassCollector.stop()

    fun runConnectivityProbe() {
        viewModelScope.launch {
            val probeResult = withContext(Dispatchers.IO) { networkCollector.executeProbe() }
            _systemState.update { current ->
                current.copy(
                    network = current.network.copy(
                        probeStatus = if (probeResult.success) "PROBE_SUCCESS" else "PROBE_FAILED",
                        probeLatencyMs = probeResult.latencyMs,
                        probeTarget = probeResult.target
                    )
                )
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
        val entities = sharedRepo.cellEntities.value
        val match = entities.find {
            it.cellId == cell.cellId &&
                it.technology == cell.technology &&
                it.pci == cell.pci &&
                it.channelNumber == cell.channelNumber &&
                it.areaCode == cell.areaCode &&
                it.registered == cell.registered
        } ?: entities.find {
            cell.cellId != null && it.cellId == cell.cellId && it.technology == cell.technology
        } ?: entities.find {
            it.technology == cell.technology && it.pci == cell.pci && it.channelNumber == cell.channelNumber
        }
        sharedRepo.selectCellById(match?.id)
    }

    fun selectRadarObservation(obs: RadarObservation?) {
        _selectedRadarObservation.value = obs
        if (obs?.cellEntityId != null) sharedRepo.selectCellById(obs.cellEntityId)
        else if (obs == null) sharedRepo.selectCellById(null)
    }

    fun setRadarFilter(filter: String) { _radarFilter.value = filter }
    fun toggleMapLayer(layer: (MapLayerSettings) -> MapLayerSettings) { _mapLayers.update(layer) }
    fun setRefreshInterval(seconds: Int) {
        _systemState.update { it.copy(autoRefreshIntervalSec = seconds) }
        startAutoRefresh()
        scheduleCloudPreferencesSync()
    }

    private fun startAutoRefresh() {
        autoRefreshJob?.cancel()
        if (!isForegroundActive) return
        val intervalSec = _systemState.value.autoRefreshIntervalSec
        if (intervalSec <= 0) return
        autoRefreshJob = viewModelScope.launch {
            while (isForegroundActive) {
                delay(intervalSec * 1000L)
                if (isForegroundActive) {
                    refreshAllTelemetry(manual = false)
                }
            }
        }
    }

    private fun updateInitStep(code: String, status: InitStepStatus, detail: String) {
        _initSteps.update { list ->
            list.map { if (it.code == code) it.copy(status = status, detail = detail) else it }
        }
    }

    private fun buildInitialSequencePlaceholders(): List<InitStepItem> = listOf(
        InitStepItem("01", "CORE SYSTEM INITIALIZATION", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("02", "ANDROID PERMISSION AUDIT", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("03", "LOCATION SERVICES", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("04", "GNSS SATELLITE ENGINE", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("05", "CELLULAR TELEMETRY", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("06", "BLUETOOTH LE SCANNER", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("07", "MAP ENGINE", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("08", "CELL TOWER DATABASE", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("09", "SECURITY MONITOR", InitStepStatus.INITIALIZING, "Queued"),
        InitStepItem("10", "VPN ENGINE", InitStepStatus.INITIALIZING, "Queued")
    )

    private fun createInitialState(): SentinelSystemState {
        val captured = formatUtcTimestamp(System.currentTimeMillis())
        return SentinelSystemState(
            cellular = CellularSnapshot(capturedAt = captured, status = EvidenceStatus.UNAVAILABLE, provenance = "initializing", freshnessMs = null),
            gps = GpsEvidence(capturedAt = captured, status = EvidenceStatus.UNAVAILABLE, provenance = "initializing", freshnessMs = null),
            wifi = WifiEvidence(capturedAt = captured, status = EvidenceStatus.UNAVAILABLE, provenance = "initializing", freshnessMs = null),
            ble = BleEvidence(capturedAt = captured, status = EvidenceStatus.UNAVAILABLE, provenance = "initializing", freshnessMs = null),
            network = NetworkEvidence(capturedAt = captured, status = EvidenceStatus.UNAVAILABLE, provenance = "initializing", freshnessMs = null),
            vpn = VpnEvidence(capturedAt = captured, status = EvidenceStatus.UNAVAILABLE, provenance = "initializing", freshnessMs = null),
            lastTelemetryUpdate = captured,
            battery = readBatteryEvidence()
        )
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
        return BatteryEvidence(
            levelPercent = pct,
            isCharging = isCharging,
            isPowerSaveMode = pm?.isPowerSaveMode == true,
            status = if (pct != null) EvidenceStatus.ACTIVE else EvidenceStatus.UNAVAILABLE
        )
    }

    fun analyzeSecurityWithGemini() {
        geminiJob?.cancel()
        val serving = _systemState.value.cellular.servingCell
        val servingSummary = if (serving != null) {
            "${serving.technology} CI=${serving.cellId ?: "N/A"} MCC=${serving.mcc ?: "--"} MNC=${serving.mnc ?: "--"} ${serving.signalDbm ?: "--"} dBm"
        } else {
            "UNAVAILABLE"
        }
        geminiJob = viewModelScope.launch {
            geminiApiService.analyzeSecurityEventsStream(
                events = securityEvents.value,
                deviceSecurity = deviceSecurity.value,
                servingSummary = servingSummary
            ).collect { analysisState ->
                _geminiAnalysisState.value = analysisState
            }
        }
    }

    private fun observeCloudAuthentication() {
        val ctx = getApplication<Application>()
        if (!GoogleAuthManager.isFirebaseConfigured(ctx) || cloudSyncRepository == null) return
        viewModelScope.launch {
            Firebase.auth.authStateFlow().collect { user ->
                if (user == null) {
                    activeCloudUid = null
                    cloudSessionJob?.cancel()
                    cloudSessionJob = null
                    manualCloudSyncJob?.cancel()
                    manualCloudSyncJob = null
                    _cloudAuthState.update {
                        it.copy(
                            isSignedIn = false,
                            uid = null,
                            displayName = null,
                            email = null,
                            isBusy = false
                        )
                    }
                    _cloudEvidenceState.value = CloudStreamState.Success(emptyList())
                    _cloudFindingsState.value = CloudStreamState.Success(emptyList())
                    _cloudSyncSummary.value = CloudSyncSummary(
                        status = CloudSyncStatus.OFFLINE_LOCAL_ONLY,
                        lastSyncLabel = "Offline / Local Only"
                    )
                } else {
                    if (activeCloudUid == user.uid && cloudSessionJob?.isActive == true) return@collect
                    activeCloudUid = user.uid
                    _cloudAuthState.update {
                        it.copy(
                            isSignedIn = true,
                            uid = user.uid,
                            displayName = user.displayName ?: "Sentinel Operator",
                            email = user.email,
                            isBusy = false,
                            errorMessage = null
                        )
                    }
                    startAuthenticatedCloudSession(user.uid, user.displayName, user.email)
                }
            }
        }
    }

    private fun startAuthenticatedCloudSession(uid: String, displayName: String?, email: String?) {
        val repo = cloudSyncRepository ?: return
        cloudSessionJob?.cancel()
        cloudSessionJob = viewModelScope.launch {
            _cloudSyncSummary.update {
                it.copy(status = CloudSyncStatus.SYNCING, errorMessage = null)
            }
            repo.upsertUserProfile(displayName, email)

            // Hydrate saved cloud preferences once on sign-in if available
            repo.fetchAppPreferences().onSuccess { cloudPrefs ->
                if (cloudPrefs != null) {
                    applyCloudPreferencesLocally(cloudPrefs)
                }
            }

            // Launch two-tier Firestore snapshot observers gated strictly to active uid
            launch {
                repo.observeEvidenceLogs(uid)
                    .map<List<CloudEvidenceLog>, CloudStreamState<List<CloudEvidenceLog>>> { CloudStreamState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        emit(CloudStreamState.Error(rootError.message ?: "Failed to sync evidence logs"))
                    }
                    .collect { state ->
                        _cloudEvidenceState.value = state
                        if (state is CloudStreamState.Success) {
                            _cloudSyncSummary.update { it.copy(syncedEvidenceCount = state.data.size) }
                        }
                    }
            }

            launch {
                repo.observeSecurityFindings(uid)
                    .map<List<CloudSecurityFinding>, CloudStreamState<List<CloudSecurityFinding>>> { CloudStreamState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        emit(CloudStreamState.Error(rootError.message ?: "Failed to sync findings"))
                    }
                    .collect { state ->
                        _cloudFindingsState.value = state
                        if (state is CloudStreamState.Success) {
                            _cloudSyncSummary.update { it.copy(syncedFindingsCount = state.data.size) }
                        }
                    }
            }

            performCloudSyncInternal(repo)
        }
    }

    private suspend fun applyCloudPreferencesLocally(cloudPrefs: CloudAppPreferences) {
        vpnRepository.updateDnsBlockerConfig(
            DnsBlockerConfig(
                spywareC2Enabled = cloudPrefs.dnsSpywareC2Enabled,
                malwareEnabled = cloudPrefs.dnsMalwareEnabled,
                trackersEnabled = cloudPrefs.dnsTrackersEnabled,
                includeUnverified = cloudPrefs.dnsIncludeUnverified
            )
        )
        val mappedCategories = cloudPrefs.notifEnabledCategories
            .mapNotNull { name -> NotificationCategory.entries.firstOrNull { it.name == name } }
            .toSet()
            .ifEmpty { NotificationCategory.entries.toSet() }
        val mappedSeverity = SecuritySeverity.entries.firstOrNull {
            it.name == cloudPrefs.notifMinSeverity
        } ?: SecuritySeverity.LOW
        notificationRepository.updatePreferences(
            NotificationPreferences(
                enabledCategories = mappedCategories,
                minimumSeverity = mappedSeverity,
                quietHoursEnabled = cloudPrefs.notifQuietHoursActive,
                quietStartHour = cloudPrefs.notifQuietStartHour.toInt().coerceIn(0, 23),
                quietEndHour = cloudPrefs.notifQuietEndHour.toInt().coerceIn(0, 23),
                signalThresholdDbm = cloudPrefs.notifSignalThresholdDbm.toInt().coerceIn(-150, -30)
            )
        )
        val currentAudio = audioPreferencesRepository.preferences.value
        audioPreferencesRepository.updatePreferences(
            currentAudio.copy(
                masterAudioEnabled = cloudPrefs.audioMasterEnabled,
                detectionSoundsEnabled = cloudPrefs.audioDetectionEnabled,
                vibrationEnabled = cloudPrefs.audioVibrationEnabled,
                volumeLevel = cloudPrefs.audioVolumeLevel.toFloat().coerceIn(0f, 1f)
            )
        )
        cellTowerRepository.setExternalLookupConsent(cloudPrefs.openCellIdConsent)
        val refreshSec = cloudPrefs.telemetryRefreshSeconds.toInt().coerceIn(0, 3600)
        _systemState.update { it.copy(autoRefreshIntervalSec = refreshSec) }
        startAutoRefresh()
    }

    fun attemptSilentCloudSignIn(context: Context) {
        if (!GoogleAuthManager.isFirebaseConfigured(context)) return
        GoogleAuthManager.attemptAutoSignIn(
            context = context,
            scope = viewModelScope,
            onAuthSuccess = {
                _cloudAuthState.update { it.copy(errorMessage = null) }
            },
            onUnauthenticated = {
                // Silent check leaves local offline mode untouched
            }
        )
    }

    fun signInWithGoogle(context: Context) {
        _cloudAuthState.update { it.copy(isBusy = true, errorMessage = null) }
        GoogleAuthManager.signInWithGoogle(
            context = context,
            scope = viewModelScope,
            onAuthSuccess = {
                _cloudAuthState.update { it.copy(isBusy = false, errorMessage = null) }
            },
            onAuthCancelled = {
                _cloudAuthState.update { it.copy(isBusy = false) }
            },
            onAuthError = { msg ->
                _cloudAuthState.update { it.copy(isBusy = false, errorMessage = msg) }
            }
        )
    }

    fun signOutFromCloud(context: Context) {
        _cloudAuthState.update { it.copy(isBusy = true, errorMessage = null) }
        GoogleAuthManager.signOut(
            context = context,
            scope = viewModelScope,
            onBeforeAuthSignOut = {
                activeCloudUid = null
                cloudSessionJob?.cancel()
                cloudSessionJob = null
                manualCloudSyncJob?.cancel()
                manualCloudSyncJob = null
            },
            onSignOutComplete = {
                _cloudAuthState.update {
                    it.copy(
                        isSignedIn = false,
                        uid = null,
                        displayName = null,
                        email = null,
                        isBusy = false,
                        errorMessage = null
                    )
                }
                _cloudEvidenceState.value = CloudStreamState.Success(emptyList())
                _cloudFindingsState.value = CloudStreamState.Success(emptyList())
                _cloudSyncSummary.value = CloudSyncSummary(
                    status = CloudSyncStatus.OFFLINE_LOCAL_ONLY,
                    lastSyncLabel = "Offline / Local Only"
                )
            }
        )
    }

    fun dismissCloudAuthError() {
        _cloudAuthState.update { it.copy(errorMessage = null) }
    }

    fun syncNowToCloud() {
        val repo = cloudSyncRepository ?: return
        if (!_cloudAuthState.value.isSignedIn) return
        manualCloudSyncJob?.cancel()
        manualCloudSyncJob = viewModelScope.launch {
            performCloudSyncInternal(repo)
        }
    }

    private fun scheduleCloudPreferencesSync() {
        val repo = cloudSyncRepository ?: return
        if (!_cloudAuthState.value.isSignedIn || activeCloudUid == null) return
        viewModelScope.launch {
            repo.syncPreferences(
                dnsConfig = vpnRepository.vpnState.value.dnsBlockerConfig,
                notificationPrefs = notificationRepository.preferences.value,
                audioPrefs = audioPreferencesRepository.preferences.value,
                telemetryRefreshSeconds = _systemState.value.autoRefreshIntervalSec,
                openCellIdConsent = cellTowerRepository.config.value.externalLookupConsentEnabled
            )
        }
    }

    private suspend fun performCloudSyncInternal(repo: FirestoreSyncRepository) {
        _cloudSyncSummary.update { it.copy(status = CloudSyncStatus.SYNCING, errorMessage = null) }
        val prefsResult = repo.syncPreferences(
            dnsConfig = vpnRepository.vpnState.value.dnsBlockerConfig,
            notificationPrefs = notificationRepository.preferences.value,
            audioPrefs = audioPreferencesRepository.preferences.value,
            telemetryRefreshSeconds = _systemState.value.autoRefreshIntervalSec,
            openCellIdConsent = cellTowerRepository.config.value.externalLookupConsentEnabled
        )
        val localLogs = withContext(Dispatchers.IO) {
            database.evidenceLogDao().getSnapshotLogs(50)
        }
        val evidenceResult = repo.syncEvidenceLogs(localLogs)
        val findingsResult = repo.syncSecurityFindings(
            anomalies = cellAnomalyDetector.recentFindings.value,
            events = securityRepository.securityEvents.value
        )
        val user = Firebase.auth.currentUser
        if (user != null) {
            repo.upsertUserProfile(user.displayName, user.email)
        }

        val firstFailure = prefsResult.exceptionOrNull()
            ?: evidenceResult.exceptionOrNull()
            ?: findingsResult.exceptionOrNull()
        if (firstFailure != null) {
            _cloudSyncSummary.update {
                it.copy(
                    status = CloudSyncStatus.ERROR,
                    errorMessage = firstFailure.localizedMessage ?: "Cloud sync failed."
                )
            }
        } else {
            val timestamp = formatUtcTimestamp(System.currentTimeMillis())
            _cloudSyncSummary.update { current ->
                current.copy(
                    status = CloudSyncStatus.SYNCED,
                    syncedEvidenceCount = maxOf(current.syncedEvidenceCount, evidenceResult.getOrDefault(0)),
                    syncedFindingsCount = maxOf(current.syncedFindingsCount, findingsResult.getOrDefault(0)),
                    preferencesSynced = true,
                    lastSyncLabel = "Synced $timestamp",
                    errorMessage = null
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        autoRefreshJob?.cancel()
        geminiJob?.cancel()
        cloudSessionJob?.cancel()
        manualCloudSyncJob?.cancel()
        bridgeReceiver?.let {
            sharedRepo.telephonyBridge.unregisterScopedReceiver(getApplication(), it)
            bridgeReceiver = null
        }
        compassCollector.stop()
        locationCollector.stopListening()
        bleCollector.stopScan()
        wifiCollector.release()
        audioManager.release()
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
