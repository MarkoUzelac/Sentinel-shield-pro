package com.example.telemetry

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.model.EvidenceStatus
import com.example.model.GpsEvidence
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Native Android GNSS / GPS Location Collector.
 * Extracts authentic geographic coordinates and positioning accuracy.
 * Never fabricates coordinates, speed, or accuracy.
 */
class LocationCollector(private val context: Context) {

    fun collect(): GpsEvidence {
        val capturedAt = formatUtcTimestamp(System.currentTimeMillis())

        if (!hasLocationPermission()) {
            return GpsEvidence(
                source = "Android LocationManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "runtime_permission_missing",
                freshnessMs = null
            )
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            return GpsEvidence(
                source = "Android LocationManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "location_service_unavailable",
                freshnessMs = null
            )
        }

        val providers = lm.getProviders(true)
        if (providers.isEmpty()) {
            return GpsEvidence(
                source = "Android LocationManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "all_location_providers_disabled",
                freshnessMs = null
            )
        }

        var bestLocation: Location? = null
        for (provider in providers) {
            val loc = try {
                lm.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
            if (loc != null) {
                if (bestLocation == null || loc.accuracy < (bestLocation.accuracy)) {
                    bestLocation = loc
                }
            }
        }

        if (bestLocation == null) {
            return GpsEvidence(
                source = "Android LocationManager",
                capturedAt = capturedAt,
                status = EvidenceStatus.UNAVAILABLE,
                provenance = "no_last_known_location",
                freshnessMs = null
            )
        }

        val nowElapsedMs = SystemClock.elapsedRealtime()
        val locElapsedMs = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN_MR1) {
            bestLocation.elapsedRealtimeNanos / 1_000_000L
        } else {
            nowElapsedMs - (System.currentTimeMillis() - bestLocation.time)
        }

        val ageMs = (nowElapsedMs - locElapsedMs).coerceAtLeast(0L)
        val status = if (ageMs <= 300_000L) EvidenceStatus.ACTIVE else EvidenceStatus.STALE

        return GpsEvidence(
            source = "Android LocationManager/${bestLocation.provider}",
            capturedAt = capturedAt,
            status = status,
            provenance = "device_observed_gnss",
            freshnessMs = ageMs,
            latitude = bestLocation.latitude,
            longitude = bestLocation.longitude,
            accuracyMeters = if (bestLocation.hasAccuracy()) bestLocation.accuracy else null,
            altitudeMeters = if (bestLocation.hasAltitude()) bestLocation.altitude else null,
            speedMps = if (bestLocation.hasSpeed()) bestLocation.speed else null,
            bearingDeg = if (bestLocation.hasBearing()) bestLocation.bearing else null,
            provider = bestLocation.provider,
            satellitesCount = bestLocation.extras?.getInt("satellites")?.takeIf { it > 0 }
        )
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun formatUtcTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }
}
