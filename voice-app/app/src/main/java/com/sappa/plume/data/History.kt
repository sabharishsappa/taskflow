package com.sappa.plume.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One dictation session: everything said between starting and stopping the mic. */
data class HistoryItem(val time: Long, val text: String, val app: String = "")

/** The last [MAX] dictations, kept on the phone only (a JSON file in the app's private storage). */
object History {
    private const val MAX = 200
    private val _items = MutableStateFlow<List<HistoryItem>>(emptyList())
    val items: StateFlow<List<HistoryItem>> = _items.asStateFlow()
    private var loaded = false

    private fun file(context: Context) = File(context.filesDir, "history.json")

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        _items.value = runCatching { parse(file(context).readText()) }.getOrDefault(emptyList())
    }

    fun parse(json: String): List<HistoryItem> {
        val a = JSONArray(json)
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            HistoryItem(it.optLong("time"), it.optString("text"), it.optString("app"))
        }.filter { it.text.isNotBlank() }
    }

    fun toJson(list: List<HistoryItem> = _items.value): JSONArray = JSONArray().apply {
        list.forEach { put(JSONObject().put("time", it.time).put("text", it.text).put("app", it.app)) }
    }

    @Synchronized
    fun add(context: Context, text: String, app: String) {
        init(context)
        if (text.isBlank()) return
        _items.value = (listOf(HistoryItem(System.currentTimeMillis(), text.trim(), app)) + _items.value).take(MAX)
        save(context)
    }

    @Synchronized
    fun delete(context: Context, item: HistoryItem) {
        _items.value = _items.value - item
        save(context)
    }

    @Synchronized
    fun clear(context: Context) {
        _items.value = emptyList()
        save(context)
    }

    /** Merges imported items with the current ones (no duplicates), newest first. */
    @Synchronized
    fun merge(context: Context, imported: List<HistoryItem>) {
        init(context)
        _items.value = (_items.value + imported).distinctBy { it.time to it.text }.sortedByDescending { it.time }.take(MAX)
        save(context)
    }

    private fun save(context: Context) {
        runCatching { file(context).writeText(toJson().toString()) }
    }
}
