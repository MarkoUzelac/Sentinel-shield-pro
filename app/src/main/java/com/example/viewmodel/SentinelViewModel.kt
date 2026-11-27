package com.example.viewmodel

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
import com.example.ai.GeminiAnalysisState
import com.example.ai.GeminiApiService
import com.example.data.local.CachedCellTowerEntity
import com.example.data.local.EvidenceExportManager
import com.example.data.local.EvidenceLogEntity
import com.example.data.local.NotificationLogEntity
import com.example.data.local.SentinelDatabase
import com.example.audio.*
import com.example.model.*
import com.example.repositories.*
import com.example.telemetry.*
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
import java.util.concurrent.atomic.AtomicBoolean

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
    val angleDegrees: Float,
    val distanceNormalized: Float,
    val isLocationVerified: Boolean = false,
    val distanceMeters: Double? = null,
    val details: String,
    val timestamp: String,
    val rawPayload: Any
)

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
    val cellRepository = com.example.data.CellRepository(database.persistenceCellDao())
    val audioPreferencesRepository = AudioPreferencesRepository(application)
    val audioManager = SentinelAudioManager.getInstance(application, audioPreferencesRepository)
    val cellAnomalyDetector = CellAnomalyDetector(
        evidenceLogDao = database.evidenceLogDao(),
        coroutineScope = viewModelScope,
        onAnomalyTriggered = { finding ->
            when (finding.riskLevel) {
                CellAnomalyRiskLevel.CRITICAL_ANOMALY -> {
                    if (finding.type == CellAnomalyType.TAC_MUTATION_SAME_CELL) {
                        audioManager.playAnomaly(SentinelSoundEffect.IMSI_WARNING, finding.id)
                    } else {
                        audioManager.playAnomaly(SentinelSoundEffect.DETECTION_CRITICAL, finding.id)
                    }
                }
                CellAnomalyRiskLevel.HIGH_ANOMALY -> {
                    audioManager.playAnomaly(SentinelSoundEffect.CELLULAR_ANOMALY, finding.id)
                }
                else -> {
                    audioManager.playAnomaly(SentinelSoundEffect.DETECTION_LOW, finding.id, cooldownMs = 120_000L)
                }
            }
        }
    )
    private val geminiApiService = GeminiApiService()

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
    val persistedCellTelemetry: StateFlow<List<com.example.persistence.CellEntity>> =
        cellRepository.latestTelemetry
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val audioPrefs: StateFlow<AudioPreferences> = audioPreferencesRepository.preferences
    val cellAnomalyRisk: StateFlow<CellAnomalyRiskLevel> = cellAnomalyDetector.currentRiskLevel
    val cellAnomalies: StateFlow<List<CellAnomalyFinding>> = cellAnomalyDetector.recentFindings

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
    private val scanInProgress = AtomicBoolean(false)

    init {
        observeReactiveCollectors()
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
                    val threats = threatEngine.analyze(snapshot, current.wifi, current.network, current.vpn)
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
                _systemState.update { it.copy(ble = ble) }
            }
        }
    }

    /**
     * Runs genuine, sequential hardware/OS/permission verification across all 10 subsystems.
     * Never fakes READY status.
     */
    fun runInitializationAudit() {
        viewModelScope.launch {
            _initCompleted.value = false
            try {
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
            val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val cellSnap = withContext(Dispatchers.IO) { cellularCollector.collect() }
            sharedRepo.ingestCellSnapshot(cellSnap, fromServiceCallback = false)
            val cellStatus = when {
                tm == null -> InitStepStatus.HARDWARE_UNSUPPORTED to "TelephonyManager unavailable"
                !permissionRepository.hasPhoneState() || !permissionRepository.hasFineLocation() ->
                    InitStepStatus.PERMISSION_REQUIRED to "READ_PHONE_STATE + Fine Location needed"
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
            val hasBleScanPermission = permissionRepository.hasBluetoothScan()
            val adapterEnabled = try {
                adapter?.isEnabled
            } catch (_: SecurityException) {
                null
            }
            val bleStatus = when {
                adapter == null -> InitStepStatus.HARDWARE_UNSUPPORTED to "Bluetooth adapter absent"
                !hasBleScanPermission -> InitStepStatus.PERMISSION_REQUIRED to "BLUETOOTH_SCAN denied"
                adapterEnabled == false -> InitStepStatus.DISABLED to "Bluetooth radio disabled"
                bleEv.isScanning -> InitStepStatus.READY to "BLE scanner active (${bleEv.devices.size} devices cached)"
                adapterEnabled == null && !permissionRepository.hasBluetoothConnect() ->
                    InitStepStatus.UNAVAILABLE to "Bluetooth radio state unavailable without BLUETOOTH_CONNECT"
                else -> InitStepStatus.READY to "BLE scanner ready (${bleEv.devices.size} devices cached)"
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
                ocCfg.apiKeyConfigured -> InitStepStatus.READY to "OpenCellID API key ready (${ocCfg.cachedTowerCount} cached)"
                ocCfg.cachedTowerCount > 0 -> InitStepStatus.READY to "${ocCfg.cachedTowerCount} cached towers (configure OpenCellID key for live lookup)"
                else -> InitStepStatus.UNAVAILABLE to "OpenCellID API key not configured in Settings"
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
            _showPermissionWizard.value = permissionRepository.refresh().hasCriticalMissing
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val detail = "Initialization interrupted: ${failure.javaClass.simpleName}"
                _initSteps.update { steps ->
                    steps.map { step ->
                        if (step.status == InitStepStatus.INITIALIZING) {
                            step.copy(status = InitStepStatus.UNAVAILABLE, detail = detail)
                        } else {
                            step
                        }
                    }
                }
                recordScanFailure(
                    status = "INITIALIZATION_FAILED",
                    measurement = detail,
                    details = failure.message ?: "No details available"
                )
            } finally {
                _initCompleted.value = true
                _showPermissionWizard.value = runCatching {
                    permissionRepository.refresh().hasCriticalMissing
                }.getOrDefault(true)
            }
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
        }
        refreshAllTelemetry()
    }

    /**
     * Executes a single guarded telemetry refresh. Automatic refreshes are silent;
     * only an explicit user initiated scan plays the scan lifecycle cues.
     */
    fun refreshAllTelemetry(manual: Boolean = false) {
        if (!scanInProgress.compareAndSet(false, true)) return
        _systemState.update { it.copy(isRefreshing = true) }
        manualScanJob = viewModelScope.launch {
            try {
                if (manual) audioManager.play(SentinelSoundEffect.SCAN_START)
                permissionRepository.refresh()
                vpnRepository.refreshSystemPermissionAndDns()

                val cellularSnapshot = withContext(Dispatchers.IO) { cellularCollector.collect() }
                sharedRepo.ingestCellSnapshot(cellularSnapshot, fromServiceCallback = false)

                val gpsEvidence = locationRepository.refreshSnapshot()
                val wifiEvidence = withContext(Dispatchers.IO) { wifiRepository.refresh() }
                val bleEvidence = bluetoothRepository.startOrRefreshScan()
                val netAudit = withContext(Dispatchers.IO) { networkCollector.collect() }
                val battery = readBatteryEvidence()

                val latestCellular = sharedRepo.cellularSnapshot.value
                val threats = threatEngine.analyze(latestCellular, wifiEvidence, netAudit.network, netAudit.vpn)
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
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (security: SecurityException) {
                recordScanFailure(
                    status = "PERMISSION_CHANGED",
                    measurement = "A required Android permission was revoked during telemetry collection.",
                    details = security.javaClass.simpleName + ": " + (security.message ?: "No details available")
                )
            } catch (failure: Exception) {
                recordScanFailure(
                    status = "SCAN_FAILED",
                    measurement = "Telemetry scan failed: ${failure.javaClass.simpleName}",
                    details = failure.message ?: "No details available"
                )
            } finally {
                _systemState.update { it.copy(isRefreshing = false) }
                scanInProgress.set(false)
            }
        }
    }

    private suspend fun recordScanFailure(status: String, measurement: String, details: String) {
        try {
            val now = System.currentTimeMillis()
            database.evidenceLogDao().insertLog(
                EvidenceLogEntity(
                    domain = "SYSTEM",
                    timestampMs = now,
                    capturedAt = formatUtcTimestamp(now),
                    source = "SentinelViewModel",
                    measurement = measurement,
                    confidence = "SYSTEM_OBSERVED",
                    verificationStatus = status,
                    details = details
                )
            )
        } catch (_: Exception) {
            // A logging failure must not replace the original telemetry scan result.
        }
    }

    fun startManualScan() = refreshAllTelemetry(manual = true)

    fun playSound(effect: SentinelSoundEffect) = audioManager.play(effect)
    fun updateAudioPrefs(prefs: AudioPreferences) = audioPreferencesRepository.updatePreferences(prefs)
    fun resetAudioPrefs() = audioPreferencesRepository.resetToDefaults()
    fun runCellAnomalyAudit() = cellAnomalyDetector.audit(persistedCellTelemetry.value)

    fun startLocationAndGnss() = locationRepository.startTracking()
    fun stopLocationAndGnss() = locationRepository.stopTracking()

    fun setMapStyleMode(mode: MapStyleMode) = mapRepository.setStyleMode(mode)
    fun setSatelliteTileUrl(url: String) = mapRepository.setSatelliteTileUrl(url)
    fun getCurrentMapStyleJson(): String = mapRepository.getCurrentStyleJson()
    fun isLicensedSatelliteConfigured(): Boolean = mapRepository.isLicensedSatelliteConfigured()

    fun saveOpenCellIdKey(key: String) {
        viewModelScope.launch {
            cellTowerRepository.saveApiKey(key)
        }
    }

    fun setOpenCellIdExternalLookupsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cellTowerRepository.setExternalLookupsEnabled(enabled)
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

    fun updateNotificationPrefs(updated: NotificationPreferences) = notificationRepository.updatePreferences(updated)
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

    fun startTelemetryService() {
        permissionRepository.refresh()
        if (!permissionRepository.hasFineLocation() || !permissionRepository.hasPhoneState()) {
            _showPermissionWizard.value = true
            return
        }

        try {
            CellTelemetryService.start(getApplication())
        } catch (failure: Exception) {
            viewModelScope.launch {
                recordScanFailure(
                    status = "FOREGROUND_SERVICE_START_FAILED",
                    measurement = "Cellular foreground service could not be started",
                    details = failure.message ?: failure.javaClass.simpleName
                )
            }
        }
    }

    fun stopTelemetryService() = CellTelemetryService.stop(getApplication())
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
        val match = sharedRepo.cellEntities.value.find {
            it.cellId == cell.cellId && it.technology == cell.technology && it.pci == cell.pci
        } ?: sharedRepo.cellEntities.value.find { it.cellId == cell.cellId }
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
    }

    private fun startAutoRefresh() {
        autoRefreshJob?.cancel()
        val intervalSec = _systemState.value.autoRefreshIntervalSec
        if (intervalSec <= 0) return
        autoRefreshJob = viewModelScope.launch {
            while (true) {
                delay(intervalSec * 1000L)
                refreshAllTelemetry(manual = false)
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
            "${serving.technology}, signal dBm=${serving.signalDbm ?: "UNAVAILABLE"}"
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

    override fun onCleared() {
        super.onCleared()
        autoRefreshJob?.cancel()
        manualScanJob?.cancel()
        geminiJob?.cancel()
        compassCollector.stop()
        locationCollector.stopListening()
        bleCollector.stopScan()
        audioManager.release()
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
