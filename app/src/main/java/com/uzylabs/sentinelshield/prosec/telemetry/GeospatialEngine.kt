package com.uzylabs.sentinelshield.prosec.telemetry

import com.uzylabs.sentinelshield.prosec.model.*
import kotlin.math.*

/**
 * Pure-Kotlin Geospatial & Unified CellEntity Intelligence Engine.
 * Enforces strict data integrity: never invents tower coordinates or distances.
 */
object GeospatialEngine {

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val MAX_HISTORY_SAMPLES = 30

    /**
     * Generates a deterministic identifier for a cell observation.
     */
    fun buildCellEntityId(cell: CellEvidence, fallbackIndex: Int): String {
        val tech = cell.technology.uppercase()
        val mcc = cell.mcc ?: "na"
        val mnc = cell.mnc ?: "na"
        val tac = cell.areaCode?.toString() ?: "na"
        val idPart = cell.cellId?.toString()
            ?: cell.pci?.let { "pci_$it" }
            ?: cell.channelNumber?.let { "ch_${it}_$fallbackIndex" }
            ?: "idx_$fallbackIndex"
        return "${tech}_${mcc}_${mnc}_${tac}_${idPart}"
    }

    /**
     * Extracts LTE eNodeB ID (upper 20 bits of 28-bit E-UTRAN Cell Identity).
     */
    fun computeLteEnodeBId(technology: String, cellId: Long?): Long? {
        if (technology.uppercase() != "LTE" || cellId == null || cellId < 0L) return null
        return cellId shr 8
    }

    /**
     * Computes true Haversine great-circle distance in meters between two WGS84 points.
     */
    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2.0).pow(2) +
                cos(rLat1) * cos(rLat2) * sin(dLon / 2.0).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Computes initial forward azimuth bearing (0..360 deg clockwise from true North).
     */
    fun bearingDegrees(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Float {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)

        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        return ((brng + 360.0) % 360.0).toFloat()
    }

    /**
     * Computes real distance (meters) and bearing (degrees) from device GPS to a verified cell.
     * Returns null if device GPS is unavailable OR the cell has no verified coordinates.
     */
    fun distanceAndBearingToCell(
        gps: GpsEvidence,
        cell: CellEntity
    ): Pair<Double, Float>? {
        val devLat = gps.latitude ?: return null
        val devLon = gps.longitude ?: return null
        val coords = cell.coordinates ?: return null
        if (cell.locationVerificationStatus != LocationVerificationStatus.VERIFIED_EXTERNAL) return null

        val towerLat = coords.latitude
        val towerLon = coords.longitude
        // Reject malformed sensor/provider coordinates before they reach Radar Canvas geometry.
        if (!devLat.isFinite() || !devLon.isFinite() || !towerLat.isFinite() || !towerLon.isFinite()) return null
        if (devLat !in -90.0..90.0 || towerLat !in -90.0..90.0) return null
        if (devLon !in -180.0..180.0 || towerLon !in -180.0..180.0) return null

        val distance = haversineDistanceMeters(devLat, devLon, towerLat, towerLon)
        val bearing = bearingDegrees(devLat, devLon, towerLat, towerLon)
        if (!distance.isFinite() || !bearing.isFinite()) return null
        return distance to bearing
    }

    /**
     * Merges a new CellularSnapshot into existing CellEntities, preserving verified coordinates
     * and appending bounded signal history samples without fabricating metrics.
     */
    fun mergeCellEntities(
        previous: List<CellEntity>,
        snapshot: CellularSnapshot,
        coordinateCache: Map<String, CellCoordinates> = emptyMap(),
        nowElapsedRealtimeMs: Long? = null
    ): List<CellEntity> {
        val prevById = previous.associateBy { it.id }

        return snapshot.cells.mapIndexed { index, cell ->
            val id = buildCellEntityId(cell, index)
            val prev = prevById[id]
            val resolvedCoords = cell.coordinates
                ?: coordinateCache[id]
                ?: prev?.coordinates

            val verificationStatus = if (resolvedCoords != null) {
                LocationVerificationStatus.VERIFIED_EXTERNAL
            } else {
                LocationVerificationStatus.UNVERIFIED_UNKNOWN
            }

            val freshnessMs = if (nowElapsedRealtimeMs != null && cell.timestampElapsedRealtimeMs != null) {
                (nowElapsedRealtimeMs - cell.timestampElapsedRealtimeMs).coerceAtLeast(0L)
            } else {
                snapshot.freshnessMs
            }

            val confidence = when {
                resolvedCoords != null && cell.registered -> "SERVING_LOCATED_VERIFIED"
                resolvedCoords != null -> "NEIGHBOR_LOCATED_VERIFIED"
                cell.registered -> "SERVING_UNLOCATED"
                else -> "NEIGHBOR_UNLOCATED"
            }

            val newSample = SignalSample(
                timestamp = snapshot.capturedAt,
                elapsedRealtimeMs = cell.timestampElapsedRealtimeMs,
                signalDbm = cell.signalDbm,
                rsrp = cell.rsrp,
                rsrq = cell.rsrq,
                sinr = cell.sinr
            )

            val prevHistory = prev?.signalHistory.orEmpty()
            val shouldAppend = newSample.signalDbm != null && (
                prevHistory.isEmpty() ||
                prevHistory.last().elapsedRealtimeMs != newSample.elapsedRealtimeMs ||
                prevHistory.last().signalDbm != newSample.signalDbm ||
                prevHistory.last().timestamp != newSample.timestamp
            )
            val updatedHistory = if (shouldAppend) {
                (prevHistory + newSample).takeLast(MAX_HISTORY_SAMPLES)
            } else {
                prevHistory
            }

            CellEntity(
                id = id,
                cellId = cell.cellId,
                eNodeBId = computeLteEnodeBId(cell.technology, cell.cellId),
                technology = cell.technology,
                registered = cell.registered,
                mcc = cell.mcc,
                mnc = cell.mnc,
                areaCode = cell.areaCode,
                pci = cell.pci,
                channelNumber = cell.channelNumber,
                bandwidthKhz = cell.bandwidthKhz,
                signalDbm = cell.signalDbm,
                signalLevel = cell.signalLevel,
                rsrp = cell.rsrp,
                rsrq = cell.rsrq,
                sinr = cell.sinr,
                rssi = cell.rssi,
                coordinates = resolvedCoords,
                locationVerificationStatus = verificationStatus,
                lastObservationTimestamp = snapshot.capturedAt,
                elapsedRealtimeMs = cell.timestampElapsedRealtimeMs,
                freshnessMs = freshnessMs,
                provenance = snapshot.provenance,
                dataSource = snapshot.source,
                confidenceLabel = confidence,
                signalHistory = updatedHistory
            )
        }
    }

    fun formatDistanceMeters(meters: Double): String = when {
        meters < 1000.0 -> "${meters.roundToInt()} m"
        else -> "%.2f km".format(meters / 1000.0)
    }
}
