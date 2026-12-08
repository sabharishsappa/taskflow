package com.sappa.plume.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.sappa.plume.data.Prefs

/**
 * Wraps Android's SpeechRecognizer (the phone's speech service, e.g. Google speech services).
 * Partial results stream in through [Callback.onPartial]; final text through [Callback.onFinal].
 */
class VoiceInput(private val context: Context, private val prefs: Prefs, private val cb: Callback) {

    interface Callback {
        fun onReady()
        fun onSpeechStart()
        fun onLevel(rmsDb: Float)
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onError(message: String, fatal: Boolean)
        fun onEnd()
    }

    private var recognizer: SpeechRecognizer? = null
    var listening = false
        private set
    private var language: String = ""
    private var stoppedByUser = false
    private var emptyRounds = 0

    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(lang: String) {
        language = lang
        stoppedByUser = false
        emptyRounds = 0
        begin()
    }

    private fun begin() {
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).also { it.setRecognitionListener(listener) }
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (language.isNotEmpty()) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
            }
            if (prefs.voicePreferOffline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            val silence = prefs.voiceSilenceMs.toLong()
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silence)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silence)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
            if (Build.VERSION.SDK_INT >= 33) {
                if (prefs.voiceAutoFormat) putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
                if (prefs.voiceMaskOffensive) putExtra(RecognizerIntent.EXTRA_MASK_OFFENSIVE_WORDS, true)
            }
        }
        listening = true
        try {
            recognizer?.startListening(i)
        } catch (t: Throwable) {
            listening = false
            cb.onError("Couldn't start voice typing", true)
        }
    }

    fun stop() {
        stoppedByUser = true
        recognizer?.stopListening()
    }

    fun cancel() {
        stoppedByUser = true
        listening = false
        recognizer?.cancel()
    }

    fun destroy() {
        listening = false
        recognizer?.destroy()
        recognizer = null
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = cb.onReady()
        override fun onBeginningOfSpeech() = cb.onSpeechStart()
        override fun onRmsChanged(rmsdB: Float) = cb.onLevel(rmsdB)
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!t.isNullOrBlank()) cb.onPartial(t)
        }

        override fun onResults(results: Bundle?) {
            val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (t.isNotBlank()) { emptyRounds = 0; cb.onFinal(t) } else emptyRounds++
            continueOrEnd()
        }

        override fun onError(error: Int) {
            val (msg, fatal) = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that. Tap the mic to try again" to false
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "No connection. Download the offline language in Voice settings" to true
                SpeechRecognizer.ERROR_AUDIO -> "Microphone problem" to true
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission needed" to true
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech service is busy. Try again" to true
                SpeechRecognizer.ERROR_CLIENT -> "" to false
                12, 13 -> "This language isn't available. Pick another in Voice settings" to true // LANGUAGE_NOT_SUPPORTED / UNAVAILABLE
                else -> "Voice typing error ($error)" to true
            }
            if (!fatal && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                emptyRounds++
                if (prefs.voiceContinuous && !stoppedByUser && emptyRounds < 3) { begin(); return }
            }
            listening = false
            if (msg.isNotEmpty() && !stoppedByUser) cb.onError(msg, fatal)
            cb.onEnd()
        }
    }

    private fun continueOrEnd() {
        if (prefs.voiceContinuous && !stoppedByUser && emptyRounds < 3) {
            begin()
        } else {
            listening = false
            cb.onEnd()
        }
    }
}
