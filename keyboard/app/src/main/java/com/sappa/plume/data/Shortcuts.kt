package com.sappa.plume.data

import android.content.Context
import java.io.File

/**
 * Text shortcuts: type a short code (e.g. "omw") and tap the suggestion to insert the full phrase
 * ("On my way!"). Stored in files/shortcuts.tsv as "code<TAB>phrase" with \n escaped.
 */
object Shortcuts {
    private var cache: LinkedHashMap<String, String>? = null

    private fun file(context: Context) = File(context.applicationContext.filesDir, "shortcuts.tsv")

    @Synchronized
    fun all(context: Context): LinkedHashMap<String, String> = cache ?: LinkedHashMap<String, String>().also { map ->
        runCatching {
            val f = file(context)
            if (f.exists()) f.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) map[line.substring(0, tab)] = line.substring(tab + 1).replace("\\n", "\n")
            }
        }
        cache = map
    }

    @Synchronized fun reload() { cache = null }

    fun expand(context: Context, typed: String): String? = all(context)[typed.lowercase()]

    @Synchronized
    fun put(context: Context, code: String, phrase: String) {
        val c = code.trim().lowercase()
        if (c.isEmpty() || c.contains(' ') || phrase.isBlank()) return
        all(context)[c] = phrase.trim()
        save(context)
    }

    @Synchronized
    fun remove(context: Context, code: String) {
        all(context).remove(code); save(context)
    }

    private fun save(context: Context) {
        val map = cache ?: return
        runCatching { file(context).writeText(map.entries.joinToString("\n") { "${it.key}\t${it.value.replace("\n", "\\n")}" }) }
    }
}
