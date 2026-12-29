package com.sappa.plume.data

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/** Export and import of all settings (and, if you like, your API keys and history) as one file. */
object Backup {
    const val FILE_NAME = "plume-voice-settings.json"
    private const val FORMAT = "plume-voice-backup"
    private val keyNames = Regex("^(ai_cloud_key|key_.*)$")

    fun export(context: Context, uri: Uri, withKeys: Boolean, withHistory: Boolean): String {
        val prefs = Prefs(context)
        val settings = JSONObject()
        for ((k, v) in prefs.sp.all) {
            if (k in Prefs.LOCAL_ONLY) continue
            if (!withKeys && keyNames.matches(k)) continue
            val type = when (v) { is Boolean -> "bool"; is Int -> "int"; is Long -> "long"; is Float -> "float"; is String -> "string"; else -> continue }
            settings.put(k, JSONObject().put("type", type).put("value", v))
        }
        val o = JSONObject().put("format", FORMAT).put("version", 2).put("exported", System.currentTimeMillis()).put("settings", settings)
        if (withHistory) { History.init(context); o.put("history", History.toJson()) }
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(o.toString(2).toByteArray()) }
        return "Saved ${settings.length()} settings" + (if (withKeys) " with your API keys" else "")
    }

    /** Reads a Plume Voice export (old 1.x exports work too: their keys and settings that still exist come in). */
    fun import(context: Context, uri: Uri): String {
        val json = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        val o = JSONObject(json)
        if (!o.has("settings")) error("that file isn't a Plume Voice settings file")
        val e = Prefs(context).sp.edit()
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
        var h = 0
        o.optJSONArray("history")?.let { a -> val list = History.parse(a.toString()); h = list.size; History.merge(context, list) }
        return buildString {
            append("Imported $n settings")
            if (keys > 0) append(", $keys API key${if (keys > 1) "s" else ""}")
            if (h > 0) append(", $h dictations")
        }
    }
}
