package com.sappa.plume.agent.core

/**
 * Splits a wake phrase into the word pieces the wake detector knows. [pieces] are its pieces with
 * their scores; the split with the highest total is the one the detector was trained on.
 */
class WakeWords(private val pieces: Map<String, Float>) {

    /** The detector's keyword line, or null when the phrase has letters it doesn't know. */
    fun line(phrase: String): String? {
        val words = Text.norm(phrase).uppercase().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty() || words.any { w -> w.any { it !in 'A'..'Z' } }) return null
        val out = words.flatMap { encode("▁$it") }
        return if (out.all { it in pieces }) out.joinToString(" ") + " @WAKE" else null
    }

    /** The split with the best total score. */
    private fun encode(word: String): List<String> {
        val best = FloatArray(word.length + 1) { Float.NEGATIVE_INFINITY }
        val from = IntArray(word.length + 1)
        best[0] = 0f
        for (end in 1..word.length) for (start in 0 until end) {
            val s = pieces[word.substring(start, end)] ?: continue
            if (best[start] + s > best[end]) { best[end] = best[start] + s; from[end] = start }
        }
        if (best[word.length] == Float.NEGATIVE_INFINITY) return listOf(word)
        val out = ArrayDeque<String>()
        var end = word.length
        while (end > 0) { out.addFirst(word.substring(from[end], end)); end = from[end] }
        return out
    }

    companion object {
        /** Short phrases fire by accident. Returns what is wrong, or null when the phrase is usable. */
        fun problem(phrase: String): String? {
            val n = Text.norm(phrase)
            val words = n.split(' ').filter { it.isNotEmpty() }
            return when {
                n.any { it.isDigit() } -> "Use words, not digits"
                words.size < 2 -> "Use at least two words, such as \"Hey Plume\""
                n.count { it != ' ' } < 6 -> "A longer phrase is safer. Short ones go off by accident"
                words.size > 5 -> "Keep it to five words or fewer"
                else -> null
            }
        }
    }
}
