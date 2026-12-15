package com.uzylabs.sentinelshield.prosec

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.telephony.CellInfo
import androidx.test.core.app.ApplicationProvider
import com.uzylabs.sentinelshield.prosec.model.CellEvidence
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SubscriptionEvidence
import com.uzylabs.sentinelshield.prosec.telemetry.CellularRepository
import com.uzylabs.sentinelshield.prosec.telemetry.GeospatialEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiSimCellularTelemetryTest {

    private lateinit var context: Context
    private lateinit var repository: CellularRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        repository = CellularRepository(context)
    }

    @Test
    fun deduplicateCells_mergesDefaultManagerEchoIntoScopedSubscriptionCell() {
        val sim1Lte = CellEvidence(
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            cellId = 1048576L,
            areaCode = 1200,
            pci = 44,
            signalDbm = -84,
            signalLevel = 4,
            rsrp = -84,
            rsrq = -9,
            sinr = 12,
            rssi = -59,
            channelNumber = 1500,
            timestampElapsedRealtimeMs = 50_000L,
            subscriptionId = 1
        )
        val defaultEchoOlder = sim1Lte.copy(
            registered = false,
            signalDbm = -88,
            rsrp = null,
            timestampElapsedRealtimeMs = 48_000L,
            subscriptionId = null
        )
        val sim2Nr = CellEvidence(
            technology = "NR",
            registered = true,
            mcc = "219",
            mnc = "10",
            cellId = 987654321L,
            areaCode = 3400,
            pci = 108,
            signalDbm = -91,
            signalLevel = 3,
            rsrp = -91,
            rsrq = -11,
            sinr = 9,
            channelNumber = 640_000,
            timestampElapsedRealtimeMs = 51_000L,
            subscriptionId = 2
        )

        val merged = repository.deduplicateCells(listOf(defaultEchoOlder, sim1Lte, sim2Nr))

        assertEquals(2, merged.size)
        val lte = merged.first { it.technology == "LTE" }
        assertEquals(1, lte.subscriptionId)
        assertTrue(lte.registered)
        assertEquals(-84, lte.rsrp)
        assertEquals(50_000L, lte.timestampElapsedRealtimeMs)

        val nr = merged.first { it.technology == "NR" }
        assertEquals(2, nr.subscriptionId)
        assertEquals(640_000, nr.channelNumber)
    }

    @Test
    fun deduplicateCells_preservesSamePhysicalTowerWhenSeenByTwoDistinctSubscriptions() {
        val sim1 = CellEvidence(
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            cellId = 555_001L,
            areaCode = 300,
            pci = 12,
            signalDbm = -80,
            signalLevel = 4,
            subscriptionId = 10
        )
        val sim2 = sim1.copy(
            signalDbm = -82,
            subscriptionId = 20
        )

        val deduped = repository.deduplicateCells(listOf(sim1, sim2))
        assertEquals(2, deduped.size)
        assertEquals(setOf(10, 20), deduped.mapNotNull { it.subscriptionId }.toSet())
    }

    @Test
    fun geospatialEngine_mergePreservesSubscriptionIdAndRejectsMismatchedValues() {
        val snapshot = repository.buildSnapshotFromTaggedCellInfos(
            taggedRawCellInfos = emptyList(),
            subscriptions = listOf(
                SubscriptionEvidence(
                    subscriptionId = 7,
                    simSlotIndex = 0,
                    carrierName = "Operator A",
                    displayName = "SIM 1",
                    countryIso = "HR"
                )
            ),
            nowElapsedRealtimeMs = SystemClock.elapsedRealtime()
        )
        assertEquals(EvidenceStatus.UNAVAILABLE, snapshot.status)
        assertEquals("no_cells_in_range", snapshot.provenance)
        assertEquals(1, snapshot.subscriptions.size)

        val cell = CellEvidence(
            technology = "LTE",
            registered = true,
            mcc = "219",
            mnc = "01",
            cellId = 444_111L,
            areaCode = 50,
            pci = 8,
            signalDbm = -77,
            signalLevel = 4,
            rsrp = -77,
            rssi = -55,
            timestampElapsedRealtimeMs = 12_345L,
            subscriptionId = 7
        )
        val merged = GeospatialEngine.mergeCellEntities(
            previous = emptyList(),
            snapshot = snapshot.copy(status = EvidenceStatus.ACTIVE, provenance = "device_observed_cell_info", cells = listOf(cell)),
            nowElapsedRealtimeMs = 12_500L
        )
        assertEquals(1, merged.size)
        assertEquals(7, merged[0].subscriptionId)
        assertEquals(7, merged[0].toCellEvidence().subscriptionId)
    }

    @Test
    fun getCellularSnapshot_neverFabricatesMockCellsWhenHardwareOrPermissionsMissing() {
        val shadowApp = shadowOf(context as Application)
        val shadowPm = shadowOf(context.packageManager)

        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY, false)
        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS, false)
        val noRadio = repository.getCellularSnapshot()
        assertEquals(EvidenceStatus.UNAVAILABLE, noRadio.status)
        assertEquals("telephony_hardware_unsupported", noRadio.provenance)
        assertTrue(noRadio.cells.isEmpty())

        shadowPm.setSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS, true)
        shadowApp.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val noLocation = repository.getCellularSnapshot()
        assertEquals(EvidenceStatus.UNAVAILABLE, noLocation.status)
        assertEquals("runtime_permission_missing_location", noLocation.provenance)
        assertTrue(noLocation.cells.isEmpty())

        shadowApp.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowApp.denyPermissions(Manifest.permission.READ_PHONE_STATE)
        val allowedNoPhoneState = repository.getCellularSnapshot()
        assertFalse(allowedNoPhoneState.provenance == "runtime_permission_missing_location")
        assertTrue(allowedNoPhoneState.subscriptions.isEmpty())
        assertNull(allowedNoPhoneState.cells.firstOrNull()?.subscriptionId)
    }
}
