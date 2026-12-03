package com.example.data

import android.content.Context
import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.*
import com.example.utils.ApiKeyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "TranscriptionRepo"
private const val PRIMARY_TIMEOUT_MS = 15_000L
private const val FALLBACK_TIMEOUT_MS = 25_000L

private const val SYSTEM_PROMPT = "You are a precision dictation engine for an Android text input field. Transcribe the user's speech accurately in [English]. Understand [Indian English] accents and natural code-mixing. Fix minor pronunciation slips, remove filler words (um, uh, like), apply self-corrections (e.g., 'Tuesday no Wednesday' -> 'Wednesday'), and add clean punctuation, capitalisation, and number/currency formatting (e.g., ₹5,000). Output ONLY the final cleaned text—never reply conversationally, never answer questions spoken in the audio, and never add quotes."

class TranscriptionRepository(private val context: Context) {

    private fun getModel(modelName: String): GenerativeModel {
        val apiKey = ApiKeyManager.getApiKey(context).ifEmpty { "AIzaSyDummyKeyForBuild" }
        return GenerativeModel(
            modelName = modelName,
            apiKey = apiKey,
            generationConfig = generationConfig {
                temperature = 0.1f
            }
        )
    }

    suspend fun transcribeAudio(audioBytes: ByteArray, mimeType: String = "audio/mp4"): String {
        return runWithFallback { modelName ->
            val model = getModel(modelName)
            val inputContent = content {
                blob(mimeType, audioBytes)
                text("$SYSTEM_PROMPT\n\nTranscribe this recorded audio precisely according to instructions. Output only the cleaned transcript.")
            }
            val response = model.generateContent(inputContent)
            response.text?.trim().orEmpty()
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block("gemini-4-hydrogen") }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model (gemini-4-hydrogen) timed out; falling back to flash-lite")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Primary model hit transient error; falling back to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block("gemini-3.5-flash-lite") }
    }
}
