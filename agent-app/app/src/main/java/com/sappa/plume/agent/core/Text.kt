package com.sappa.plume.agent.core

/** Text helpers for matching what was heard against names on the phone. Plain Kotlin, no Android. */
object Text {
    private val consonants = mapOf(
        'క' to "k", 'ఖ' to "kh", 'గ' to "g", 'ఘ' to "gh", 'ఙ' to "n", 'చ' to "ch", 'ఛ' to "ch", 'జ' to "j", 'ఝ' to "jh", 'ఞ' to "n",
        'ట' to "t", 'ఠ' to "th", 'డ' to "d", 'ఢ' to "dh", 'ణ' to "n", 'త' to "t", 'థ' to "th", 'ద' to "d", 'ధ' to "dh", 'న' to "n",
        'ప' to "p", 'ఫ' to "f", 'బ' to "b", 'భ' to "bh", 'మ' to "m", 'య' to "y", 'ర' to "r", 'ఱ' to "r", 'ల' to "l", 'ళ' to "l",
        'వ' to "v", 'శ' to "sh", 'ష' to "sh", 'స' to "s", 'హ' to "h",
    )
    private val vowelSigns = mapOf(
        'ా' to "a", 'ి' to "i", 'ీ' to "i", 'ు' to "u", 'ూ' to "u", 'ృ' to "ru", 'ె' to "e", 'ే' to "e", 'ై' to "ai", 'ొ' to "o", 'ో' to "o", 'ౌ' to "au",
    )
    private val vowels = mapOf(
        'అ' to "a", 'ఆ' to "a", 'ఇ' to "i", 'ఈ' to "i", 'ఉ' to "u", 'ఊ' to "u", 'ఋ' to "ru", 'ఎ' to "e", 'ఏ' to "e", 'ఐ' to "ai", 'ఒ' to "o", 'ఓ' to "o", 'ఔ' to "au",
    )

    /** Telugu script written in Latin letters ("రవి కి" becomes "ravi ki"). Other characters pass through. */
    fun toLatin(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val cons = consonants[c]
            if (cons != null) {
                out.append(cons)
                val next = s.getOrNull(i + 1)
                when {
                    next == '్' -> i++
                    next != null && next in vowelSigns -> { out.append(vowelSigns[next]); i++ }
                    else -> out.append('a')
                }
            } else when {
                c in vowels -> out.append(vowels[c])
                c == 'ం' -> out.append('m')
                c == 'ః' -> out.append('h')
                c in '౦'..'౯' -> out.append('0' + (c - '౦'))
                c == '\u200c' || c == '\u200d' -> {}
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    /** Lower case Latin letters and digits, single spaces, no punctuation. */
    fun norm(s: String): String {
        val latin = java.text.Normalizer.normalize(toLatin(s), java.text.Normalizer.Form.NFD).lowercase()
        val out = StringBuilder()
        for (c in latin) when {
            c in 'a'..'z' || c in '0'..'9' -> out.append(c)
            c == '\'' || c == '’' || c == '.' || Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> {}
            else -> if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
        }
        return out.toString().trim()
    }

    /** How a word sounds, roughly: consonants only, with letters that are often confused merged. */
    fun sound(s: String): String {
        var t = norm(s).replace(" ", "")
        for ((a, b) in listOf("tch" to "C", "ch" to "C", "ph" to "f", "gh" to "g", "kh" to "k", "bh" to "b", "dh" to "d", "th" to "t",
            "sh" to "s", "jh" to "j", "ck" to "k", "qu" to "kv", "x" to "ks", "ce" to "se", "ci" to "si", "cy" to "sy", "c" to "k", "q" to "k",
            "z" to "s", "w" to "v", "b" to "v")) t = t.replace(a, b)
        val out = StringBuilder()
        for ((i, c) in t.withIndex()) {
            val vowel = c in "aeiou"
            if (vowel && i != 0) continue
            if (c == 'y' && i != 0) continue
            if (c == 'h' && i != 0) continue
            val k = if (vowel) 'a' else c
            if (out.isNotEmpty() && out.last() == k) continue
            out.append(k)
        }
        return out.toString()
    }

    fun editDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    private fun ratio(a: String, b: String): Double {
        val m = maxOf(a.length, b.length)
        return if (m == 0) 0.0 else 1.0 - editDistance(a, b).toDouble() / m
    }

    /** 0 to 1: how alike two names look and sound. Spaces are ignored, so "phone pay" is close to "PhonePe". */
    fun similarity(a: String, b: String): Double {
        val x = norm(a).replace(" ", "")
        val y = norm(b).replace(" ", "")
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        val sx = sound(a)
        val sy = sound(b)
        // Very short sound keys ("Ravi" is "rv") match too much by themselves, so spelling counts more there.
        val soundWeight = if (minOf(sx.length, sy.length) >= 3) 0.5 else 0.35
        return minOf(0.98, soundWeight * ratio(sx, sy) + (1 - soundWeight) * ratio(x, y))
    }

    /** Matches a spoken name against a full name, or against one or two words of it. */
    fun nameScore(spoken: String, name: String): Double {
        val whole = similarity(spoken, name)
        if (whole == 1.0) return 1.0
        val words = norm(name).split(' ').filter { it.isNotEmpty() }
        if (words.size < 2) return whole
        val spokenWords = norm(spoken).split(' ').filter { it.isNotEmpty() }
        var part = 0.0
        for (n in 1..minOf(spokenWords.size + 1, words.size - 1)) {
            for (i in 0..words.size - n) {
                val s = similarity(spoken, words.subList(i, i + n).joinToString(" "))
                // Part of a name is a good match, but the full name beats it. The first word is the likeliest.
                part = maxOf(part, s * if (i == 0) 0.96 else 0.92)
            }
        }
        return maxOf(whole, part)
    }

    data class Match<T>(val item: T, val score: Double)

    fun <T> rank(spoken: String, items: List<T>, min: Double, names: (T) -> List<String>): List<Match<T>> =
        items.map { item -> Match(item, names(item).maxOfOrNull { nameScore(spoken, it) } ?: 0.0) }
            .filter { it.score >= min }
            .sortedByDescending { it.score }
}
