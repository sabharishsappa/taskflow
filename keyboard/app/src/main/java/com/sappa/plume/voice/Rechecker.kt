package com.sappa.plume.voice

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig

/**
 * Second pass for live voice typing: once a sentence is finished, a stronger phrase model
 * (Parakeet by default) listens to the same audio again; the better text is swapped in place.
 */
class Rechecker(context: Context, val model: SpeechModel) {
    private val recognizer = OfflineRecognizer(
        null,
        OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = model.featureDim),
            modelConfig = requireNotNull(model.config)(SpeechModels.dir(context, model).absolutePath, "en"),
        ),
    )

    fun recognise(samples: FloatArray): String? = try {
        val s = recognizer.createStream()
        s.acceptWaveform(samples, 16000)
        recognizer.decode(s)
        val t = recognizer.getResult(s).text.trim()
        s.release()
        t.takeIf { it.any { c -> c.isLetterOrDigit() } }
    } catch (e: Exception) {
        Log.e("PlumeOffline", "Re-check failed", e); null
    }

    fun release() = recognizer.release()

    companion object {
        /** Best installed English phrase model for re-checking, strongest first. */
        val preference = listOf("parakeet-tdt-0.6b-v2", "whisper-small", "moonshine-base-en", "whisper-base")
        fun pick(context: Context): SpeechModel? =
            preference.map { SpeechModels.byId(it) }.firstOrNull { it.id in preference && SpeechModels.isInstalled(context, it) }
    }
}
