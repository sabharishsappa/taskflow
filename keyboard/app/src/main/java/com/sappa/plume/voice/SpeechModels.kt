package com.sappa.plume.voice

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineOmnilingualAsrCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineQwen3AsrModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** An open-source speech-to-text model that runs on the phone (via sherpa-onnx). */
data class SpeechModel(
    val id: String,
    val name: String,
    val description: String,
    val downloadMb: Int,
    /** Release archive on github.com/k2-fsa/sherpa-onnx. */
    val archive: String,
    /** Files to keep from the archive ("dir/" keeps a folder). */
    val files: List<String>,
    val multilingual: Boolean = false,
    val featureDim: Int = 80,
    /** Live model: words appear while you speak. */
    val streaming: ((dir: String) -> OnlineModelConfig)? = null,
    /** Phrase model: text appears after each pause. */
    val config: ((dir: String, language: String) -> OfflineModelConfig)? = null,
) {
    val isStreaming get() = streaming != null
}

object SpeechModels {
    private const val TAG = "SpeechModels"
    private const val BASE_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/"
    const val DEFAULT_ID = "kroko-en-live"

    private fun moonshine(dir: String) = OfflineModelConfig(
        moonshine = OfflineMoonshineModelConfig(
            encoder = "$dir/encoder_model.ort",
            mergedDecoder = "$dir/decoder_model_merged.ort",
        ),
        tokens = "$dir/tokens.txt",
        numThreads = 4,
    )

