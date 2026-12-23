package com.sappa.plume.agent.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import com.sappa.plume.agent.speech.SpeechEngine.Problem

/**
 * The phone's own speech service, through Android's on-device recogniser only
 * ([SpeechRecognizer.createOnDeviceSpeechRecognizer], Android 12 and later). The ordinary recogniser
 * may send audio to a server, so this app never uses it. Call from the main thread.
 */
@RequiresApi(31)
class PhoneEngine(context: Context, private val language: String, private val names: List<String> = emptyList()) : SpeechEngine {
    override val name = "Phone's own (on-device)"
    private val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
    private val main = Handler(Looper.getMainLooper())
    private var current: SpeechEngine.Listener? = null
    private var partial = ""

    override fun start(listener: SpeechEngine.Listener) {
        current = listener
        partial = ""
        recognizer.setRecognitionListener(object : RecognitionListener {
            private val live get() = current === listener
            override fun onReadyForSpeech(params: Bundle?) { if (live) listener.onReady() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { if (live) listener.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(results: Bundle?) { text(results)?.let { partial = it; if (live) listener.onPartial(it) } }
            override fun onResults(results: Bundle?) {
                if (!live) return
                current = null
                val t = text(results) ?: partial
                if (t.isBlank()) listener.onError(Problem.NOTHING_HEARD) else listener.onFinal(t)
            }
            override fun onError(error: Int) {
                if (!live) return
                current = null
                listener.onError(when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Problem.NOTHING_HEARD
                    SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> Problem.MIC_BUSY
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Problem.NO_PERMISSION
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> Problem.LANGUAGE_MISSING
                    else -> Problem.FAILED
                })
            }
        })
        try { recognizer.startListening(intent(language, names)) } catch (e: Exception) {
            current = null
            main.post { listener.onError(Problem.FAILED) }
        }
    }

    private fun text(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    override fun finish() = recognizer.stopListening()
    override fun cancel() { current = null; recognizer.cancel() }
    override fun release() { current = null; recognizer.destroy() }

    companion object {
        fun intent(language: String, names: List<String> = emptyList()) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            if (Build.VERSION.SDK_INT >= 33 && names.isNotEmpty()) putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(names.take(200)))
        }
    }
}
