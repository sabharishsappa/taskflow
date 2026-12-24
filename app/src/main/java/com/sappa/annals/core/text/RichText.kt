package com.sappa.annals.core.text

/**
 * Annals stores rich descriptions as a small, durable Markdown subset so entries stay readable
 * in any export, decades from now:
 *   # Heading, ## Subheading, **bold**, _italic_, ~~strike~~, `code`, - bullet, 1. numbered,
 *   - [ ] / - [x] checklist, > quote
 */
object RichText {
    sealed interface Block {
        data class Heading(val level: Int, val spans: List<Span>) : Block
        data class Paragraph(val spans: List<Span>) : Block
        data class Bullet(val spans: List<Span>) : Block
        data class Numbered(val number: Int, val spans: List<Span>) : Block
        data class Check(val checked: Boolean, val spans: List<Span>) : Block
        data class Quote(val spans: List<Span>) : Block
        data object Blank : Block
    }

    data class Span(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val strike: Boolean = false,
        val code: Boolean = false,
    )

    private val numbered = Regex("^(\\d{1,3})[.)]\\s+(.*)$")

    fun parse(markdown: String): List<Block> = markdown.replace("\r\n", "\n").split('\n').map { line ->
        val t = line.trimEnd()
        when {
            t.isBlank() -> Block.Blank
            t.startsWith("### ") -> Block.Heading(3, inline(t.removePrefix("### ")))
            t.startsWith("## ") -> Block.Heading(2, inline(t.removePrefix("## ")))
            t.startsWith("# ") -> Block.Heading(1, inline(t.removePrefix("# ")))
            t.startsWith("- [ ] ") -> Block.Check(false, inline(t.substring(6)))
            t.startsWith("- [x] ", ignoreCase = true) -> Block.Check(true, inline(t.substring(6)))
            t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ") -> Block.Bullet(inline(t.substring(2)))
            t.startsWith("> ") -> Block.Quote(inline(t.substring(2)))
            numbered.matches(t) -> {
                val m = numbered.find(t)!!
                Block.Numbered(m.groupValues[1].toInt(), inline(m.groupValues[2]))
            }
            else -> Block.Paragraph(inline(t))
        }
    }

    /** Parses inline markers. Unclosed markers are kept as literal text. */
    fun inline(s: String): List<Span> {
        val out = ArrayList<Span>()
        val sb = StringBuilder()
        var bold = false; var italic = false; var strike = false; var code = false
        fun flush() {
            if (sb.isNotEmpty()) { out += Span(sb.toString(), bold, italic, strike, code); sb.clear() }
        }
        fun hasClosing(marker: String, from: Int) = s.indexOf(marker, from) >= 0
        var i = 0
        while (i < s.length) {
            when {
                s.startsWith("`", i) && (code || hasClosing("`", i + 1)) -> { flush(); code = !code; i += 1 }
                code -> { sb.append(s[i]); i++ }
                s.startsWith("**", i) && (bold || hasClosing("**", i + 2)) -> { flush(); bold = !bold; i += 2 }
                s.startsWith("~~", i) && (strike || hasClosing("~~", i + 2)) -> { flush(); strike = !strike; i += 2 }
                s[i] == '_' && (italic || hasClosing("_", i + 1)) &&
                    (italic || i == 0 || !s[i - 1].isLetterOrDigit()) -> { flush(); italic = !italic; i += 1 }
                else -> { sb.append(s[i]); i++ }
            }
        }
        flush()
        return out
    }

    /** Plain text with formatting markers removed; used for search indexing, snippets and CSV. */
    fun toPlain(markdown: String): String = parse(markdown).joinToString("\n") { b ->
        when (b) {
            is Block.Heading -> b.spans.joinToString("") { it.text }
            is Block.Paragraph -> b.spans.joinToString("") { it.text }
            is Block.Bullet -> "• " + b.spans.joinToString("") { it.text }
            is Block.Numbered -> "${b.number}. " + b.spans.joinToString("") { it.text }
            is Block.Check -> (if (b.checked) "☑ " else "☐ ") + b.spans.joinToString("") { it.text }
            is Block.Quote -> b.spans.joinToString("") { it.text }
            Block.Blank -> ""
        }
    }.trim()

    /** Toggles a checklist item on the given (0-based) line. */
    fun toggleCheck(markdown: String, lineIndex: Int): String {
        val lines = markdown.split('\n').toMutableList()
        if (lineIndex !in lines.indices) return markdown
        val l = lines[lineIndex]
        lines[lineIndex] = when {
            l.startsWith("- [ ] ") -> "- [x] " + l.substring(6)
            l.startsWith("- [x] ", true) -> "- [ ] " + l.substring(6)
            else -> l
        }
        return lines.joinToString("\n")
    }

