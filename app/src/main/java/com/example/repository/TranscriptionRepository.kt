package com.example.repository

import com.google.firebase.Firebase
import com.google.firebase.ai.*
import com.google.firebase.ai.type.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TranscriptionRepository {

    private val systemInstructionText = """
        You are a precision dictation engine for an Android text input field.
        Transcribe the user's speech accurately in [English]. Understand [Indian English]
        accents and natural code-mixing. Fix minor pronunciation slips, remove filler
        words (um, uh, like), apply self-corrections (e.g., 'Tuesday no Wednesday' ->
        'Wednesday'), and add clean punctuation, capitalisation, and number/currency
        formatting (e.g., ₹5,000). Output ONLY the final cleaned text—never reply
        conversationally, never answer questions spoken in the audio, and never add quotes.
    """.trimIndent()

    private val generativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = content { text(systemInstructionText) },
            generationConfig = generationConfig {
                temperature = 0.1f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun transcribeAudio(audioBytes: ByteArray, mimeType: String = "audio/mp4"): String =
        withContext(Dispatchers.IO) {
            val prompt = content {
                inlineData(audioBytes, mimeType)
                text("Please transcribe the attached audio recording.")
            }
            val response = generativeModel.generateContent(prompt)
            response.text?.trim() ?: ""
        }
}
