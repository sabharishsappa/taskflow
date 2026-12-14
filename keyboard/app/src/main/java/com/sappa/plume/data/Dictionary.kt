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
    private val learned = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private var learnedDirty = false
    private val io = Executors.newSingleThreadExecutor()

    private val learnedFile get() = File(appContext.filesDir, "learned_words.txt")
    private val pairsFile get() = File(appContext.filesDir, "learned_pairs.txt")

    /** Most likely next words after each word (from web bigram counts), plus pairs this user types. */
    /** Next-word table; loaded after the word list (suggestions work first), swapped in whole. */
    @Volatile private var next: Map<String, Array<String>> = emptyMap()
    /** Most common words for each 1- and 2-letter start, so the first letters of a word are instant. */
    @Volatile private var topByPrefix: Map<String, Array<String>> = emptyMap()
    private val userPairs = HashMap<String, HashMap<String, Int>>()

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
            runCatching {
                if (pairsFile.exists()) pairsFile.forEachLine { line ->
                    val p = line.split('\t')
                    if (p.size == 3) userPairs.getOrPut(p[0]) { HashMap() }[p[1]] = p[2].toIntOrNull() ?: 1
                }
            }
            for (w in learned.keys) if (w !in freq) list += w
            list.sort()
            synchronized(this) { sorted = list.toTypedArray() }
            loaded = true
            // Second step, after suggestions already work: the prefix index and the next-word table.
            topByPrefix = buildPrefixIndex(list)
            runCatching {
                val table = HashMap<String, Array<String>>(16_000)
                appContext.assets.open("en_next.txt").bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val tab = line.indexOf('\t')
                        if (tab > 0) table[line.substring(0, tab)] = line.substring(tab + 1).split(' ').toTypedArray()
                    }
                }
                next = table
            }
        }
    }

    fun isLoaded() = loaded

    private fun buildPrefixIndex(words: List<String>): Map<String, Array<String>> {
        val groups = HashMap<String, ArrayList<String>>()
        for (w in words) {
            if (w.isEmpty()) continue
            groups.getOrPut(w.substring(0, 1)) { ArrayList() } += w
            if (w.length >= 2) groups.getOrPut(w.substring(0, 2)) { ArrayList() } += w
        }
        val out = HashMap<String, Array<String>>(groups.size * 2)
        for ((k, v) in groups) {
            if (v.size <= PREFIX_TOP) continue // small groups are scanned directly
            v.sortByDescending { freq[it] ?: 18 }
            out[k] = v.subList(0, PREFIX_TOP).toTypedArray()
        }
        return out
    }

    /** How common an English word is (Zipf x10, about 10..80), or null if unknown. Learned words count as common. */
    fun frequency(word: String): Int? {
        val w = word.lowercase()
        return if (learned.containsKey(w)) 60 else freq[w]
    }

    fun isKnown(word: String): Boolean {
        val w = word.lowercase()
        return freq.containsKey(w) || learned.containsKey(w)
    }

    private fun score(w: String): Double {
        val base = freq[w] ?: 18
        val boost = learned[w]?.let { kotlin.math.min(20.0, 4.0 + it * 2.0) } ?: 0.0
        return base + boost
    }

    /** Words likely to come next after [prev] (null = start of a sentence). */
    fun predict(prev: String?, limit: Int = 3): List<String> {
        if (!loaded) return emptyList()
        if (prev == null) return listOf("I", "Thanks", "The").take(limit)
        val p = prev.lowercase()
        val scored = LinkedHashMap<String, Double>()
        userPairs[p]?.forEach { (w, c) -> scored[w] = 100.0 + c * 10 }
        next[p]?.forEachIndexed { i, w -> scored.merge(w, 90.0 - i * 5) { a, b -> a + b } }
        return scored.entries.sortedByDescending { it.value }.map { it.key }.take(limit)
    }

    /** Remembers that [word] followed [prev], so it is predicted next time. */
    fun learnPair(prev: String, word: String) {
        val a = prev.lowercase(); val b = word.lowercase()
        if (a.length > 30 || b.length > 30 || b.any { !it.isLetter() && it != '\'' } || a.any { !it.isLetter() && it != '\'' }) return
        val m = userPairs.getOrPut(a) { HashMap() }
        m[b] = (m[b] ?: 0) + 1
        learnedDirty = true
    }

    private fun contextBoost(prev: String?, w: String): Double {
        if (prev == null) return 0.0
        val p = prev.lowercase()
        var b = 0.0
        userPairs[p]?.get(w)?.let { b += 10.0 + kotlin.math.min(10, it) }
        next[p]?.indexOf(w)?.takeIf { it >= 0 }?.let { b += 9.0 - it }
        return b
    }

    /** Cost of typing [typed] when [intended] was meant at position [i], using where the finger landed. */
    private fun substitutionCost(typed: Char, intended: Char, touch: Map<Char, Float>?): Double {
        val d = touch?.get(intended)
        if (d != null) return when {
            d < 0.75f -> 1.0   // the finger was on the edge towards this key
            d < 0.95f -> 2.5
            d < 1.15f -> 4.5
            else -> 8.0
        }
        return if (isNeighbour(typed, intended)) 4.0 else 8.0
    }

    /**
     * Swipe typing: the words whose key-to-key path best matches the traced [path].
     * Words must start near where the finger went down, end near where it lifted, and pass close to
     * each of their letters in order; then the path shape, word frequency and the previous word decide.
     */
    fun glide(path: List<android.graphics.PointF>, keys: Map<Char, android.graphics.PointF>, keyW: Float,
              prev: String? = null, limit: Int = 4): List<String> {
        if (!loaded || path.size < 2 || keys.isEmpty()) return emptyList()
        fun near(pt: android.graphics.PointF, r: Float) = keys.filter { (_, c) -> kotlin.math.hypot(c.x - pt.x, c.y - pt.y) < r * keyW }.keys
        val starts = near(path.first(), 0.9f)
        val ends = near(path.last(), 0.9f)
        if (starts.isEmpty() || ends.isEmpty()) return emptyList()
        val userLen = pathLength(path)
        val user = resample(path, 40)
        val arr = synchronized(this) { sorted }
        val scored = ArrayList<Pair<String, Double>>()
        for (start in starts) {
            var i = lowerBound(arr, start.toString())
            while (i < arr.size && arr[i][0] == start) {
                val word = arr[i++]
                val letters = word.filter { it != '\'' && it != '-' }
                if (letters.length < 2 || letters.last() !in ends) continue
                // Collapse double letters ("hello" -> h e l o) for the key path.
                val pts = ArrayList<android.graphics.PointF>(letters.length)
                var ok = true
                var lastCh = ' '
                for (ch in letters) {
                    if (ch == lastCh) continue
                    val c = keys[ch]; if (c == null) { ok = false; break }
                    pts += c; lastCh = ch
                }
                if (!ok) continue
                val idealLen = pathLength(pts)
                if (pts.size > 1 && (userLen < idealLen * 0.45f || userLen > idealLen * 2.6f + keyW)) continue
                // Every letter must lie near the path, in order.
                var j = 0
                for (c in pts) {
                    var found = -1
                    while (j < path.size) {
                        if (kotlin.math.hypot(path[j].x - c.x, path[j].y - c.y) < keyW * 0.95f) { found = j; break }
                        j++
                    }
                    if (found < 0) { ok = false; break }
                }
                if (!ok) continue
                val ideal = if (pts.size == 1) List(40) { pts[0] } else resample(pts, 40)
                var d = 0.0
                for (k in 0 until 40) d += kotlin.math.hypot((user[k].x - ideal[k].x).toDouble(), (user[k].y - ideal[k].y).toDouble())
                d /= 40 * keyW
                val s = -d * 30 + score(word) + contextBoost(prev, word)
                scored += word to s
            }
        }
        return scored.sortedByDescending { it.second }.map { it.first }.distinct().take(limit)
    }

    private fun pathLength(p: List<android.graphics.PointF>): Float {
        var l = 0f
        for (i in 1 until p.size) l += kotlin.math.hypot(p[i].x - p[i - 1].x, p[i].y - p[i - 1].y)
        return l
    }

    private fun resample(p: List<android.graphics.PointF>, n: Int): List<android.graphics.PointF> {
        val total = pathLength(p)
        if (total <= 0f) return List(n) { p[0] }
        val step = total / (n - 1)
        val out = ArrayList<android.graphics.PointF>(n)
        out += p[0]
        var acc = 0f
        var i = 1
        var prevPt = p[0]
        while (i < p.size && out.size < n) {
            val cur = p[i]
            val seg = kotlin.math.hypot(cur.x - prevPt.x, cur.y - prevPt.y)
            if (acc + seg >= step && seg > 0f) {
                val t = (step - acc) / seg
                val q = android.graphics.PointF(prevPt.x + t * (cur.x - prevPt.x), prevPt.y + t * (cur.y - prevPt.y))
                out += q; prevPt = q; acc = 0f
            } else { acc += seg; prevPt = cur; i++ }
        }
        while (out.size < n) out += p.last()
        return out
    }

    /** Up to [limit] completions/corrections for the word being typed. */
    fun suggest(typed: String, limit: Int = 3, prev: String? = null, touches: List<Map<Char, Float>?>? = null): List<Suggestion> {
        if (!loaded || typed.isEmpty()) return emptyList()
        val lower = typed.lowercase()
        val out = LinkedHashMap<String, Suggestion>()
        val taps = touches?.takeIf { it.size == lower.length }

        // Prefix completions.
        val arr = synchronized(this) { sorted }
        val best = ArrayList<Pair<String, Double>>()
        fun add(w: String) {
            val lengthPenalty = (w.length - lower.length) * 0.35
            best += w to (score(w) - lengthPenalty + contextBoost(prev, w) + if (w == lower) 6.0 else 0.0)
        }
        val top = if (lower.length <= 2) topByPrefix[lower] else null
        if (top != null) {
            // Short start of a word: the most common words, plus the user's own and the likely next words.
            val seen = HashSet<String>(top.size * 2)
            for (w in top) if (seen.add(w)) add(w)
            for (w in learned.keys) if (w.startsWith(lower) && seen.add(w)) add(w)
            if (prev != null) {
                val p = prev.lowercase()
                next[p]?.forEach { w -> if (w.startsWith(lower) && seen.add(w)) add(w) }
                userPairs[p]?.keys?.forEach { w -> if (w.startsWith(lower) && seen.add(w)) add(w) }
            }
            if (lower in freq && seen.add(lower)) add(lower)
        } else {
            var lo = lowerBound(arr, lower)
            var scanned = 0
            while (lo < arr.size && arr[lo].startsWith(lower) && scanned < 4000) { add(arr[lo]); lo++; scanned++ }
        }
        // Touch-aware completions: the finger landed near another key (for example between "o" and "i").
        if (taps != null) {
            for (i in lower.indices) {
                val near = taps[i]?.filter { (c, d) -> c != lower[i] && d < 0.9f } ?: continue
                for ((c, d) in near) {
                    val variant = lower.substring(0, i) + c + lower.substring(i + 1)
                    var j = lowerBound(arr, variant); var n = 0
                    while (j < arr.size && arr[j].startsWith(variant) && n < 300) {
                        val w = arr[j]
                        best += w to (score(w) - (w.length - lower.length) * 0.35 + contextBoost(prev, w) - 3.0 - d * 4 + if (w == variant) 6.0 else 0.0)
                        j++; n++
                    }
                }
            }
        }
        best.sortByDescending { it.second }

        // Corrections at edit distance 1 (weighted by keyboard proximity).
        val corrections = ArrayList<Pair<String, Double>>()
        if (lower.length >= 2) {
            for ((cand, cost) in edits1(lower, taps)) {
                if (cand == lower) continue
                if (freq.containsKey(cand) || learned.containsKey(cand)) {
                    corrections += cand to (score(cand) - 2 * cost + contextBoost(prev, cand))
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
            val topPrefix = best.firstOrNull { it.first.startsWith(lower) }?.second ?: 0.0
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
        val w = word.lowercase()
        if (learned.remove(w) != null) learnedDirty = true
        userPairs.remove(w); userPairs.values.forEach { it.remove(w) }
        if (loaded && !freq.containsKey(w)) synchronized(this) { sorted = sorted.filter { it != w }.toTypedArray() }
        saveIfNeeded()
    }

    /** Words the user typed or added (personal dictionary), most used first. */
    fun learnedWords(): List<String> = learned.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }

    /** Adds a word to the personal dictionary so it is suggested and never autocorrected. */
    fun addWord(word: String): Boolean {
        val w = word.trim().lowercase()
        if (w.length < 2 || w.length > 30 || w.any { !it.isLetter() && it != '\'' }) return false
        repeat(4) { learn(w) }
        saveIfNeeded()
        return true
    }

    /** Writes learned words now (used before a backup). */
    fun saveNow() {
        val snapshot = HashMap(learned)
        val pairs = userPairs.flatMap { (a, m) -> m.map { (b, c) -> Triple(a, b, c) } }.sortedByDescending { it.third }.take(5000)
        runCatching {
            learnedFile.writeText(snapshot.entries.joinToString("\n") { "${it.key}\t${it.value}" })
            pairsFile.writeText(pairs.joinToString("\n") { "${it.first}\t${it.second}\t${it.third}" })
        }
        learnedDirty = false
    }

    /** Reloads everything from disk (after a restore). */
    fun reload() {
        learned.clear(); userPairs.clear(); learnedDirty = false
        loaded = false; freq.clear(); next = emptyMap(); topByPrefix = emptyMap(); loadAsync()
    }

    fun saveIfNeeded() {
        if (!learnedDirty) return
        learnedDirty = false
        val snapshot = HashMap(learned)
        val pairs = userPairs.flatMap { (a, m) -> m.map { (b, c) -> Triple(a, b, c) } }.sortedByDescending { it.third }.take(5000)
        io.execute {
            runCatching {
                learnedFile.writeText(snapshot.entries.joinToString("\n") { "${it.key}\t${it.value}" })
                pairsFile.writeText(pairs.joinToString("\n") { "${it.first}\t${it.second}\t${it.third}" })
            }
        }
    }

    fun clearLearned() {
        learned.clear(); userPairs.clear(); learnedDirty = false
        io.execute { runCatching { pairsFile.delete() } }
        io.execute { runCatching { learnedFile.delete() } }
        loaded = false; freq.clear(); loadAsync()
    }

    private fun lowerBound(arr: Array<String>, key: String): Int {
        var lo = 0; var hi = arr.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (arr[mid] < key) lo = mid + 1 else hi = mid }
        return lo
    }

    private fun edits1(w: String, taps: List<Map<Char, Float>?>? = null): List<Pair<String, Double>> {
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
                res += (w.substring(0, i) + l + w.substring(i + 1)) to substitutionCost(w[i], l, taps?.getOrNull(i))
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
        private const val PREFIX_TOP = 160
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
