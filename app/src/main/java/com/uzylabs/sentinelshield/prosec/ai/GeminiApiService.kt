package com.uzylabs.sentinelshield.prosec.ai

import android.annotation.SuppressLint
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.uzylabs.sentinelshield.prosec.model.DeviceSecuritySnapshot
import com.uzylabs.sentinelshield.prosec.model.SecurityEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

sealed interface GeminiAnalysisState {
    data object Idle : GeminiAnalysisState
    data object Loading : GeminiAnalysisState
    data class Streaming(val brief: String) : GeminiAnalysisState
    data class Success(val brief: String) : GeminiAnalysisState
    data class Error(val message: String) : GeminiAnalysisState
}

/**
 * Intelligence analysis client powered by Firebase AI Logic (`Firebase.ai`) and App Check.
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) as primary model with split-timeout
 * transient failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`).
 * Operates exclusively on user-initiated analysis requests using observed security posture
 * and RF anomaly summaries without embedding client API keys or fabricating fallback outputs.
 */
@SuppressLint("LogNotTimber")
class GeminiApiService {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH thinking; LOW minimizes latency safely (MINIMAL throws HTTP 400).
        createModel(modelName = PRIMARY_MODEL_ID, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL_ID, level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL_ID", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model hit transient failure; failing over to $FALLBACK_MODEL_ID", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeTelemetryIntelligence(prompt: String): Result<String> {
        return try {
            val response = runWithFallback { model ->
                model.generateContent(prompt)
            }
            val text = response.text?.trim()
            if (!text.isNullOrBlank()) {
                Result.success(text)
            } else {
                Result.failure(IllegalStateException("Gemini returned an empty intelligence brief."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini intelligence analysis timed out after failover", e)
            Result.failure(IllegalStateException("Intelligence analysis timed out after fallback attempt."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic analysis failed", e)
            Result.failure(e)
        }
    }

    fun analyzeSecurityEventsStream(
        events: List<SecurityEvent>,
        deviceSecurity: DeviceSecuritySnapshot,
        servingSummary: String
    ): Flow<GeminiAnalysisState> = flow {
        emit(GeminiAnalysisState.Loading)
        val prompt = buildDiagnosticPrompt(events, deviceSecurity, servingSummary)
        val finalBrief = runWithFallback { model ->
            emit(GeminiAnalysisState.Loading)
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val text = chunk.text.orEmpty()
                if (text.isNotEmpty()) {
                    accumulated.append(text)
                    emit(GeminiAnalysisState.Streaming(accumulated.toString()))
                }
            }
            accumulated.toString().trim()
        }

        if (finalBrief.isNotBlank()) {
            emit(GeminiAnalysisState.Success(finalBrief))
        } else {
            emit(GeminiAnalysisState.Error("Gemini returned an empty intelligence response."))
        }
    }.catch { throwable ->
        if (throwable is CancellationException && throwable !is TimeoutCancellationException) {
            throw throwable
        }
        Log.e(TAG, "Streaming intelligence analysis failed", throwable)
        val message = when {
            throwable is TimeoutCancellationException ->
                "Analysis timed out across primary and fallback models. Please retry."
            throwable is IllegalStateException &&
                throwable.message?.contains("Default FirebaseApp is not initialized", ignoreCase = true) == true ->
                "Firebase is not configured for this build (missing app/google-services.json). Provision Firebase to enable AI analysis."
            else -> throwable.localizedMessage ?: "Firebase AI Logic request failed."
        }
        emit(GeminiAnalysisState.Error(message))
    }

    fun buildDiagnosticPrompt(
        events: List<SecurityEvent>,
        deviceSecurity: DeviceSecuritySnapshot,
        servingSummary: String
    ): String = buildString {
        appendLine("You are a defensive mobile RF and Android security analyst reviewing sanitized device observations.")
        appendLine("Do not invent missing telemetry, coordinates, or confirmed attacks; distinguish circumstantial indicators from verified threats.")
        appendLine("Provide: (1) Concise Threat Assessment, (2) Evidence Interpretation, (3) Concrete Hardening Steps.")
        appendLine()
        appendLine("DEVICE POSTURE:")
        appendLine("- Android ${deviceSecurity.androidVersion} (API ${deviceSecurity.apiLevel}), Security Patch: ${deviceSecurity.securityPatchLevel}")
        appendLine("- Hardware Keystore: ${deviceSecurity.hardwareBackedKeystoreAvailable}")
        appendLine("- Developer Options Enabled: ${deviceSecurity.isDeveloperOptionsEnabled ?: "UNKNOWN"}")
        appendLine("- Serving Radio Summary: $servingSummary")
        appendLine()
        appendLine("OBSERVED SECURITY EVENTS (${events.size}):")
        events.take(10).forEach { ev ->
            appendLine("- [${ev.severity.name}/${ev.classification.name}] ${ev.title} | Evidence: ${ev.technicalEvidence}")
        }
    }

    companion object {
        private const val TAG = "GeminiApiService"
        private const val PRIMARY_MODEL_ID = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
