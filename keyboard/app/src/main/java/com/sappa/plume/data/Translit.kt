package com.sappa.plume.data

/**
 * Phonetic transliteration from Latin letters to Hindi (Devanagari) or Telugu script, the way people
 * type Hinglish / Tenglish: "namaste" -> नमस्ते, "ela unnaru" -> ఎలా ఉన్నారు.
 *
 * Each Latin sound can mean more than one letter (t: त or ट, a: अ or आ, n: न or ण …). All likely
 * spellings are generated and ranked with the language's word list, so real words win; when no
 * spelling is a known word the plain phonetic rendering is used.
 *
 * Pure Kotlin (no Android types) so it can be tested on a computer.
 */
class Translit(val script: Script, words: Sequence<String>) {

    enum class Script(val base: Int, val id: String) { HINDI(0x0900, "hi"), TELUGU(0x0C00, "te") }

    private val freq = HashMap<String, Int>(30_000)
    private val sorted: Array<String>

    init {
        val list = ArrayList<String>(30_000)
        for (line in words) {
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val w = line.substring(0, tab)
            freq[w] = line.substring(tab + 1).trim().toIntOrNull() ?: 20
            list += w
        }
        list.sort()
        sorted = list.toTypedArray()
    }

    val size get() = freq.size

    // ---- units ---------------------------------------------------------------------------------

    /** A consonant (possibly a cluster such as क्ष), a vowel, or a sign (ं ः). */
    private sealed class U {
        class C(val text: String) : U()
        class V(val ind: String, val matra: String) : U()  // matra "" = inherent a
        class Sign(val text: String) : U()
        object Skip : U()
    }

    private val b = script.base
    private val te = script == Script.TELUGU
    private fun ch(off: Int) = (b + off).toChar().toString()
    private val virama = ch(0x4D)
    private val anusvara = ch(0x02)
    private val visarga = ch(0x03)
    private fun c(off: Int) = U.C(ch(off))
    private fun c2(a: Int, z: Int) = U.C(ch(a) + virama + ch(z))
    private fun v(ind: Int, matra: Int?) = U.V(ch(ind), matra?.let { ch(it) } ?: "")
    private fun nukta(off: Int) = if (te) c(off) else U.C(ch(off) + "़")

    private val A = v(0x05, null); private val AA = v(0x06, 0x3E)
    private val I = v(0x07, 0x3F); private val II = v(0x08, 0x40)
    private val UU_ = v(0x0A, 0x42); private val U_ = v(0x09, 0x41)
    private val E_SHORT = v(0x0E, 0x46); private val E_LONG = v(0x0F, 0x47)
    private val O_SHORT = v(0x12, 0x4A); private val O_LONG = v(0x13, 0x4B)
    private val E = if (te) E_SHORT else E_LONG
    private val O = if (te) O_SHORT else O_LONG
    private val AI = v(0x10, 0x48); private val AU = v(0x14, 0x4C)
    private val RI = v(0x0B, 0x43)

    private val K = c(0x15); private val KH = c(0x16); private val G = c(0x17); private val GH = c(0x18)
    private val CH = c(0x1A); private val CHH = c(0x1B); private val J = c(0x1C); private val JH = c(0x1D)
    private val TT = c(0x1F); private val TTH = c(0x20); private val DD = c(0x21); private val DDH = c(0x22); private val NN = c(0x23)
    private val T = c(0x24); private val TH = c(0x25); private val D = c(0x26); private val DH = c(0x27); private val N = c(0x28)
    private val P = c(0x2A); private val PH = c(0x2B); private val B = c(0x2C); private val BH = c(0x2D); private val M = c(0x2E)
    private val Y = c(0x2F); private val R = c(0x30); private val L = c(0x32); private val LL = c(0x33)
    private val V = c(0x35); private val SH = c(0x36); private val SSH = c(0x37); private val S = c(0x38); private val H = c(0x39)
    private val KSH = c2(0x15, 0x37); private val GY = c2(0x1C, 0x1E)

    /** Latin sound -> spellings, most likely first. */
    private val table: Map<String, List<U>> by lazy {
        val m = HashMap<String, List<U>>()
        fun put(k: String, vararg u: U) { m[k] = u.toList() }
        put("a", A, AA); put("aa", AA); put("A", AA)
        put("i", I, II); put("ii", II); put("ee", II, if (te) E_LONG else II); put("I", II)
        put("u", U_, UU_); put("uu", UU_); put("oo", UU_, if (te) O_LONG else UU_); put("U", UU_)
        if (te) { put("e", E_SHORT, E_LONG); put("E", E_LONG); put("o", O_SHORT, O_LONG); put("O", O_LONG) }
        else { put("e", E_LONG); put("E", E_LONG); put("o", O_LONG); put("O", O_LONG) }
        put("ai", AI); put("ei", AI); put("au", AU); put("ou", AU); put("R", RI)
        put("k", K); put("kh", KH); put("g", G); put("gh", GH)
        put("c", CH, K); put("ch", CH, CHH); put("chh", CHH); put("j", J); put("jh", JH)
        put("t", T, TT); put("th", TH, TTH, T); put("T", TT); put("Th", TTH)
        if (te) { put("d", D, DD); put("D", DD); put("dh", DH, DDH); put("Dh", DDH) }
        else { put("d", D, DD, nukta(0x21)); put("D", DD, nukta(0x21)); put("dh", DH, DDH, nukta(0x22)); put("Dh", DDH, nukta(0x22)) }
        put("n", N, NN); put("N", NN)
        put("p", P); put("ph", PH); put("f", nukta(0x2B), PH); put("b", B); put("bh", BH); put("m", M)
        put("y", Y); if (te) put("r", R) else put("r", R, nukta(0x21)); put("l", L, LL); put("L", LL); put("v", V); put("w", V)
        put("s", S, SH); put("sh", SH, SSH); put("Sh", SSH); put("h", H)
        put("x", KSH); put("ksh", KSH); put("gy", GY, c2(0x17, 0x2F)); put("q", nukta(0x15), K); put("z", nukta(0x1C), J)
        put("M", U.Sign(anusvara)); put("H", U.Sign(visarga))
        m
    }
    private val maxKey = 3

