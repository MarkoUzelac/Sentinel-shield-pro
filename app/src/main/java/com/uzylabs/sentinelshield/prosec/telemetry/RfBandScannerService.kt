package com.uzylabs.sentinelshield.prosec.telemetry

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.LocationManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.telephony.CellInfo
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.uzylabs.sentinelshield.prosec.MainActivity
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.RfBandScanSummary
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

    @Volatile
    private var isContinuousMode = false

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

                if (!cellularRepository.hasLocationPermissionForCellInfo()) {
                    stopScanningLocked(
                        diagnosticNote = "ACCESS_FINE_LOCATION permission required for RF band & CellInfo scan."
                    )
                    stopForegroundAndSelfLocked()
                    return@withLock START_NOT_STICKY
                }

                if (!isLocationEnabled(applicationContext)) {
                    stopScanningLocked(
                        diagnosticNote = "System Location Services are disabled. Enable Location to scan RF bands."
                    )
                    stopForegroundAndSelfLocked()
                    return@withLock START_NOT_STICKY
                }

                val continuous = action == ACTION_START_CONTINUOUS
                if (isScanning && !isStopping && activeScanJob?.isActive == true && isContinuousMode == continuous) {
                    return@withLock if (continuous) START_STICKY else START_NOT_STICKY
                }

                isStopping = false
                isScanning = true
                isContinuousMode = continuous
                activeStartId = startId
                activeScanJob?.cancel()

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
                                    isContinuousMode = false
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
                            "Permission denied during RF band scan: ${e.message ?: "ACCESS_FINE_LOCATION required"}"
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
            !cellularRepository.hasLocationPermissionForCellInfo() ->
                "Precise location permission (ACCESS_FINE_LOCATION) required to query cellular bands & Wi-Fi spectrum."
            !isLocationEnabled(applicationContext) ->
                "System Location Services are disabled. Enable Location to scan cellular & Wi-Fi RF bands."
            !cellularRepository.hasTelephonyHardware() ->
                "Cellular radio hardware unsupported on this device (Wi-Fi spectrum scan only)."
            cellularSnapshot.provenance == "telephony_security_exception" ->
                "Android SecurityException blocked reading modem CellInfo."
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
            cellularRepository.hasTelephonyHardware() &&
            cellularRepository.hasLocationPermissionForCellInfo() &&
            isLocationEnabled(applicationContext)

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
        isContinuousMode = false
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
        // Cellular and Wi-Fi scans are location-gated. This service does not sync remote data,
        // so it must not declare the dataSync foreground type. If the runtime location
        // permission is missing, startForeground throws and the caller stops the service.
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }

        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
            true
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
            .setSmallIcon(com.uzylabs.sentinelshield.prosec.R.drawable.ic_sentinel_notification)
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

        const val ACTION_SCAN_ONCE = "com.uzylabs.sentinelshield.prosec.telemetry.action.SCAN_RF_BANDS_ONCE"
        const val ACTION_START_CONTINUOUS = "com.uzylabs.sentinelshield.prosec.telemetry.action.START_RF_BANDS_CONTINUOUS"
        const val ACTION_STOP_SCAN = "com.uzylabs.sentinelshield.prosec.telemetry.action.STOP_RF_BANDS"
        const val ACTION_STOP = ACTION_STOP_SCAN
        const val ACTION_RF_BAND_SCAN_COMPLETED = "com.uzylabs.sentinelshield.prosec.telemetry.RF_BAND_SCAN_COMPLETED"

        const val EXTRA_DETECTED_TOWER_COUNT = "extra_detected_tower_count"
        const val EXTRA_ACTIVE_BAND_COUNT = "extra_active_band_count"
        const val EXTRA_SERVING_BAND = "extra_serving_band"

        fun isLocationEnabled(context: Context): Boolean {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
            return LocationManagerCompat.isLocationEnabled(lm)
        }

        fun startScan(context: Context, continuous: Boolean = false) {
            val cellularRepo = CellularRepository(context.applicationContext)
            val telemetryRepo = SentinelTelemetryRepository.getInstance(context.applicationContext)
            if (!cellularRepo.hasLocationPermissionForCellInfo()) {
                telemetryRepo.setRfBandScanning(
                    isScanning = false,
                    diagnosticNote = "Precise location permission (ACCESS_FINE_LOCATION) required for RF Band Scanner."
                )
                return
            }
            if (!isLocationEnabled(context.applicationContext)) {
                telemetryRepo.setRfBandScanning(
                    isScanning = false,
                    diagnosticNote = "Location Services are disabled. Enable Location in device settings before scanning."
                )
                return
            }

            val intent = Intent(context, RfBandScannerService::class.java).apply {
                action = if (continuous) ACTION_START_CONTINUOUS else ACTION_SCAN_ONCE
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: SecurityException) {
                telemetryRepo.setRfBandScanning(
                    isScanning = false,
                    diagnosticNote = "SecurityException starting Location Foreground Service for RF Band Scanner."
                )
            } catch (_: IllegalStateException) {
                telemetryRepo.setRfBandScanning(
                    isScanning = false,
                    diagnosticNote = "OS background restriction blocked RF Band Scanner foreground launch."
                )
            } catch (e: Exception) {
                telemetryRepo.setRfBandScanning(
                    isScanning = false,
                    diagnosticNote = "Unable to start RF Band Scanner (${e.javaClass.simpleName})."
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, RfBandScannerService::class.java)) }
            SentinelTelemetryRepository.getInstance(context.applicationContext).setRfBandScanning(isScanning = false)
        }
    }
}
