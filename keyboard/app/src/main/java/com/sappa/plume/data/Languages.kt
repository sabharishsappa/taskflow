package com.sappa.plume.data

import android.content.Context
import java.io.File

/**
 * Hindi and Telugu typing from English letters. Loads each language's word list once, in the
 * background, and remembers the spelling the user picks for a Latin word (files/translit_<id>.tsv).
 */
object TypingLanguages {
    class Lang(val id: String, val name: String, val spaceLabel: String, val script: Translit.Script?)

    val all = listOf(
        Lang("en", "English (India)", "English", null),
        Lang("hi", "Hindi · हिन्दी (type in English letters)", "हिन्दी · Hinglish", Translit.Script.HINDI),
        Lang("te", "Telugu · తెలుగు (type in English letters)", "తెలుగు · Tenglish", Translit.Script.TELUGU),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all[0]

    private val engines = HashMap<String, Translit>()
    private val picks = HashMap<String, HashMap<String, String>>()

    @Synchronized
    fun engine(context: Context, script: Translit.Script): Translit = engines.getOrPut(script.id) {
        val lines = runCatching {
            context.assets.open("${script.id}_words.txt").bufferedReader().readLines()
        }.getOrDefault(emptyList())
        Translit(script, lines.asSequence())
    }

    fun preload(context: Context, ids: List<String>) {
        val app = context.applicationContext
        Thread({ ids.mapNotNull { byId(it).script }.forEach { engine(app, it); userPicks(app, it) } }, "translit-load")
            .apply { priority = Thread.MIN_PRIORITY }.start()
    }

    private fun file(context: Context, script: Translit.Script) = File(context.filesDir, "translit_${script.id}.tsv")

    @Synchronized
    private fun userPicks(context: Context, script: Translit.Script) = picks.getOrPut(script.id) {
        HashMap<String, String>().also { m ->
            runCatching { file(context, script).takeIf { it.exists() }?.forEachLine { l ->
                val t = l.indexOf('\t'); if (t > 0) m[l.substring(0, t)] = l.substring(t + 1)
            } }
        }
    }

    private var lastKey = ""
    private var lastResult: List<String> = emptyList()

    /** Spellings for [latin], the user's earlier choice first. */
    @Synchronized
    fun candidates(context: Context, script: Translit.Script, latin: String): List<String> {
        val key = script.id + ":" + latin
        if (key == lastKey) return lastResult
        val list = engine(context, script).convert(latin, 4)
        val mine = userPicks(context, script)[latin.lowercase()]
        val result = if (mine == null) list else listOf(mine) + list.filter { it != mine }.take(3)
        lastKey = key; lastResult = result
        return result
    }

    /** The spelling the user picked before for [latin], if any. */
    fun picked(context: Context, script: Translit.Script, latin: String): String? = userPicks(context, script)[latin.lowercase()]

    fun isWord(context: Context, script: Translit.Script, w: String) = engine(context, script).isWord(w)

    /** Remembers that [latin] should become [word] next time. */
    @Synchronized
    fun remember(context: Context, script: Translit.Script, latin: String, word: String) {
        val m = userPicks(context, script)
        val key = latin.lowercase()
        if (m[key] == word) return
        m[key] = word
        lastKey = ""
        val snapshot = m.entries.joinToString("\n") { "${it.key}\t${it.value}" }
        val f = file(context, script)
        Thread { runCatching { f.writeText(snapshot) } }.start()
    }

    @Synchronized fun reload() { picks.clear(); lastKey = "" }
}
