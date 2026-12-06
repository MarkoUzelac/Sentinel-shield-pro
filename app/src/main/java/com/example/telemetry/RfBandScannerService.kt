package com.example.telemetry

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
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.telephony.CellInfo
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.local.EvidenceLogEntity
import com.example.data.local.SentinelDatabase
import com.example.model.CellularSnapshot
import com.example.model.RfBandScanSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * RfBandScannerService — Native Android Service component dedicated to scanning local RF
 * frequency bands (Cellular LTE/5G NR/WCDMA/GSM bands & Wi-Fi 2.4/5/6 GHz spectrum) and
 * computing the detected physical cell tower count by leveraging the existing Sentinel telemetry framework.
 */
class RfBandScannerService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): RfBandScannerService = this@RfBandScannerService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val stateMutex = Mutex()

    private lateinit var cellularRepository: CellularRepository
    private lateinit var wifiCollector: WifiCollector
    private lateinit var sharedRepository: SentinelTelemetryRepository
    private lateinit var database: SentinelDatabase
    private var telephonyManager: TelephonyManager? = null

    private var activeScanJob: Job? = null

    @Volatile
    private var isScanning = false

    @Volatile
    private var isStopping = false

    @Volatile
    private var activeStartId = 0

    override fun onCreate() {
        super.onCreate()
        cellularRepository = CellularRepository(applicationContext)
        wifiCollector = WifiCollector(applicationContext)
        sharedRepository = SentinelTelemetryRepository.getInstance(applicationContext)
        database = SentinelDatabase.getInstance(applicationContext)
        telephonyManager = getSystemService(TelephonyManager::class.java)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Enter foreground immediately before any logic or locking to satisfy Android 12+/14+ FGS rules.
        val fgStarted = startForegroundCompat(
            buildNotification(summary = null, fastPlaceholder = true)
        )

        val action = intent?.action ?: ACTION_SCAN_ONCE
        return runBlocking {
            stateMutex.withLock {
                if (action == ACTION_STOP_SCAN || action == ACTION_STOP) {
                    stopScanningLocked()
                    stopForegroundAndSelfLocked()
                    return@withLock START_NOT_STICKY
                }

                if (!fgStarted) {
                    stopScanningLocked(
                        diagnosticNote = "Foreground RF band scanner blocked by OS start-policy restriction."
                    )
                    stopForegroundAndSelfLocked()
                    return@withLock START_NOT_STICKY
                }

                isStopping = false
                isScanning = true
                activeStartId = startId
                activeScanJob?.cancel()

                val continuous = action == ACTION_START_CONTINUOUS
                sharedRepository.setRfBandScanning(
                    isScanning = true,
                    diagnosticNote = if (continuous) "Continuous RF band sweep active" else "Scanning local RF bands..."
                )

                activeScanJob = serviceScope.launch {
                    try {
                        if (continuous) {
                            while (isActive) {
                                val shouldContinue = stateMutex.withLock {
                                    isScanning && !isStopping && activeStartId == startId
                                }
                                if (!shouldContinue) break
                                performSingleBandScan(continuousMode = true)
                                delay(CONTINUOUS_SCAN_INTERVAL_MS)
                            }
                        } else {
                            performSingleBandScan(continuousMode = false)
                            stateMutex.withLock {
                                if (activeStartId == startId) {
                                    isScanning = false
                                    sharedRepository.setRfBandScanning(isScanning = false)
                                    stopForegroundAndSelfLocked()
                                }
                            }
                        }
                    } catch (_: CancellationException) {
                        // Normal cancellation via stop action
                    } catch (e: SecurityException) {
                        handleScanFailure(
                            startId,
                            "Permission denied during RF band scan: ${e.message ?: "ACCESS_FINE_LOCATION / READ_PHONE_STATE required"}"
                        )
                    } catch (e: Exception) {
                        handleScanFailure(
                            startId,
                            "RF band scan error (${e.javaClass.simpleName}): ${e.message ?: "unknown"}"
                        )
                    }
                }

                if (continuous) START_STICKY else START_NOT_STICKY
            }
        }
    }

    /**
     * Executes a single authentic RF band + tower scan using existing [CellularRepository]
     * (plus API 29+ modem `requestCellInfoUpdate`) and [WifiCollector], then updates
     * [SentinelTelemetryRepository.rfBandScanSummary].
     */
    suspend fun performSingleBandScan(continuousMode: Boolean = false): RfBandScanSummary {
        val cellularSnapshot = captureFreshCellularSnapshot()
        sharedRepository.ingestCellSnapshot(
            snapshot = cellularSnapshot,
            fromServiceCallback = cellularSnapshot.cells.isNotEmpty()
        )

        val wifiEvidence = runCatching { wifiCollector.collect() }.getOrNull()
        val diagnostic = when {
            !cellularRepository.hasFineLocationPermission() || !cellularRepository.hasPhoneStatePermission() ->
                "Location and Phone State permissions required to query cellular bands & towers."
            cellularSnapshot.cells.isEmpty() ->
                "Modem reported 0 cells (${cellularSnapshot.provenance})."
            else -> null
        }

        val summary = sharedRepository.updateRfBandScanSummary(
            cellular = cellularSnapshot,
            wifi = wifiEvidence,
            isScanning = continuousMode && isScanning && !isStopping,
            incrementScanCount = true,
            source = "RfBandScannerService",
            diagnosticNote = diagnostic
        )

        persistScanLog(summary)
        updateNotification(summary)
        broadcastScanResult(summary)
        return summary
    }

    private suspend fun captureFreshCellularSnapshot(): CellularSnapshot {
        val tm = telephonyManager
        val canQueryModem = tm != null &&
            cellularRepository.hasFineLocationPermission() &&
            cellularRepository.hasPhoneStatePermission()

        if (!canQueryModem || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return cellularRepository.getCellularSnapshot()
        }

        val callbackSnapshot = withTimeoutOrNull(MODEM_SCAN_TIMEOUT_MS) {
            suspendCancellableCoroutine<CellularSnapshot?> { cont ->
                try {
                    tm.requestCellInfoUpdate(scanExecutor, object : TelephonyManager.CellInfoCallback() {
                        override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                            if (cont.isActive) {
                                cont.resume(
                                    cellularRepository.buildSnapshotFromRawCellInfos(
                                        rawCellInfos = cellInfo,
                                        source = "RfBandScannerService (requestCellInfoUpdate)"
                                    )
                                )
                            }
                        }

                        override fun onError(errorCode: Int, detail: Throwable?) {
                            if (cont.isActive) {
                                cont.resume(null)
                            }
                        }
                    })
                } catch (_: SecurityException) {
                    if (cont.isActive) cont.resume(null)
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        return callbackSnapshot ?: cellularRepository.getCellularSnapshot()
    }

    private suspend fun handleScanFailure(requestStartId: Int, note: String) {
        stateMutex.withLock {
            if (activeStartId == requestStartId) {
                isScanning = false
                sharedRepository.setRfBandScanning(isScanning = false, diagnosticNote = note)
                stopForegroundAndSelfLocked()
            }
        }
    }

    private suspend fun persistScanLog(summary: RfBandScanSummary) {
        val nowMs = System.currentTimeMillis()
        runCatching {
            database.evidenceLogDao().insertLog(
                EvidenceLogEntity(
                    domain = "RF_SPECTRUM",
                    timestampMs = nowMs,
                    capturedAt = summary.lastScanAt ?: "UNAVAILABLE",
                    source = summary.source,
                    measurement = "${summary.detectedTowerCount} towers · ${summary.activeBandCount} bands",
                    confidence = summary.status.name,
                    verificationStatus = summary.status.name,
                    details = buildString {
                        append("ServingBand=${summary.servingBandLabel ?: "UNAVAILABLE"} ")
                        append("Cells=${summary.totalObservedCells} ")
                        append("Bands=${summary.bands.joinToString(",") { it.bandName }}")
                    }
                )
            )
        }
    }

    private fun broadcastScanResult(summary: RfBandScanSummary) {
        val intent = Intent(ACTION_RF_BAND_SCAN_COMPLETED).apply {
            setPackage(packageName)
            putExtra(EXTRA_DETECTED_TOWER_COUNT, summary.detectedTowerCount)
            putExtra(EXTRA_ACTIVE_BAND_COUNT, summary.activeBandCount)
            putExtra(EXTRA_SERVING_BAND, summary.servingBandLabel ?: "UNAVAILABLE")
        }
        runCatching { sendBroadcast(intent) }
    }

    override fun onTimeout(startId: Int) {
        handleTimeout()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        handleTimeout()
    }

    private fun handleTimeout() {
        runCatching {
            runBlocking {
                stateMutex.withLock {
                    stopScanningLocked("RF band scanner foreground timeout reached")
                    stopForegroundAndSelfLocked()
                }
            }
        }
    }

    override fun onDestroy() {
        runCatching {
            runBlocking {
                stateMutex.withLock {
                    stopScanningLocked()
                }
            }
        }
        serviceScope.cancel()
        runCatching { scanExecutor.shutdownNow() }
        super.onDestroy()
    }

    private fun stopScanningLocked(diagnosticNote: String? = null) {
        isStopping = true
        isScanning = false
        activeScanJob?.cancel()
        activeScanJob = null
        sharedRepository.setRfBandScanning(isScanning = false, diagnosticNote = diagnosticNote)
    }

    private fun stopForegroundAndSelfLocked() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching { stopSelf() }
    }

    private fun startForegroundCompat(notification: Notification): Boolean {
        val hasLocationPermission =
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        val serviceType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                if (hasLocationPermission) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                if (hasLocationPermission) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            }
            else -> 0
        }

        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
            true
        } catch (_: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                try {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                    true
                } catch (_: Throwable) {
                    false
                }
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun updateNotification(summary: RfBandScanSummary) {
        if (isStopping) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            nm.notify(NOTIFICATION_ID, buildNotification(summary, fastPlaceholder = false))
        } catch (_: SecurityException) {
        }
    }

    private fun buildNotification(
        summary: RfBandScanSummary?,
        fastPlaceholder: Boolean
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

        val stopIntent = Intent(this, RfBandScannerService::class.java).apply {
            action = ACTION_STOP_SCAN
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            summary != null -> "RF Band Scanner · ${summary.detectedTowerCount} Towers"
            else -> "RF Band Scanner · Active"
        }
        val body = when {
            fastPlaceholder -> "Scanning local cellular & Wi-Fi RF frequency bands..."
            summary != null -> "${summary.activeBandCount} RF bands active · ${summary.servingBandLabel ?: "No serving band"}"
            else -> "Evaluating RF spectrum..."
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(body)
            .setSmallIcon(com.example.R.drawable.ic_sentinel_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RF Frequency Band Scanner",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "On-demand and continuous local RF band and cell tower scanner"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "sentinel_rf_band_scanner"
        const val NOTIFICATION_ID = 4110
        private const val MODEM_SCAN_TIMEOUT_MS = 3_000L
        private const val CONTINUOUS_SCAN_INTERVAL_MS = 15_000L

        const val ACTION_SCAN_ONCE = "com.example.telemetry.action.SCAN_RF_BANDS_ONCE"
        const val ACTION_START_CONTINUOUS = "com.example.telemetry.action.START_RF_BANDS_CONTINUOUS"
        const val ACTION_STOP_SCAN = "com.example.telemetry.action.STOP_RF_BANDS"
        const val ACTION_STOP = ACTION_STOP_SCAN
        const val ACTION_RF_BAND_SCAN_COMPLETED = "com.example.telemetry.RF_BAND_SCAN_COMPLETED"

        const val EXTRA_DETECTED_TOWER_COUNT = "extra_detected_tower_count"
        const val EXTRA_ACTIVE_BAND_COUNT = "extra_active_band_count"
        const val EXTRA_SERVING_BAND = "extra_serving_band"

        fun startScan(context: Context, continuous: Boolean = false) {
            val intent = Intent(context, RfBandScannerService::class.java).apply {
                action = if (continuous) ACTION_START_CONTINUOUS else ACTION_SCAN_ONCE
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: SecurityException) {
                SentinelTelemetryRepository.getInstance(context).setRfBandScanning(
                    isScanning = false,
                    diagnosticNote = "Permission denied starting RF Band Scanner service."
                )
            } catch (_: IllegalStateException) {
                SentinelTelemetryRepository.getInstance(context).setRfBandScanning(
                    isScanning = false,
                    diagnosticNote = "OS blocked background RF Band Scanner launch."
                )
            } catch (_: Exception) {
                SentinelTelemetryRepository.getInstance(context).setRfBandScanning(isScanning = false)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RfBandScannerService::class.java).apply {
                action = ACTION_STOP_SCAN
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                runCatching { context.stopService(Intent(context, RfBandScannerService::class.java)) }
                SentinelTelemetryRepository.getInstance(context).setRfBandScanning(isScanning = false)
            }
        }
    }
}
