package com.sappa.annals.core.text

import java.util.concurrent.atomic.AtomicLong

/**
 * The note editor's model: a note is a list of lines, each with a kind (plain text, checkbox,
 * bullet, numbered, heading, quote). The editor shows one text field per line with a real
 * checkbox or marker beside it, so no Markdown markers are ever typed or seen. The note is still
 * stored as the same Markdown subset [RichText] reads, so the web page and backups are unchanged.
 */
object NoteLines {
    enum class Kind { TEXT, CHECK, BULLET, NUMBER, HEADING, QUOTE }

    data class Line(val id: Long, val kind: Kind, val text: String, val checked: Boolean = false, val level: Int = 2) {
        val isList get() = kind == Kind.CHECK || kind == Kind.BULLET || kind == Kind.NUMBER || kind == Kind.QUOTE
    }

    /** The lines after an edit, and where the cursor goes: line [focus] at offset [cursor]. */
    data class Result(val lines: List<Line>, val focus: Int, val cursor: Int)

    private val ids = AtomicLong(1)
    fun newId(): Long = ids.getAndIncrement()

    private val numbered = Regex("^\\d{1,3}[.)] ")
    private val heading = Regex("^(#{1,3}) ")

    fun parseLine(raw: String): Line {
        val s = raw.trimEnd('\r')
        heading.find(s)?.let { return Line(newId(), Kind.HEADING, s.substring(it.value.length), level = it.groupValues[1].length) }
        if (s.startsWith("- [ ] ")) return Line(newId(), Kind.CHECK, s.substring(6))
        if (s.startsWith("- [x] ", ignoreCase = true)) return Line(newId(), Kind.CHECK, s.substring(6), checked = true)
        if (s == "- [ ]") return Line(newId(), Kind.CHECK, "")
        if (s.equals("- [x]", ignoreCase = true)) return Line(newId(), Kind.CHECK, "", checked = true)
        if (s.startsWith("- ") || s.startsWith("* ") || s.startsWith("• ")) return Line(newId(), Kind.BULLET, s.substring(2))
        if (s.startsWith("> ")) return Line(newId(), Kind.QUOTE, s.substring(2))
        numbered.find(s)?.let { return Line(newId(), Kind.NUMBER, s.substring(it.value.length)) }
        return Line(newId(), Kind.TEXT, s)
    }

    fun parse(markdown: String): List<Line> = markdown.replace("\r\n", "\n").split('\n').map(::parseLine)

    /** The number shown beside numbered line [index]: numbering restarts after any other kind of line. */
    fun numberOf(lines: List<Line>, index: Int): Int {
        var n = 0
        var i = index
        while (i >= 0 && lines[i].kind == Kind.NUMBER) { n++; i-- }
        return n
    }

    fun serialize(lines: List<Line>): String = lines.mapIndexed { i, l ->
        when (l.kind) {
            Kind.TEXT -> l.text
            Kind.CHECK -> (if (l.checked) "- [x] " else "- [ ] ") + l.text
            Kind.BULLET -> "- " + l.text
            Kind.NUMBER -> "${numberOf(lines, i)}. " + l.text
            Kind.HEADING -> "#".repeat(l.level.coerceIn(1, 3)) + " " + l.text
            Kind.QUOTE -> "> " + l.text
        }
    }.joinToString("\n").trimEnd('\n', ' ')

    /**
     * Line [index] now reads [newText] with the cursor at [cursor]. A typed or pasted line break
     * splits the line: the new line continues the list (checkboxes start unticked). Enter on an
     * empty list item ends the list instead. Pasted Markdown lines keep their own kind.
     */
    fun edit(lines: List<Line>, index: Int, newText: String, cursor: Int): Result {
        val cur = lines[index]
        if ('\n' !in newText) return Result(lines.replaceAt(index, cur.copy(text = newText)), index, cursor.coerceIn(0, newText.length))
        val parts = newText.replace("\r\n", "\n").split('\n')
        val after = newText.substring(cursor.coerceIn(0, newText.length)).substringAfterLast('\n')
        if (parts.size == 2 && cur.isList && parts[0].isEmpty() && parts[1].isEmpty())
            return Result(lines.replaceAt(index, cur.copy(kind = Kind.TEXT, checked = false)), index, 0)
        val first = cur.copy(text = parts[0])
        val added = parts.drop(1).map { p ->
            val parsed = parseLine(p)
            when {
                parsed.kind != Kind.TEXT -> parsed
                cur.isList -> Line(newId(), cur.kind, p)
                else -> parsed
            }
        }
        val out = lines.toMutableList()
        out[index] = first
        out.addAll(index + 1, added)
        val last = added.last()
        return Result(out, index + added.size, (last.text.length - after.length).coerceIn(0, last.text.length))
    }

    /** Backspace at the very start of line [index]: a list item becomes plain text, plain text joins the line above. */
    fun backspaceAtStart(lines: List<Line>, index: Int): Result? {
        val cur = lines[index]
        if (cur.kind != Kind.TEXT) return Result(lines.replaceAt(index, cur.copy(kind = Kind.TEXT, checked = false)), index, 0)
        if (index == 0) return null
        val prev = lines[index - 1]
        val out = lines.toMutableList()
        out[index - 1] = prev.copy(text = prev.text + cur.text)
        out.removeAt(index)
        return Result(out, index - 1, prev.text.length)
    }

    /** Toolbar: turns line [index] into [kind], or back to plain text if it already is one. */
    fun toggleKind(lines: List<Line>, index: Int, kind: Kind): List<Line> {
        val cur = lines[index]
        val next = if (cur.kind == kind) cur.copy(kind = Kind.TEXT, checked = false) else cur.copy(kind = kind, checked = false, level = 2)
        return lines.replaceAt(index, next)
    }

    fun toggleChecked(lines: List<Line>, index: Int): List<Line> =
        lines.replaceAt(index, lines[index].let { it.copy(checked = !it.checked) })

    fun remove(lines: List<Line>, index: Int): List<Line> =
        if (lines.size <= 1) listOf(Line(newId(), Kind.TEXT, "")) else lines.toMutableList().apply { removeAt(index) }

    fun removeTicked(lines: List<Line>): List<Line> =
        lines.filterNot { it.kind == Kind.CHECK && it.checked }.ifEmpty { listOf(Line(newId(), Kind.TEXT, "")) }

    /** Ticked items listed after the unticked ones, like a checklist app; other lines keep their place. */
    fun tickedLast(lines: List<Line>): List<Line> {
        val checks = lines.filter { it.kind == Kind.CHECK }
        if (checks.isEmpty()) return lines
        val ordered = checks.filter { !it.checked } + checks.filter { it.checked }
        var k = 0
        return lines.map { if (it.kind == Kind.CHECK) ordered[k++] else it }
    }

    private fun <T> List<T>.replaceAt(i: Int, v: T): List<T> = toMutableList().also { it[i] = v }
}