    private fun tokenize(latin: String): List<String>? {
        val out = ArrayList<String>()
        var i = 0
        while (i < latin.length) {
            var found: String? = null
            for (len in minOf(maxKey, latin.length - i) downTo 1) {
                val s = latin.substring(i, i + len)
                if (table.containsKey(s)) { found = s; break }
                val lower = s.lowercase()
                if (s != lower && table.containsKey(lower)) { found = lower; break }
            }
            if (found == null) return null
            out += found; i += found.length
        }
        return out
    }

    // ---- rendering -----------------------------------------------------------------------------

    private fun render(units: List<U>): String {
        val sb = StringBuilder()
        for ((i, u) in units.withIndex()) {
            val prev = units.getOrNull(i - 1)
            val next = units.getOrNull(i + 1)
            when (u) {
                is U.C -> {
                    sb.append(u.text)
                    when (next) {
                        is U.C -> sb.append(virama)
                        null, is U.Sign -> if (te && next == null) sb.append(virama)
                        else -> Unit
                    }
                }
                is U.V -> sb.append(if (prev is U.C) u.matra else u.ind)
                is U.Sign -> sb.append(u.text)
                U.Skip -> Unit
            }
        }
        return sb.toString()
    }

    /** Candidate spellings for one Latin word, best first (at most [limit]). */
    fun convert(latin: String, limit: Int = 4): List<String> {
        if (latin.isEmpty()) return emptyList()
        val tokens = tokenize(latin) ?: return emptyList()
        val isC = tokens.map { table.getValue(it).first() is U.C }
        val perToken: List<List<U>> = tokens.mapIndexed { i, t ->
            val base = table.getValue(t)
            val nextIsConsonant = tokens.getOrNull(i + 1)?.let { table.getValue(it).first() is U.C } == true
            // n / m before another consonant is often written as the nasal sign: हिंदी, అందరు.
            if ((t == "n" || t == "m") && nextIsConsonant && tokens[i + 1] != t && tokens[i + 1] !in setOf("y", "r", "v", "h", "l")) {
                if (te) listOf<U>(U.Sign(anusvara)) + base else base + U.Sign(anusvara)
            } else if (!te && t == "n" && i == tokens.size - 1 && i > 0 && !isC[i - 1]) {
                base + U.Sign(anusvara) // hain -> हैं
            } else base
        }
        // Hindi drops the written "a" between consonants (milte = मिलते, ladka = लड़का): allow it.
        val choices = ArrayList<List<U>>()
        perToken.forEachIndexed { i, opts ->
            choices += opts
            if (!te && isC[i] && i + 1 < tokens.size && isC[i + 1] && i > 0) choices += listOf(U.Skip, A)
        }
        // Enumerate spellings, cheapest first (each non-default choice costs 1), bounded.
        val results = HashMap<String, Int>()
        val pick = IntArray(choices.size)
        var visited = 0
        fun dfs(i: Int, cost: Int) {
            if (visited > 6000) return
            if (i == choices.size) {
                visited++
                val units = choices.indices.map { choices[it][pick[it]] }.filter { it !is U.Skip }
                val w = render(units)
                if (results[w]?.let { it <= cost } != true) results[w] = cost
                return
            }
            for (k in choices[i].indices) {
                val nc = cost + if (k == 0) 0 else 1
                if (nc > 4) continue
                pick[i] = k; dfs(i + 1, nc)
            }
        }
        dfs(0, 0)
        val default = results.minByOrNull { it.value }?.key ?: return emptyList()
        fun score(w: String, cost: Int): Double {
            val f = freq[w]
            return if (f != null) 100.0 + f - cost * 4.0 else -cost * 10.0 - (if (w == default) 0.0 else 1.0)
        }
        return results.entries.sortedByDescending { score(it.key, it.value) }.map { it.key }.take(limit)
    }

    fun isWord(w: String) = freq.containsKey(w)

    /** Known words starting with [prefix] (completions), most frequent first. */
    fun complete(prefix: String, limit: Int = 2): List<String> {
        val p = prefix.removeSuffix(virama)
        if (p.length < 2) return emptyList()
        var lo = 0; var hi = sorted.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (sorted[mid] < p) lo = mid + 1 else hi = mid }
        val out = ArrayList<String>()
        var i = lo; var n = 0
        while (i < sorted.size && sorted[i].startsWith(p) && n < 3000) { if (sorted[i] != prefix) out += sorted[i]; i++; n++ }
        return out.sortedByDescending { freq[it] ?: 0 }.take(limit)
    }
}
