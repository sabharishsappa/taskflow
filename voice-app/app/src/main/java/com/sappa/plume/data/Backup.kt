package com.sappa.plume.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.sappa.plume.ai.AiModels
import com.sappa.plume.voice.SpeechModels
import org.json.JSONObject
import java.io.File

/**
 * Export and import of everything: all settings (including API keys), the models you added from
 * links, your dictation history, and every downloaded model. Written to a folder you pick, as
 * "Plume Voice backup/plume-voice-settings.json" plus "Plume Voice backup/Plume models/…".
 * Import also accepts an older Plume Keyboard "Plume models" folder or a single settings file.
 */
object Backup {
    const val FOLDER = "Plume Voice backup"
    const val SETTINGS_FILE = "plume-voice-settings.json"
    private const val FORMAT = "plume-voice-backup"

    data class Options(val keys: Boolean = true, val models: Boolean = true, val history: Boolean = true)

    private val keyNames = Regex("^(ai_cloud_key|key_.*)$")

    /** All settings as JSON. API keys are left out unless [withKeys]. */
    fun settingsJson(context: Context, withKeys: Boolean, withHistory: Boolean): JSONObject {
        val prefs = Prefs(context)
        val settings = JSONObject()
        for ((k, v) in prefs.sp.all) {
            if (k in Prefs.LOCAL_ONLY) continue
            if (!withKeys && keyNames.matches(k)) continue
            val type = when (v) { is Boolean -> "bool"; is Int -> "int"; is Long -> "long"; is Float -> "float"; is String -> "string"; else -> continue }
            settings.put(k, JSONObject().put("type", type).put("value", v))
        }
        val o = JSONObject()
            .put("format", FORMAT).put("version", 1)
            .put("exported", System.currentTimeMillis())
            .put("app", runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "")
            .put("settings", settings)
            .put("customSpeechModels", readText(File(context.filesDir, "models/custom.tsv")))
            .put("customAiModels", readText(File(context.filesDir, "ai/custom.tsv")))
        if (withHistory) { History.init(context); o.put("history", History.toJson()) }
        return o
    }

    private fun readText(f: File) = if (f.exists()) f.readText() else ""

    /** Applies a settings JSON. Returns a short summary. */
    fun applySettings(context: Context, json: String): String {
        val o = JSONObject(json)
        if (o.optString("format") != FORMAT && !o.has("settings")) error("that file isn't a Plume Voice settings file")
        val prefs = Prefs(context)
        val e = prefs.sp.edit()
        val s = o.getJSONObject("settings")
        var n = 0; var keys = 0
        for (k in s.keys()) {
            if (k in Prefs.LOCAL_ONLY) continue
            val item = s.getJSONObject(k)
            when (item.optString("type")) {
                "bool" -> e.putBoolean(k, item.getBoolean("value"))
                "int" -> e.putInt(k, item.getInt("value"))
                "long" -> e.putLong(k, item.getLong("value"))
                "float" -> e.putFloat(k, item.getDouble("value").toFloat())
                "string" -> e.putString(k, item.getString("value"))
                else -> continue
            }
            n++
            if (keyNames.matches(k) && item.optString("value").isNotBlank()) keys++
        }
        e.apply()
        mergeTsv(File(context.filesDir, "models/custom.tsv"), o.optString("customSpeechModels"))
        mergeTsv(File(context.filesDir, "ai/custom.tsv"), o.optString("customAiModels"))
        SpeechModels.init(context); AiModels.init(context)
        SpeechModels.notifyChanged(); AiModels.notifyChanged()
        var h = 0
        o.optJSONArray("history")?.let { a -> val list = History.parse(a.toString()); h = list.size; History.merge(context, list) }
        return buildString {
            append("$n settings")
            if (keys > 0) append(", $keys API key${if (keys > 1) "s" else ""}")
            if (h > 0) append(", $h dictations")
        }
    }

    private fun mergeTsv(f: File, incoming: String) {
        if (incoming.isBlank()) return
        val have = readText(f).lines().filter { it.isNotBlank() }
        val ids = have.map { it.substringBefore('\t') }.toSet()
        val add = incoming.lines().filter { it.isNotBlank() && it.substringBefore('\t') !in ids }
        if (add.isEmpty()) return
        f.parentFile?.mkdirs()
        f.writeText((have + add).joinToString("") { "$it\n" })
    }

    /** Exports to a folder the user picked. Runs in the background; progress in [ModelStore.status]. */
    fun export(context: Context, tree: Uri, opt: Options) = ModelStore.run("export") {
        val picked = DocumentFile.fromTreeUri(context, tree) ?: error("folder not available")
        val root = if (picked.name == FOLDER) picked else ModelStore.subdir(picked, FOLDER)
        ModelStore.setStatus("Saving settings…")
        root.findFile(SETTINGS_FILE)?.delete()
        val doc = root.createFile("application/json", SETTINGS_FILE) ?: error("can't write the settings file")
        context.contentResolver.openOutputStream(doc.uri)!!.use {
            it.write(settingsJson(context, opt.keys, opt.history).toString(2).toByteArray())
        }
        // Some file pickers add ".json" again; keep the expected name.
        if (doc.name != SETTINGS_FILE) runCatching { doc.renameTo(SETTINGS_FILE) }
        val models = if (opt.models) ModelStore.backupInto(context, ModelStore.subdir(root, ModelStore.FOLDER)) else 0
        buildString {
            append("Exported settings")
            if (opt.keys) append(", API keys")
            if (opt.history) append(", history")
            if (opt.models) append(" and $models model${if (models == 1) "" else "s"}")
            append(" to \"$FOLDER\"")
        }
    }

    /**
     * Imports from a folder: a Plume Voice backup (or the folder that holds one), or an older Plume
     * Keyboard "Plume models" folder. Settings are applied first, so models added from links are known.
     */
    fun import(context: Context, tree: Uri) = ModelStore.run("import") {
        val picked = DocumentFile.fromTreeUri(context, tree) ?: error("folder not available")
        val root = picked.findFile(FOLDER)?.takeIf { it.isDirectory } ?: picked
        val parts = mutableListOf<String>()
        val settings = root.findFile(SETTINGS_FILE) ?: root.listFiles().firstOrNull { it.name?.startsWith("plume-voice-settings") == true }
        if (settings != null) {
            ModelStore.setStatus("Importing settings…")
            val json = context.contentResolver.openInputStream(settings.uri)!!.bufferedReader().use { it.readText() }
            parts += applySettings(context, json)
        }
        val modelsRoot = root.findFile(ModelStore.FOLDER)?.takeIf { it.isDirectory } ?: root
        val models = ModelStore.restoreFrom(context, modelsRoot)
        if (models > 0) parts += "$models model${if (models == 1) "" else "s"}"
        if (parts.isEmpty()) "Nothing to import there. Pick the \"$FOLDER\" or \"${ModelStore.FOLDER}\" folder"
        else "Imported " + parts.joinToString(" and ") + ". Models already on the phone were kept"
    }

    /** Imports a single settings file (.json). */
    fun importSettingsFile(context: Context, uri: Uri) = ModelStore.run("import settings") {
        var name = ""
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: "" }
        }
        val json = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        "Imported " + applySettings(context, json) + (if (name.isNotEmpty()) " from $name" else "")
    }

    /** Settings as text to share (API keys left out). */
    fun shareText(context: Context): String = settingsJson(context, withKeys = false, withHistory = false).toString(2)
}
