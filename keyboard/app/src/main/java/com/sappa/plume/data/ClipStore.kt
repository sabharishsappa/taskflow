package com.sappa.plume.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Clipboard history kept on the device only. Pinned items are never trimmed. */
class ClipStore private constructor(context: Context) {
    data class Clip(val text: String, val time: Long, val pinned: Boolean)

    private val file = File(context.filesDir, "clipboard.json")
    private val items = ArrayList<Clip>()
    var lastCopiedAt = 0L
        private set

    init {
        runCatching {
            if (file.exists()) {
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    items += Clip(o.getString("t"), o.getLong("at"), o.optBoolean("p"))
                }
            }
        }
    }

    fun all(): List<Clip> = items.sortedWith(compareByDescending<Clip> { it.pinned }.thenByDescending { it.time })

    fun latest(): Clip? = items.maxByOrNull { it.time }

    fun add(text: String) {
        if (text.isBlank()) return
        val existing = items.firstOrNull { it.text == text }
        items.remove(existing)
        items += Clip(text, System.currentTimeMillis(), existing?.pinned ?: false)
        lastCopiedAt = System.currentTimeMillis()
        val unpinned = items.filter { !it.pinned }.sortedByDescending { it.time }
        if (unpinned.size > MAX) items.removeAll(unpinned.drop(MAX).toSet())
        save()
    }

    fun togglePin(clip: Clip) {
        val i = items.indexOfFirst { it.text == clip.text }
        if (i >= 0) { items[i] = items[i].copy(pinned = !items[i].pinned); save() }
    }

    fun remove(clip: Clip) { items.removeAll { it.text == clip.text }; save() }

    fun clear() { items.removeAll { !it.pinned }; save() }

    private fun save() {
        val arr = JSONArray()
        items.forEach { arr.put(JSONObject().put("t", it.text).put("at", it.time).put("p", it.pinned)) }
        runCatching { file.writeText(arr.toString()) }
    }

    companion object {
        private const val MAX = 25
        @Volatile private var instance: ClipStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: ClipStore(context.applicationContext).also { instance = it }
        }
    }
}
