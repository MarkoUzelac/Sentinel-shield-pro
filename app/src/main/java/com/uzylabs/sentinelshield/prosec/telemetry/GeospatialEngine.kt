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

    fun isValidCoordinate(lat: Double, lon: Double): Boolean =
        lat.isFinite() &&
            lon.isFinite() &&
            lat in -90.0..90.0 &&
            lon in -180.0..180.0

    /**
     * Computes true Haversine great-circle distance in meters between two WGS84 points.
     * Returns 0.0 cleanly if inputs contain NaN, Infinity, or out-of-range coordinates.
     */
    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        if (!isValidCoordinate(lat1, lon1) || !isValidCoordinate(lat2, lon2)) return 0.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = (sin(dLat / 2.0).pow(2) +
                cos(rLat1) * cos(rLat2) * sin(dLon / 2.0).pow(2)).coerceIn(0.0, 1.0)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceIn(0.0, 1.0)))
        val meters = EARTH_RADIUS_METERS * c
        return if (meters.isFinite()) meters else 0.0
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
        if (!isValidCoordinate(lat1, lon1) || !isValidCoordinate(lat2, lon2)) return 0f
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)

        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        if (!brng.isFinite()) return 0f
        val normalized = ((brng % 360.0) + 360.0) % 360.0
        return if (normalized.isFinite()) normalized.toFloat() else 0f
    }

    /**
     * Computes real distance (meters) and bearing (degrees) from device GPS to a verified cell.
     * Returns null if device GPS is unavailable/stale/invalid OR the cell has no verified coordinates.
     */
    fun distanceAndBearingToCell(
        gps: GpsEvidence,
        cell: CellEntity
    ): Pair<Double, Float>? {
        if (gps.status == EvidenceStatus.UNAVAILABLE ||
            gps.status == EvidenceStatus.STALE ||
            gps.status == EvidenceStatus.ERROR
        ) {
            return null
        }
        val devLat = gps.latitude ?: return null
        val devLon = gps.longitude ?: return null
        if (!isValidCoordinate(devLat, devLon)) return null
        val coords = cell.coordinates ?: return null
        if (!isValidCoordinate(coords.latitude, coords.longitude)) return null
        if (cell.locationVerificationStatus != LocationVerificationStatus.VERIFIED_EXTERNAL) return null

        val distance = haversineDistanceMeters(devLat, devLon, coords.latitude, coords.longitude)
        val bearing = bearingDegrees(devLat, devLon, coords.latitude, coords.longitude)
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
            val candidateCoords = cell.coordinates
                ?: coordinateCache[id]
                ?: prev?.coordinates
            val resolvedCoords = candidateCoords?.takeIf {
                isValidCoordinate(it.latitude, it.longitude)
            }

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
                signalHistory = updatedHistory,
                subscriptionId = cell.subscriptionId ?: prev?.subscriptionId
            )
        }
    }

    /**
     * Computes real distance (meters) and bearing (degrees) from device GPS to target coordinates.
     */
    fun distanceAndBearingToCoordinates(
        gps: GpsEvidence,
        targetLat: Double?,
        targetLon: Double?
    ): Pair<Double, Float>? {
        if (targetLat == null || targetLon == null || !isValidCoordinate(targetLat, targetLon)) return null
        if (gps.status == EvidenceStatus.UNAVAILABLE ||
            gps.status == EvidenceStatus.STALE ||
            gps.status == EvidenceStatus.ERROR
        ) {
            return null
        }
        val devLat = gps.latitude ?: return null
        val devLon = gps.longitude ?: return null
        if (!isValidCoordinate(devLat, devLon)) return null

        val distance = haversineDistanceMeters(devLat, devLon, targetLat, targetLon)
        val bearing = bearingDegrees(devLat, devLon, targetLat, targetLon)
        if (!distance.isFinite() || !bearing.isFinite()) return null
        return distance to bearing
    }

    /**
     * Generates a closed geodesic polygon of (longitude, latitude) pairs representing
     * the coverage range radius circle around a cell tower coordinate.
     */
    fun generateGeodesicCirclePolygon(
        centerLat: Double,
        centerLon: Double,
        radiusMeters: Double,
        pointsCount: Int = 48
    ): List<Pair<Double, Double>> {
        if (!isValidCoordinate(centerLat, centerLon) || radiusMeters <= 0.0) return emptyList()
        val safeRadius = radiusMeters.coerceIn(10.0, 500_000.0)
        val rLat = Math.toRadians(centerLat)
        val rLon = Math.toRadians(centerLon)
        val dOverR = safeRadius / EARTH_RADIUS_METERS

        val ring = mutableListOf<Pair<Double, Double>>()
        val count = pointsCount.coerceIn(16, 128)
        for (i in 0..count) {
            val theta = (2.0 * Math.PI * i) / count
            val ptLat = asin(sin(rLat) * cos(dOverR) + cos(rLat) * sin(dOverR) * cos(theta))
            val ptLon = rLon + atan2(sin(theta) * sin(dOverR) * cos(rLat), cos(dOverR) - sin(rLat) * sin(ptLat))
            val degLat = Math.toDegrees(ptLat)
            val degLon = ((Math.toDegrees(ptLon) + 540.0) % 360.0) - 180.0
            if (isValidCoordinate(degLat, degLon)) {
                // GeoJSON format: Pair(Longitude, Latitude)
                ring.add(degLon to degLat)
            }
        }
        return ring
    }

    fun formatDistanceMeters(meters: Double): String = when {
        !meters.isFinite() || meters < 0.0 -> "UNAVAILABLE"
        meters < 1000.0 -> "${meters.roundToInt()} m"
        else -> "%.2f km".format(meters / 1000.0)
    }
}
