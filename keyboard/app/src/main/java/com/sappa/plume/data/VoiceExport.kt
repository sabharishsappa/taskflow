package com.sappa.plume.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject
import java.io.File

/**
 * Exports everything Plume Voice can import: all settings including API keys, the models added from
 * links, and every downloaded model, into "Plume Voice backup" inside the folder the user picks.
 * Same format as Plume Voice's own export.
 */
object VoiceExport {
    const val FOLDER = "Plume Voice backup"
    private const val SETTINGS_FILE = "plume-voice-settings.json"

    private fun readText(f: File) = if (f.exists()) f.readText() else ""

    private fun settingsJson(context: Context): JSONObject {
        val settings = JSONObject()
        for ((k, v) in Prefs(context).sp.all) {
            val type = when (v) { is Boolean -> "bool"; is Int -> "int"; is Long -> "long"; is Float -> "float"; is String -> "string"; else -> continue }
            settings.put(k, JSONObject().put("type", type).put("value", v))
        }
        return JSONObject()
            .put("format", "plume-voice-backup").put("version", 1)
            .put("exported", System.currentTimeMillis())
            .put("app", "Plume Keyboard")
            .put("settings", settings)
            .put("customSpeechModels", readText(File(context.filesDir, "models/custom.tsv")))
            .put("customAiModels", readText(File(context.filesDir, "ai/custom.tsv")))
    }

    fun export(context: Context, tree: Uri) = ModelStore.run("export") {
        val picked = DocumentFile.fromTreeUri(context, tree) ?: error("folder not available")
        val root = if (picked.name == FOLDER) picked else ModelStore.subdir(picked, FOLDER)
        ModelStore.setStatus("Saving settings and keys…")
        root.findFile(SETTINGS_FILE)?.delete()
        val doc = root.createFile("application/json", SETTINGS_FILE) ?: error("can't write the settings file")
        context.contentResolver.openOutputStream(doc.uri)!!.use { it.write(settingsJson(context).toString(2).toByteArray()) }
        if (doc.name != SETTINGS_FILE) runCatching { doc.renameTo(SETTINGS_FILE) }
        val n = ModelStore.backupInto(context, ModelStore.subdir(root, ModelStore.FOLDER))
        "Exported settings, API keys and $n model${if (n == 1) "" else "s"} to \"$FOLDER\". Now open Plume Voice → Export & import → Import from a folder"
    }
}
