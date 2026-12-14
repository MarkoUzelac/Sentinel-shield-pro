package com.uzylabs.sentinelshield.prosec.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.GnssEvidence
import com.uzylabs.sentinelshield.prosec.model.GnssSatelliteItem
import com.uzylabs.sentinelshield.prosec.model.GpsEvidence
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * Repaired Native Android GNSS & GPS Location Collector.
 * Actively registers LocationManager + FusedLocationProviderClient + GnssStatus.Callback
 * when location permission and Location Services are enabled.
 * Never fabricates coordinates, satellites, or fix speeds.
 */
class LocationCollector(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val fusedClient: FusedLocationProviderClient? = try {
        LocationServices.getFusedLocationProviderClient(context)
    } catch (_: Exception) {
        null
    }

    private val gnssExecutor = Executors.newSingleThreadExecutor()

    private val _gpsEvidence = MutableStateFlow(
        GpsEvidence(
            source = "Android LocationManager/FusedLocation",
            capturedAt = formatUtcTimestamp(System.currentTimeMillis()),
            status = EvidenceStatus.UNAVAILABLE,
            provenance = "not_started",
            freshnessMs = null
        )
    )
    val gpsEvidence: StateFlow<GpsEvidence> = _gpsEvidence.asStateFlow()

    private val _gnssEvidence = MutableStateFlow(
        GnssEvidence(
            status = EvidenceStatus.UNAVAILABLE,
            isGnssEnabled = false,
            isHardwarePresent = hasGnssHardware(),
            provenance = "not_started",
            capturedAt = formatUtcTimestamp(System.currentTimeMillis())
        )
    )
    val gnssEvidence: StateFlow<GnssEvidence> = _gnssEvidence.asStateFlow()

    @Volatile
    private var isListening = false
    @Volatile
    private var lastBestLocation: Location? = null
    @Volatile
    private var lastSatellitesUsedInFix: Int? = null
    @Volatile
    private var lastFirstFixMs: Long? = null

    private val lmListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onNewLocation(location, "LocationManager/${location.provider}")
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

        override fun onProviderEnabled(provider: String) {
            refreshStateSnapshot()
        }

        override fun onProviderDisabled(provider: String) {
            refreshStateSnapshot()
        }
    }

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            onNewLocation(loc, "FusedLocationProvider/${loc.provider ?: "fused"}")
        }
    }

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onStarted() {
            _gnssEvidence.value = _gnssEvidence.value.copy(
                isGnssEnabled = true,
                status = EvidenceStatus.ACTIVE_UNVERIFIED,
                provenance = "gnss_engine_started_awaiting_satellites",
                capturedAt = formatUtcTimestamp(System.currentTimeMillis())
            )
        }

        override fun onStopped() {
            _gnssEvidence.value = _gnssEvidence.value.copy(
                isGnssEnabled = isLocationEnabled(),
                provenance = "gnss_engine_stopped",
                capturedAt = formatUtcTimestamp(System.currentTimeMillis())
            )
        }

        override fun onFirstFix(ttffMillis: Int) {
            lastFirstFixMs = ttffMillis.toLong()
            _gnssEvidence.value = _gnssEvidence.value.copy(
                firstFixMillis = lastFirstFixMs,
                capturedAt = formatUtcTimestamp(System.currentTimeMillis())
            )
        }

        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val count = status.satelliteCount
            val list = ArrayList<GnssSatelliteItem>(count)
            val constellationMap = linkedMapOf<String, Int>()
            var usedCount = 0
            var cn0Sum = 0f
            var cn0ValidCount = 0

            for (i in 0 until count) {
                val constellation = mapConstellation(status.getConstellationType(i))
                constellationMap[constellation] = (constellationMap[constellation] ?: 0) + 1
                val used = status.usedInFix(i)
                if (used) usedCount++
                val cn0 = status.getCn0DbHz(i).takeIf { it > 0f && !it.isNaN() }
                if (cn0 != null) {
                    cn0Sum += cn0
                    cn0ValidCount++
                }
                list += GnssSatelliteItem(
                    svid = status.getSvid(i),
                    constellation = constellation,
                    cn0DbHz = cn0,
                    elevationDeg = status.getElevationDegrees(i).takeIf { !it.isNaN() },
                    azimuthDeg = status.getAzimuthDegrees(i).takeIf { !it.isNaN() },
                    usedInFix = used,
                    hasAlmanac = status.hasAlmanacData(i),
                    hasEphemeris = status.hasEphemerisData(i)
                )
            }

            lastSatellitesUsedInFix = usedCount
            val avgCn0 = if (cn0ValidCount > 0) cn0Sum / cn0ValidCount else null
            val evidenceStatus = when {
                usedCount > 0 -> EvidenceStatus.ACTIVE
                count > 0 -> EvidenceStatus.ACTIVE_UNVERIFIED
                else -> EvidenceStatus.UNAVAILABLE
            }

            _gnssEvidence.value = GnssEvidence(
                status = evidenceStatus,
                isGnssEnabled = isLocationEnabled(),
                isHardwarePresent = hasGnssHardware(),
                satellitesInView = count,
                satellitesUsedInFix = usedCount,
                firstFixMillis = lastFirstFixMs,
                averageCn0DbHz = avgCn0,
                satellites = list.sortedByDescending { it.cn0DbHz ?: 0f },
                constellationCounts = constellationMap,
                source = "Android GnssStatus.Callback",
                provenance = if (count > 0) "device_gnss_constellation_observed" else "gnss_listening_no_sv_in_view",
                capturedAt = formatUtcTimestamp(System.currentTimeMillis())
            )
            refreshGpsSatelliteCountOnly()
        }
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun startListening() {
        if (!hasLocationPermission()) {
            stopListeningLocked()
            emitUnavailableLocation("runtime_permission_missing", isGnssEnabled = isLocationEnabled())
            return
        }

        if (!isLocationEnabled()) {
            stopListeningLocked()
            emitUnavailableLocation("location_services_disabled_in_android_settings", isGnssEnabled = false)
            return
        }

        if (isListening) return
        val lm = locationManager
        if (lm == null) {
            emitUnavailableLocation("location_service_unavailable", isGnssEnabled = false)
            return
        }

        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    2_000L,
                    1f,
                    lmListener,
                    Looper.getMainLooper()
                )
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    4_000L,
                    5f,
                    lmListener,
                    Looper.getMainLooper()
                )
            }
            if (!gnssExecutor.isShutdown) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    lm.registerGnssStatusCallback(gnssExecutor, gnssStatusCallback)
                } else {
                    @Suppress("DEPRECATION")
                    lm.registerGnssStatusCallback(gnssStatusCallback)
                }
            }

            if (hasFineLocation() || hasLocationPermission()) {
                val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3_000L)
                    .setMinUpdateIntervalMillis(1_500L)
                    .setWaitForAccurateLocation(false)
                    .build()
                fusedClient?.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
                fusedClient?.lastLocation?.addOnSuccessListener { loc ->
                    if (loc != null && isValidAndroidLocation(loc)) {
                        val current = lastBestLocation
                        if (current == null || loc.elapsedRealtimeNanos > current.elapsedRealtimeNanos) {
                            onNewLocation(loc, "FusedLocationProvider/${loc.provider ?: "fused"}")
                        }
                    }
                }
            }
            isListening = true
        } catch (_: SecurityException) {
            stopListeningLocked()
            emitUnavailableLocation("runtime_permission_missing", isGnssEnabled = isLocationEnabled())
            return
        } catch (_: Exception) {
            stopListeningLocked()
            emitUnavailableLocation("location_listener_registration_failed", isGnssEnabled = isLocationEnabled())
            return
        }

        refreshStateSnapshot()
    }

    @Synchronized
    fun stopListening() {
        stopListeningLocked()
    }

    private fun stopListeningLocked() {
        val lm = locationManager
        try {
            runCatching { lm?.removeUpdates(lmListener) }
            runCatching { lm?.unregisterGnssStatusCallback(gnssStatusCallback) }
            runCatching { fusedClient?.removeLocationUpdates(fusedCallback) }
        } finally {
            isListening = false
        }
    }

    fun collect(): GpsEvidence {
        if (!isListening && hasLocationPermission() && isLocationEnabled()) {
            startListening()
        }
        return refreshStateSnapshot()
    }

    private fun emitUnavailableLocation(provenance: String, isGnssEnabled: Boolean) {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())
        lastBestLocation = null
        lastSatellitesUsedInFix = null
        _gpsEvidence.value = GpsEvidence(
            source = "Android LocationManager/FusedLocation",
            capturedAt = capturedAt,
            status = EvidenceStatus.UNAVAILABLE,
            provenance = provenance,
            freshnessMs = null
        )
        _gnssEvidence.value = _gnssEvidence.value.copy(
            status = EvidenceStatus.UNAVAILABLE,
            isGnssEnabled = isGnssEnabled,
            satellitesInView = 0,
            satellitesUsedInFix = 0,
            satellites = emptyList(),
            constellationCounts = emptyMap(),
            provenance = provenance,
            capturedAt = capturedAt
        )
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    private fun refreshStateSnapshot(): GpsEvidence {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())
        if (!hasLocationPermission()) {
            stopListeningLocked()
            emitUnavailableLocation("runtime_permission_missing", isGnssEnabled = isLocationEnabled())
            return _gpsEvidence.value
        }

        val lm = locationManager
        if (lm == null) {
            stopListeningLocked()
            emitUnavailableLocation("location_service_unavailable", isGnssEnabled = false)
            return _gpsEvidence.value
        }

        if (!isLocationEnabled()) {
            stopListeningLocked()
            emitUnavailableLocation("all_location_providers_disabled", isGnssEnabled = false)
            return _gpsEvidence.value
        }

        var best = lastBestLocation?.takeIf { isValidAndroidLocation(it) }
        val providers = try {
            lm.getProviders(true)
        } catch (_: SecurityException) {
            stopListeningLocked()
            emitUnavailableLocation("runtime_permission_missing", isGnssEnabled = isLocationEnabled())
            return _gpsEvidence.value
        } catch (_: Exception) {
            emptyList()
        }

        for (provider in providers) {
            val loc = try {
                lm.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                stopListeningLocked()
                emitUnavailableLocation("runtime_permission_missing", isGnssEnabled = isLocationEnabled())
                return _gpsEvidence.value
            } catch (_: Exception) {
                null
            }
            if (loc != null && isValidAndroidLocation(loc)) {
                val curBest = best
                if (curBest == null ||
                    loc.elapsedRealtimeNanos > curBest.elapsedRealtimeNanos + 5_000_000_000L ||
                    (loc.hasAccuracy() && curBest.hasAccuracy() && loc.accuracy < curBest.accuracy)
                ) {
                    best = loc
                }
            }
        }

        if (best == null) {
            val res = GpsEvidence(
                source = "Android LocationManager/GnssStatus",
                capturedAt = capturedAt,
                status = EvidenceStatus.ACTIVE_UNVERIFIED,
                provenance = "awaiting_first_gnss_fix",
                freshnessMs = null,
                satellitesCount = lastSatellitesUsedInFix
            )
            _gpsEvidence.value = res
            return res
        }

        return onNewLocation(best, "Android ${best.provider ?: "gnss"}")
    }

    private fun onNewLocation(location: Location, sourceLabel: String): GpsEvidence {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())
        if (!hasLocationPermission()) {
            stopListeningLocked()
            emitUnavailableLocation("runtime_permission_missing", isGnssEnabled = isLocationEnabled())
            return _gpsEvidence.value
        }
        if (!isLocationEnabled()) {
            stopListeningLocked()
            emitUnavailableLocation("all_location_providers_disabled", isGnssEnabled = false)
            return _gpsEvidence.value
        }
        if (!isValidAndroidLocation(location)) {
            val res = GpsEvidence(
                source = sourceLabel,
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "invalid_non_finite_coordinates",
                freshnessMs = null
            )
            _gpsEvidence.value = res
            return res
        }

        val nowElapsedMs = SystemClock.elapsedRealtime()
        val locElapsedMs = location.elapsedRealtimeNanos / 1_000_000L
        val ageMs = (nowElapsedMs - locElapsedMs).coerceAtLeast(0L)
        val status = if (ageMs <= STALE_FIX_THRESHOLD_MS) EvidenceStatus.ACTIVE else EvidenceStatus.STALE
        if (status == EvidenceStatus.ACTIVE) {
            lastBestLocation = location
        }
        val sats = lastSatellitesUsedInFix
            ?: location.extras?.getInt("satellites")?.takeIf { it > 0 }
        val isMocked = isLocationMocked(location)

        val evidence = GpsEvidence(
            source = sourceLabel,
            capturedAt = capturedAt,
            status = status,
            provenance = when {
                status == EvidenceStatus.STALE -> "stale_location_fix_excluded_from_live_radar"
                isMocked -> "emulated_or_mock_location_provider"
                else -> "device_observed_gnss"
            },
            freshnessMs = ageMs,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy.takeIf { it.isFinite() && it >= 0f } else null,
            altitudeMeters = if (location.hasAltitude()) location.altitude.takeIf { it.isFinite() } else null,
            speedMps = if (location.hasSpeed()) location.speed.takeIf { it.isFinite() && it >= 0f } else null,
            bearingDeg = if (location.hasBearing()) location.bearing.takeIf { it.isFinite() } else null,
            provider = location.provider,
            satellitesCount = sats
        )
        _gpsEvidence.value = evidence
        return evidence
    }

    private fun isValidAndroidLocation(location: Location): Boolean =
        GeospatialEngine.isValidCoordinate(location.latitude, location.longitude)

    private fun isLocationMocked(location: Location): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }
    }

    private fun refreshGpsSatelliteCountOnly() {
        val current = _gpsEvidence.value
        val used = lastSatellitesUsedInFix
        if (used != null && current.satellitesCount != used) {
            _gpsEvidence.value = current.copy(satellitesCount = used)
        }
    }

    private companion object {
        private const val STALE_FIX_THRESHOLD_MS = 300_000L
    }

    private fun mapConstellation(type: Int): String = when (type) {
        GnssStatus.CONSTELLATION_GPS -> "GPS"
        GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
        GnssStatus.CONSTELLATION_GALILEO -> "GALILEO"
        GnssStatus.CONSTELLATION_BEIDOU -> "BEIDOU"
        GnssStatus.CONSTELLATION_QZSS -> "QZSS"
        GnssStatus.CONSTELLATION_SBAS -> "SBAS"
        GnssStatus.CONSTELLATION_IRNSS -> "IRNSS"
        else -> "UNKNOWN"
    }

    fun hasGnssHardware(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)

    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission(): Boolean =
        hasFineLocation() ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }
}
