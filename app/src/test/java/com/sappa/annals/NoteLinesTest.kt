package com.sappa.annals

import com.sappa.annals.core.text.NoteLines
import com.sappa.annals.core.text.NoteLines.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteLinesTest {
    private val md = "## Weekend\nBefore Friday\n- [ ] Post office\n- [x] Bank\n1. One\n2. Two\n- Bullet\n> Quote"

    @Test fun roundTripsMarkdown() {
        val lines = NoteLines.parse(md)
        assertEquals(listOf(Kind.HEADING, Kind.TEXT, Kind.CHECK, Kind.CHECK, Kind.NUMBER, Kind.NUMBER, Kind.BULLET, Kind.QUOTE), lines.map { it.kind })
        assertEquals(md, NoteLines.serialize(lines))
        assertEquals("empty note is one empty line", 1, NoteLines.parse("").size)
    }

    @Test fun enterContinuesListAndEndsOnEmptyItem() {
        var lines = NoteLines.parse("- [x] Milk")
        // cursor at end, Enter
        var r = NoteLines.edit(lines, 0, "Milk\n", 5)
        assertEquals(2, r.lines.size); assertEquals(Kind.CHECK, r.lines[1].kind); assertEquals(false, r.lines[1].checked)
        assertEquals(1, r.focus); assertEquals(0, r.cursor)
        lines = r.lines
        r = NoteLines.edit(lines, 1, "\n", 1)
        assertEquals("Enter on an empty item ends the list", Kind.TEXT, r.lines[1].kind)
        assertEquals(2, r.lines.size)
    }

    @Test fun enterInMiddleSplitsTheLine() {
        val r = NoteLines.edit(NoteLines.parse("1. Milk bread"), 0, "Milk\n bread", 5)
        assertEquals("1. Milk\n2.  bread", NoteLines.serialize(r.lines))
        assertEquals(0, r.cursor)
    }

    @Test fun pasteOfSeveralLinesKeepsTheirKinds() {
        val r = NoteLines.edit(NoteLines.parse("Shop"), 0, "Shop\n- [ ] Eggs\n- [ ] Tea", 25)
        assertEquals(listOf(Kind.TEXT, Kind.CHECK, Kind.CHECK), r.lines.map { it.kind })
        assertEquals(2, r.focus); assertEquals(3, r.cursor)
    }

    @Test fun backspaceAtStart() {
        val lines = NoteLines.parse("Title\n- [ ] Eggs\nmore")
        val a = NoteLines.backspaceAtStart(lines, 1)!!
        assertEquals("a list item turns into text first", Kind.TEXT, a.lines[1].kind)
        val b = NoteLines.backspaceAtStart(a.lines, 1)!!
        assertEquals("TitleEggs\nmore", NoteLines.serialize(b.lines))
        assertEquals(0, b.focus); assertEquals(5, b.cursor)
        assertNull(NoteLines.backspaceAtStart(b.lines, 0))
    }

    @Test fun tickedItemsGoLastAndCanBeRemoved() {
        val lines = NoteLines.parse("- [x] A\n- [ ] B\nText\n- [ ] C")
        assertEquals("- [ ] B\n- [ ] C\nText\n- [x] A", NoteLines.serialize(NoteLines.tickedLast(lines)))
        assertEquals("- [ ] B\nText\n- [ ] C", NoteLines.serialize(NoteLines.removeTicked(lines)))
        assertEquals("numbering restarts", "1. a\nx\n1. b", NoteLines.serialize(NoteLines.parse("3. a\nx\n7. b")))
    }
}
