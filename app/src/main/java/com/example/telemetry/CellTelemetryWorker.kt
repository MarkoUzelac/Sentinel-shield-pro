package com.example.telemetry

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Battery-conscious WorkManager periodic telemetry collector.
 * Performs a single lightweight snapshot of native Android cellular telemetry
 * when scheduled constraints (e.g. battery not low) are satisfied, updating
 * the shared SentinelTelemetryRepository without holding wake locks.
 */
class CellTelemetryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val cellularRepo = CellularRepository(applicationContext)
        if (!cellularRepo.hasFineLocationPermission() || !cellularRepo.hasPhoneStatePermission()) {
            return Result.success()
        }

        val snapshot = cellularRepo.getCellularSnapshot()
        val sharedRepo = SentinelTelemetryRepository.getInstance(applicationContext)
        sharedRepo.ingestCellSnapshot(snapshot, fromServiceCallback = false)
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "sentinel_periodic_cell_telemetry_work"
    }
}
