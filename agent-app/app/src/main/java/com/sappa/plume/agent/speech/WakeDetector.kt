package com.sappa.plume.agent.speech

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.sappa.plume.agent.core.WakeWords
import java.io.File

/**
 * Hears one phrase and nothing else: a 5 MB model that can't write down speech. Audio is only
 * passed to it while there is sound in the room, so in silence it costs almost nothing.
 */
class WakeDetector(context: Context, phrase: String) {
    private val spotter: KeywordSpotter
    private var stream: com.k2fsa.sherpa.onnx.OnlineStream
    private val before = ArrayDeque<FloatArray>()
    private var floor = 0.01f
    private var hold = 0
    /** Share of the time the model was running, for the battery note. */
    var heard = 0L; private set
    var decoded = 0L; private set

    init {
        val dir = File(context.filesDir, "wake").apply { mkdirs() }
        val stamp = File(dir, "v1")
        for (n in FILES) File(dir, n).let { f -> if (!stamp.exists() || !f.exists()) context.assets.open("wake/$n").use { i -> f.outputStream().use { i.copyTo(it) } } }
        stamp.createNewFile()
        val line = requireNotNull(line(context, phrase)) { "Can't listen for \"$phrase\"" }
        val keywords = File(dir, "keywords.txt").apply { writeText(line + "\n") }
        spotter = KeywordSpotter(null, KeywordSpotterConfig(
            featConfig = FeatureConfig(sampleRate = BundledEngine.RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(encoder = "$dir/encoder.onnx", decoder = "$dir/decoder.onnx", joiner = "$dir/joiner.onnx"),
                tokens = "$dir/tokens.txt", numThreads = 1, modelType = "zipformer2",
            ),
            keywordsFile = keywords.absolutePath, keywordsScore = 1.5f, keywordsThreshold = 0.15f,
        ))
        stream = spotter.createStream()
    }

    /** True when the phrase was just said. [chunk] is about a tenth of a second at 16 kHz. */
    fun accept(chunk: FloatArray): Boolean {
        heard += chunk.size
        val level = BundledEngine.rms(chunk)
        // Follow the room's own noise: down quickly, up slowly.
        floor = if (level < floor) level * 0.5f + floor * 0.5f else floor * 1.005f
        if (level > maxOf(floor * 1.8f, 0.0025f)) {
            if (hold == 0) { before.forEach { feed(it) }; before.clear() }
            hold = HOLD
        }
        if (hold == 0) {
            before.addLast(chunk); if (before.size > 5) before.removeFirst()
            return false
        }
        hold--
        feed(chunk)
        var hit = false
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
            if (spotter.getResult(stream).keyword.isNotEmpty()) hit = true
        }
        if (hit || hold == 0) restart()
        return hit
    }

    private fun feed(c: FloatArray) { decoded += c.size; stream.acceptWaveform(c, BundledEngine.RATE) }

    fun restart() { stream.release(); stream = spotter.createStream(); hold = 0; before.clear() }

    fun release() { stream.release(); spotter.release() }

    companion object {
        private val FILES = listOf("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt")
        /** Chunks to keep going after the last sound; the detector answers a little late. */
        private const val HOLD = 15
        private var pieces: WakeWords? = null

        fun line(context: Context, phrase: String): String? {
            val w = pieces ?: WakeWords(context.assets.open("wake/bpe.txt").bufferedReader().readLines().filter { '\t' in it }
                .associate { it.substringBefore('\t') to it.substringAfter('\t').toFloat() }).also { pieces = it }
            return w.line(phrase)
        }
    }
}
