package com.sappa.plume.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.sappa.plume.ai.AiModels
import com.sappa.plume.voice.SpeechModels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.InputStream

/**
 * Copies downloaded models to and from a folder the user picks (for example Download/Plume models),
 * so they survive a reinstall and never have to be downloaded twice. Also imports single model files
 * (.gguf or the sherpa-onnx .tar.bz2 archive) downloaded with a browser or copied from a computer.
 */
object ModelStore {
    private const val TAG = "ModelStore"
    const val FOLDER = "Plume models"

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    internal fun setStatus(text: String?) { _status.value = text }

    internal fun run(name: String, block: () -> String) {
        if (_busy.value) return
        _busy.value = true
        Thread({
            _status.value = try { block() } catch (e: Throwable) {
                Log.e(TAG, "$name failed", e); "Stopped: ${e.message ?: e.javaClass.simpleName}"
            }
            SpeechModels.notifyChanged(); AiModels.notifyChanged()
            _busy.value = false
        }, "model-store").start()
    }

    private fun DocumentFile.dir(name: String): DocumentFile =
        findFile(name)?.takeIf { it.isDirectory } ?: createDirectory(name) ?: error("can't create folder $name")

    private fun copy(input: InputStream, out: java.io.OutputStream, label: String, total: Long) {
        val buf = ByteArray(1 shl 16); var done = 0L; var last = -1
        input.use { i -> out.use { o ->
            while (true) {
                val n = i.read(buf); if (n < 0) break
                o.write(buf, 0, n); done += n
                if (total > 0) { val p = (done * 100 / total).toInt(); if (p != last) { last = p; _status.value = "$label $p%" } }
            }
        } }
    }

    // Small files that hold the user's own data: learned words, shortcuts and the lists of added models.
    private val dataFiles = listOf("learned_words.txt", "learned_pairs.txt", "shortcuts.tsv", "translit_hi.tsv", "translit_te.tsv", "kb_background.jpg", "models/custom.tsv", "ai/custom.tsv")

    private fun writeDoc(context: Context, dir: DocumentFile, name: String, bytes: ByteArray) {
        dir.findFile(name)?.delete()
        val doc = dir.createFile("application/octet-stream", name) ?: error("can't write $name")
        context.contentResolver.openOutputStream(doc.uri)!!.use { it.write(bytes) }
    }

    /** All settings (including API keys), learned words and shortcuts, as files in [root]/settings. */
    private fun backupSettings(context: Context, root: DocumentFile) {
        val dir = root.dir("settings")
        val json = org.json.JSONObject()
        for ((k, v) in Prefs(context).sp.all) {
            val o = org.json.JSONObject()
            when (v) {
                is Boolean -> o.put("t", "b").put("v", v)
                is Int -> o.put("t", "i").put("v", v)
                is Long -> o.put("t", "l").put("v", v)
                is Float -> o.put("t", "f").put("v", v.toDouble())
                is String -> o.put("t", "s").put("v", v)
                else -> continue
            }
            json.put(k, o)
        }
        writeDoc(context, dir, "settings.json", json.toString(1).toByteArray())
        Dictionary.get(context).saveNow()
        for (path in dataFiles) {
            val f = File(context.filesDir, path)
            if (f.exists()) writeDoc(context, dir, path.replace('/', '_'), f.readBytes())
        }
    }