    val all: List<SpeechModel> = listOf(
        SpeechModel(
            DEFAULT_ID, "Kroko live", "English · words appear as you speak · punctuation · recommended", 57,
            "sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06",
            listOf("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt"),
            streaming = { dir ->
                OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = "$dir/encoder.onnx", decoder = "$dir/decoder.onnx", joiner = "$dir/joiner.onnx",
                    ),
                    tokens = "$dir/tokens.txt", modelType = "zipformer2", numThreads = 2,
                )
            },
        ),
        SpeechModel(
            "nemotron-live-0.6b", "NVIDIA Nemotron live 0.6B", "English · words appear as you speak · most accurate · needs a fast phone", 464,
            "sherpa-onnx-nemotron-speech-streaming-en-0.6b-560ms-int8-2026-04-25",
            listOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt"),
            streaming = { dir ->
                OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = "$dir/encoder.int8.onnx", decoder = "$dir/decoder.int8.onnx", joiner = "$dir/joiner.int8.onnx",
                    ),
                    tokens = "$dir/tokens.txt", numThreads = 4,
                )
            },
        ),
        SpeechModel(
            "moonshine-tiny-en", "Moonshine tiny", "English · smallest and fastest · punctuation", 28,
            "sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27",
            listOf("encoder_model.ort", "decoder_model_merged.ort", "tokens.txt"),
        ) { dir, _ -> moonshine(dir) },
        SpeechModel(
            "moonshine-base-en", "Moonshine base", "English · more accurate than tiny · fast", 106,
            "sherpa-onnx-moonshine-base-en-quantized-2026-02-27",
            listOf("encoder_model.ort", "decoder_model_merged.ort", "tokens.txt"),
        ) { dir, _ -> moonshine(dir) },
        SpeechModel(
            "parakeet-tdt-0.6b-v2", "NVIDIA Parakeet 0.6B", "English · most accurate English · punctuation", 460,
            "sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8",
            listOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt"),
        ) { dir, _ ->
            OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = "$dir/encoder.int8.onnx", decoder = "$dir/decoder.int8.onnx", joiner = "$dir/joiner.int8.onnx",
                ),
                tokens = "$dir/tokens.txt", modelType = "nemo_transducer", numThreads = 4,
            )
        },
        SpeechModel(
            "whisper-base", "Whisper base", "99 languages incl. Hindi · good with accents", 197,
            "sherpa-onnx-whisper-base",
            listOf("base-encoder.int8.onnx", "base-decoder.int8.onnx", "base-tokens.txt"), multilingual = true,
        ) { dir, lang ->
            OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = "$dir/base-encoder.int8.onnx", decoder = "$dir/base-decoder.int8.onnx", language = lang,
                ),
                tokens = "$dir/base-tokens.txt", modelType = "whisper", numThreads = 4,
            )
        },
        SpeechModel(
            "whisper-small", "Whisper small", "99 languages · more accurate than base · slower", 609,
            "sherpa-onnx-whisper-small",
            listOf("small-encoder.int8.onnx", "small-decoder.int8.onnx", "small-tokens.txt"), multilingual = true,
        ) { dir, lang ->
            OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = "$dir/small-encoder.int8.onnx", decoder = "$dir/small-decoder.int8.onnx", language = lang,
                ),
                tokens = "$dir/small-tokens.txt", modelType = "whisper", numThreads = 4,
            )
        },
        SpeechModel(
            "qwen3-asr-0.6b", "Qwen3-ASR 0.6B", "Many languages, detects the language itself · large, slowest", 878,
            "sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25",
            listOf("conv_frontend.onnx", "encoder.int8.onnx", "decoder.int8.onnx", "tokenizer/"), featureDim = 128,
        ) { dir, _ ->
            OfflineModelConfig(
                qwen3Asr = OfflineQwen3AsrModelConfig(
                    convFrontend = "$dir/conv_frontend.onnx", encoder = "$dir/encoder.int8.onnx",
                    decoder = "$dir/decoder.int8.onnx", tokenizer = "$dir/tokenizer",
                ),
                tokens = "", numThreads = 4,
            )
        },
        SpeechModel(
            "omnilingual-300m", "Omnilingual 300M", "1,600 languages incl. Telugu, Tamil · no punctuation", 292,
            "sherpa-onnx-omnilingual-asr-1600-languages-300M-ctc-int8-2025-11-12",
            listOf("model.int8.onnx", "tokens.txt"),
        ) { dir, _ ->
            OfflineModelConfig(
                omnilingual = OfflineOmnilingualAsrCtcModelConfig(model = "$dir/model.int8.onnx"),
                tokens = "$dir/tokens.txt", numThreads = 4,
            )
        },
    )

    fun byId(id: String): SpeechModel = all.firstOrNull { it.id == id } ?: all.first()

    fun dir(context: Context, model: SpeechModel): File = File(context.filesDir, "models/${model.id}")

    fun isInstalled(context: Context, model: SpeechModel) = File(dir(context, model), ".complete").exists()

    private val _progress = MutableStateFlow<Map<String, String>>(emptyMap())
    val progress: StateFlow<Map<String, String>> = _progress.asStateFlow()
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private fun setProgress(id: String, text: String?) =
        _progress.update { if (text == null) it - id else it + (id to text) }

    /** Downloads (resumable) and unpacks a model. Starts its own thread. */
    fun downloadAsync(context: Context, model: SpeechModel) {
        if (_progress.value.containsKey(model.id)) return
        setProgress(model.id, "Starting…")
        _error.value = null
        val app = context.applicationContext
        Thread({ download(app, model) }, "model-download").start()
    }

    private fun download(context: Context, model: SpeechModel) {
        val root = File(context.filesDir, "models")
        val target = dir(context, model)
        val archive = File(root, "${model.id}.tar.bz2.download")
        try {
            root.mkdirs()
            fetch(BASE_URL + "${model.archive}.tar.bz2", archive) { setProgress(model.id, "Downloading $it%") }
            setProgress(model.id, "Unpacking…")
            target.deleteRecursively(); target.mkdirs()
            unpack(archive.inputStream(), target, model.files)
            val missing = model.files.filter { !it.endsWith("/") && !File(target, it).exists() }
            if (missing.isNotEmpty()) error("archive is missing $missing")
            File(target, ".complete").writeText("ok")
            archive.delete()
        } catch (e: Throwable) {
            Log.e(TAG, "download of ${model.id} failed", e)
            _error.value = "${model.name} download stopped (${e.message}). Tap Download to resume."
        }
        setProgress(model.id, null)
        _changes.update { it + 1 }
    }

    fun delete(context: Context, model: SpeechModel) {
        dir(context, model).deleteRecursively()
        File(context.filesDir, "models/${model.id}.tar.bz2.download").delete()
        _changes.update { it + 1 }
    }

    private fun fetch(url: String, file: File, onPercent: (Int) -> Unit) {
        var have = file.length()
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true; connectTimeout = 20_000; readTimeout = 60_000
            if (have > 0) setRequestProperty("Range", "bytes=$have-")
        }
        val code = c.responseCode
        if (code == 416) return
        if (code !in listOf(200, 206)) error("HTTP $code")
        if (code == 200) have = 0
        val total = have + c.contentLengthLong.coerceAtLeast(0)
        c.inputStream.use { input ->
            FileOutputStream(file, have > 0).use { out ->
                val buf = ByteArray(1 shl 16); var last = -1
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); have += n
                    if (total > 0) { val p = (have * 100 / total).toInt(); if (p != last) { last = p; onPercent(p) } }
                }
            }
        }
        c.disconnect()
        if (total > 0 && have < total) error("download incomplete")
    }

    internal fun notifyChanged() = _changes.update { it + 1 }

    internal fun unpack(archive: java.io.InputStream, target: File, keep: List<String>) {
        TarArchiveInputStream(BZip2CompressorInputStream(archive.buffered(1 shl 16))).use { tar ->
            while (true) {
                val e = tar.nextEntry ?: break
                if (e.isDirectory) continue
                val rel = e.name.substringAfter('/', "")
                if (rel.isEmpty() || rel.contains("..")) continue
                if (!keep.any { k -> if (k.endsWith("/")) rel.startsWith(k) else rel == k }) continue
                val out = File(target, rel); out.parentFile?.mkdirs()
                FileOutputStream(out).use { tar.copyTo(it, 1 shl 16) }
            }
        }
    }
}
