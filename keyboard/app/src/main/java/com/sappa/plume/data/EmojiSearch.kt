package com.sappa.plume.data

import android.content.Context

/**
 * Emoji keywords (from Unicode CLDR annotations, assets/emoji_en.txt). Used for emoji search in the
 * emoji panel and for an emoji suggestion while typing a word like "love" or "pizza".
 * Loaded on first use only, about 60 KB.
 */
object EmojiSearch {
    private class Entry(val emoji: String, val words: List<String>)

    @Volatile private var entries: List<Entry>? = null

    private fun load(context: Context): List<Entry> = entries ?: synchronized(this) {
        entries ?: runCatching {
            context.assets.open("emoji_en.txt").bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val tab = line.indexOf('\t')
                    if (tab <= 0) null else Entry(line.substring(0, tab), line.substring(tab + 1).split(' '))
                }.toList()
            }
        }.getOrDefault(emptyList()).also { entries = it }
    }

    /** Emojis whose keywords start with every word of [query], best matches first. */
    fun search(context: Context, query: String, limit: Int = 40): List<String> {
        val terms = query.lowercase().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        val scored = ArrayList<Pair<String, Int>>()
        load(context).forEachIndexed { i, e ->
            var score = 0
            for (t in terms) {
                val idx = e.words.indexOfFirst { it.startsWith(t) }
                if (idx < 0) { score = -1; break }
                score += (if (e.words[idx] == t) 100 else 40) - idx.coerceAtMost(30) * 2
            }
            if (score > 0) scored += e.emoji to score * 2000 - i
        }
        return scored.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /** One emoji for a whole word just typed (exact keyword match only), or null. */
    fun forWord(context: Context, word: String): String? {
        val w = word.lowercase()
        if (w.length < 3 || w in common) return null
        val list = load(context)
        return list.firstOrNull { it.words.firstOrNull() == w }?.emoji
            ?: list.firstOrNull { e -> e.words.take(4).contains(w) }?.emoji
    }

    /** Everyday words that should never pull up an emoji. */
    private val common = setOf("the", "and", "you", "for", "are", "with", "not", "but", "all", "can", "had", "her", "was",
        "one", "our", "out", "has", "him", "his", "how", "man", "new", "now", "old", "see", "two", "way", "who", "did",
        "its", "let", "put", "say", "she", "too", "use", "button", "mark", "sign", "symbol", "face", "hand", "person",
        "left", "right", "up", "down", "on", "off", "this", "that", "with", "from", "they", "will", "would", "there",
        "their", "what", "about", "which", "when", "make", "like", "time", "just", "know", "take", "into", "year",
        "your", "some", "could", "them", "than", "then", "look", "only", "come", "over", "also", "back", "after",
        "work", "first", "well", "even", "want", "because", "any", "these", "give", "day", "most", "small", "large")
}
