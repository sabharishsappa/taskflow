package com.sappa.plume.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Cloud voice without an on-phone model: the microphone is split into phrases with the on-phone
 * voice activity detector, and each phrase is sent to the cloud speech model with the user's key.
 * Phrases are transcribed one at a time, in order. Callbacks arrive on worker threads.
 */
class CloudEngine(
    context: Context,
    private val transcribe: (FloatArray) -> String,
    private val onText: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onLevel: (Float) -> Unit,
    private val onBusy: (Boolean) -> Unit,
) {
    private val vad = Vad(
        context.assets,
        VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = "silero_vad.onnx", threshold = 0.5f, minSilenceDuration = 0.6f,
                minSpeechDuration = 0.25f, windowSize = 512, maxSpeechDuration = 25f,
            ),
            sampleRate = SAMPLE_RATE, numThreads = 1,
        ),
    )
    private val sender = Executors.newSingleThreadExecutor()
    @Volatile private var running = false
    @Volatile private var generation = 0
    @Volatile private var pending = 0
    private var worker: Thread? = null

    val isListening get() = running

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(onMicError: () -> Unit) {
        if (running) return
        running = true
        val my = ++generation
        val previous = worker
        worker = thread(name = "plume-cloud-mic") {
            previous?.join()
            val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val record = try {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SAMPLE_RATE * 2))
            } catch (e: Exception) { null }
            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                record?.release()
                if (generation == my) running = false
                onMicError()
                return@thread
            }
            vad.reset()
            record.startRecording()
            val buf = ShortArray(512)
            while (running && generation == my) {
                val n = record.read(buf, 0, buf.size)
                if (n <= 0) continue
                var sum = 0.0
                for (i in 0 until n) sum += buf[i].toDouble() * buf[i]
                onLevel(minOf(1f, (Math.sqrt(sum / n) / 4500.0).toFloat()))
                vad.acceptWaveform(FloatArray(n) { buf[it] / 32768f })
                drain()
            }
            record.stop(); record.release()
            onLevel(0f)
            vad.flush(); drain()
            vad.reset()
        }
    }

    private fun drain() {
        while (!vad.empty()) {
            val samples = vad.front().samples
            vad.pop()
            if (samples.size < SAMPLE_RATE / 3) continue
            pending++; onBusy(true)
            try {
                sender.execute {
                    try {
                        val t = transcribe(samples).trim()
                        if (t.any { it.isLetterOrDigit() }) onText(t)
                    } catch (e: Exception) {
                        Log.w(TAG, "cloud phrase failed: ${e.message}")
                        onError(e.message ?: "Cloud voice failed")
                    } finally {
                        pending--; if (pending <= 0) onBusy(false)
                    }
                }
            } catch (_: java.util.concurrent.RejectedExecutionException) { pending-- }
        }
    }

    @Synchronized
    fun stop() { running = false }

    fun release() {
        stop()
        worker?.join(1500)
        sender.shutdown()
        sender.awaitTermination(30, TimeUnit.SECONDS)
        vad.release()
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val TAG = "PlumeCloud"
    }
}
