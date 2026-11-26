package com.example.telemetry

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Battery-conscious WorkManager periodic cellular telemetry sync worker.
 *
 * Enforces `requiresDeviceIdle = true`, `requiresBatteryNotLow = true`, and
 * `NetworkType.CONNECTED` so cellular snapshots are persisted to Room and resolved
 * against OpenCellID only while the device is idle with minimal battery impact.
 */
class CellTelemetryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val cellularRepo = CellularRepository(applicationContext)
        if (!cellularRepo.hasFineLocationPermission() || !cellularRepo.hasPhoneStatePermission()) {
            return@withContext Result.success(
                workDataOf(KEY_SYNCED_CELL_COUNT to 0)
            )
        }

        return@withContext try {
            val snapshot = cellularRepo.getCellularSnapshot()
            val sharedRepo = SentinelTelemetryRepository.getInstance(applicationContext)
            val syncedCount = sharedRepo.syncCellularSnapshotAndResolve(
                snapshot = snapshot,
                sourceTag = "CellTelemetryWorker"
            )
            sharedRepo.updateServiceRunning(
                isRunning = sharedRepo.serviceState.value.isForegroundRunning,
                workManagerScheduled = true,
                lastBroadcastTimestamp = snapshot.capturedAt
            )
            Result.success(
                workDataOf(
                    KEY_SYNCED_CELL_COUNT to syncedCount,
                    KEY_CAPTURED_AT to snapshot.capturedAt,
                    KEY_IDLE_SYNC_ATTEMPT to (runAttemptCount + 1)
                )
            )
        } catch (t: Exception) {
            if (runAttemptCount < MAX_SYNC_RETRIES) {
                Result.retry()
            } else {
                Result.failure(
                    workDataOf(KEY_ERROR_MESSAGE to (t.message ?: "Idle cellular telemetry sync failed"))
                )
            }
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "sentinel_periodic_cell_telemetry_work"
        const val WORK_TAG = "sentinel_cell_idle_sync"
        const val REPEAT_INTERVAL_MINUTES = 15L
        const val FLEX_INTERVAL_MINUTES = 5L
        const val BACKOFF_DELAY_SECONDS = 30L
        const val MAX_SYNC_RETRIES = 3

        const val KEY_SYNCED_CELL_COUNT = "synced_cell_count"
        const val KEY_CAPTURED_AT = "captured_at"
        const val KEY_IDLE_SYNC_ATTEMPT = "idle_sync_attempt"
        const val KEY_ERROR_MESSAGE = "error_message"

        private const val PREFS_NAME = "sentinel_telemetry_prefs"
        private const val KEY_IDLE_SYNC_ENABLED = "idle_sync_enabled"

        fun buildIdleSyncConstraints(): Constraints =
            Constraints.Builder()
                .setRequiresDeviceIdle(true)
                .setRequiresBatteryNotLow(true)
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        fun buildPeriodicSyncRequest(): PeriodicWorkRequest =
            PeriodicWorkRequestBuilder<CellTelemetryWorker>(
                REPEAT_INTERVAL_MINUTES,
                TimeUnit.MINUTES,
                FLEX_INTERVAL_MINUTES,
                TimeUnit.MINUTES
            )
                .setConstraints(buildIdleSyncConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_DELAY_SECONDS,
                    TimeUnit.SECONDS
                )
                .addTag(WORK_TAG)
                .build()

        fun isIdleSyncEnabled(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_IDLE_SYNC_ENABLED, true)

        fun setIdleSyncEnabled(context: Context, enabled: Boolean) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_IDLE_SYNC_ENABLED, enabled)
                .apply()
        }

        fun schedulePeriodicSync(context: Context) {
            setIdleSyncEnabled(context, true)
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                buildPeriodicSyncRequest()
            )
        }

        fun cancelPeriodicSync(context: Context) {
            setIdleSyncEnabled(context, false)
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
