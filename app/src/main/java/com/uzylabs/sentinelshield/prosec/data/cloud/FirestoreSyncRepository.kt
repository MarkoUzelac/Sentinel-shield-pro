package com.uzylabs.sentinelshield.prosec.data.cloud

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.uzylabs.sentinelshield.prosec.R
import com.uzylabs.sentinelshield.prosec.audio.AudioPreferences
import com.uzylabs.sentinelshield.prosec.data.local.EvidenceLogEntity
import com.uzylabs.sentinelshield.prosec.model.DnsBlockerConfig
import com.uzylabs.sentinelshield.prosec.model.NotificationPreferences
import com.uzylabs.sentinelshield.prosec.model.SecurityEvent
import com.uzylabs.sentinelshield.prosec.telemetry.CellAnomalyFinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/**
 * Authenticated Firestore synchronization repository using the named enterprise database
 * (`R.string.firestore_database_id`) and path-scoped `/users/{uid}/...` subcollections.
 * Never exposes WireGuard keys, OpenCellID keys, or subscriber identifiers to Firestore.
 */
class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        private val VALID_ID_REGEX = Regex("[^a-zA-Z0-9_\\-]")

        fun createOptional(context: Context): FirestoreSyncRepository? {
            return runCatching {
                val appContext = context.applicationContext
                val initialized = FirebaseApp.getApps(appContext).isNotEmpty() ||
                    FirebaseApp.initializeApp(appContext) != null
                if (!initialized) return null
                val dbId = appContext.getString(R.string.firestore_database_id).trim()
                if (dbId.isBlank()) return null
                FirestoreSyncRepository(FirebaseFirestore.getInstance(dbId), Firebase.auth)
            }.getOrNull()
        }

        internal fun sanitizeDocumentId(raw: String): String {
            val cleaned = raw.replace(VALID_ID_REGEX, "_")
            if (cleaned.length in 1..120) return cleaned
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(raw.toByteArray(Charsets.UTF_8))
                .take(16)
                .joinToString("") { "%02x".format(it) }
            return "doc_$digest"
        }
    }

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    fun observeEvidenceLogs(userId: String): Flow<List<CloudEvidenceLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user stream." }
        val path = "users/$uid/evidence_logs"
        emitAll(
            db.collection("users").document(uid).collection("evidence_logs")
                .orderBy("timestampMs", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudEvidenceLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSecurityFindings(userId: String): Flow<List<CloudSecurityFinding>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user stream." }
        val path = "users/$uid/security_findings"
        emitAll(
            db.collection("users").document(uid).collection("security_findings")
                .orderBy("timestampMs", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudSecurityFinding::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAppPreferences(userId: String): Flow<CloudAppPreferences?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user stream." }
        val path = "users/$uid/preferences/app"
        emitAll(
            db.collection("users").document(uid).collection("preferences").document("app")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CloudAppPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertUserProfile(displayName: String?, email: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val safeName = displayName?.trim()?.take(80)?.takeIf { it.isNotEmpty() } ?: "Sentinel Operator"
            val safeEmail = email?.trim()?.take(160)?.takeIf { it.isNotEmpty() }
            val syncNowMs = System.currentTimeMillis()
            FirestoreContractValidator.validateProfile(uid, uid, safeName, safeEmail, syncNowMs)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updateMap = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "lastSyncAtMs" to syncNowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) {
                    updateMap["email"] = safeEmail
                }
                docRef.update(updateMap).await()
            } else {
                val createMap = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "lastSyncAtMs" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) {
                    createMap["email"] = safeEmail
                }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchAppPreferences(): Result<CloudAppPreferences?> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/app"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("preferences").document("app")
            docPath = docRef.path
            val snap = docRef.get().await()
            val prefs = if (snap.exists()) {
                snap.toObject(CloudAppPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(prefs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPreferences(
        dnsConfig: DnsBlockerConfig,
        notificationPrefs: NotificationPreferences,
        audioPrefs: AudioPreferences,
        telemetryRefreshSeconds: Int,
        openCellIdConsent: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/app"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("preferences").document("app")
            docPath = docRef.path

            val safeCategories = notificationPrefs.enabledCategories
                .map { it.name.take(40) }
                .take(10)
            val safeRefresh = telemetryRefreshSeconds.coerceIn(0, 3600).toLong()
            val safeQuietStart = notificationPrefs.quietStartHour.coerceIn(0, 23).toLong()
            val safeQuietEnd = notificationPrefs.quietEndHour.coerceIn(0, 23).toLong()
            val safeThreshold = notificationPrefs.signalThresholdDbm.coerceIn(-150, -30).toLong()
            val safeVolume = audioPrefs.volumeLevel.toDouble().coerceIn(0.0, 1.0)

            FirestoreContractValidator.validatePreferences(
                dnsConfig.spywareC2Enabled,
                dnsConfig.malwareEnabled,
                dnsConfig.trackersEnabled,
                dnsConfig.includeUnverified,
                notificationPrefs.minimumSeverity.name,
                safeRefresh.toInt(),
                safeVolume
            )

            val mutableFields = mapOf<String, Any>(
                "dnsSpywareC2Enabled" to dnsConfig.spywareC2Enabled,
                "dnsMalwareEnabled" to dnsConfig.malwareEnabled,
                "dnsTrackersEnabled" to dnsConfig.trackersEnabled,
                "dnsIncludeUnverified" to dnsConfig.includeUnverified,
                "notifEnabledCategories" to safeCategories,
                "notifMinSeverity" to notificationPrefs.minimumSeverity.name,
                "notifQuietHoursActive" to notificationPrefs.quietHoursEnabled,
                "notifQuietStartHour" to safeQuietStart,
                "notifQuietEndHour" to safeQuietEnd,
                "notifSignalThresholdDbm" to safeThreshold,
                "audioMasterEnabled" to audioPrefs.masterAudioEnabled,
                "audioDetectionEnabled" to audioPrefs.detectionSoundsEnabled,
                "audioVibrationEnabled" to audioPrefs.vibrationEnabled,
                "audioVolumeLevel" to safeVolume,
                "telemetryRefreshSeconds" to safeRefresh,
                "openCellIdConsent" to openCellIdConsent,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(mutableFields).await()
            } else {
                val createFields = mutableFields.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncEvidenceLogs(logs: List<EvidenceLogEntity>): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/evidence_logs"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("evidence_logs")
            val existingIds = colRef.limit(200).get().await().documents.map { it.id }.toSet()
            var synced = 0
            val batch = db.batch()
            val targetLogs = logs.take(50)
            targetLogs.forEach { log ->
                val docId = sanitizeDocumentId("ev_${log.id}")
                val docRef = colRef.document(docId)
                docPath = docRef.path
                val mutableFields = mapOf<String, Any>(
                    "localRecordId" to log.id.coerceAtLeast(0L),
                    "domain" to log.domain.take(40).ifBlank { "GENERAL" },
                    "timestampMs" to log.timestampMs.coerceAtLeast(0L),
                    "capturedAt" to log.capturedAt.take(64).ifBlank { "1970-01-01T00:00:00Z" },
                    "source" to log.source.take(120).ifBlank { "Sentinel" },
                    "measurement" to log.measurement.take(300).ifBlank { "Observation" },
                    "confidence" to log.confidence.take(64).ifBlank { "UNKNOWN" },
                    "verificationStatus" to log.verificationStatus.take(64).ifBlank { "UNVERIFIED" },
                    "details" to log.details.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (docId in existingIds) {
                    batch.update(docRef, mutableFields)
                } else {
                    val createFields = mutableFields.toMutableMap().apply {
                        put("userId", uid)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    batch.set(docRef, createFields)
                }
                synced++
            }
            if (synced > 0) {
                batch.commit().await()
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncSecurityFindings(
        anomalies: List<CellAnomalyFinding>,
        events: List<SecurityEvent>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/security_findings"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("security_findings")
            val existingIds = colRef.limit(200).get().await().documents.map { it.id }.toSet()
            var synced = 0
            val batch = db.batch()

            anomalies.take(25).forEach { anomaly ->
                val docId = sanitizeDocumentId("anom_${anomaly.id}")
                val docRef = colRef.document(docId)
                docPath = docRef.path
                FirestoreContractValidator.validateFinding(
                    "ANOMALY",
                    anomaly.title.take(200).ifBlank { "Cellular Anomaly" },
                    anomaly.description.take(1000),
                    anomaly.formattedTimestamp.take(64).ifBlank { "1970-01-01T00:00:00Z" },
                    anomaly.timestampMs.coerceAtLeast(0L)
                )
                val mutableFields = mapOf<String, Any>(
                    "findingKind" to "ANOMALY",
                    "category" to "CELLULAR",
                    "severity" to anomaly.riskLevel.name.take(64),
                    "classification" to anomaly.type.name.take(64),
                    "title" to anomaly.title.take(200).ifBlank { "Cellular Anomaly" },
                    "description" to anomaly.description.take(1000),
                    "technicalEvidence" to anomaly.technicalEvidence.take(1000),
                    "recommendedAction" to anomaly.recommendedAction.take(600),
                    "confidence" to anomaly.riskLevel.displayName.take(64),
                    "observedAt" to anomaly.formattedTimestamp.take(64).ifBlank { "1970-01-01T00:00:00Z" },
                    "timestampMs" to anomaly.timestampMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (docId in existingIds) {
                    batch.update(docRef, mutableFields)
                } else {
                    val createFields = mutableFields.toMutableMap().apply {
                        put("userId", uid)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    batch.set(docRef, createFields)
                }
                synced++
            }

            events.take(25).forEach { ev ->
                val docId = sanitizeDocumentId("sec_${ev.id}")
                val docRef = colRef.document(docId)
                docPath = docRef.path
                FirestoreContractValidator.validateFinding(
                    "SECURITY_EVENT",
                    ev.title.take(200).ifBlank { "Security Event" },
                    ev.explanation.take(1000),
                    ev.timestamp.take(64).ifBlank { "1970-01-01T00:00:00Z" },
                    System.currentTimeMillis()
                )
                val mutableFields = mapOf<String, Any>(
                    "findingKind" to "SECURITY_EVENT",
                    "category" to ev.category.take(64).ifBlank { "SECURITY" },
                    "severity" to ev.severity.name.take(64),
                    "classification" to ev.classification.name.take(64),
                    "title" to ev.title.take(200).ifBlank { "Security Event" },
                    "description" to ev.explanation.take(1000),
                    "technicalEvidence" to ev.technicalEvidence.take(1000),
                    "recommendedAction" to ev.recommendedAction.take(600),
                    "confidence" to ev.confidence.take(64),
                    "observedAt" to ev.timestamp.take(64).ifBlank { "1970-01-01T00:00:00Z" },
                    "timestampMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (docId in existingIds) {
                    batch.update(docRef, mutableFields)
                } else {
                    val createFields = mutableFields.toMutableMap().apply {
                        put("userId", uid)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                    batch.set(docRef, createFields)
                }
                synced++
            }

            if (synced > 0) {
                batch.commit().await()
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
