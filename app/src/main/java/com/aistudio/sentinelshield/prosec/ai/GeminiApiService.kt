package com.aistudio.sentinelshield.prosec.ai

import android.annotation.SuppressLint
import android.util.Log
import com.aistudio.sentinelshield.prosec.model.DeviceSecuritySnapshot
import com.aistudio.sentinelshield.prosec.model.SecurityEvent
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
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
 * Operates exclusively on user-initiated analysis requests using observed security posture
 * and RF anomaly summaries without embedding client API keys or fabricating fallback outputs.
 */
@SuppressLint("LogNotTimber")
class GeminiApiService {

    private val model by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    suspend fun analyzeTelemetryIntelligence(prompt: String): Result<String> {
        return try {
            val response = withTimeout(TIMEOUT_MS) {
                model.generateContent(prompt)
            }
            val text = response.text?.trim()
            if (!text.isNullOrBlank()) {
                Result.success(text)
            } else {
                Result.failure(IllegalStateException("Gemini returned an empty intelligence brief."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini intelligence analysis timed out", e)
            Result.failure(IllegalStateException("Intelligence analysis timed out after 60 seconds."))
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
        val accumulated = StringBuilder()

        withTimeout(TIMEOUT_MS) {
            model.generateContentStream(prompt).collect { chunk ->
                val text = chunk.text.orEmpty()
                if (text.isNotEmpty()) {
                    accumulated.append(text)
                    emit(GeminiAnalysisState.Streaming(accumulated.toString()))
                }
            }
        }

        val finalBrief = accumulated.toString().trim()
        if (finalBrief.isNotBlank()) {
            emit(GeminiAnalysisState.Success(finalBrief))
        } else {
            emit(GeminiAnalysisState.Error("Gemini returned an empty intelligence response."))
        }
    }.catch { throwable ->
        if (throwable is CancellationException) throw throwable
        Log.e(TAG, "Streaming intelligence analysis failed", throwable)
        val message = when {
            throwable is TimeoutCancellationException ->
                "Analysis timed out after 60 seconds. Please retry."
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
        private const val TIMEOUT_MS = 60_000L
    }
}
