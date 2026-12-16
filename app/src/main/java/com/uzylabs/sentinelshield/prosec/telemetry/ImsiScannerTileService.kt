package com.uzylabs.sentinelshield.prosec.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.uzylabs.sentinelshield.prosec.MainActivity
import com.uzylabs.sentinelshield.prosec.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Android Quick Settings TileService (`Cell Watch`) that binds directly to the
 * live [CellTelemetryService] foreground monitor state and allows one-tap toggling
 * from the Quick Settings shade when required telemetry permissions are granted.
 */
@RequiresApi(Build.VERSION_CODES.N)
class ImsiScannerTileService : TileService() {

    private var tileScope: CoroutineScope? = null
    private var stateJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        syncTileWithRepository()
        tileScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        tileScope = scope
        stateJob = scope.launch {
            kotlinx.coroutines.flow.combine(
                SentinelTelemetryRepository.getInstance(applicationContext).serviceState,
                SentinelTelemetryRepository.getInstance(applicationContext).cellularSnapshot
            ) { svc, snap -> svc to snap }.collectLatest { (svc, snap) ->
                applyTileState(
                    isRunning = svc.isForegroundRunning,
                    servingTech = snap.servingCell?.technology,
                    cellCount = snap.cells.size
                )
            }
        }
    }

    override fun onStopListening() {
        stateJob?.cancel()
        stateJob = null
        tileScope?.cancel()
        tileScope = null
        super.onStopListening()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val repo = SentinelTelemetryRepository.getInstance(applicationContext)
        val currentlyRunning = repo.serviceState.value.isForegroundRunning

        if (currentlyRunning) {
            CellTelemetryService.stop(applicationContext)
            applyTileState(isRunning = false, servingTech = null, cellCount = 0)
            return
        }

        val hasFineLocation = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFineLocation) {
            val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val startedViaTile = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pendingIntent = android.app.PendingIntent.getActivity(
                        applicationContext,
                        4108,
                        launchIntent,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pendingIntent)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(launchIntent)
                }
            }.isSuccess
            if (!startedViaTile) {
                runCatching { applicationContext.startActivity(launchIntent) }
            }
            return
        }

        CellTelemetryService.start(applicationContext)
        applyTileState(
            isRunning = true,
            servingTech = repo.cellularSnapshot.value.servingCell?.technology,
            cellCount = repo.cellularSnapshot.value.cells.size
        )
    }

    private fun syncTileWithRepository() {
        val repo = SentinelTelemetryRepository.getInstance(applicationContext)
        val svc = repo.serviceState.value
        val snap = repo.cellularSnapshot.value
        applyTileState(
            isRunning = svc.isForegroundRunning,
            servingTech = snap.servingCell?.technology,
            cellCount = snap.cells.size
        )
    }

    private fun applyTileState(
        isRunning: Boolean,
        servingTech: String?,
        cellCount: Int
    ) {
        val tile = qsTile ?: return
        val hasLocation = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_sentinel_notification)
        tile.label = getString(R.string.qs_tile_imsi_scanner_label)
        tile.state = when {
            !hasLocation -> Tile.STATE_INACTIVE
            isRunning -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !hasLocation -> "Grant location"
                isRunning -> listOfNotNull(
                    servingTech ?: "Live",
                    if (cellCount > 0) "$cellCount cells" else null
                ).joinToString(" · ")
                else -> "Standby"
            }
        }
        runCatching { tile.updateTile() }
    }
}
