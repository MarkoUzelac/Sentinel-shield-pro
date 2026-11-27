package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Sentinel Shield PRO Native Audio, Voice Synthesizer, and Haptic Feedback Manager.
 *
 * Utilizes low-latency SoundPool for synthesized 16-bit PCM sound effects,
 * system Vibrator with contextual waveforms, and lifecycle-aware TextToSpeech
 * for mission-critical spoken alerts.
 */
class SentinelAudioManager(
    private val context: Context,
    private val preferencesRepository: AudioPreferencesRepository
) : SoundPool.OnLoadCompleteListener {

    companion object {
        private const val MAX_ANOMALY_CACHE_AGE_MS = 7_200_000L

        @Volatile
        private var INSTANCE: SentinelAudioManager? = null

        fun getInstance(context: Context, preferencesRepository: AudioPreferencesRepository): SentinelAudioManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SentinelAudioManager(context.applicationContext, preferencesRepository).also {
                    INSTANCE = it
                }
            }
        }

        private fun clearInstance(instance: SentinelAudioManager) {
            synchronized(this) {
                if (INSTANCE === instance) INSTANCE = null
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val soundPool: SoundPool
    private val soundIdMap = ConcurrentHashMap<SentinelSoundEffect, Int>()
    private val loadedSounds = ConcurrentHashMap.newKeySet<Int>()
    private val cooldownMap = ConcurrentHashMap<SentinelSoundEffect, Long>()
    private val lastAnomalyPlayback = ConcurrentHashMap<String, Long>()
    private val released = AtomicBoolean(false)

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    init {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(audioAttributes)
            .build()

        soundPool.setOnLoadCompleteListener(this)

        preloadSoundLibrary()
        initializeTts()
    }

    private fun preloadSoundLibrary() {
        for (effect in SentinelSoundEffect.entries) {
            try {
                val soundId = soundPool.load(context, effect.rawResId, 1)
                soundIdMap[effect] = soundId
            } catch (_: Exception) {
            }
        }
    }

    private fun initializeTts() {
        try {
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale.US)
                    isTtsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                            result != TextToSpeech.LANG_NOT_SUPPORTED
                    tts?.setPitch(0.95f)
                    tts?.setSpeechRate(1.05f)
                }
            }
        } catch (_: Exception) {
            isTtsReady = false
        }
    }

    override fun onLoadComplete(soundPool: SoundPool?, sampleId: Int, status: Int) {
        if (status == 0) {
            loadedSounds.add(sampleId)
        }
    }

    /**
     * Plays a synthesized sound effect based on active audio preferences,
     * category toggles, cooldown deduplication, and volume configuration.
     */
    fun play(effect: SentinelSoundEffect) {
        if (!released.get()) playInternal(effect)
    }

    /**
     * Deduplicates the same anomaly signature so a persistent detector result
     * cannot repeatedly alarm on every telemetry poll.
     */
    fun playAnomaly(effect: SentinelSoundEffect, signature: String, cooldownMs: Long = 60_000L) {
        if (released.get() || signature.isBlank() || cooldownMs <= 0L) return
        val now = System.currentTimeMillis()
        var shouldPlay = false
        lastAnomalyPlayback.compute(signature) { _, previous ->
            if (previous == null || now - previous >= cooldownMs) {
                shouldPlay = true
                now
            } else {
                previous
            }
        }
        if (!shouldPlay) return

        if (lastAnomalyPlayback.size > 256) {
            lastAnomalyPlayback.entries.removeIf { now - it.value > MAX_ANOMALY_CACHE_AGE_MS }
        }
        playInternal(effect)
    }

    private fun playInternal(effect: SentinelSoundEffect) {
        if (released.get()) return
        val prefs = preferencesRepository.preferences.value

        // Check master audio or critical alarm override
        if (!prefs.masterAudioEnabled && (!effect.isCritical || !prefs.criticalAlarmOverride)) {
            return
        }

        // Check category-level permission
        val categoryAllowed = when (effect.category) {
            AudioCategory.UI -> prefs.uiSoundsEnabled
            AudioCategory.DETECTION -> prefs.detectionSoundsEnabled
            AudioCategory.CELLULAR -> prefs.cellularAlertsEnabled
            AudioCategory.NETWORK -> prefs.networkAlertsEnabled
            AudioCategory.BLUETOOTH -> prefs.bluetoothAlertsEnabled
            AudioCategory.PRIVACY -> prefs.privacyAlertsEnabled
        }

        if (!categoryAllowed && (!effect.isCritical || !prefs.criticalAlarmOverride)) {
            return
        }

        // Apply rate-limiting cooldowns to avoid audio glitching/stuttering
        val now = System.currentTimeMillis()
        val minInterval = when {
            effect.category == AudioCategory.UI -> 150L
            effect.isCritical -> 3000L
            else -> 1200L
        }
        val lastPlayed = cooldownMap[effect] ?: 0L
        if (now - lastPlayed < minInterval) {
            return
        }
        cooldownMap[effect] = now

        // Play audio from SoundPool
        val soundId = soundIdMap[effect]
        if (soundId != null && loadedSounds.contains(soundId)) {
            val vol = (prefs.volumeLevel * (if (effect.isCritical) 1.0f else 0.85f)).coerceIn(0.0f, 1.0f)
            val priority = if (effect.isCritical) 2 else 1
            soundPool.play(soundId, vol, vol, priority, 0, 1.0f)
        }

        // Trigger contextual haptic vibration
        if (prefs.vibrationEnabled) {
            triggerHaptic(effect)
        }

        // Speak alert phrase if voice synthesiser is enabled
        if (prefs.voiceAlertsEnabled && effect.speechPhrase != null && isTtsReady) {
            speakAlert(effect.speechPhrase)
        }
    }

    private fun triggerHaptic(effect: SentinelSoundEffect) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                when {
                    effect.isCritical -> {
                        // Triple urgency buzz for critical anomalies
                        val timings = longArrayOf(0, 180, 80, 180, 80, 300)
                        val amplitudes = intArrayOf(0, 255, 0, 255, 0, 255)
                        vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                    }
                    effect.category == AudioCategory.DETECTION || effect.category == AudioCategory.CELLULAR -> {
                        // Warning pulse
                        val timings = longArrayOf(0, 120, 60, 140)
                        val amplitudes = intArrayOf(0, 200, 0, 220)
                        vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                    }
                    effect.category == AudioCategory.UI -> {
                        // Subtle crisp tap
                        vib.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
                    }
                    else -> {
                        vib.vibrate(VibrationEffect.createOneShot(45, 160))
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                when {
                    effect.isCritical -> vib.vibrate(longArrayOf(0, 180, 80, 180, 80, 300), -1)
                    effect.category == AudioCategory.UI -> vib.vibrate(25)
                    else -> vib.vibrate(100)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun speakAlert(phrase: String) {
        scope.launch {
            try {
                tts?.speak(phrase, TextToSpeech.QUEUE_ADD, null, "sentinel_alert_${System.currentTimeMillis()}")
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Clean release of SoundPool and TTS resources.
     */
    fun release() {
        if (!released.compareAndSet(false, true)) return
        clearInstance(this)
        scope.cancel()
        try {
            soundPool.setOnLoadCompleteListener(null)
            soundPool.release()
        } catch (_: Exception) {
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        } finally {
            tts = null
            isTtsReady = false
        }
    }
}
