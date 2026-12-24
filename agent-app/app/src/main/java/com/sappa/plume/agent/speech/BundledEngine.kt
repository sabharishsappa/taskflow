package com.sappa.plume.agent.speech

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.sappa.plume.agent.core.Hearing
import com.sappa.plume.agent.speech.SpeechEngine.Problem
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * The recogniser that ships inside the app (English). It is loaded when listening starts and freed
 * with [release]; the microphone opens first, so nothing said while it loads is lost.
 *
 * [names] are contact and app names to listen out for. With [continuous] the microphone stays on after a
 * sentence and onFinal is called for each one, until [cancel]. The recogniser then rests while it is quiet.
 */
class BundledEngine(private val context: Context, names: List<String> = emptyList(), val continuous: Boolean = false) : SpeechEngine {
    override val name = "Built-in"
    private val main = Handler(Looper.getMainLooper())
    private val hotwords = hotwords(names)
    private var holding = false
    private var holdingAccent = false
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
            // The previous round switched this off on its way out.
            if (generation == my) recording = true else return@thread
            val record = openMic()
            if (record == null) { post { onError(Problem.MIC_BUSY) }; return@thread }
            val mic = thread(name = "agent-mic") {
                record.startRecording()
                post { onReady() }
                // Keeps the phone's own sound out of the recording, where the phone can.
                val echo = if (continuous && AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull() else null
                val buf = ShortArray(RATE / 10)
                while (recording && generation == my) {
                    val n = record.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    TestAudio.fill(buf, n)
                    audio.put(FloatArray(n) { buf[it] / 32768f })
                }
                echo?.release()
                record.stop(); record.release()
                audio.put(END)
            }
            try {
                val wanted = { generation == my }
                val ears = Ears()
                if (continuous) {
                    // Loaded right away, so that the first command isn't slower than the rest.
                    synchronized(lock) { if (!released) load() }
                    synchronized(accentLock) { if (!released) loadAccent() }
                    while (wanted() && !released) {
                        val first = awaitVoice(audio, ears, wanted) { post { onLevel(it) } } ?: break
                        val text = synchronized(lock) { if (released) null else transcribe(load(), audio, ears, first, wanted, {}, { post { onPartial(it) } }, { post { onLevel(it) } }) } ?: break
                        val texts = again(text)
                        if (texts.isNotEmpty()) post { onHeard(texts) }
                    }
                    return@thread
                }
                // Ready by the time the sentence ends.
                thread(name = "agent-asr-load") { synchronized(lock) { if (!released) load() }; synchronized(accentLock) { if (!released) loadAccent() } }
                val text = synchronized(lock) { if (released) null else transcribe(load(), audio, ears, emptyList(), wanted, { recording = false }, { post { onPartial(it) } }, { post { onLevel(it) } }) }
                if (text != null) {
                    val texts = again(text)
                    if (texts.isEmpty()) post { onError(Problem.NOTHING_HEARD) } else post { onHeard(texts) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Recognition failed", e)
                post { onError(Problem.FAILED) }
            } finally {
                recording = false
                mic.join()
            }
        }
    }

    /** What was said last, for the second hearing. Used by the listening thread only. */
    private val sentence = ArrayList<FloatArray>()

    /** Hears the sentence once more with the model that is better with accents. Its result comes first. */
    private fun again(first: String): List<String> {
        val mine = listOf(first).filter { it.isNotEmpty() }
        if (Hearing.plain(first)) return mine
        val from = SystemClock.elapsedRealtime()
        val samples = FloatArray(sentence.sumOf { it.size })
        var at = 0
        for (c in sentence) { c.copyInto(samples, at); at += c.size }
        // Quiet speech is made as loud as the model is used to.
        val peak = samples.maxOfOrNull { kotlin.math.abs(it) } ?: return mine
        if (peak < 0.002f) return mine
        val gain = (0.5f / peak).coerceIn(1f, 20f)
        for (i in samples.indices) samples[i] *= gain
        val second = synchronized(accentLock) {
            if (released) return mine
            val r = loadAccent() ?: return mine
            val s = r.createStream()
            try { s.acceptWaveform(samples, RATE); r.decode(s); clean(r.getResult(s).text) } finally { s.release() }
        }
        Log.i(TAG, "asr: second hearing of ${samples.size / RATE} s took ${SystemClock.elapsedRealtime() - from} ms")
        return (listOf(second) + mine).filter { it.isNotEmpty() }.distinct()
    }

    /** Null on phones short of memory, which make do with the first model. Call with [accentLock] held. */
    private fun loadAccent(): OfflineRecognizer? {
        if (!holdingAccent) { holdingAccent = true; accentUsers++ }
        accent?.let { return it }
        val m = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        if (m.totalMem < 2_800_000_000L || m.lowMemory) { Log.i(TAG, "asr: too little memory for the second hearing"); return null }
        return OfflineRecognizer(context.applicationContext.assets, OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = RATE, featureDim = 80),
            modelConfig = OfflineModelConfig(nemo = OfflineNemoEncDecCtcModelConfig("asr/accent.onnx"), tokens = "asr/accent-tokens.txt", numThreads = 2),
        )).also { accent = it }
    }

    /** Call with [lock] held. */
    private fun load(): OnlineRecognizer {
        if (!holding) { holding = true; users++ }
        return shared ?: create(context.applicationContext).also { shared = it }
    }

    /** How loud the room is, kept from one sentence to the next. */
    private class Ears {
        var floor = 0.02f
        fun voice(level: Float): Boolean {
            floor = minOf(floor * 1.01f, maxOf(level, 0.0008f))
            return level > maxOf(floor * 2.5f, 0.004f)
        }
    }

    /** Costs next to nothing while it is quiet. Returns the last half second too, so that the first word is whole; null when cancelled. */
    private fun awaitVoice(audio: LinkedBlockingQueue<FloatArray>, ears: Ears, wanted: () -> Boolean, onLevel: (Float) -> Unit): List<FloatArray>? {
        val recent = ArrayDeque<FloatArray>()
        while (wanted()) {
            val chunk = audio.poll(200, TimeUnit.MILLISECONDS) ?: continue
            if (chunk === END) return null
            recent.addLast(chunk)
            if (recent.size > 5) recent.removeFirst()
            val level = rms(chunk)
            if (ears.voice(level)) { onLevel(minOf(1f, level * 7f)); return recent.toList() }
        }
        return null
    }

    /** Null when it was cancelled. */
    private fun transcribe(r: OnlineRecognizer, audio: LinkedBlockingQueue<FloatArray>, ears: Ears, first: List<FloatArray>, wanted: () -> Boolean, stopMic: () -> Unit,
        onPartial: (String) -> Unit, onLevel: (Float) -> Unit): String? {
        val stream = r.createStream(hotwords)
        try {
            var last = ""
            var quiet = 0
            var total = 0
            sentence.clear()
            for (c in first) { stream.acceptWaveform(c, RATE); sentence += c }
            while (true) {
                if (!wanted()) return null
                val chunk = audio.poll(200, TimeUnit.MILLISECONDS) ?: continue
                if (chunk === END) break
                val level = rms(chunk)
                quiet = if (ears.voice(level)) 0 else quiet + chunk.size
                total += chunk.size
                onLevel(minOf(1f, level * 7f))
                stream.acceptWaveform(chunk, RATE)
                sentence += chunk
                // Catch up first when audio queued while the model was loading.
                if (audio.size > 3) continue
                while (r.isReady(stream)) r.decode(stream)
                val text = clean(r.getResult(stream).text)
                if (text != last) { last = text; if (text.isNotEmpty()) onPartial(text) }
                val said = text.isNotEmpty()
                val done = (said && r.isEndpoint(stream) && quiet >= RATE * 7 / 10) || (said && quiet >= RATE * 2) || (!said && if (continuous) quiet >= RATE else total >= RATE * 8) || total >= RATE * (if (continuous) 15 else 25)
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
        thread(name = "agent-asr-free") {
            synchronized(accentLock) { if (holdingAccent) { holdingAccent = false; if (--accentUsers == 0) { accent?.release(); accent = null } } }
            synchronized(lock) { if (holding) { holding = false; if (--users == 0) { shared?.release(); shared = null } } }
        }
    }

    companion object {
        const val RATE = 16000
        private const val TAG = "PlumeAgent"
        private val END = FloatArray(0)

        /** One recogniser for the whole app, freed when nothing uses it. */
        private val lock = Any()
        private var shared: OnlineRecognizer? = null
        private var users = 0
        private val accentLock = Any()
        private var accent: OfflineRecognizer? = null
        private var accentUsers = 0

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
