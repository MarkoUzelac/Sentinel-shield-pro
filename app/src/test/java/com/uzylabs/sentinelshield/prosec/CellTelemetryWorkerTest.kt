package com.uzylabs.sentinelshield.prosec

import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.uzylabs.sentinelshield.prosec.data.local.SentinelDatabase
import com.uzylabs.sentinelshield.prosec.model.CellCoordinates
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.CellularSnapshot
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.telemetry.CellTelemetryService
import com.uzylabs.sentinelshield.prosec.telemetry.CellTelemetryWorker
import com.uzylabs.sentinelshield.prosec.telemetry.SentinelTelemetryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CellTelemetryWorkerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        runCatching { WorkManager.getInstance(context) }.onFailure {
            WorkManager.initialize(
                context,
                Configuration.Builder()
                    .setExecutor(Executors.newSingleThreadExecutor())
                    .build()
            )
        }
    }

    @Test
    fun buildIdleSyncConstraints_enforcesDeviceIdleBatteryNotLowAndNetworkConnected() {
        val constraints = CellTelemetryWorker.buildIdleSyncConstraints()
        assertTrue("Expected device idle constraint", constraints.requiresDeviceIdle())
        assertTrue("Expected battery-not-low constraint", constraints.requiresBatteryNotLow())
        assertEquals(NetworkType.CONNECTED, constraints.requiredNetworkType)
    }

    @Test
    fun buildPeriodicSyncRequest_configuresIntervalsBackoffAndIdleConstraints() {
        val request = CellTelemetryWorker.buildPeriodicSyncRequest()
        val spec = request.workSpec

        assertTrue(spec.isPeriodic)
        assertEquals(TimeUnit.MINUTES.toMillis(CellTelemetryWorker.REPEAT_INTERVAL_MINUTES), spec.intervalDuration)
        assertEquals(TimeUnit.MINUTES.toMillis(CellTelemetryWorker.FLEX_INTERVAL_MINUTES), spec.flexDuration)
        assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
        assertEquals(TimeUnit.SECONDS.toMillis(CellTelemetryWorker.BACKOFF_DELAY_SECONDS), spec.backoffDelayDuration)
        assertTrue(spec.constraints.requiresDeviceIdle())
        assertTrue(spec.constraints.requiresBatteryNotLow())
        assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
        assertTrue(request.tags.contains(CellTelemetryWorker.WORK_TAG))
    }

    @Test
    fun idleSync_isOffUntilTheUserTurnsItOn() {
        assertFalse(CellTelemetryWorker.isIdleSyncEnabled(context))
    }

    @Test
    fun scheduleAndCancelPeriodicSync_updatesWorkManagerAndPreferences() {
        CellTelemetryService.scheduleBackgroundWorker(context)
        assertTrue(CellTelemetryWorker.isIdleSyncEnabled(context))

        val scheduledInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(CellTelemetryWorker.UNIQUE_WORK_NAME)
            .get(5, TimeUnit.SECONDS)

        assertFalse("Expected unique periodic work info", scheduledInfos.isEmpty())
        val workInfo = scheduledInfos.first()
        assertEquals(WorkInfo.State.ENQUEUED, workInfo.state)
        assertTrue(workInfo.constraints.requiresDeviceIdle())
        assertTrue(workInfo.constraints.requiresBatteryNotLow())
        assertEquals(NetworkType.CONNECTED, workInfo.constraints.requiredNetworkType)
        assertTrue(workInfo.tags.contains(CellTelemetryWorker.WORK_TAG))

        CellTelemetryService.cancelBackgroundWorker(context)
        assertFalse(CellTelemetryWorker.isIdleSyncEnabled(context))

        val cancelledInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(CellTelemetryWorker.UNIQUE_WORK_NAME)
            .get(5, TimeUnit.SECONDS)
        assertTrue(cancelledInfos.all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun syncCellularSnapshotAndResolve_persistsTelemetryAndEvidenceLogToRoomSynchronously() = runBlocking {
        val database = SentinelDatabase.getInstance(context)
        database.evidenceLogDao().clearAll()

        val snapshot = CellularSnapshot(
            capturedAt = "2026-11-26T08:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "telephony_manager_cell_info",
            freshnessMs = 42L,
            cells = listOf(
                CellEvidence(
                    technology = "LTE",
                    registered = true,
                    mcc = "310",
                    mnc = "260",
                    cellId = 8842101L,
                    areaCode = 4102,
                    pci = 17,
                    signalDbm = -72,
                    signalLevel = 4,
                    rsrp = -72,
                    rsrq = -8,
                    sinr = 18,
                    timestampElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                    coordinates = CellCoordinates(latitude = 37.4220, longitude = -122.0841)
                ),
                CellEvidence(
                    technology = "LTE",
                    registered = false,
                    mcc = "310",
                    mnc = "260",
                    cellId = 8842102L,
                    areaCode = 4102,
                    pci = 29,
                    signalDbm = -88,
                    signalLevel = 3,
                    timestampElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                    coordinates = CellCoordinates(latitude = 37.4240, longitude = -122.0860)
                )
            )
        )

        val sharedRepo = SentinelTelemetryRepository.getInstance(context)
        val persistedCount = sharedRepo.syncCellularSnapshotAndResolve(
            snapshot = snapshot,
            sourceTag = "CellTelemetryWorker"
        )

        assertEquals(2, persistedCount)
        assertEquals(2, sharedRepo.cellEntities.value.size)

        val evidenceLogs = database.evidenceLogDao().observeRecentLogs(20).first()
        val workerLog = evidenceLogs.firstOrNull { it.source == "CellTelemetryWorker" }
        assertTrue("Expected CellTelemetryWorker audit entry in Room", workerLog != null)
        assertEquals("CELLULAR", workerLog!!.domain)
        assertTrue(workerLog.measurement.contains("8842101"))

        val historyCount = sharedRepo.persistedRecordCount.first()
        assertTrue("Expected persisted cell history rows >= 2", historyCount >= 2)
    }
}
