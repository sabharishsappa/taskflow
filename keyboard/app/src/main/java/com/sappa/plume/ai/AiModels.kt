package com.sappa.plume.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** An open-source chat model (GGUF) that fixes grammar and spelling on the phone via llama.cpp. */
data class AiModel(val id: String, val name: String, val description: String, val size: String, val url: String, val isCustom: Boolean = false)

object AiModels {
    private const val TAG = "AiModels"
    const val DEFAULT_ID = "qwen3-0.6b"

    private val builtIn = listOf(
        AiModel(
            "qwen3-1.7b", "Qwen3 1.7B (better rephrasing)",
            "Newer and better at fixing and rephrasing than Qwen 2.5 1.5B, same size. About 1 to 2 seconds per sentence on a recent phone", "1.1 GB",
            "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf",
        ),
        AiModel(
            "qwen3-0.6b", "Qwen3 0.6B (recommended, fastest)",
            "Fixes punctuation and small mistakes in well under a second; rephrases less well", "400 MB",
            "https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf",
        ),
        AiModel(
            "qwen2.5-1.5b", "Qwen 2.5 1.5B",
            "Best corrections. The same model VoxType uses. Needs a phone with 6 GB RAM or more", "1.1 GB",
            "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
        ),
        AiModel(
            "qwen2.5-0.5b", "Qwen 2.5 0.5B", "Smaller and about 3× faster; catches fewer mistakes", "490 MB",
            "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
        ),
        AiModel(
            "qwen3-4b", "Qwen3 4B Instruct (best for 8 GB phones)",
            "Newest and strongest on-phone model: much better rewrites and Indian English. Needs 8 GB RAM; about 2 seconds per sentence", "2.5 GB",
            "https://huggingface.co/unsloth/Qwen3-4B-Instruct-2507-GGUF/resolve/main/Qwen3-4B-Instruct-2507-Q4_K_M.gguf",
        ),
        AiModel(
            "qwen2.5-3b", "Qwen 2.5 3B", "Most careful corrections, slowest. Needs 8 GB RAM or more", "2.1 GB",
            "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf",
        ),
    )

    internal fun notifyChanged() = _changes.update { it + 1 }
    @Volatile private var custom: List<AiModel> = emptyList()
    val all: List<AiModel> get() = builtIn + custom

    private fun customFile(context: Context) = File(context.filesDir, "ai/custom.tsv")

    fun init(context: Context) {
        val f = customFile(context)
        custom = if (!f.exists()) emptyList() else f.readLines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 3) null else AiModel(p[0], p[1], "Added from link", "", p[2], isCustom = true)
        }
    }

    /** Adds a GGUF chat model from a link (for example Hugging Face). Returns an error message or null. */
    fun addCustom(context: Context, name: String, link: String): String? {
        var url = link.trim().replace("/blob/", "/resolve/")
        if (!url.startsWith("https://")) return "Use an https:// link"
        val file = url.substringAfterLast('/').substringBefore('?')
        if (!file.endsWith(".gguf", ignoreCase = true)) return "Use a link to a single .gguf file (on Hugging Face, open the file and copy its download link)"
        if (all.any { it.url == url }) return "That model is already in the list"
        val id = "custom-" + Integer.toHexString(url.hashCode())
        val m = AiModel(id, name.trim().ifEmpty { file.removeSuffix(".gguf") }, "Added from link", "", url, isCustom = true)
        custom = custom + m
        saveCustom(context)
        _changes.update { it + 1 }
        downloadAsync(context, m)
        return null
    }

    private fun saveCustom(context: Context) {
        val f = customFile(context); f.parentFile?.mkdirs()
        f.writeText(custom.joinToString("") { "${it.id}\t${it.name}\t${it.url}\n" })
    }

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
    fun file(context: Context, m: AiModel) = File(context.filesDir, "ai/${m.id}.gguf")
    fun isInstalled(context: Context, m: AiModel) = file(context, m).exists()

    private val _progress = MutableStateFlow<Map<String, String>>(emptyMap())
    val progress: StateFlow<Map<String, String>> = _progress.asStateFlow()
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private fun setProgress(id: String, t: String?) = _progress.update { if (t == null) it - id else it + (id to t) }

    fun downloadAsync(context: Context, m: AiModel) {
        if (_progress.value.containsKey(m.id) || isInstalled(context, m)) return
        setProgress(m.id, "Starting…"); _error.value = null
        val app = context.applicationContext
        Thread({ download(app, m) }, "ai-download").start()
    }

    private fun download(context: Context, m: AiModel) {
        val target = file(context, m)
        val partial = File(target.parentFile, "${m.id}.gguf.download")
        try {
            target.parentFile?.mkdirs()
            var have = partial.length()
            val c = (URL(m.url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true; connectTimeout = 20_000; readTimeout = 60_000
                if (have > 0) setRequestProperty("Range", "bytes=$have-")
            }
            val code = c.responseCode
            if (code != 416) {
                if (code !in listOf(200, 206)) error("HTTP $code")
                if (code == 200) have = 0
                val total = have + c.contentLengthLong.coerceAtLeast(0)
                c.inputStream.use { input ->
                    FileOutputStream(partial, have > 0).use { out ->
                        val buf = ByteArray(1 shl 16); var last = -1
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); have += n
                            if (total > 0) {
                                val p = (have * 100 / total).toInt()
                                if (p != last) { last = p; setProgress(m.id, "Downloading $p%") }
                            }
                        }
                    }
                }
                c.disconnect()
                if (total > 0 && have < total) error("download incomplete")
            }
            if (!partial.renameTo(target)) error("could not save the model")
        } catch (e: Throwable) {
            Log.e(TAG, "download of ${m.id} failed", e)
            _error.value = "${m.name} download stopped (${e.message}). Tap Download to resume."
        }
        setProgress(m.id, null)
        _changes.update { it + 1 }
    }

    fun delete(context: Context, m: AiModel) {
        file(context, m).delete()
        File(context.filesDir, "ai/${m.id}.gguf.download").delete()
        AiEngine.unloadIf(m.id)
        if (m.isCustom) { custom = custom.filter { it.id != m.id }; saveCustom(context) }
        _changes.update { it + 1 }
    }
}
