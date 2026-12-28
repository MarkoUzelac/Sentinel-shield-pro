package com.uzylabs.sentinelshield.prosec.telemetry

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.telephony.CellInfo
import android.telephony.CellSignalStrength
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthWcdma
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.uzylabs.sentinelshield.prosec.MainActivity
import com.uzylabs.sentinelshield.prosec.model.CellSignalMetric
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * CellTelemetryService — Android Foreground Service for continuous cellular RF telemetry.
 *
 * Implements real TelephonyManager listeners (TelephonyCallback on API 31+ and PhoneStateListener
 * on API < 31) across all active SIM subscriptions via createForSubscriptionId(), plus throttled
 * TelephonyManager.requestCellInfoUpdate() on API 29+ to capture LTE, 5G NR, WCDMA, GSM,
 * TD-SCDMA, and CDMA CellInfo in real time without fallback mocks.
 *
 * Updates the shared SentinelTelemetryRepository StateFlow, emits scoped in-app telemetry
 * broadcasts, and schedules battery-conscious WorkManager periodic backups without holding
 * indefinite wake locks.
 */
class CellTelemetryService : Service() {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("CellTelemetryService", "Uncaught coroutine exception", throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)
    private val telephonyExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val stateMutex = Mutex()

    private lateinit var cellularRepository: CellularRepository
    private lateinit var sharedRepository: SentinelTelemetryRepository
    private var telephonyManager: TelephonyManager? = null

    private val api31CallbacksBySubId = ConcurrentHashMap<Int, Pair<TelephonyManager, Any>>()
    @Suppress("DEPRECATION")
    private val legacyListenersBySubId = ConcurrentHashMap<Int, Pair<TelephonyManager, PhoneStateListener>>()
    private val latestCellsBySubId = ConcurrentHashMap<Int, List<CellInfo>>()
    private var adaptiveRefreshJob: Job? = null
    @Volatile
    private var isStarted = false
    @Volatile
    private var isStopping = false
    @Volatile
    private var activeStartId = 0

