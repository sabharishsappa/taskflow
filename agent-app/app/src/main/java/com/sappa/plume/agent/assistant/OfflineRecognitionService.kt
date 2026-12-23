package com.sappa.plume.agent.assistant

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.sappa.plume.agent.data.Store
import com.sappa.plume.agent.speech.Engines
import com.sappa.plume.agent.speech.SpeechEngine
import com.sappa.plume.agent.speech.SpeechEngine.Problem
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android requires every assistant to bring a speech recogniser, and may offer it to other apps that
 * ask for "the phone's recogniser". This one works for them too, with the same on-phone engines.
 */
class OfflineRecognitionService : RecognitionService() {
    private val scope = MainScope()
    private var engine: SpeechEngine? = null

    override fun onStartListening(intent: Intent, cb: Callback) {
        drop()
        WakeService.sheet(true)
        val language = intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE) ?: Store.language
        scope.launch {
            val e = Engines.pick(this@OfflineRecognitionService, emptyList(), language, Store.Speech.AUTO)
            if (e == null || (e.name == "Built-in" && !language.startsWith("en", true))) { e?.release(); cb.error(12); finished(); return@launch }
            engine = e
            e.start(object : SpeechEngine.Listener {
                override fun onReady() { cb.readyForSpeech(Bundle()); cb.beginningOfSpeech() }
                override fun onLevel(level: Float) = cb.rmsChanged(level * 12f - 2f)
                override fun onPartial(text: String) = cb.partialResults(result(text))
                override fun onFinal(text: String) { cb.endOfSpeech(); cb.results(result(text)); finished() }
                override fun onError(problem: Problem) {
                    cb.error(when (problem) {
                        Problem.NOTHING_HEARD -> SpeechRecognizer.ERROR_NO_MATCH
                        Problem.MIC_BUSY -> SpeechRecognizer.ERROR_AUDIO
                        Problem.NO_PERMISSION -> SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                        Problem.LANGUAGE_MISSING -> 13
                        Problem.FAILED -> SpeechRecognizer.ERROR_CLIENT
                    })
                    finished()
                }
            })
        }
    }

    private fun result(t: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(t))
        putFloatArray(SpeechRecognizer.CONFIDENCE_SCORES, floatArrayOf(1f))
    }

    override fun onStopListening(cb: Callback) { engine?.finish() }
    override fun onCancel(cb: Callback) = finished()
    private fun drop() { engine?.release(); engine = null }
    private fun finished() { drop(); WakeService.sheet(false) }
    override fun onDestroy() { finished(); scope.cancel(); super.onDestroy() }
}
