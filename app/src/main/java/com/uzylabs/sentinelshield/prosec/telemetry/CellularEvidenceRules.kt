package com.uzylabs.sentinelshield.prosec.telemetry

import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus

data class FreshnessResult(
    val ageMillis: Long?,
    val status: EvidenceStatus
)

data class NrIdentityFields(
    val areaCode: Int?,
    val channelNumber: Int?
)

/**
 * Android CellInfo timestamps use elapsed-realtime time since boot.
 * API 30+ exposes milliseconds; older APIs expose nanoseconds.
 */
fun cellTimestampToElapsedRealtimeMillis(rawTimestamp: Long, apiLevel: Int): Long? {
    if (rawTimestamp <= 0L) return null
    return if (apiLevel >= 30) rawTimestamp else rawTimestamp / 1_000_000L
}

/**
 * Calculates evidence freshness using monotonic elapsed-realtime.
 * Default TTL is 300_000 ms (5 minutes).
 */
fun calculateCellFreshness(
    hasCells: Boolean,
    nowElapsedRealtimeMs: Long,
    timestampsElapsedRealtimeMs: List<Long>,
    ttlMillis: Long = 300_000L
): FreshnessResult {
    require(ttlMillis >= 0L) { "TTL must not be negative" }
    if (!hasCells) return FreshnessResult(null, EvidenceStatus.UNAVAILABLE)
    val freshest = timestampsElapsedRealtimeMs.maxOrNull()
        ?: return FreshnessResult(null, EvidenceStatus.ACTIVE_UNVERIFIED)
    val age = (nowElapsedRealtimeMs - freshest).coerceAtLeast(0L)
    return FreshnessResult(
        ageMillis = age,
        status = if (age <= ttlMillis) EvidenceStatus.ACTIVE else EvidenceStatus.STALE
    )
}

/**
 * Keep the 5G Tracking Area Code and NR-ARFCN in their own fields.
 * NR-ARFCN is a radio-channel number, not an area code.
 */
fun mapNrIdentityFields(
    tac: Int,
    nrarfcn: Int,
    unavailableValue: Int
): NrIdentityFields = NrIdentityFields(
    areaCode = tac.takeUnless { it == unavailableValue },
    channelNumber = nrarfcn.takeUnless { it == unavailableValue }
)

/**
 * Translates LTE EARFCN or NR NRARFCN to an estimated frequency band label.
 */
fun getBandDescription(technology: String, channelNumber: Int?): String {
    if (channelNumber == null) return "Unknown Band"
    return when (technology.uppercase()) {
        "LTE" -> when {
            channelNumber in 0..599 -> "Band 1 (2100 MHz)"
            channelNumber in 600..1199 -> "Band 2 (1900 MHz)"
            channelNumber in 1200..1949 -> "Band 3 (1800 MHz)"
            channelNumber in 1950..2399 -> "Band 4 (AWS-1 1700/2100 MHz)"
            channelNumber in 2400..2649 -> "Band 5 (850 MHz)"
            channelNumber in 2750..3449 -> "Band 7 (2600 MHz)"
            channelNumber in 3450..3799 -> "Band 8 (900 MHz)"
            channelNumber in 6150..6449 -> "Band 20 (800 MHz DD)"
            channelNumber in 9210..9659 -> "Band 28 (700 MHz APT)"
            channelNumber in 37750..38249 -> "Band 38 (TDD 2600 MHz)"
            channelNumber in 38650..39649 -> "Band 40 (TDD 2300 MHz)"
            channelNumber in 39650..41589 -> "Band 41 (TDD 2500 MHz)"
            else -> "LTE EARFCN $channelNumber"
        }
        "NR" -> when {
            channelNumber in 422000..434000 -> "n1 (2100 MHz)"
            channelNumber in 356000..368000 -> "n3 (1800 MHz)"
            channelNumber in 151600..160600 -> "n28 (700 MHz)"
            channelNumber in 499200..537999 -> "n41 (2500 MHz)"
            channelNumber in 620000..680000 -> "n78 (3500 MHz C-Band)"
            channelNumber in 693334..733333 -> "n77 (3700 MHz)"
            else -> "5G NR-ARFCN $channelNumber"
        }
        else -> "$technology Channel $channelNumber"
    }
}

/**
 * Signal quality textual interpretation.
 */
fun evaluateSignalQuality(technology: String, signalDbm: Int?): String {
    if (signalDbm == null) return "UNAVAILABLE"
    return when (technology.uppercase()) {
        "LTE", "NR" -> when {
            signalDbm >= -80 -> "EXCELLENT"
            signalDbm >= -95 -> "GOOD"
            signalDbm >= -105 -> "FAIR"
            signalDbm >= -120 -> "POOR"
            else -> "CRITICAL_LOW"
        }
        else -> when {
            signalDbm >= -70 -> "EXCELLENT"
            signalDbm >= -85 -> "GOOD"
            signalDbm >= -100 -> "FAIR"
            else -> "POOR"
        }
    }
}

/**
 * Android does not expose the serving cell's cipher to ordinary apps, so a missing value is
 * reported as missing instead of being inferred from the radio technology.
 */
fun cipherDisplayLabel(cipheringAlgorithm: String?): String =
    cipheringAlgorithm?.takeIf { it.isNotBlank() } ?: "NOT REPORTED BY ANDROID"
