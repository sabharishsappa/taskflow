package com.example

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineOmnilingualAsrCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineQwen3AsrModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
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

/** One offline speech-to-text model that VoxType can use. */
data class SpeechModel(
    val id: String,
    val name: String,
    val description: String,
    /** Download size in MB (0 = built into the app). */
    val downloadMb: Int,
    /** Release archive name on github.com/k2-fsa/sherpa-onnx (null = built into the app). */
    val archive: String?,
    /** Files to keep from the archive, relative to its top folder ("dir/" keeps a folder). */
    val files: List<String>,
    val usesLanguage: Boolean = false,
    /** Audio feature size the model expects (Qwen3-ASR uses 128, the others 80). */
    val featureDim: Int = 80,
    /** Builds the recognizer config; [dir] is the model folder (or asset folder). */
    val config: (dir: String, language: String) -> OfflineModelConfig,
) {
    val isBundled: Boolean get() = archive == null
}

object SpeechModels {

    private const val TAG = "SpeechModels"
    private const val BASE_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/"
    const val DEFAULT_ID = "moonshine-base-en"

    val all: List<SpeechModel> = listOf(
        SpeechModel(
            id = DEFAULT_ID,
            name = "Moonshine base",
            description = "English · built in · fastest · punctuation",
            downloadMb = 0,
            archive = null,
            files = emptyList(),
        ) { dir, _ ->
            OfflineModelConfig(
                moonshine = OfflineMoonshineModelConfig(
                    encoder = "$dir/encoder_model.ort",
                    mergedDecoder = "$dir/decoder_model_merged.ort",
                ),
                tokens = "$dir/tokens.txt",
                numThreads = 4,
            )
        },
        SpeechModel(
            id = "parakeet-tdt-0.6b-v2",
            name = "NVIDIA Parakeet 0.6B",
            description = "English · most accurate English · fast · punctuation",
            downloadMb = 482,
            archive = "sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8",
            files = listOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt"),
        ) { dir, _ ->
            OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = "$dir/encoder.int8.onnx",
                    decoder = "$dir/decoder.int8.onnx",
                    joiner = "$dir/joiner.int8.onnx",
                ),
                tokens = "$dir/tokens.txt",
                modelType = "nemo_transducer",
                numThreads = 4,
            )
        },
        SpeechModel(
            id = "whisper-small",
            name = "Whisper small",
            description = "English, Hindi + 97 languages · good with accents · slower",
            downloadMb = 639,
            archive = "sherpa-onnx-whisper-small",
            files = listOf("small-encoder.int8.onnx", "small-decoder.int8.onnx", "small-tokens.txt"),
            usesLanguage = true,
        ) { dir, language ->
            OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = "$dir/small-encoder.int8.onnx",
                    decoder = "$dir/small-decoder.int8.onnx",
                    language = language,
                ),
                tokens = "$dir/small-tokens.txt",
                modelType = "whisper",
                numThreads = 4,
            )
        },
        SpeechModel(
            id = "whisper-base",
            name = "Whisper base",
            description = "English, Hindi + 97 languages · quicker, less accurate than small",
            downloadMb = 207,
            archive = "sherpa-onnx-whisper-base",
            files = listOf("base-encoder.int8.onnx", "base-decoder.int8.onnx", "base-tokens.txt"),
            usesLanguage = true,
        ) { dir, language ->
            OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = "$dir/base-encoder.int8.onnx",
                    decoder = "$dir/base-decoder.int8.onnx",
                    language = language,
                ),
                tokens = "$dir/base-tokens.txt",
                modelType = "whisper",
                numThreads = 4,
            )
        },
        SpeechModel(
            id = "qwen3-asr-0.6b",
            name = "Qwen3-ASR 0.6B",
            description = "Multilingual incl. Hindi, detects language itself · newest · slowest, large",
            downloadMb = 878,
            archive = "sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25",
            files = listOf("conv_frontend.onnx", "encoder.int8.onnx", "decoder.int8.onnx", "tokenizer/"),
            featureDim = 128,
        ) { dir, _ ->
            OfflineModelConfig(
                qwen3Asr = OfflineQwen3AsrModelConfig(
                    convFrontend = "$dir/conv_frontend.onnx",
                    encoder = "$dir/encoder.int8.onnx",
                    decoder = "$dir/decoder.int8.onnx",
                    tokenizer = "$dir/tokenizer",
                ),
                tokens = "",
                numThreads = 4,
            )
        },
        SpeechModel(
            id = "omnilingual-300m",
            name = "Omnilingual 300M",
            description = "1,600 languages incl. Hindi, Telugu, Tamil · no punctuation",
            downloadMb = 292,
            archive = "sherpa-onnx-omnilingual-asr-1600-languages-300M-ctc-int8-2025-11-12",
            files = listOf("model.int8.onnx", "tokens.txt"),
        ) { dir, _ ->
            OfflineModelConfig(
                omnilingual = OfflineOmnilingualAsrCtcModelConfig(model = "$dir/model.int8.onnx"),
                tokens = "$dir/tokens.txt",
                numThreads = 4,
            )
        },
    )

    fun byId(id: String): SpeechModel = all.firstOrNull { it.id == id } ?: all.first()

    /** Asset folder of the built-in model, or the download folder of the others. */
    fun dir(context: Context, model: SpeechModel): String =
        if (model.isBundled) "moonshine" else File(context.filesDir, "models/${model.id}").absolutePath

    fun isInstalled(context: Context, model: SpeechModel): Boolean {
        if (model.isBundled) return true
        val dir = File(context.filesDir, "models/${model.id}")
        return File(dir, ".complete").exists()
    }

    // ---- downloads -----------------------------------------------------------------------

    /** Model id -> progress text, for the models currently downloading. */
    private val _progress = MutableStateFlow<Map<String, String>>(emptyMap())
    val progress: StateFlow<Map<String, String>> = _progress.asStateFlow()

    /** Bumped whenever a model is installed or deleted, so the screen refreshes. */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()

    private fun setProgress(id: String, text: String?) {
        _progress.update { if (text == null) it - id else it + (id to text) }
    }

    /** Downloads (resumable) and unpacks a model. Call off the main thread. */
    fun download(context: Context, model: SpeechModel) {
        val archiveName = model.archive ?: return
        if (_progress.value.containsKey(model.id)) return
        setProgress(model.id, "Starting…")
        val root = File(context.filesDir, "models")
        val target = File(root, model.id)
        val archive = File(root, "${model.id}.tar.bz2.download")
        try {
            root.mkdirs()
            fetch(BASE_URL + "$archiveName.tar.bz2", archive) { percent ->
                setProgress(model.id, "Downloading $percent%")
            }
            setProgress(model.id, "Unpacking…")
            target.deleteRecursively()
            target.mkdirs()
            unpack(archive, target, model.files)
            val missing = model.files.filter { !it.endsWith("/") && !File(target, it).exists() }
            if (missing.isNotEmpty()) error("archive is missing $missing")
            File(target, ".complete").writeText("ok")
            archive.delete()
            setProgress(model.id, null)
        } catch (e: Throwable) {
            Log.e(TAG, "download of ${model.id} failed", e)
            setProgress(model.id, null)
            DictationStateManager.recordError(
                "${model.name} download stopped: ${e.message}. Tap Download to resume."
            )
        }
        _changes.update { it + 1 }
    }

    fun delete(context: Context, model: SpeechModel) {
        if (model.isBundled) return
        File(context.filesDir, "models/${model.id}").deleteRecursively()
        File(context.filesDir, "models/${model.id}.tar.bz2.download").delete()
        _changes.update { it + 1 }
    }

    private fun fetch(url: String, file: File, onPercent: (Int) -> Unit) {
        var have = file.length()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 60_000
            if (have > 0) setRequestProperty("Range", "bytes=$have-")
        }
        val code = connection.responseCode
        if (code == 416) return // already complete
        if (code !in listOf(200, 206)) error("HTTP $code")
        if (code == 200) have = 0
        val total = have + connection.contentLengthLong.coerceAtLeast(0)
        connection.inputStream.use { input ->
            FileOutputStream(file, have > 0).use { output ->
                val buffer = ByteArray(1 shl 16)
                var last = -1
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    have += n
                    if (total > 0) {
                        val percent = (have * 100 / total).toInt()
                        if (percent != last) {
                            last = percent
                            onPercent(percent)
                        }
                    }
                }
            }
        }
        connection.disconnect()
        if (total > 0 && have < total) error("download incomplete")
    }

    private fun unpack(archive: File, target: File, keep: List<String>) {
        TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered(1 shl 16))).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                if (entry.isDirectory) continue
                // Drop the archive's top folder, keep only the files the model needs.
                val relative = entry.name.substringAfter('/', "")
                if (relative.isEmpty() || relative.contains("..")) continue
                val wanted = keep.any { k -> if (k.endsWith("/")) relative.startsWith(k) else relative == k }
                if (!wanted) continue
                val out = File(target, relative)
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { tar.copyTo(it, 1 shl 16) }
            }
        }
    }
}
