package com.uzylabs.sentinelshield.prosec.data.cloud

/** Client-side guard for shared Firestore field constraints. Rules remain authoritative. */
object FirestoreContractValidator {
    private const val MAX_SAFE_INTEGER = 9_007_199_254_740_991L

    private fun validateLength(field: String, value: String, min: Int, max: Int) {
        val length = value.codePointCount(0, value.length)
        require(length in min..max) { "$field must contain $min..$max Unicode code points" }
    }

    fun validateProfile(
        authenticatedUid: String,
        userId: String,
        displayName: String,
        email: String?,
        lastSyncAtMs: Long
    ) {
        require(authenticatedUid.isNotBlank()) { "Authenticated UID is required" }
        require(userId == authenticatedUid) { "userId must match authenticated UID" }
        validateLength("displayName", displayName, 1, 80)
        email?.let { validateLength("email", it, 0, 160) }
        require(lastSyncAtMs in 0L..MAX_SAFE_INTEGER) {
            "lastSyncAtMs must be a non-negative JavaScript-safe integer"
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun validatePreferences(
        dnsSpywareC2Enabled: Boolean,
        dnsMalwareEnabled: Boolean,
        dnsTrackersEnabled: Boolean,
        dnsIncludeUnverified: Boolean,
        notifMinSeverity: String,
        telemetryRefreshSeconds: Int,
        audioVolumeLevel: Double
    ) {
        require(notifMinSeverity in setOf("INFO", "LOW", "MEDIUM", "HIGH", "CRITICAL")) {
            "notifMinSeverity is not an allowed severity"
        }
        require(telemetryRefreshSeconds in 0..3600) { "telemetryRefreshSeconds must be 0..3600" }
        require(audioVolumeLevel.isFinite() && audioVolumeLevel in 0.0..1.0) {
            "audioVolumeLevel must be finite and 0.0..1.0"
        }
    }

    fun validateFinding(
        findingKind: String,
        title: String,
        description: String,
        observedAt: String,
        timestampMs: Long
    ) {
        require(findingKind == "ANOMALY" || findingKind == "SECURITY_EVENT") {
            "findingKind must be ANOMALY or SECURITY_EVENT"
        }
        validateLength("title", title, 1, 200)
        validateLength("description", description, 0, 1000)
        validateLength("observedAt", observedAt, 1, 64)
        require(timestampMs in 0L..MAX_SAFE_INTEGER) {
            "timestampMs must be a non-negative JavaScript-safe integer"
        }
    }
}
