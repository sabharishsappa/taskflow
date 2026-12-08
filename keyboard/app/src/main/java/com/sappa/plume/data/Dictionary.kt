package com.sappa.plume.data

import android.content.Context
import java.io.File
import java.util.concurrent.Executors

/**
 * Word list + learned words. Loads once in the background; until loaded it simply returns no suggestions.
 * Frequencies are Zipf values x10 (so roughly 10..80).
 */
class Dictionary private constructor(private val appContext: Context) {

    class Suggestion(val word: String, val score: Double, val isCorrection: Boolean)

    @Volatile private var loaded = false
    private var sorted: Array<String> = emptyArray()
    private val freq = HashMap<String, Int>(80_000)
    private val learned = HashMap<String, Int>()
    private var learnedDirty = false
    private val io = Executors.newSingleThreadExecutor()

    private val learnedFile get() = File(appContext.filesDir, "learned_words.txt")

    fun loadAsync() {
        if (loaded) return
        io.execute {
            if (loaded) return@execute
            val list = ArrayList<String>(52_000)
            appContext.assets.open("en_words.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) {
                        val w = line.substring(0, tab)
                        freq[w] = line.substring(tab + 1).toIntOrNull() ?: 20
                        list += w
                    }
                }
            }
            runCatching {
                if (learnedFile.exists()) learnedFile.forEachLine { line ->
                    val p = line.split('\t')
                    if (p.size == 2) learned[p[0]] = p[1].toIntOrNull() ?: 1
                }
            }
            for (w in learned.keys) if (w !in freq) list += w
            list.sort()
            synchronized(this) { sorted = list.toTypedArray() }
            loaded = true
        }
    }

    fun isLoaded() = loaded

    fun isKnown(word: String): Boolean {
        val w = word.lowercase()
        return freq.containsKey(w) || learned.containsKey(w)
    }

    private fun score(w: String): Double {
        val base = freq[w] ?: 18
        val boost = learned[w]?.let { kotlin.math.min(20.0, 4.0 + it * 2.0) } ?: 0.0
        return base + boost
    }

    /** Up to [limit] completions/corrections for the word being typed. */
    fun suggest(typed: String, limit: Int = 3): List<Suggestion> {
        if (!loaded || typed.isEmpty()) return emptyList()
        val lower = typed.lowercase()
        val out = LinkedHashMap<String, Suggestion>()

        // Prefix completions.
        val arr = synchronized(this) { sorted }
        var lo = lowerBound(arr, lower)
        val best = ArrayList<Pair<String, Double>>()
        var scanned = 0
        while (lo < arr.size && arr[lo].startsWith(lower) && scanned < 4000) {
            val w = arr[lo]
            val lengthPenalty = (w.length - lower.length) * 0.35
            best += w to (score(w) - lengthPenalty + if (w == lower) 6.0 else 0.0)
            lo++; scanned++
        }
        best.sortByDescending { it.second }

        // Corrections at edit distance 1 (weighted by keyboard proximity).
        val corrections = ArrayList<Pair<String, Double>>()
        if (lower.length >= 2) {
            for ((cand, cost) in edits1(lower)) {
                if (cand == lower) continue
                if (freq.containsKey(cand) || learned.containsKey(cand)) {
                    corrections += cand to (score(cand) - 2 * cost)
                }
            }
            corrections.sortByDescending { it.second }
        }

        val known = isKnown(lower)
        val typedFreq = freq[lower]
        val trusted = learned.containsKey(lower)
        // Missing apostrophe: dont -> don't, im -> I'm (only when the contraction is clearly more common).
        val contraction = (1 until lower.length).map { lower.substring(0, it) + "'" + lower.substring(it) }
            .filter { freq.containsKey(it) }.maxByOrNull { freq[it]!! }
        if (!trusted && contraction != null && (typedFreq == null ||
                (typedFreq < 55 && freq[contraction]!! >= typedFreq + 5))) {
            out[contraction] = Suggestion(contraction, score(contraction), isCorrection = true)
        } else if (!known && corrections.isNotEmpty()) {
            val (w, s) = corrections[0]
            val topPrefix = best.firstOrNull()?.second ?: 0.0
            out[w] = Suggestion(w, s, isCorrection = s > topPrefix - 8 && lower.length >= 2)
        } else if (known && !trusted && typedFreq != null && typedFreq < 35 && corrections.isNotEmpty() &&
            corrections[0].second >= typedFreq + 12) {
            // The word list contains common misspellings (teh, recieve, realy); fix them when a
            // far more common word is one typo away.
            val (w, s) = corrections[0]
            out[w] = Suggestion(w, s, isCorrection = true)
        }
        for ((w, s) in best) { if (out.size >= limit + 1) break; out.putIfAbsent(w, Suggestion(w, s, false)) }
        for ((w, s) in corrections) { if (out.size >= limit + 1) break; out.putIfAbsent(w, Suggestion(w, s, false)) }
        return out.values.take(limit + 1).map { Suggestion(matchCase(typed, it.word), it.score, it.isCorrection) }
    }

    fun learn(word: String) {
        val w = word.lowercase().trim()
        if (w.length < 2 || w.length > 30 || w.any { !it.isLetter() && it != '\'' }) return
        val isNew = !freq.containsKey(w) && !learned.containsKey(w)
        learned[w] = (learned[w] ?: 0) + 1
        learnedDirty = true
        if (isNew && loaded) io.execute {
            synchronized(this) {
                val list = sorted.toMutableList(); val idx = lowerBound(sorted, w)
                list.add(idx, w); sorted = list.toTypedArray()
            }
        }
    }

    fun forget(word: String) {
        if (learned.remove(word.lowercase()) != null) learnedDirty = true
    }

    fun saveIfNeeded() {
        if (!learnedDirty) return
        learnedDirty = false
        val snapshot = HashMap(learned)
        io.execute {
            runCatching {
                learnedFile.writeText(snapshot.entries.joinToString("\n") { "${it.key}\t${it.value}" })
            }
        }
    }

    fun clearLearned() {
        learned.clear(); learnedDirty = false
        io.execute { runCatching { learnedFile.delete() } }
        loaded = false; freq.clear(); loadAsync()
    }

    private fun lowerBound(arr: Array<String>, key: String): Int {
        var lo = 0; var hi = arr.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (arr[mid] < key) lo = mid + 1 else hi = mid }
        return lo
    }

    private fun edits1(w: String): List<Pair<String, Double>> {
        val res = ArrayList<Pair<String, Double>>(w.length * 60)
        val letters = "abcdefghijklmnopqrstuvwxyz"
        for (i in w.indices) {
            res += (w.removeRange(i, i + 1)) to 3.0 // deletion
            if (i < w.length - 1) {
                val c = w.toCharArray(); val t = c[i]; c[i] = c[i + 1]; c[i + 1] = t
                res += String(c) to 2.0 // transposition
            }
            for (l in letters) {
                if (l == w[i]) continue
                val near = isNeighbour(w[i], l)
                res += (w.substring(0, i) + l + w.substring(i + 1)) to (if (near) 4.0 else 8.0)
            }
        }
        for (i in 0..w.length) for (l in letters) {
            // A missed letter is the most common typo; a missed double letter ("helo") even more so.
            val doubled = (i > 0 && w[i - 1] == l) || (i < w.length && w[i] == l)
            res += (w.substring(0, i) + l + w.substring(i)) to (if (doubled) -2.5 else 1.0)
        }
        return res
    }

    companion object {
        @Volatile private var instance: Dictionary? = null
        fun get(context: Context): Dictionary =
            instance ?: synchronized(this) { instance ?: Dictionary(context.applicationContext).also { instance = it } }

        private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        private val pos = HashMap<Char, Pair<Int, Float>>().apply {
            rows.forEachIndexed { r, s -> s.forEachIndexed { i, c -> put(c, r to (i + r * 0.5f)) } }
        }

        fun isNeighbour(a: Char, b: Char): Boolean {
            val pa = pos[a] ?: return false; val pb = pos[b] ?: return false
            return kotlin.math.abs(pa.first - pb.first) <= 1 && kotlin.math.abs(pa.second - pb.second) <= 1.01f
        }

        fun matchCase(typed: String, word: String): String {
            val fixed = when {
                word == "i" -> "I"
                word.startsWith("i'") -> "I" + word.substring(1)
                else -> word
            }
            return when {
                typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> fixed.uppercase()
                typed.firstOrNull()?.isUpperCase() == true -> fixed.replaceFirstChar { it.uppercase() }
                else -> fixed
            }
        }

    }
}
