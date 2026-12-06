package com.example

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Microphone -> voice activity detection -> Moonshine speech recognition.
 * Each time you pause for about half a second, the phrase you just said is recognised
 * and handed to [onText]. Everything runs on the phone.
 */
class SpeechEngine(
  context: Context,
  private val onText: (String) -> Unit,
  private val onLevel: (Float) -> Unit = {},
) {

  private val recognizer: OfflineRecognizer
  private val vad: Vad
  private val decoder = Executors.newSingleThreadExecutor()

  @Volatile private var running = false
  @Volatile private var generation = 0
  private var worker: Thread? = null

  init {
    val assets = context.assets
    recognizer = OfflineRecognizer(
      assets,
      OfflineRecognizerConfig(
        featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
        modelConfig = OfflineModelConfig(
          moonshine = OfflineMoonshineModelConfig(
            encoder = "moonshine/encoder_model.ort",
            mergedDecoder = "moonshine/decoder_model_merged.ort",
          ),
          tokens = "moonshine/tokens.txt",
          numThreads = 4,
        ),
      ),
    )
    vad = Vad(
      assets,
      VadModelConfig(
        sileroVadModelConfig = SileroVadModelConfig(
          model = "silero_vad.onnx",
          threshold = 0.5f,
          minSilenceDuration = 0.45f, // pause length that ends a phrase
          minSpeechDuration = 0.25f,
          windowSize = 512,
          maxSpeechDuration = 20f,
        ),
        sampleRate = SAMPLE_RATE,
        numThreads = 1,
      ),
    )
  }

  val isListening: Boolean get() = running

  @SuppressLint("MissingPermission") // checked by the caller
  @Synchronized
  fun start() {
    if (running) return
    running = true
    val myGeneration = ++generation
    val previous = worker
    worker = thread(name = "mic") {
      previous?.join()
      val minBuffer = AudioRecord.getMinBufferSize(
        SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
      )
      val record = try {
        AudioRecord(
          MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
          maxOf(minBuffer, SAMPLE_RATE * 2),
        )
      } catch (e: Exception) {
        Log.e(TAG, "AudioRecord failed", e)
        if (generation == myGeneration) running = false
        return@thread
      }
      if (record.state != AudioRecord.STATE_INITIALIZED) {
        Log.e(TAG, "Microphone not available")
        record.release()
        if (generation == myGeneration) running = false
        return@thread
      }
      vad.reset()
      record.startRecording()
      val buffer = ShortArray(512)
      while (running && generation == myGeneration) {
        val n = record.read(buffer, 0, buffer.size)
        if (n <= 0) continue
        val samples = FloatArray(n) { buffer[it] / 32768f }
        var sum = 0.0
        for (i in 0 until n) sum += buffer[i].toDouble() * buffer[i]
        onLevel(minOf(1f, (Math.sqrt(sum / n) / 4500.0).toFloat()))
        vad.acceptWaveform(samples)
        drainSegments()
      }
      record.stop()
      record.release()
      onLevel(0f)
      // Half-finished phrase when listening stops (you started typing, or left the box): drop it.
      vad.clear()
      vad.reset()
    }
  }

  @Synchronized
  fun stop() {
    running = false
  }

  private fun drainSegments() {
    while (!vad.empty()) {
      val samples = vad.front().samples
      vad.pop()
      decoder.execute { recognise(samples) }
    }
  }

  private fun recognise(samples: FloatArray) {
    try {
      val stream = recognizer.createStream()
      stream.acceptWaveform(samples, SAMPLE_RATE)
      recognizer.decode(stream)
      val text = recognizer.getResult(stream).text.trim()
      stream.release()
      // Ignore empty results and stray punctuation from background noise.
      if (text.any { it.isLetterOrDigit() }) onText(text)
    } catch (e: Exception) {
      Log.e(TAG, "Recognition failed", e)
    }
  }

  fun release() {
    stop()
    worker?.join(1000)
    decoder.shutdown()
    vad.release()
    recognizer.release()
  }

  companion object {
    const val SAMPLE_RATE = 16000
    private const val TAG = "SpeechEngine"
  }
}
