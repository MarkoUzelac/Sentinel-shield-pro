package com.aistudio.sentinelshield.prosec.audio

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.audioDataStore by preferencesDataStore(name = "sentinel_audio_prefs")

/**
 * DataStore repository managing user audio preferences, toggles, and volume levels.
 */
class AudioPreferencesRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val masterKey = booleanPreferencesKey("audio_master_enabled")
    private val uiKey = booleanPreferencesKey("audio_ui_enabled")
    private val detectionKey = booleanPreferencesKey("audio_detection_enabled")
    private val cellularKey = booleanPreferencesKey("audio_cellular_enabled")
    private val networkKey = booleanPreferencesKey("audio_network_enabled")
    private val bleKey = booleanPreferencesKey("audio_ble_enabled")
    private val privacyKey = booleanPreferencesKey("audio_privacy_enabled")
    private val criticalKey = booleanPreferencesKey("audio_critical_override")
    private val voiceKey = booleanPreferencesKey("audio_voice_enabled")
    private val vibrationKey = booleanPreferencesKey("audio_vibration_enabled")
    private val volumeKey = floatPreferencesKey("audio_volume_level")

    private val _preferences = MutableStateFlow(AudioPreferences())
    val preferences: StateFlow<AudioPreferences> = _preferences.asStateFlow()

    init {
        scope.launch {
            val p = context.audioDataStore.data.first()
            _preferences.value = AudioPreferences(
                masterAudioEnabled = p[masterKey] ?: false,
                uiSoundsEnabled = p[uiKey] ?: false,
                detectionSoundsEnabled = p[detectionKey] ?: true,
                cellularAlertsEnabled = p[cellularKey] ?: true,
                networkAlertsEnabled = p[networkKey] ?: true,
                bluetoothAlertsEnabled = p[bleKey] ?: true,
                privacyAlertsEnabled = p[privacyKey] ?: true,
                criticalAlarmOverride = p[criticalKey] ?: false,
                voiceAlertsEnabled = p[voiceKey] ?: false,
                vibrationEnabled = p[vibrationKey] ?: true,
                volumeLevel = p[volumeKey] ?: 0.85f
            )
        }
    }

    fun updatePreferences(updated: AudioPreferences) {
        _preferences.value = updated
        scope.launch {
            context.audioDataStore.edit { p ->
                p[masterKey] = updated.masterAudioEnabled
                p[uiKey] = updated.uiSoundsEnabled
                p[detectionKey] = updated.detectionSoundsEnabled
                p[cellularKey] = updated.cellularAlertsEnabled
                p[networkKey] = updated.networkAlertsEnabled
                p[bleKey] = updated.bluetoothAlertsEnabled
                p[privacyKey] = updated.privacyAlertsEnabled
                p[criticalKey] = updated.criticalAlarmOverride
                p[voiceKey] = updated.voiceAlertsEnabled
                p[vibrationKey] = updated.vibrationEnabled
                p[volumeKey] = updated.volumeLevel
            }
        }
    }

    fun resetToDefaults() {
        updatePreferences(AudioPreferences())
    }
}
