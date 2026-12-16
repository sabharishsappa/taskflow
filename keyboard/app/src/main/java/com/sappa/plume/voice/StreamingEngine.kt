package com.sappa.plume.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Live (streaming) on-phone speech recognition: words are passed to [onPartial] while you are
 * still speaking, and the finished phrase to [onFinal] when you pause. Nothing leaves the phone.
 * Construct off the main thread. Callbacks arrive on worker threads.
 */
class StreamingEngine(
    context: Context,
    val model: SpeechModel,
    private val onPartial: (String) -> Unit,
    /** The finished phrase and the audio it was heard in (for a second, stronger pass). */
    private val onFinal: (String, FloatArray) -> Unit,
    private val onLevel: (Float) -> Unit,
) {
    private val recognizer: OnlineRecognizer
    @Volatile private var running = false
    @Volatile private var generation = 0
    private var mic: Thread? = null
    private var decoder: Thread? = null

    init {
        val streaming = requireNotNull(model.streaming) { "${model.id} is not a streaming model" }
        recognizer = OnlineRecognizer(
            null,
            OnlineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = model.featureDim),
                modelConfig = streaming(SpeechModels.dir(context, model).absolutePath),
                endpointConfig = EndpointConfig(
                    rule1 = EndpointRule(false, 2.0f, 0.0f),
                    rule2 = EndpointRule(true, 0.8f, 0.0f),
                    rule3 = EndpointRule(false, 0.0f, 20.0f),
                ),
                enableEndpoint = true,
            ),
        )
        Log.i(TAG, "Loaded streaming ${model.id}")
    }

    val isListening get() = running

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(onMicError: () -> Unit) {
        if (running) return
        running = true
        val my = ++generation
        val previousMic = mic
        val previousDecoder = decoder
        // Each start gets its own audio queue. (One shared queue let the previous session's "end"
        // marker reach the new decoder, which then stopped at once while the mic kept recording, and
        // clearing it threw away the last words of the previous session.)
        val audio = LinkedBlockingQueue<FloatArray>()
        mic = thread(name = "plume-mic") {
            previousMic?.join(); previousDecoder?.join()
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
            val dec = thread(name = "plume-stream-decode") { decodeLoop(my, audio) }
            decoder = dec
            record.startRecording()
            Log.i(TAG, "Listening (live)")
            val buf = ShortArray(SAMPLE_RATE / 10) // 100 ms
            while (running && generation == my) {
                val n = record.read(buf, 0, buf.size)
                if (n <= 0) continue
                var sum = 0.0
                for (i in 0 until n) sum += buf[i].toDouble() * buf[i]
                onLevel(minOf(1f, (Math.sqrt(sum / n) / 4500.0).toFloat()))
                audio.put(FloatArray(n) { buf[it] / 32768f })
            }
            record.stop(); record.release()
            onLevel(0f)
            audio.put(END)
            dec.join()
        }
    }

    private fun decodeLoop(my: Int, audio: LinkedBlockingQueue<FloatArray>) {
        val stream: OnlineStream = recognizer.createStream()
        var last = ""
        val utterance = ArrayList<FloatArray>()
        var utteranceLen = 0
        fun take(c: FloatArray) { if (utteranceLen < SAMPLE_RATE * 30) { utterance += c; utteranceLen += c.size } }
        fun audioSoFar(): FloatArray {
            val out = FloatArray(utteranceLen); var o = 0
            for (c in utterance) { c.copyInto(out, o); o += c.size }
            utterance.clear(); utteranceLen = 0
            return out
        }
        try {
            while (true) {
                val chunk = audio.poll(200, TimeUnit.MILLISECONDS)
                if (chunk == null) { if (generation != my) break else continue }
                if (chunk === END) {
                    // Finish whatever was said just before the mic was turned off.
                    stream.acceptWaveform(FloatArray(SAMPLE_RATE * 6 / 10), SAMPLE_RATE)
                    stream.inputFinished()
                    while (recognizer.isReady(stream)) recognizer.decode(stream)
                    val text = recognizer.getResult(stream).text.trim()
                    if (text.any { it.isLetterOrDigit() }) onFinal(text, audioSoFar())
                    break
                }
                stream.acceptWaveform(chunk, SAMPLE_RATE); take(chunk)
                // Take any audio that queued up while decoding, so a slow phone catches up.
                while (true) { val more = audio.peek() ?: break; if (more === END) break; val c = audio.poll()!!; stream.acceptWaveform(c, SAMPLE_RATE); take(c) }
                while (recognizer.isReady(stream)) recognizer.decode(stream)
                val text = recognizer.getResult(stream).text.trim()
                if (recognizer.isEndpoint(stream)) {
                    val pcm = audioSoFar()
                    if (text.any { it.isLetterOrDigit() }) onFinal(text, pcm)
                    recognizer.reset(stream)
                    last = ""
                } else if (text != last) {
                    last = text
                    if (text.any { it.isLetterOrDigit() }) onPartial(text)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Live recognition failed", e)
        } finally {
            stream.release()
        }
    }

    @Synchronized
    fun stop() { running = false }

    fun release() {
        stop()
        mic?.join(3000)
        recognizer.release()
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val TAG = "PlumeOffline"
        private val END = FloatArray(0)
    }
}
