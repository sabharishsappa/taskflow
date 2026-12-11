package com.sappa.plume.voice

import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineOmnilingualAsrCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OnlineZipformer2CtcModelConfig
import java.io.File

/**
 * Speech models added from a link. Any sherpa-onnx model archive (.tar.bz2) works when it is one of
 * the common layouts: transducer (Zipformer, Parakeet, Nemotron, Kroko), Whisper, Moonshine,
 * SenseVoice or a single-file CTC model. The layout is worked out from the files after download.
 */
internal object CustomSpeech {
    private fun pick(dir: File, prefix: String, ext: String = ".onnx"): String? {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(ext) && it.name.contains(prefix) }.orEmpty()
        return (files.firstOrNull { it.name.contains("int8") } ?: files.firstOrNull())?.absolutePath
    }

    private fun tokens(dir: File): String =
        dir.listFiles()?.firstOrNull { it.name == "tokens.txt" }?.absolutePath
            ?: dir.listFiles()?.firstOrNull { it.name.endsWith("tokens.txt") }?.absolutePath
            ?: error("tokens.txt not found in the model")

    fun offline(dirPath: String, language: String, hint: String): OfflineModelConfig {
        val dir = File(dirPath)
        val h = hint.lowercase()
        pick(dir, "encoder_model", ".ort")?.let { enc ->
            return OfflineModelConfig(
                moonshine = OfflineMoonshineModelConfig(encoder = enc, mergedDecoder = pick(dir, "decoder_model_merged", ".ort") ?: error("Moonshine decoder missing")),
                tokens = tokens(dir), numThreads = 4,
            )
        }
        val enc = pick(dir, "encoder"); val dec = pick(dir, "decoder"); val joiner = pick(dir, "joiner")
        if (enc != null && dec != null && joiner != null) {
            return OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(encoder = enc, decoder = dec, joiner = joiner),
                tokens = tokens(dir), numThreads = 4,
                modelType = if ("nemo" in h || "parakeet" in h || "canary" in h) "nemo_transducer" else "",
            )
        }
        if (enc != null && dec != null && "whisper" in h) {
            return OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(encoder = enc, decoder = dec, language = language),
                tokens = tokens(dir), modelType = "whisper", numThreads = 4,
            )
        }
        val single = pick(dir, "model") ?: error("no model file found")
        return when {
            "sense" in h -> OfflineModelConfig(senseVoice = OfflineSenseVoiceModelConfig(model = single, language = language.ifEmpty { "auto" }),
                tokens = tokens(dir), numThreads = 4)
            "omnilingual" in h -> OfflineModelConfig(omnilingual = OfflineOmnilingualAsrCtcModelConfig(model = single), tokens = tokens(dir), numThreads = 4)
            else -> OfflineModelConfig(nemo = OfflineNemoEncDecCtcModelConfig(model = single), tokens = tokens(dir), numThreads = 4)
        }
    }

    fun online(dirPath: String, hint: String): OnlineModelConfig {
        val dir = File(dirPath)
        val h = hint.lowercase()
        val enc = pick(dir, "encoder"); val dec = pick(dir, "decoder"); val joiner = pick(dir, "joiner")
        if (enc != null && dec != null && joiner != null) {
            return OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(encoder = enc, decoder = dec, joiner = joiner),
                tokens = tokens(dir), numThreads = 2,
                modelType = if ("zipformer" in h) "zipformer2" else "",
            )
        }
        val single = pick(dir, "model") ?: error("no model file found")
        return OnlineModelConfig(zipformer2Ctc = OnlineZipformer2CtcModelConfig(model = single), tokens = tokens(dir), numThreads = 2)
    }
}
