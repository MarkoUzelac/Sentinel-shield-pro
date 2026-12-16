package com.uzylabs.sentinelshield.prosec.ui.theme

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.themeDataStore by preferencesDataStore(name = "sentinel_theme_prefs")

enum class SentinelSkin(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val tagline: String
) {
    PHOSPHOR_MATRIX(
        id = "phosphor_matrix",
        displayName = "Phosphor Matrix",
        subtitle = "OLED Lime · Tactical Green",
        tagline = "REFINED PHOSPHOR MATRIX"
    ),
    ARCTIC_CYAN(
        id = "arctic_cyan",
        displayName = "Arctic Cyan",
        subtitle = "Deep Slate · Electric Cyan",
        tagline = "ARCTIC TACTICAL MATRIX"
    ),
    AMBER_COMMAND(
        id = "amber_command",
        displayName = "Amber Command",
        subtitle = "Carbon Dark · High-Contrast Gold",
        tagline = "AMBER COMMAND CONSOLE"
    ),
    OBSIDIAN_STEALTH(
        id = "obsidian_stealth",
        displayName = "Obsidian Stealth",
        subtitle = "Low-Glare Slate · Emerald Teal",
        tagline = "OBSIDIAN STEALTH OPS"
    );

    companion object {
        fun fromId(raw: String?): SentinelSkin =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) || it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: PHOSPHOR_MATRIX
    }
}

data class ThemePreferences(
    val skin: SentinelSkin = SentinelSkin.PHOSPHOR_MATRIX,
    val reducedMotion: Boolean = false
)

class ThemePreferencesRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val skinKey = stringPreferencesKey("ui_skin_id")
    private val reducedMotionKey = booleanPreferencesKey("ui_reduced_motion")

    private val _preferences = MutableStateFlow(ThemePreferences())
    val preferences: StateFlow<ThemePreferences> = _preferences.asStateFlow()

    init {
        scope.launch {
            val prefs = context.themeDataStore.data.first()
            _preferences.value = ThemePreferences(
                skin = SentinelSkin.fromId(prefs[skinKey]),
                reducedMotion = prefs[reducedMotionKey] ?: false
            )
        }
    }

    fun setSkin(skin: SentinelSkin) {
        val updated = _preferences.value.copy(skin = skin)
        _preferences.value = updated
        scope.launch {
            context.themeDataStore.edit { p ->
                p[skinKey] = skin.id
            }
        }
    }

    suspend fun saveSkinAndAwait(skin: SentinelSkin) {
        _preferences.value = _preferences.value.copy(skin = skin)
        context.themeDataStore.edit { p ->
            p[skinKey] = skin.id
        }
    }

    fun setReducedMotion(enabled: Boolean) {
        val updated = _preferences.value.copy(reducedMotion = enabled)
        _preferences.value = updated
        scope.launch {
            context.themeDataStore.edit { p ->
                p[reducedMotionKey] = enabled
            }
        }
    }

    suspend fun saveReducedMotionAndAwait(enabled: Boolean) {
        _preferences.value = _preferences.value.copy(reducedMotion = enabled)
        context.themeDataStore.edit { p ->
            p[reducedMotionKey] = enabled
        }
    }

    suspend fun readPersistedPreferences(): ThemePreferences {
        val prefs = context.themeDataStore.data.first()
        return ThemePreferences(
            skin = SentinelSkin.fromId(prefs[skinKey]),
            reducedMotion = prefs[reducedMotionKey] ?: false
        )
    }

    fun resetToDefaults() {
        val defaults = ThemePreferences()
        _preferences.value = defaults
        scope.launch {
            context.themeDataStore.edit { p ->
                p[skinKey] = defaults.skin.id
                p[reducedMotionKey] = defaults.reducedMotion
            }
        }
    }
}
