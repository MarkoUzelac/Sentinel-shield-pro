package com.uzylabs.sentinelshield.prosec

import com.uzylabs.sentinelshield.prosec.model.*
import com.uzylabs.sentinelshield.prosec.telemetry.GeospatialEngine
import org.junit.Assert.*
import org.junit.Test

class GeospatialEngineTest {

    @Test
    fun `LTE eNodeB ID extracts upper 20 bits of 28-bit Cell Identity`() {
        // ECI = (123456 shl 8) + 12 = 31604748
        val eci = (123_456L shl 8) + 12L
        assertEquals(123_456L, GeospatialEngine.computeLteEnodeBId("LTE", eci))
        assertNull(GeospatialEngine.computeLteEnodeBId("NR", eci))
        assertNull(GeospatialEngine.computeLteEnodeBId("LTE", null))
    }

    @Test
    fun `distanceAndBearingToCell returns null when coordinates or GPS are absent`() {
        val validGps = GpsEvidence(
            capturedAt = "2026-11-25T00:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_gnss",
            freshnessMs = 500L,
            latitude = 44.8125,
            longitude = 20.4612
        )
        val unlocatedCell = CellEntity(
            id = "LTE_220_01_100_200",
            cellId = 200L,
            technology = "LTE",
            registered = true,
            mcc = "220",
            mnc = "01",
            areaCode = 100,
            pci = 42,
            coordinates = null,
            locationVerificationStatus = LocationVerificationStatus.UNVERIFIED_UNKNOWN,
            lastObservationTimestamp = "2026-11-25T00:00:00Z",
            provenance = "device_observed_cell_info"
        )

        assertNull(GeospatialEngine.distanceAndBearingToCell(validGps, unlocatedCell))

        val missingGps = validGps.copy(latitude = null, longitude = null, status = EvidenceStatus.UNAVAILABLE)
        val locatedCell = unlocatedCell.copy(
            coordinates = CellCoordinates(44.8200, 20.4612),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL
        )
        assertNull(GeospatialEngine.distanceAndBearingToCell(missingGps, locatedCell))
    }

    @Test
    fun `distanceAndBearingToCell rejects non-finite and out-of-range coordinates`() {
        val validGps = GpsEvidence(
            capturedAt = "2026-12-12T00:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_gnss",
            freshnessMs = 100L,
            latitude = 44.8,
            longitude = 20.4
        )
        val validCell = CellEntity(
            id = "LTE_220_01_100_200",
            cellId = 200L,
            technology = "LTE",
            registered = true,
            mcc = "220",
            mnc = "01",
            areaCode = 100,
            pci = 42,
            coordinates = CellCoordinates(44.81, 20.4),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
            lastObservationTimestamp = "2026-12-12T00:00:00Z",
            provenance = "external_provider_verified"
        )

        assertNull(GeospatialEngine.distanceAndBearingToCell(validGps.copy(latitude = Double.NaN), validCell))
        assertNull(GeospatialEngine.distanceAndBearingToCell(validGps.copy(longitude = Double.POSITIVE_INFINITY), validCell))
        assertNull(
            GeospatialEngine.distanceAndBearingToCell(
                validGps,
                validCell.copy(coordinates = CellCoordinates(Double.NaN, 20.4))
            )
        )
        assertNull(
            GeospatialEngine.distanceAndBearingToCell(
                validGps,
                validCell.copy(coordinates = CellCoordinates(91.0, 20.4))
            )
        )
    }

    @Test
    fun `distanceAndBearingToCell computes accurate North bearing and Haversine distance`() {
        val gps = GpsEvidence(
            capturedAt = "2026-11-25T00:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_gnss",
            freshnessMs = 500L,
            latitude = 44.8000,
            longitude = 20.4500
        )
        val northTower = CellEntity(
            id = "NR_220_01_10_99",
            cellId = 99L,
            technology = "NR",
            registered = true,
            mcc = "220",
            mnc = "01",
            areaCode = 10,
            pci = 15,
            coordinates = CellCoordinates(44.8090, 20.4500),
            locationVerificationStatus = LocationVerificationStatus.VERIFIED_EXTERNAL,
            lastObservationTimestamp = "2026-11-25T00:00:00Z",
            provenance = "device_observed_cell_info"
        )

        val result = GeospatialEngine.distanceAndBearingToCell(gps, northTower)
        assertNotNull(result)
        val (distance, bearing) = result!!
        // ~0.009 deg latitude ~ 1000m
        assertTrue("Expected ~1000m, got $distance", distance in 950.0..1050.0)
        assertTrue("Expected due North (~0 deg), got $bearing", bearing < 2f || bearing > 358f)
    }

    @Test
    fun `mergeCellEntities preserves verified coordinates and appends bounded signal history`() {
        val cell1 = CellEvidence(
            technology = "LTE",
            registered = true,
            mcc = "310",
            mnc = "410",
            cellId = 100_000L,
            areaCode = 200,
            pci = 12,
            signalDbm = -85,
            signalLevel = 3,
            rsrp = -85,
            timestampElapsedRealtimeMs = 10_000L
        )
        val snap1 = CellularSnapshot(
            capturedAt = "2026-11-25T00:00:00Z",
            status = EvidenceStatus.ACTIVE,
            provenance = "device_observed_cell_info",
            freshnessMs = 100L,
            cells = listOf(cell1)
        )
        val id = GeospatialEngine.buildCellEntityId(cell1, 0)
        val coordsMap = mapOf(id to CellCoordinates(37.7749, -122.4194))

        val firstMerge = GeospatialEngine.mergeCellEntities(emptyList(), snap1, coordsMap, 10_500L)
        assertEquals(1, firstMerge.size)
        assertEquals(LocationVerificationStatus.VERIFIED_EXTERNAL, firstMerge[0].locationVerificationStatus)
        assertEquals(1, firstMerge[0].signalHistory.size)

        // Second observation with updated signal and timestamp preserves coordinates and appends history
        val snap2 = snap1.copy(
            capturedAt = "2026-11-25T00:00:10Z",
            cells = listOf(cell1.copy(signalDbm = -79, rsrp = -79, timestampElapsedRealtimeMs = 20_000L))
        )
        val secondMerge = GeospatialEngine.mergeCellEntities(firstMerge, snap2, emptyMap(), 20_100L)
        assertEquals(LocationVerificationStatus.VERIFIED_EXTERNAL, secondMerge[0].locationVerificationStatus)
        assertEquals(2, secondMerge[0].signalHistory.size)
        assertEquals(-79, secondMerge[0].signalDbm)
    }
}
