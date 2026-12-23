package com.sappa.plume.agent.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.sappa.plume.agent.speech.SpeechEngine.Problem
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * The recogniser that ships inside the app (English). It is loaded when listening starts and freed
 * with [release]; the microphone opens first, so nothing said while it loads is lost.
 *
 * [names] are contact and app names to listen out for.
 */
class BundledEngine(private val context: Context, names: List<String> = emptyList()) : SpeechEngine {
    override val name = "Built-in"
    private val main = Handler(Looper.getMainLooper())
    private val hotwords = hotwords(names)
    private val lock = Any()
    private var recognizer: OnlineRecognizer? = null
    private var worker: Thread? = null
    @Volatile private var generation = 0
    @Volatile private var recording = false
    @Volatile private var released = false

    @SuppressLint("MissingPermission")
    override fun start(listener: SpeechEngine.Listener) {
        val my = ++generation
        val previous = worker
        recording = true
        val audio = LinkedBlockingQueue<FloatArray>()
        fun post(block: SpeechEngine.Listener.() -> Unit) { main.post { if (generation == my) listener.block() } }

        worker = thread(name = "agent-asr") {
            previous?.join()
            val record = openMic()
            if (record == null) { post { onError(Problem.MIC_BUSY) }; return@thread }
            val mic = thread(name = "agent-mic") {
                record.startRecording()
                post { onReady() }
                val buf = ShortArray(RATE / 10)
                while (recording && generation == my) {
                    val n = record.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    TestAudio.fill(buf, n)
                    audio.put(FloatArray(n) { buf[it] / 32768f })
                }
                record.stop(); record.release()
                audio.put(END)
            }
            try {
                val text = synchronized(lock) { if (released) null else transcribe(load(), audio, { generation == my }, { recording = false }, { post { onPartial(it) } }, { post { onLevel(it) } }) }
                if (text != null) if (text.isEmpty()) post { onError(Problem.NOTHING_HEARD) } else post { onFinal(text) }
            } catch (e: Exception) {
                Log.e(TAG, "Recognition failed", e)
                post { onError(Problem.FAILED) }
            } finally {
                recording = false
                mic.join()
            }
        }
    }

    private fun load() = recognizer ?: create(context).also { recognizer = it }

    /** Null when it was cancelled. */
    private fun transcribe(r: OnlineRecognizer, audio: LinkedBlockingQueue<FloatArray>, wanted: () -> Boolean, stopMic: () -> Unit,
        onPartial: (String) -> Unit, onLevel: (Float) -> Unit): String? {
        val stream = r.createStream(hotwords)
        try {
            var last = ""
            var quiet = 0
            var total = 0
            var floor = 0.02f
            while (true) {
                if (!wanted()) return null
                val chunk = audio.poll(200, TimeUnit.MILLISECONDS) ?: continue
                if (chunk === END) break
                val level = rms(chunk)
                floor = minOf(floor * 1.01f, maxOf(level, 0.0008f))
                quiet = if (level > maxOf(floor * 2.5f, 0.004f)) 0 else quiet + chunk.size
                total += chunk.size
                onLevel(minOf(1f, level * 7f))
                stream.acceptWaveform(chunk, RATE)
                // Catch up first when audio queued while the model was loading.
                if (audio.size > 3) continue
                while (r.isReady(stream)) r.decode(stream)
                val text = clean(r.getResult(stream).text)
                if (text != last) { last = text; if (text.isNotEmpty()) onPartial(text) }
                val said = text.isNotEmpty()
                val done = (said && r.isEndpoint(stream) && quiet >= RATE * 7 / 10) || (said && quiet >= RATE * 2) || (!said && total >= RATE * 8) || total >= RATE * 25
                if (done) break
            }
            stopMic()
            return finish(r, stream)
        } finally {
            stream.release()
        }
    }

    override fun finish() { recording = false }

    override fun cancel() { generation++; recording = false }

    override fun release() {
        cancel()
        released = true
        // Freeing waits for the last decode step, so not on the main thread.
        thread(name = "agent-asr-free") { synchronized(lock) { recognizer?.release(); recognizer = null } }
    }

    companion object {
        const val RATE = 16000
        private const val TAG = "PlumeAgent"
        private val END = FloatArray(0)

        fun create(context: Context) = OnlineRecognizer(context.assets, OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(encoder = "asr/encoder.onnx", decoder = "asr/decoder.onnx", joiner = "asr/joiner.onnx"),
                tokens = "asr/tokens.txt", numThreads = 2, modelType = "zipformer2", modelingUnit = "bpe", bpeVocab = "asr/bpe.vocab",
            ),
            endpointConfig = EndpointConfig(EndpointRule(false, 6f, 0f), EndpointRule(true, 0.9f, 0f), EndpointRule(false, 0f, 25f)),
            enableEndpoint = true,
            // Beam search is what makes listening out for names possible.
            decodingMethod = "modified_beam_search", maxActivePaths = 4, hotwordsScore = 1.5f,
        ))

        /** The model needs over a second of silence after the last word before it writes that word down. */
        fun finish(r: OnlineRecognizer, stream: OnlineStream): String {
            stream.acceptWaveform(FloatArray(RATE * 18 / 10), RATE)
            stream.inputFinished()
            while (r.isReady(stream)) r.decode(stream)
            return clean(r.getResult(stream).text)
        }

        private fun clean(s: String) = s.trim().takeIf { t -> t.any { it.isLetterOrDigit() } }.orEmpty()

        fun rms(a: FloatArray): Float { var s = 0.0; for (x in a) s += x * x; return sqrt(s / maxOf(1, a.size)).toFloat() }

        /** Only plain Latin names can be listened out for. Too many would slow it down and cause false matches. */
        fun hotwords(names: List<String>) = names.map { n -> n.map { if (it in 'a'..'z' || it in 'A'..'Z') it else ' ' }.joinToString("").trim().replace(Regex(" +"), " ") }
            .filter { it.length in 3..30 }.distinct().take(200).joinToString("/")

        @SuppressLint("MissingPermission")
        fun openMic(): AudioRecord? = try {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE * 2))
                .let { if (it.state == AudioRecord.STATE_INITIALIZED) it else { it.release(); null } }
        } catch (e: Exception) { Log.w(TAG, "Microphone could not be opened", e); null }
    }
}