    override fun onCreate() {
        super.onCreate()
        cellularRepository = CellularRepository(applicationContext)
        sharedRepository = SentinelTelemetryRepository.getInstance(applicationContext)
        telephonyManager = getSystemService(TelephonyManager::class.java)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always enter foreground immediately BEFORE any logic, intent branching, or locking
        // to prevent ForegroundServiceDidNotStartInTimeException on rapid Start -> Stop taps.
        val fgStarted = startForegroundCompat(
            buildForegroundNotification(snapshot = null, fastPlaceholder = true)
        )

        val action = intent?.action
        val startResult = runBlocking {
            stateMutex.withLock {
                when (action) {
                    ACTION_STOP_SERVICE -> {
                        isStopping = true
                        if (isStarted) {
                            stopActiveMonitoringLocked()
                        } else {
                            adaptiveRefreshJob?.cancel()
                            adaptiveRefreshJob = null
                            sharedRepository.updateServiceRunning(isRunning = false)
                        }
                        runCatching {
                            ServiceCompat.stopForeground(
                                this@CellTelemetryService,
                                ServiceCompat.STOP_FOREGROUND_REMOVE
                            )
                        }
                        runCatching { stopSelf() }
                        return@withLock START_NOT_STICKY
                    }
                    ACTION_DISABLE_WORKMANAGER -> {
                        runCatching { cancelBackgroundWorker(applicationContext) }
                        val currentlyRunning = isStarted && !isStopping
                        sharedRepository.updateServiceRunning(
                            isRunning = currentlyRunning,
                            workManagerScheduled = false
                        )
                        if (!currentlyRunning) {
                            isStopping = true
                            runCatching {
                                ServiceCompat.stopForeground(
                                    this@CellTelemetryService,
                                    ServiceCompat.STOP_FOREGROUND_REMOVE
                                )
                            }
                            runCatching { stopSelf() }
                        }
                        return@withLock if (currentlyRunning) START_STICKY else START_NOT_STICKY
                    }
                }

                if (!fgStarted) {
                    isStopping = true
                    stopActiveMonitoringLocked()
                    runCatching {
                        ServiceCompat.stopForeground(
                            this@CellTelemetryService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE
                        )
                    }
                    runCatching { stopSelf() }
                    return@withLock START_NOT_STICKY
                }

                isStopping = false
                activeStartId = startId
                if (!isStarted) {
                    isStarted = true
                    runCatching { registerTelephonyListeners() }
                    startAdaptiveBatteryAwareUpdates()
                    // The idle check is a separate opt-in. Starting the monitor must not turn it on.
                    if (CellTelemetryWorker.isIdleSyncEnabled(applicationContext)) {
                        runCatching { scheduleBackgroundWorker(applicationContext) }
                    }
                }

                sharedRepository.updateServiceRunning(
                    isRunning = true,
                    batteryMode = resolveBatteryModeLabel(),
                    workManagerScheduled = runCatching {
                        CellTelemetryWorker.isIdleSyncEnabled(applicationContext)
                    }.getOrDefault(false)
                )
                START_STICKY
            }
        }

        if (startResult == START_STICKY && action != ACTION_DISABLE_WORKMANAGER) {
            launchInitialSnapshotCapture(startId)
        }
        return startResult
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        // Finish cleanup before cancelling the scope so listeners cannot leak
        // and the shared repository cannot remain in the running state.
        isStopping = true
        try {
            runBlocking {
                stateMutex.withLock {
                    stopActiveMonitoringLocked()
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("CellTelemetryService", "Failed to clean up telemetry service", e)
        } finally {
            serviceScope.cancel()
            runCatching { telephonyExecutor.shutdownNow() }
            super.onDestroy()
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onTimeout(startId: Int) {
        stopSelfAndCleanup()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelfAndCleanup()
    }

    private fun stopSelfAndCleanup() {
        runCatching {
            runBlocking {
                stateMutex.withLock {
                    isStopping = true
                    stopActiveMonitoringLocked()
                    runCatching {
                        ServiceCompat.stopForeground(
                            this@CellTelemetryService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE
                        )
                    }
                    runCatching { stopSelf() }
                }
            }
        }
    }

    private fun stopActiveMonitoringLocked() {
        runCatching { unregisterTelephonyListeners() }
        adaptiveRefreshJob?.cancel()
        adaptiveRefreshJob = null
        isStarted = false
        sharedRepository.updateServiceRunning(isRunning = false)
    }

    private fun launchInitialSnapshotCapture(requestStartId: Int) {
        serviceScope.launch {
            val initialSnapshot = runCatching { cellularRepository.getCellularSnapshot() }
                .getOrElse {
                    CellularSnapshot(
                        capturedAt = "UNAVAILABLE",
                        status = com.uzylabs.sentinelshield.prosec.model.EvidenceStatus.UNAVAILABLE,
                        provenance = "telephony_error",
                        freshnessMs = null
                    )
                }
            val shouldPublish = stateMutex.withLock {
                isStarted && !isStopping && activeStartId == requestStartId
            }
            if (!shouldPublish) return@launch
            sharedRepository.ingestCellSnapshot(initialSnapshot, fromServiceCallback = false)
            updateNotification(initialSnapshot)
            runCatching { broadcastTelemetryUpdate(initialSnapshot) }
        }
    }

    private fun startForegroundCompat(notification: Notification): Boolean {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }

        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun resolveMonitoredManagers(defaultTm: TelephonyManager): List<Pair<Int, TelephonyManager>> {
        val subscriptions = if (cellularRepository.hasPhoneStatePermission()) {
            cellularRepository.getActiveSubscriptions()
        } else {
            emptyList()
        }
        if (subscriptions.isEmpty()) {
            return listOf(DEFAULT_SUB_KEY to defaultTm)
        }
        val scoped = subscriptions.mapNotNull { sub ->
            try {
                sub.subscriptionId to defaultTm.createForSubscriptionId(sub.subscriptionId)
            } catch (_: SecurityException) {
                null
            } catch (_: UnsupportedOperationException) {
                null
            } catch (_: RuntimeException) {
                null
            }
        }
        return if (scoped.isNotEmpty()) scoped else listOf(DEFAULT_SUB_KEY to defaultTm)
    }

    private fun registerTelephonyListeners() {
        val tm = telephonyManager ?: return
        if (!cellularRepository.hasTelephonyHardware() || !cellularRepository.hasLocationPermissionForCellInfo()) {
            return
        }

        if (cellularRepository.hasPhoneStatePermission()) {
            cellularRepository.subscriptionManager.registerSubscriptionsChangedListener(telephonyExecutor) {
                if (!isStarted || isStopping) return@registerSubscriptionsChangedListener
                serviceScope.launch {
                    stateMutex.withLock {
                        if (!isStarted || isStopping) return@withLock
                        unregisterTelephonyCallbacksOnly()
                        val updatedTargets = resolveMonitoredManagers(tm)
                        for ((subKey, subTm) in updatedTargets) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                registerApi31Callback(subKey, subTm)
                            } else {
                                registerLegacyListener(subKey, subTm)
                            }
                        }
                    }
                }
            }
        }

        val targets = resolveMonitoredManagers(tm)
        for ((subKey, subTm) in targets) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                registerApi31Callback(subKey, subTm)
            } else {
                registerLegacyListener(subKey, subTm)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun registerApi31Callback(subKey: Int, tm: TelephonyManager) {
        if (api31CallbacksBySubId.containsKey(subKey)) return
        val fullCallback = object : TelephonyCallback(),
            TelephonyCallback.CellInfoListener,
            TelephonyCallback.SignalStrengthsListener,
            TelephonyCallback.ServiceStateListener,
            TelephonyCallback.DisplayInfoListener {

            override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
                handleSubscriptionCellInfos(subKey, cellInfo, source = "Android TelephonyCallback (Real-Time)")
            }

            override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                val metrics = extractSignalMetrics(signalStrength)
                sharedRepository.updateCellularRadioState(liveSignalMetrics = metrics)
                val snapshot = cellularRepository.getCellularSnapshot()
                handleSnapshotUpdate(snapshot)
            }

            override fun onServiceStateChanged(serviceState: ServiceState) {
                val operatorAlpha = try {
                    if (cellularRepository.hasLocationPermissionForCellInfo() || cellularRepository.hasPhoneStatePermission()) {
                        serviceState.operatorAlphaLong?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                } catch (_: SecurityException) {
                    null
                }
                sharedRepository.updateCellularRadioState(
                    serviceStateLabel = mapServiceState(serviceState.state),
                    isRoaming = serviceState.roaming,
                    operatorAlpha = operatorAlpha
                )
                requestModemCellInfoUpdate()
            }

            override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                sharedRepository.updateCellularRadioState(
                    overrideNetworkType = mapOverrideNetworkType(telephonyDisplayInfo.overrideNetworkType)
                )
            }
        }

        val cellOnlyCallback = object : TelephonyCallback(),
            TelephonyCallback.CellInfoListener,
            TelephonyCallback.SignalStrengthsListener {

            override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
                handleSubscriptionCellInfos(subKey, cellInfo, source = "Android TelephonyCallback (Real-Time)")
            }

            override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                val metrics = extractSignalMetrics(signalStrength)
                sharedRepository.updateCellularRadioState(liveSignalMetrics = metrics)
                val snapshot = cellularRepository.getCellularSnapshot()
                handleSnapshotUpdate(snapshot)
            }
        }

