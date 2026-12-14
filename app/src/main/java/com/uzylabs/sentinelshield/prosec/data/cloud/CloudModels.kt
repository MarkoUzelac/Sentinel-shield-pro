package com.uzylabs.sentinelshield.prosec.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val lastSyncAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudAppPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dnsSpywareC2Enabled: Boolean = true,
    val dnsMalwareEnabled: Boolean = true,
    val dnsTrackersEnabled: Boolean = true,
    val dnsIncludeUnverified: Boolean = false,
    val notifEnabledCategories: List<String> = emptyList(),
    val notifMinSeverity: String = "LOW",
    val notifQuietHoursActive: Boolean = false,
    val notifQuietStartHour: Long = 22L,
    val notifQuietEndHour: Long = 7L,
    val notifSignalThresholdDbm: Long = -105L,
    val audioMasterEnabled: Boolean = false,
    val audioDetectionEnabled: Boolean = true,
    val audioVibrationEnabled: Boolean = true,
    val audioVolumeLevel: Double = 0.85,
    val telemetryRefreshSeconds: Long = 5L,
    val openCellIdConsent: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudEvidenceLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val localRecordId: Long = 0L,
    val domain: String = "",
    val timestampMs: Long = 0L,
    val capturedAt: String = "",
    val source: String = "",
    val measurement: String = "",
    val confidence: String = "",
    val verificationStatus: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudSecurityFinding(
    @DocumentId val id: String = "",
    val userId: String = "",
    val findingKind: String = "SECURITY_EVENT",
    val category: String = "",
    val severity: String = "",
    val classification: String = "",
    val title: String = "",
    val description: String = "",
    val technicalEvidence: String = "",
    val recommendedAction: String = "",
    val confidence: String = "",
    val observedAt: String = "",
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class CloudSyncStatus {
    OFFLINE_LOCAL_ONLY,
    READY,
    SYNCING,
    SYNCED,
    ERROR
}

data class CloudAuthState(
    val isSignedIn: Boolean = false,
    val uid: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val isBusy: Boolean = false,
    val firebaseConfigured: Boolean = false,
    val errorMessage: String? = null
)

data class CloudSyncSummary(
    val status: CloudSyncStatus = CloudSyncStatus.OFFLINE_LOCAL_ONLY,
    val syncedEvidenceCount: Int = 0,
    val syncedFindingsCount: Int = 0,
    val preferencesSynced: Boolean = false,
    val lastSyncLabel: String = "Offline / Local Only",
    val errorMessage: String? = null
)

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}
