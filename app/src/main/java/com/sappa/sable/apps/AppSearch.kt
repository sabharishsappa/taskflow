package com.sappa.sable.apps

import com.sappa.sable.model.AppEntry
import java.text.Normalizer
import java.util.Locale

/** An app name prepared once for matching: lower case, without accents, split into words. */
class SearchText private constructor(private val variants: List<Variant>) {

    private class Variant(val text: String) {
        val wordStarts: List<Int> = text.indices.filter { i ->
            text[i].isLetterOrDigit() && (i == 0 || !text[i - 1].isLetterOrDigit())
        }
        val initials: String = wordStarts.map { text[it] }.joinToString("")
        val compact: String = text.filter { it.isLetterOrDigit() }
    }

    /** Lower is better. Null means no match. [query] must already be [normalise]d. */
    fun rank(query: String): Int? = variants.mapNotNull { rank(it, query) }.minOrNull()

    private fun rank(variant: Variant, query: String): Int? = when {
        variant.text == query -> 0
        variant.text.startsWith(query) -> 1
        variant.wordStarts.any { variant.text.startsWith(query, it) } -> 2
        query.length >= 2 && variant.initials.startsWith(query) -> 3
        query in variant.text -> 4
        // "youtube" finds "You Tube", and "you tube" finds "YouTube".
        query.filter { it.isLetterOrDigit() }.let { it.isNotEmpty() && it in variant.compact } -> 5
        else -> null
    }

    override fun equals(other: Any?) =
        other is SearchText && variants.map { it.text } == other.variants.map { it.text }

    override fun hashCode() = variants.map { it.text }.hashCode()

    companion object {
        private val SPACES = Regex("\\s+")
        private val MARKS = Regex("[\\u0300-\\u036f]")

        /** A renamed app can still be found by its original name. */
        fun of(label: String, originalLabel: String = label) =
            SearchText(listOf(label, originalLabel).map(::normalise).distinct().map(::Variant))

        fun normalise(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(MARKS, "")
                .lowercase(Locale.ROOT)
                .trim()
                .replace(SPACES, " ")
    }
}

object AppSearch {
    /** Matches in [apps], best first. Apps that match equally well keep their order. */
    fun filter(apps: List<AppEntry>, query: String): List<AppEntry> {
        val wanted = SearchText.normalise(query)
        if (wanted.isEmpty()) return apps
        return apps.mapNotNull { app -> app.search.rank(wanted)?.let { app to it } }
            .sortedBy { it.second }
            .map { it.first }
    }
}