        val preferredCallback = if (cellularRepository.hasPhoneStatePermission()) fullCallback else cellOnlyCallback
        try {
            tm.registerTelephonyCallback(telephonyExecutor, preferredCallback)
            api31CallbacksBySubId[subKey] = tm to preferredCallback
        } catch (_: SecurityException) {
            if (preferredCallback !== cellOnlyCallback) {
                try {
                    tm.registerTelephonyCallback(telephonyExecutor, cellOnlyCallback)
                    api31CallbacksBySubId[subKey] = tm to cellOnlyCallback
                } catch (_: SecurityException) {
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
            // Device telephony limitation
        }
    }

    @Suppress("DEPRECATION")
    private fun registerLegacyListener(subKey: Int, tm: TelephonyManager) {
        if (legacyListenersBySubId.containsKey(subKey)) return
        val listener = object : PhoneStateListener() {
            @Deprecated("Deprecated in Java")
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>?) {
                if (!cellInfo.isNullOrEmpty()) {
                    handleSubscriptionCellInfos(subKey, cellInfo, source = "Android PhoneStateListener (Real-Time)")
                }
            }

            @Deprecated("Deprecated in Java")
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {
                val metrics = signalStrength?.let { extractSignalMetrics(it) }
                if (metrics != null) {
                    sharedRepository.updateCellularRadioState(liveSignalMetrics = metrics)
                }
                val snapshot = cellularRepository.getCellularSnapshot()
                handleSnapshotUpdate(snapshot)
            }

            @Deprecated("Deprecated in Java")
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onServiceStateChanged(serviceState: ServiceState?) {
                if (serviceState != null) {
                    val operatorAlpha = try {
                        if (cellularRepository.hasFineLocationPermission() || cellularRepository.hasPhoneStatePermission()) {
                            serviceState.operatorAlphaLong?.takeIf { it.isNotBlank() }
                        } else {
                            null
                        }
                    } catch (_: SecurityException) {
                        null
                    }
                    sharedRepository.updateCellularRadioState(
                        serviceStateLabel = mapServiceState(serviceState.state),
                        isRoaming = serviceState.roaming,
                        operatorAlpha = operatorAlpha
                    )
                }
            }
        }

        val events = PhoneStateListener.LISTEN_CELL_INFO or
            PhoneStateListener.LISTEN_SIGNAL_STRENGTHS or
            if (cellularRepository.hasPhoneStatePermission()) PhoneStateListener.LISTEN_SERVICE_STATE else 0
        try {
            tm.listen(listener, events)
            legacyListenersBySubId[subKey] = tm to listener
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    private fun unregisterTelephonyCallbacksOnly() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            api31CallbacksBySubId.values.forEach { (tm, cbObj) ->
                val cb = cbObj as? TelephonyCallback ?: return@forEach
                try {
                    tm.unregisterTelephonyCallback(cb)
                } catch (_: Exception) {
                }
            }
            api31CallbacksBySubId.clear()
        } else {
            @Suppress("DEPRECATION")
            legacyListenersBySubId.values.forEach { (tm, listener) ->
                try {
                    @Suppress("DEPRECATION")
                    tm.listen(listener, PhoneStateListener.LISTEN_NONE)
                } catch (_: Exception) {
                }
            }
            legacyListenersBySubId.clear()
        }
    }

