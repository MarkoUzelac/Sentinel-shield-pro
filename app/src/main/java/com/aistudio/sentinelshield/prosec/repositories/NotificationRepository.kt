package com.aistudio.sentinelshield.prosec.repositories

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aistudio.sentinelshield.prosec.MainActivity
import com.aistudio.sentinelshield.prosec.data.local.NotificationLogDao
import com.aistudio.sentinelshield.prosec.data.local.NotificationLogEntity
import com.aistudio.sentinelshield.prosec.model.NotificationCategory
import com.aistudio.sentinelshield.prosec.model.NotificationPreferences
import com.aistudio.sentinelshield.prosec.model.SecurityEvent
import com.aistudio.sentinelshield.prosec.model.SecuritySeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

private val Context.notifDataStore by preferencesDataStore(name = "sentinel_notification_prefs")

/**
 * 5-Channel Real-Time Security Notification Engine with quiet hours,
 * severity threshold filtering, cooldown deduplication, Room audit history, and deep links.
 */
class NotificationRepository(
    private val context: Context,
    private val notificationLogDao: NotificationLogDao
) {
    companion object {
        const val EXTRA_TARGET_SCREEN = "sentinel_target_screen"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val enabledCatsKey = stringSetPreferencesKey("enabled_categories")
    private val minSeverityKey = intPreferencesKey("min_severity_ordinal")
    private val quietEnabledKey = booleanPreferencesKey("quiet_hours_enabled")
    private val quietStartKey = intPreferencesKey("quiet_start_hour")
    private val quietEndKey = intPreferencesKey("quiet_end_hour")
    private val signalThresholdKey = intPreferencesKey("signal_threshold_dbm")

    private val cooldownMap = ConcurrentHashMap<String, Long>()
    private val eventCooldownMs = 10 * 60_000L

    private val _preferences = MutableStateFlow(NotificationPreferences())
    val preferences: StateFlow<NotificationPreferences> = _preferences.asStateFlow()

    val recentHistory: Flow<List<NotificationLogEntity>> = notificationLogDao.observeRecent(100)
    val unreadCount: Flow<Int> = notificationLogDao.observeUnreadCount()

    init {
        ensureChannelsCreated()
        scope.launch {
            val prefs = context.notifDataStore.data.first()
            val cats = prefs[enabledCatsKey]?.mapNotNull { name ->
                NotificationCategory.entries.firstOrNull { it.name == name }
            }?.toSet() ?: NotificationCategory.entries.toSet()
            val sevOrdinal = prefs[minSeverityKey] ?: SecuritySeverity.LOW.ordinal
            val sev = SecuritySeverity.entries.getOrElse(sevOrdinal) { SecuritySeverity.LOW }
            _preferences.value = NotificationPreferences(
                enabledCategories = cats,
                minimumSeverity = sev,
                quietHoursEnabled = prefs[quietEnabledKey] ?: false,
                quietStartHour = prefs[quietStartKey] ?: 22,
                quietEndHour = prefs[quietEndKey] ?: 7,
                signalThresholdDbm = prefs[signalThresholdKey] ?: -105
            )
        }
    }

    fun ensureChannelsCreated() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        NotificationCategory.entries.forEach { category ->
            val importance = when (category) {
                NotificationCategory.CRITICAL_SECURITY -> NotificationManager.IMPORTANCE_HIGH
                NotificationCategory.NETWORK_ANOMALIES,
                NotificationCategory.CELLULAR_CHANGES,
                NotificationCategory.DEVICE_SECURITY -> NotificationManager.IMPORTANCE_DEFAULT
                NotificationCategory.SYSTEM_STATUS -> NotificationManager.IMPORTANCE_LOW
            }
            val channel = NotificationChannel(category.channelId, category.title, importance).apply {
                description = "Sentinel Shield PRO ${category.title} telemetry alerts"
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun updatePreferences(updated: NotificationPreferences) {
        _preferences.value = updated
        scope.launch {
            context.notifDataStore.edit { p ->
                p[enabledCatsKey] = updated.enabledCategories.map { it.name }.toSet()
                p[minSeverityKey] = updated.minimumSeverity.ordinal
                p[quietEnabledKey] = updated.quietHoursEnabled
                p[quietStartKey] = updated.quietStartHour
                p[quietEndKey] = updated.quietEndHour
                p[signalThresholdKey] = updated.signalThresholdDbm
            }
        }
    }

    fun dispatchEvents(events: List<SecurityEvent>) {
        events.filter { it.severity >= SecuritySeverity.MEDIUM }.forEach { event ->
            val category = mapCategory(event)
            val key = "${event.category}:${event.title}"
            val nowMs = System.currentTimeMillis()
            val last = cooldownMap[key] ?: 0L
            if (nowMs - last < eventCooldownMs) return@forEach
            cooldownMap[key] = nowMs

            val prefs = _preferences.value
            val shouldPost = category in prefs.enabledCategories &&
                event.severity.ordinal >= prefs.minimumSeverity.ordinal &&
                (!prefs.quietHoursEnabled || !isWithinQuietHours(prefs) || event.severity == SecuritySeverity.CRITICAL) &&
                hasPostPermission()

            var posted = false
            if (shouldPost) {
                posted = postSystemNotification(category, event, nowMs.toInt())
            }

            scope.launch {
                try {
                    notificationLogDao.insert(
                        NotificationLogEntity(
                            eventKey = key,
                            category = category.name,
                            severity = event.severity.name,
                            title = event.title,
                            message = event.explanation,
                            targetScreen = event.targetScreen,
                            wasPostedToSystem = posted,
                            timestampMs = nowMs,
                            capturedAt = event.timestamp,
                            isRead = false,
                            sourceModule = event.source,
                            verificationStatus = when (event.severity) {
                                SecuritySeverity.CRITICAL -> "Critical Security Indicator — Verification Required"
                                SecuritySeverity.HIGH -> "Suspicious Indicator — Not Confirmed Surveillance"
                                else -> "Informational Diagnostic Observation"
                            },
                            disclaimer = getDisclaimerForEvent(event)
                        )
                    )
                } catch (_: Exception) {
                }
            }
        }
    }

    fun sendTestAlert() {
        val nowMs = System.currentTimeMillis()
        val testEvent = SecurityEvent(
            id = "test_$nowMs",
            timestamp = "LIVE TEST",
            source = "Notification Diagnostics",
            technicalEvidence = "User-triggered diagnostic alert",
            severity = SecuritySeverity.HIGH,
            classification = com.aistudio.sentinelshield.prosec.model.SecurityClassification.INFORMATIONAL,
            confidence = "DIAGNOSTIC",
            title = "Sentinel Shield Alert Test",
            explanation = "5-channel real-time security notification pipeline verified.",
            recommendedAction = "Tap notification to jump to Security Center.",
            category = "CELLULAR",
            targetScreen = "THREAT_CENTER"
        )
        val posted = if (hasPostPermission()) {
            postSystemNotification(NotificationCategory.CELLULAR_CHANGES, testEvent, 9001)
        } else false

        scope.launch {
            notificationLogDao.insert(
                NotificationLogEntity(
                    eventKey = "TEST_ALERT",
                    category = NotificationCategory.CELLULAR_CHANGES.name,
                    severity = testEvent.severity.name,
                    title = testEvent.title,
                    message = testEvent.explanation,
                    targetScreen = testEvent.targetScreen,
                    wasPostedToSystem = posted,
                    timestampMs = nowMs,
                    capturedAt = "DIAGNOSTIC",
                    isRead = false,
                    sourceModule = "Notification Diagnostics",
                    verificationStatus = "Diagnostic Test Record",
                    disclaimer = "This is a user-initiated diagnostic test alert verifying the notification and audio dispatch pipeline."
                )
            )
        }
    }

    fun recordAnomalyNotification(
        eventKey: String,
        title: String,
        message: String,
        severity: SecuritySeverity,
        category: NotificationCategory,
        sourceModule: String,
        targetScreen: String,
        capturedAt: String,
        verificationStatus: String,
        disclaimer: String
    ) {
        val nowMs = System.currentTimeMillis()
        val last = cooldownMap[eventKey] ?: 0L
        if (nowMs - last < eventCooldownMs) return
        cooldownMap[eventKey] = nowMs

        scope.launch {
            try {
                notificationLogDao.insert(
                    NotificationLogEntity(
                        eventKey = eventKey,
                        category = category.name,
                        severity = severity.name,
                        title = title,
                        message = message,
                        targetScreen = targetScreen,
                        wasPostedToSystem = false,
                        timestampMs = nowMs,
                        capturedAt = capturedAt,
                        isRead = false,
                        sourceModule = sourceModule,
                        verificationStatus = verificationStatus,
                        disclaimer = disclaimer
                    )
                )
            } catch (_: Exception) {
            }
        }
    }

    suspend fun markAsRead(id: Long) {
        notificationLogDao.markAsRead(id)
    }

    suspend fun markAllAsRead() {
        notificationLogDao.markAllAsRead()
    }

    suspend fun deleteById(id: Long) {
        notificationLogDao.deleteById(id)
    }

    suspend fun clearHistory() {
        notificationLogDao.clearAll()
    }

    private fun getDisclaimerForEvent(event: SecurityEvent): String = when {
        event.category.contains("CELL", ignoreCase = true) ->
            "An unusual cellular network observation was detected. This indicator alone does not confirm the presence of an IMSI catcher, interception device or surveillance activity."
        event.category.contains("WIFI", ignoreCase = true) || event.category.contains("NET", ignoreCase = true) ->
            "An unusual network event was detected. The available evidence does not necessarily indicate unauthorized access or interception."
        event.category.contains("BLE", ignoreCase = true) || event.category.contains("BLUETOOTH", ignoreCase = true) ->
            "A Bluetooth beacon pattern matching known tracking-device characteristics was observed. This does not establish the identity of the device owner or confirm that you are being tracked."
        event.severity == SecuritySeverity.CRITICAL ->
            "Critical security indicator detected. Review the available evidence immediately. This alert reflects the detected condition and should not be interpreted as proof of surveillance or compromise unless independently verified."
        else ->
            "A security or privacy indicator was identified. Additional investigation is required to determine whether the device is affected."
    }

    private fun postSystemNotification(
        category: NotificationCategory,
        event: SecurityEvent,
        notifId: Int
    ): Boolean {
        return try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_SCREEN, event.targetScreen)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notifId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, category.channelId)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(event.title)
                .setContentText(event.explanation)
                .setStyle(NotificationCompat.BigTextStyle().bigText("${event.explanation}\nAction: ${event.recommendedAction}"))
                .setPriority(
                    if (category == NotificationCategory.CRITICAL_SECURITY) {
                        NotificationCompat.PRIORITY_HIGH
                    } else {
                        NotificationCompat.PRIORITY_DEFAULT
                    }
                )
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun mapCategory(event: SecurityEvent): NotificationCategory = when {
        event.severity == SecuritySeverity.CRITICAL -> NotificationCategory.CRITICAL_SECURITY
        event.category == "ROGUE_CELL" || event.category == "CELLULAR" -> NotificationCategory.CELLULAR_CHANGES
        event.category == "WIFI" || event.category == "NETWORK" -> NotificationCategory.NETWORK_ANOMALIES
        event.category == "DEVICE" || event.category == "LINK" -> NotificationCategory.DEVICE_SECURITY
        else -> NotificationCategory.SYSTEM_STATUS
    }

    private fun isWithinQuietHours(prefs: NotificationPreferences): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (prefs.quietStartHour <= prefs.quietEndHour) {
            hour in prefs.quietStartHour until prefs.quietEndHour
        } else {
            hour >= prefs.quietStartHour || hour < prefs.quietEndHour
        }
    }

    private fun hasPostPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
}
