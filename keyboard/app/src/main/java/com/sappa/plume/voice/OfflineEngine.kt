package com.sappa.plume.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Microphone -> voice activity detection -> on-phone speech model. Each time you pause, the phrase
 * you just said is recognised and passed to [onText]. Nothing leaves the phone.
 * Construct off the main thread (loading a model takes a moment). Callbacks arrive on worker threads.
 */
class OfflineEngine(
    context: Context,
    val model: SpeechModel,
    val language: String,
    private val onText: (String) -> Unit,
    private val onLevel: (Float) -> Unit,
) {
    private val recognizer: OfflineRecognizer
    private val vad: Vad
    private val decoder = Executors.newSingleThreadExecutor()
    @Volatile private var running = false
    @Volatile private var generation = 0
    private var worker: Thread? = null

    init {
        val phraseConfig = requireNotNull(model.config) { "${model.id} is a live model" }
        recognizer = OfflineRecognizer(
            null,
            OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = model.featureDim),
                modelConfig = phraseConfig(SpeechModels.dir(context, model).absolutePath, language),
            ),
        )
        vad = Vad(
            context.assets,
            VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(
                    model = "silero_vad.onnx", threshold = 0.5f, minSilenceDuration = 0.45f,
                    minSpeechDuration = 0.25f, windowSize = 512, maxSpeechDuration = 20f,
                ),
                sampleRate = SAMPLE_RATE, numThreads = 1,
            ),
        )
        Log.i(TAG, "Loaded ${model.id} (language '$language')")
    }

    val isListening get() = running

    /** Returns false if the microphone could not be opened. */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(onMicError: () -> Unit) {
        if (running) return
        running = true
        val my = ++generation
        val previous = worker
        worker = thread(name = "plume-mic") {
            previous?.join()
            val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val record = try {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SAMPLE_RATE * 2))
            } catch (e: Exception) { null }
            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                Log.w(TAG, "Microphone could not be opened")
                record?.release()
                if (generation == my) running = false
                onMicError()
                return@thread
            }
            vad.reset()
            record.startRecording()
            Log.i(TAG, "Listening")
            val buf = ShortArray(512)
            while (running && generation == my) {
                val n = record.read(buf, 0, buf.size)
                if (n <= 0) continue
                val samples = FloatArray(n) { buf[it] / 32768f }
                var sum = 0.0
                for (i in 0 until n) sum += buf[i].toDouble() * buf[i]
                onLevel(minOf(1f, (Math.sqrt(sum / n) / 4500.0).toFloat()))
                vad.acceptWaveform(samples)
                drain()
            }
            record.stop(); record.release()
            onLevel(0f)
            // Recognise whatever was said just before stopping.
            vad.flush(); drain()
            vad.reset()
        }
    }

    @Synchronized
    fun stop() { running = false }

    private fun drain() {
        while (!vad.empty()) {
            val samples = vad.front().samples
            vad.pop()
            try { decoder.execute { recognise(samples) } } catch (_: java.util.concurrent.RejectedExecutionException) {}
        }
    }

    private fun recognise(samples: FloatArray) {
        try {
            val s = recognizer.createStream()
            s.acceptWaveform(samples, SAMPLE_RATE)
            recognizer.decode(s)
            val text = recognizer.getResult(s).text.trim()
            s.release()
            if (text.any { it.isLetterOrDigit() }) onText(text)
        } catch (e: Exception) {
            Log.e(TAG, "Recognition failed", e)
        }
    }

    fun release() {
        stop()
        worker?.join(1500)
        decoder.shutdown()
        decoder.awaitTermination(10, TimeUnit.SECONDS)
        vad.release()
        recognizer.release()
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val TAG = "PlumeOffline"
    }
}
