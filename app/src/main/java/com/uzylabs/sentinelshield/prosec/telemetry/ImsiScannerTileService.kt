package com.uzylabs.sentinelshield.prosec.telemetry

import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.location.LocationManagerCompat
import com.uzylabs.sentinelshield.prosec.MainActivity
import com.uzylabs.sentinelshield.prosec.R
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.repositories.PermissionRepository

/**
 * Quick Settings toggle for the app's real cellular telemetry monitor.
 *
 * Android does not expose a general-purpose IMSI-catcher detector or IMSI reader to ordinary
 * applications. This tile only controls the existing CellTelemetryService; its anomaly findings
 * remain heuristic evidence and must not be presented as confirmed interception.
 */
class ImsiScannerTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val tile = qsTile ?: return
        val telemetry = SentinelTelemetryRepository.getInstance(applicationContext)

        if (telemetry.serviceState.value.isForegroundRunning) {
            CellTelemetryService.stop(applicationContext)
            tile.state = Tile.STATE_INACTIVE
            setTileDescription("Stopping cellular telemetry")
            tile.updateTile()
            return
        }

        if (!hasLocationPermission() || !isLocationEnabled()) {
            tile.state = Tile.STATE_UNAVAILABLE
            setTileDescription(
                if (!hasLocationPermission()) {
                    "Open Sentinel Shield to grant location permission"
                } else {
                    "Enable Android Location to start monitoring"
                }
            )
            tile.updateTile()
            startActivityAndCollapse(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            )
            return
        }

        CellTelemetryService.start(applicationContext)
        tile.state = Tile.STATE_ACTIVE
        setTileDescription("Starting cellular telemetry")
        tile.updateTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val running = SentinelTelemetryRepository.getInstance(applicationContext)
            .serviceState.value.isForegroundRunning
        tile.label = getString(R.string.cell_watch_tile_label)
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        setTileDescription(
            if (running) "Cellular telemetry monitor active"
            else "Cellular telemetry monitor inactive"
        )
        tile.updateTile()
    }

    private fun hasLocationPermission(): Boolean =
        com.uzylabs.sentinelshield.prosec.telemetry.CellularRepository(applicationContext)
            .hasLocationPermissionForCellInfo()

    private fun isLocationEnabled(): Boolean {
        val manager = getSystemService(LOCATION_SERVICE) as? LocationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    private fun setTileDescription(description: String) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.cell_watch_tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = description
            tile.contentDescription =
                "Cell Watch. $description. This feature monitors cellular telemetry and anomaly indicators; it does not read IMSI."
        }
    }
}