    /** Puts back settings, learned words, shortcuts and added-model lists. Returns true if found. */
    private fun restoreSettings(context: Context, root: DocumentFile): Boolean {
        val dir = root.findFile("settings")?.takeIf { it.isDirectory } ?: return false
        dir.findFile("settings.json")?.let { doc ->
            val json = org.json.JSONObject(context.contentResolver.openInputStream(doc.uri)!!.use { String(it.readBytes()) })
            val e = Prefs(context).sp.edit()
            for (k in json.keys()) {
                val o = json.optJSONObject(k) ?: continue
                when (o.optString("t")) {
                    "b" -> e.putBoolean(k, o.getBoolean("v"))
                    "i" -> e.putInt(k, o.getInt("v"))
                    "l" -> e.putLong(k, o.getLong("v"))
                    "f" -> e.putFloat(k, o.getDouble("v").toFloat())
                    "s" -> e.putString(k, o.getString("v"))
                }
            }
            e.commit()
        }
        for (path in dataFiles) {
            val doc = dir.findFile(path.replace('/', '_')) ?: continue
            val f = File(context.filesDir, path); f.parentFile?.mkdirs()
            context.contentResolver.openInputStream(doc.uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        }
        SpeechModels.init(context); AiModels.init(context)
        Shortcuts.reload(); TypingLanguages.reload()
        Dictionary.get(context).reload()
        return true
    }

    /** Some file pickers save "done" as "done.txt"; accept both. */
    private fun DocumentFile.hasDone() = findFile("done") != null || findFile("done.txt") != null

    /** Copies settings and every downloaded model into "Plume models" inside the picked folder. */
    fun backup(context: Context, tree: Uri) = run("backup") {
        val picked = DocumentFile.fromTreeUri(context, tree) ?: error("folder not available")
        val root = if (picked.name == FOLDER) picked else picked.dir(FOLDER)
        _status.value = "Saving settings…"
        backupSettings(context, root)
        val count = backupInto(context, root)
        if (count == 0) "Backed up your settings to \"$FOLDER\" (no downloaded models yet)"
        else "Backed up settings and $count model${if (count > 1) "s" else ""} to \"$FOLDER\""
    }

    internal fun subdir(parent: DocumentFile, name: String) = parent.dir(name)

    /** Copies every downloaded model into [root] (speech/<id>/… and ai/<id>.gguf). Returns how many. */
    internal fun backupInto(context: Context, root: DocumentFile): Int {
        var count = 0
        for (m in SpeechModels.all) {
            if (!SpeechModels.isInstalled(context, m)) continue
            val src = SpeechModels.dir(context, m)
            val dst = root.dir("speech").dir(m.id)
            src.walkTopDown().filter { it.isFile && it.name != ".complete" }.forEach { f ->
                var parent = dst
                f.parentFile!!.relativeTo(src).path.split('/').filter { it.isNotEmpty() }.forEach { parent = parent.dir(it) }
                val existing = parent.findFile(f.name)
                if (existing != null && existing.length() == f.length()) return@forEach
                existing?.delete()
                val doc = parent.createFile("application/octet-stream", f.name) ?: error("can't write ${f.name}")
                copy(f.inputStream(), context.contentResolver.openOutputStream(doc.uri)!!, "Saving ${m.name}", f.length())
            }
            dst.findFile("done")?.delete(); dst.findFile("done.txt")?.delete(); dst.createFile("application/octet-stream", "done")
            count++
        }
        for (m in AiModels.all) {
            val f = AiModels.file(context, m)
            if (!f.exists()) continue
            val ai = root.dir("ai")
            val existing = ai.findFile(f.name)
            if (existing == null || existing.length() != f.length()) {
                existing?.delete()
                val doc = ai.createFile("application/octet-stream", f.name) ?: error("can't write ${f.name}")
                copy(f.inputStream(), context.contentResolver.openOutputStream(doc.uri)!!, "Saving ${m.name}", f.length())
            }
            count++
        }
        return count
    }

    /** Copies models back from a backup folder (the "Plume models" folder or the folder holding it). */
    fun restore(context: Context, tree: Uri) = run("restore") {
        val picked = DocumentFile.fromTreeUri(context, tree) ?: error("folder not available")
        val root = picked.findFile(FOLDER)?.takeIf { it.isDirectory } ?: picked
        // Settings first, so models added from links are known before their files are copied back.
        val gotSettings = restoreSettings(context, root)
        var count = 0
        root.findFile("speech")?.let { speech ->
            for (m in SpeechModels.all) {
                if (SpeechModels.isInstalled(context, m)) continue
                val src = speech.findFile(m.id)?.takeIf { it.isDirectory } ?: continue
                if (!src.hasDone()) continue
                val dst = SpeechModels.dir(context, m)
                dst.deleteRecursively(); dst.mkdirs()
                fun copyDir(d: DocumentFile, to: File) {
                    for (c in d.listFiles()) {
                        if (c.isDirectory) { copyDir(c, File(to, c.name!!).apply { mkdirs() }); continue }
                        if (c.name == "done" || c.name == "done.txt") continue
                        copy(context.contentResolver.openInputStream(c.uri)!!, File(to, c.name!!).outputStream(), "Restoring ${m.name}", c.length())
                    }
                }
                copyDir(src, dst)
                if (m.files.all { it.endsWith("/") || File(dst, it).exists() }) {
                    File(dst, ".complete").writeText("ok"); count++
                } else dst.deleteRecursively()
            }
        }
        root.findFile("ai")?.let { ai ->
            for (m in AiModels.all) {
                val target = AiModels.file(context, m)
                if (target.exists()) continue
                val doc = ai.findFile(target.name) ?: continue
                importGguf(context, doc.uri, doc.length(), m)
                count++
            }
        }
        // Loose files: archives or .gguf files saved straight into the folder.
        for (doc in root.listFiles()) {
            val name = doc.name ?: continue
            if (doc.isFile && importByName(context, doc.uri, name, doc.length(), skipInstalled = true)) count++
        }
        val settings = if (gotSettings) "settings, words and shortcuts" else null
        when {
            count == 0 && settings == null -> "No Plume backup found in that folder"
            count == 0 -> "Restored your $settings"
            else -> "Restored ${settings?.let { "$it and " } ?: ""}$count model${if (count > 1) "s" else ""}. No download needed"
        }
    }

    /** Imports one file: a speech model archive (.tar.bz2) or a correction model (.gguf). */
    fun importFile(context: Context, uri: Uri) = run("import") {
        var name = ""; var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: "" }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        if (importByName(context, uri, name, size, skipInstalled = false)) "Imported $name"
        else "\"$name\" isn't a model Plume knows. Pick a Plume speech model (.tar.bz2) or a Qwen 2.5 .gguf file"
    }

