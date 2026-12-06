package com.aistudio.sentinelshield.prosec.repositories

import android.content.Context
import com.aistudio.sentinelshield.prosec.model.GpsEvidence
import com.aistudio.sentinelshield.prosec.telemetry.LocationCollector
import kotlinx.coroutines.flow.StateFlow

/**
 * Reactive repository wrapping repaired active LocationCollector (GPS + FusedLocation).
 */
class LocationRepository(private val collector: LocationCollector) {

    val gpsEvidence: StateFlow<GpsEvidence> = collector.gpsEvidence

    fun startTracking() = collector.startListening()

    fun stopTracking() = collector.stopListening()

    fun refreshSnapshot(): GpsEvidence = collector.collect()

    fun isLocationEnabled(): Boolean = collector.isLocationEnabled()
}

/**
 * Reactive repository exposing authentic GnssStatus satellite constellation telemetry.
 */
class GnssRepository(private val collector: LocationCollector) {

    val gnssEvidence = collector.gnssEvidence

    fun isGnssHardwareSupported(): Boolean = collector.hasGnssHardware()

    fun isLocationEnabled(): Boolean = collector.isLocationEnabled()
}