    data class Edit(val text: String, val selStart: Int, val selEnd: Int)

    private val listPrefix = Regex("^(- \\[[ xX]\\] |[-*•] |(\\d{1,3})([.)]) |> )")

    /**
     * Keeps lists going like a notes app: when Enter was just pressed ([new] is [old] plus one "\n"
     * ending at [cursor]) on a list line, the next line gets the same marker (numbers count up,
     * checklist items start unticked). Enter on an empty list line ends the list instead.
     */
    fun continueList(old: String, new: String, cursor: Int): Edit? {
        if (new.length != old.length + 1 || cursor < 1 || cursor > new.length || new[cursor - 1] != '\n') return null
        if (new.removeRange(cursor - 1, cursor) != old) return null
        val lineStart = new.lastIndexOf('\n', cursor - 2).let { if (it < 0) 0 else it + 1 }
        val line = new.substring(lineStart, cursor - 1)
        val m = listPrefix.find(line) ?: return null
        val prefix = m.value
        if (line.length == prefix.length) {
            // Empty item: remove the marker and the new line, ending the list.
            val text = new.substring(0, lineStart) + new.substring(cursor)
            return Edit(text, lineStart, lineStart)
        }
        val next = when {
            prefix.startsWith("- [") -> "- [ ] "
            m.groups[2] != null -> "${m.groupValues[2].toInt() + 1}${m.groupValues[3]} "
            else -> prefix
        }
        val text = new.substring(0, cursor) + next + new.substring(cursor)
        return Edit(text, cursor + next.length, cursor + next.length)
    }

    /** Wraps the selection with an inline marker, or inserts an empty pair at the cursor. */
    fun wrap(text: String, selStart: Int, selEnd: Int, marker: String): Edit {
        val a = minOf(selStart, selEnd).coerceIn(0, text.length)
        val b = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val selected = text.substring(a, b)
        // Unwrap if already wrapped
        if (a >= marker.length && b + marker.length <= text.length &&
            text.substring(a - marker.length, a) == marker && text.substring(b, b + marker.length) == marker
        ) {
            val t = text.substring(0, a - marker.length) + selected + text.substring(b + marker.length)
            return Edit(t, a - marker.length, b - marker.length)
        }
        val t = text.substring(0, a) + marker + selected + marker + text.substring(b)
        return Edit(t, a + marker.length, b + marker.length)
    }

    /** Toggles a line prefix (heading, bullet, checklist, quote) on every line in the selection. */
    fun toggleLinePrefix(text: String, selStart: Int, selEnd: Int, prefix: String): Edit {
        val a = minOf(selStart, selEnd).coerceIn(0, text.length)
        val b = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (a - 1).coerceAtLeast(0)).let { if (a == 0 || it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', b).let { if (it < 0) text.length else it }
        val block = text.substring(lineStart, lineEnd)
        val knownPrefixes = listOf("### ", "## ", "# ", "- [ ] ", "- [x] ", "- ", "> ", "1. ")
        val lines = block.split('\n')
        val allHave = lines.all { it.startsWith(prefix) }
        val newLines = lines.map { line ->
            val stripped = knownPrefixes.firstOrNull { line.startsWith(it) }?.let { line.removePrefix(it) } ?: line
            if (allHave) stripped else prefix + stripped
        }
        val newBlock = newLines.joinToString("\n")
        val t = text.substring(0, lineStart) + newBlock + text.substring(lineEnd)
        val delta = newBlock.length - block.length
        return Edit(t, (a + if (allHave) -minOf(prefix.length, a - lineStart) else prefix.length).coerceIn(0, t.length), (b + delta).coerceIn(0, t.length))
    }

    /** Builds a short snippet centred on the first match of any of [terms]. */
    fun snippet(plain: String, terms: List<String>, max: Int = 160): String {
        val flat = plain.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (flat.length <= max) return flat
        val idx = terms.asSequence().map { flat.indexOf(it, ignoreCase = true) }.filter { it >= 0 }.minOrNull() ?: 0
        val start = (idx - max / 3).coerceAtLeast(0)
        val end = (start + max).coerceAtMost(flat.length)
        return (if (start > 0) "…" else "") + flat.substring(start, end).trim() + (if (end < flat.length) "…" else "")
    }

    /** Ranges (start, endExclusive) of every case-insensitive occurrence of the terms. */
    fun matchRanges(text: String, terms: List<String>): List<IntRange> {
        val ranges = ArrayList<IntRange>()
        for (term in terms.filter { it.isNotBlank() }) {
            var i = text.indexOf(term, ignoreCase = true)
            while (i >= 0) {
                ranges += i until (i + term.length)
                i = text.indexOf(term, i + term.length, ignoreCase = true)
            }
        }
        return ranges.sortedBy { it.first }
    }
}