    private fun importByName(context: Context, uri: Uri, name: String, size: Long, skipInstalled: Boolean): Boolean {
        SpeechModels.all.firstOrNull { name == "${it.archive}.tar.bz2" }?.let { m ->
            if (skipInstalled && SpeechModels.isInstalled(context, m)) return false
            _status.value = "Unpacking ${m.name}…"
            val dst = SpeechModels.dir(context, m)
            dst.deleteRecursively(); dst.mkdirs()
            SpeechModels.unpack(context.contentResolver.openInputStream(uri)!!, dst, m.files)
            val missing = m.files.filter { !it.endsWith("/") && !File(dst, it).exists() }
            if (missing.isNotEmpty()) { dst.deleteRecursively(); error("archive is missing $missing") }
            File(dst, ".complete").writeText("ok")
            return true
        }
        AiModels.all.firstOrNull { name == it.url.substringAfterLast('/') || name == "${it.id}.gguf" }?.let { m ->
            if (skipInstalled && AiModels.isInstalled(context, m)) return false
            importGguf(context, uri, size, m)
            return true
        }
        return false
    }

    private fun importGguf(context: Context, uri: Uri, size: Long, m: com.sappa.plume.ai.AiModel) {
        val target = AiModels.file(context, m)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${m.id}.gguf.import")
        copy(context.contentResolver.openInputStream(uri)!!, tmp.outputStream(), "Copying ${m.name}", size)
        // A GGUF file starts with the bytes "GGUF".
        val magic = tmp.inputStream().use { i -> ByteArray(4).also { i.read(it) } }
        if (String(magic) != "GGUF") { tmp.delete(); error("${m.name} file is damaged") }
        if (!tmp.renameTo(target)) { tmp.delete(); error("couldn't save ${m.name}") }
    }
}