    private fun unregisterTelephonyListeners() {
        cellularRepository.subscriptionManager.unregisterSubscriptionsChangedListener()
        unregisterTelephonyCallbacksOnly()
        latestCellsBySubId.clear()
    }

    /**
     * Battery-efficient adaptive update loop:
     * Uses TelephonyManager.requestCellInfoUpdate on API 29+ with dynamic backoff when
     * Android Power Save mode or low battery is active, without holding wake locks.
     */
    private fun startAdaptiveBatteryAwareUpdates() {
        adaptiveRefreshJob?.cancel()
        adaptiveRefreshJob = serviceScope.launch {
            while (isActive) {
                val intervalMs = computeAdaptiveIntervalMs()
                val shouldRun = stateMutex.withLock {
                    if (!isStarted || isStopping) {
                        false
                    } else {
                        sharedRepository.updateServiceRunning(
                            isRunning = true,
                            batteryMode = resolveBatteryModeLabel()
                        )
                        true
                    }
                }
                if (!shouldRun) break
                requestModemCellInfoUpdate()
                delay(intervalMs)
            }
        }
    }

    private fun requestModemCellInfoUpdate() {
        if (!isStarted || isStopping) return
        val tm = telephonyManager ?: return
        if (!cellularRepository.hasTelephonyHardware() || !cellularRepository.hasLocationPermissionForCellInfo()) {
            return
        }
        if (!cellularRepository.isLocationServicesEnabled()) {
            handleSnapshotUpdate(cellularRepository.getCellularSnapshot())
            return
        }

        val targets = resolveMonitoredManagers(tm)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            for ((subKey, subTm) in targets) {
                try {
                    subTm.requestCellInfoUpdate(telephonyExecutor, object : TelephonyManager.CellInfoCallback() {
                        override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                            handleSubscriptionCellInfos(
                                subKey = subKey,
                                rawCellInfos = cellInfo,
                                source = "Android TelephonyManager.requestCellInfoUpdate"
                            )
                        }

                        override fun onError(errorCode: Int, detail: Throwable?) {
                            val fallbackSnapshot = cellularRepository.getCellularSnapshot()
                            val errorProvenance = CellInfoIngestionEngine.mapCellInfoUpdateErrorProvenance(errorCode)
                            val annotated = if (fallbackSnapshot.cells.isEmpty()) {
                                fallbackSnapshot.copy(provenance = errorProvenance)
                            } else {
                                fallbackSnapshot
                            }
                            handleSnapshotUpdate(annotated)
                        }
                    })
                } catch (_: SecurityException) {
                } catch (_: Exception) {
                }
            }
        } else {
            val snapshot = cellularRepository.getCellularSnapshot()
            handleSnapshotUpdate(snapshot)
        }
    }

    private fun handleSubscriptionCellInfos(subKey: Int, rawCellInfos: List<CellInfo>, source: String) {
        latestCellsBySubId[subKey] = rawCellInfos.toList()
        val taggedAll = latestCellsBySubId.entries.flatMap { (key, list) ->
            val actualSubId = if (key == DEFAULT_SUB_KEY) null else key
            list.map { actualSubId to it }
        }
        val snapshot = cellularRepository.buildSnapshotFromTaggedCellInfos(
            taggedRawCellInfos = taggedAll,
            source = source
        )
        handleSnapshotUpdate(snapshot)
    }

    private fun handleSnapshotUpdate(snapshot: CellularSnapshot) {
        if (!isStarted || isStopping) return
        sharedRepository.ingestCellSnapshot(snapshot, fromServiceCallback = true)
        updateNotification(snapshot)
        broadcastTelemetryUpdate(snapshot)
    }

    private fun extractSignalMetrics(signalStrength: SignalStrength): List<CellSignalMetric> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        return signalStrength.cellSignalStrengths.mapNotNull { css: CellSignalStrength ->
            when (css) {
                is CellSignalStrengthNr -> CellSignalMetric(
                    technology = "NR",
                    dbm = css.dbm.takeUnless { it == CellInfo.UNAVAILABLE },
                    level = css.level,
                    rsrp = css.ssRsrp.takeUnless { it == CellInfo.UNAVAILABLE },
                    rsrq = css.ssRsrq.takeUnless { it == CellInfo.UNAVAILABLE },
                    sinr = css.ssSinr.takeUnless { it == CellInfo.UNAVAILABLE }
                )
                is CellSignalStrengthLte -> CellSignalMetric(
                    technology = "LTE",
                    dbm = css.dbm.takeUnless { it == CellInfo.UNAVAILABLE },
                    level = css.level,
                    rsrp = css.rsrp.takeUnless { it == CellInfo.UNAVAILABLE },
                    rsrq = css.rsrq.takeUnless { it == CellInfo.UNAVAILABLE },
                    sinr = css.rssnr.takeUnless { it == CellInfo.UNAVAILABLE }
                )
                is CellSignalStrengthWcdma -> CellSignalMetric(
                    technology = "WCDMA",
                    dbm = css.dbm.takeUnless { it == CellInfo.UNAVAILABLE },
                    level = css.level
                )
                else -> null
            }
        }
    }

    private fun mapServiceState(state: Int): String = when (state) {
        ServiceState.STATE_IN_SERVICE -> "IN_SERVICE"
        ServiceState.STATE_OUT_OF_SERVICE -> "OUT_OF_SERVICE"
        ServiceState.STATE_EMERGENCY_ONLY -> "EMERGENCY_ONLY"
        ServiceState.STATE_POWER_OFF -> "RADIO_POWER_OFF"
        else -> "UNKNOWN"
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun mapOverrideNetworkType(overrideType: Int): String = when (overrideType) {
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> "5G_NR_NSA"
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> "5G_NR_ADVANCED"
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> "4G_LTE_CA"
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> "4G_LTE_ADV_PRO"
        else -> "NONE"
    }

    private fun broadcastTelemetryUpdate(snapshot: CellularSnapshot) {
        if (!isStarted || isStopping) return
        val serving = snapshot.servingCell
        val activeTechs = snapshot.cells.map { it.technology }.distinct().toTypedArray()
        val readiness = cellularRepository.evaluateReadiness()
        sharedRepository.telephonyBridge.publish(
            snapshot = snapshot,
            readiness = readiness,
            collectorNode = "CellTelemetryService",
            dispatchIpcBroadcast = true
        )
        val broadcastIntent = Intent(ACTION_CELL_TELEMETRY_UPDATED).apply {
            setPackage(packageName)
            putExtra(EXTRA_CELL_COUNT, snapshot.cells.size)
            putExtra(EXTRA_SERVING_TECH, serving?.technology ?: "UNAVAILABLE")
            putExtra(EXTRA_SERVING_CELL_ID, serving?.cellId ?: -1L)
            putExtra(EXTRA_SERVING_DBM, serving?.signalDbm ?: Int.MIN_VALUE)
            putExtra(EXTRA_ACTIVE_TECHS, activeTechs)
            putExtra(EXTRA_CAPTURED_AT, snapshot.capturedAt)
        }
        sendBroadcast(broadcastIntent)
        sharedRepository.updateServiceRunning(
            isRunning = isStarted && !isStopping,
            lastBroadcastTimestamp = snapshot.capturedAt
        )
    }

    private fun computeAdaptiveIntervalMs(): Long {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val isPowerSave = pm?.isPowerSaveMode == true
        val isScreenOn = pm?.isInteractive ?: true
        val batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
        val isCharging = bm?.isCharging == true

        return when {
            isPowerSave -> 30_000L
            !isScreenOn && !isCharging -> 30_000L
            !isCharging && batteryPct in 1..20 -> 25_000L
            !isCharging && batteryPct in 21..40 -> 15_000L
            else -> 10_000L
        }
    }

    private fun resolveBatteryModeLabel(): String {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val isPowerSave = pm?.isPowerSaveMode == true
        val isScreenOn = pm?.isInteractive ?: true
        val batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
        val isCharging = bm?.isCharging == true

        return when {
            isPowerSave -> "POWER_SAVER_THROTTLED (30s)"
            !isScreenOn && !isCharging -> "SCREEN_OFF_LOW_POWER (30s)"
            !isCharging && batteryPct in 1..20 -> "LOW_BATTERY_THROTTLED (25s)"
            else -> "ADAPTIVE_EVENT_DRIVEN (10s)"
        }
    }

    private fun updateNotification(snapshot: CellularSnapshot) {
        if (!isStarted || isStopping) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            nm.notify(NOTIFICATION_ID, buildForegroundNotification(snapshot))
        } catch (_: SecurityException) {
        }
    }

    private fun buildForegroundNotification(
        snapshot: CellularSnapshot?,
        fastPlaceholder: Boolean = false
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, CellTelemetryService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val serving = snapshot?.servingCell
        val title = if (serving != null) {
            "Sentinel Shield · ${serving.technology} Active"
        } else {
            "Sentinel Shield · RF Monitor Active"
        }
        val body = if (serving != null) {
            val dbm = serving.signalDbm?.let { "$it dBm" } ?: "N/A"
            val cid = serving.cellId?.toString() ?: "N/A"
            "Serving ID: $cid ($dbm) · ${snapshot.cells.size} cells observed"
        } else if (fastPlaceholder) {
            "Initializing cellular RF telemetry monitor..."
        } else {
            "Listening for cellular CellInfo updates (${resolveBatteryModeLabel()})"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(body)
            .setSmallIcon(com.uzylabs.sentinelshield.prosec.R.drawable.ic_sentinel_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Monitor", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Cellular RF Telemetry Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Continuous cellular signal and tower observation service"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val DEFAULT_SUB_KEY = -1
        const val CHANNEL_ID = "sentinel_cell_telemetry"
        const val NOTIFICATION_ID = 4109

        const val ACTION_START_SERVICE = "com.uzylabs.sentinelshield.prosec.telemetry.action.START_CELL_TELEMETRY"
        const val ACTION_STOP_SERVICE = "com.uzylabs.sentinelshield.prosec.telemetry.action.STOP_CELL_TELEMETRY"
        const val ACTION_STOP = ACTION_STOP_SERVICE
        const val ACTION_DISABLE_WORKMANAGER = "com.uzylabs.sentinelshield.prosec.telemetry.action.DISABLE_WORKMANAGER"
        const val ACTION_CELL_TELEMETRY_UPDATED = "com.uzylabs.sentinelshield.prosec.telemetry.CELL_TELEMETRY_UPDATED"

        const val EXTRA_CELL_COUNT = "extra_cell_count"
        const val EXTRA_SERVING_TECH = "extra_serving_tech"
        const val EXTRA_SERVING_CELL_ID = "extra_serving_cell_id"
        const val EXTRA_SERVING_DBM = "extra_serving_dbm"
        const val EXTRA_ACTIVE_TECHS = "extra_active_techs"
        const val EXTRA_CAPTURED_AT = "extra_captured_at"

        fun start(context: Context) {
            val intent = Intent(context, CellTelemetryService::class.java).apply {
                action = ACTION_START_SERVICE
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: SecurityException) {
                SentinelTelemetryRepository.getInstance(context).updateServiceRunning(isRunning = false)
            } catch (_: IllegalStateException) {
                SentinelTelemetryRepository.getInstance(context).updateServiceRunning(isRunning = false)
            } catch (_: Exception) {
                SentinelTelemetryRepository.getInstance(context).updateServiceRunning(isRunning = false)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CellTelemetryService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            try {
                context.startService(intent)
            } catch (_: IllegalStateException) {
                runCatching { context.stopService(Intent(context, CellTelemetryService::class.java)) }
                SentinelTelemetryRepository.getInstance(context).updateServiceRunning(isRunning = false)
            } catch (_: Exception) {
                runCatching { context.stopService(Intent(context, CellTelemetryService::class.java)) }
                SentinelTelemetryRepository.getInstance(context).updateServiceRunning(isRunning = false)
            }
        }

        fun scheduleBackgroundWorker(context: Context) {
            CellTelemetryWorker.schedulePeriodicSync(context)
        }

        fun cancelBackgroundWorker(context: Context) {
            CellTelemetryWorker.cancelPeriodicSync(context)
        }
    }
}
