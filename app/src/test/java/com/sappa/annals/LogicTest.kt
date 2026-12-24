package com.sappa.annals

import com.sappa.annals.core.query.EntryFilter
import com.sappa.annals.core.query.EntryQuery
import com.sappa.annals.core.text.RichText
import com.sappa.annals.core.time.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class LogicTest {
    @Test fun listsContinueOnEnter() {
        fun enter(text: String): RichText.Edit? = RichText.continueList(text, text + "\n", text.length + 1)
        assertEquals("1. Milk\n2. ", enter("1. Milk")!!.text)
        assertEquals("- [x] Done\n- [ ] ", enter("- [x] Done")!!.text)
        assertEquals("- a\n- ", enter("- a")!!.text)
        assertEquals("ending an empty item ends the list", "- a\n", enter("- a\n- ")!!.text)
        assertNull("plain lines are left alone", enter("hello"))
        assertNull("not a single newline", RichText.continueList("1. a", "1. ab", 5))
        val mid = RichText.continueList("1. a\n2. b", "1. a\n\n2. b", 5)!!
        assertEquals("1. a\n2. \n2. b", mid.text); assertEquals(8, mid.selStart)
    }

    @Test fun markdownParsesBlocksAndSpans() {
        val blocks = RichText.parse("# Visit\n**Dr. Rao** said _rest_\n- [x] Blood test\n- Paracetamol\n1. Morning")
        assertTrue(blocks[0] is RichText.Block.Heading)
        val p = blocks[1] as RichText.Block.Paragraph
        assertTrue(p.spans.first().bold)
        assertTrue(p.spans.any { it.italic && it.text == "rest" })
        assertTrue((blocks[2] as RichText.Block.Check).checked)
        assertTrue(blocks[3] is RichText.Block.Bullet)
        assertEquals(1, (blocks[4] as RichText.Block.Numbered).number)
        assertEquals("Visit\nDr. Rao said rest\n☑ Blood test\n• Paracetamol\n1. Morning", RichText.toPlain("# Visit\n**Dr. Rao** said _rest_\n- [x] Blood test\n- Paracetamol\n1. Morning"))
    }

    @Test fun unclosedMarkersStayLiteral() {
        assertEquals("a ** b", RichText.toPlain("a ** b"))
        assertEquals("snake_case_name", RichText.toPlain("snake_case_name"))
    }

    @Test fun wrapAndUnwrap() {
        val e = RichText.wrap("hello world", 0, 5, "**")
        assertEquals("**hello** world", e.text)
        val back = RichText.wrap(e.text, e.selStart, e.selEnd, "**")
        assertEquals("hello world", back.text)
        val l = RichText.toggleLinePrefix("one\ntwo", 0, 7, "- ")
        assertEquals("- one\n- two", l.text)
        assertEquals("one\ntwo", RichText.toggleLinePrefix(l.text, 0, l.text.length, "- ").text)
    }

    @Test fun ftsMatchSanitisesInput() {
        assertEquals("blood* test*", EntryQuery.ftsMatch("Blood \"test\""))
        assertNull(EntryQuery.ftsMatch("  -*\"  "))
        assertEquals("2023* 03*", EntryQuery.ftsMatch("2023-03"))
    }

    @Test fun queryBuilderAddsFilters() {
        val q = EntryQuery.build(EntryFilter(text = "doctor", tagIds = setOf("b", "a"), matchAllTags = true, withAttachments = true, year = 2024, month = 2))
        assertTrue(q.sql.contains("entry_fts MATCH ?"))
        assertTrue(q.sql.contains("COUNT(DISTINCT et.tagId)"))
        assertTrue(q.sql.contains("EXISTS (SELECT 1 FROM attachments"))
        assertEquals(listOf<Any>("doctor*", java.time.LocalDate.of(2024, 2, 1).toEpochDay(), java.time.LocalDate.of(2024, 2, 29).toEpochDay(), "a", "b", 2), q.args)
        assertEquals(q.sql.count { it == '?' }, q.args.size)
    }

    @Test fun recurrenceAdvancesPastNow() {
        val zone = ZoneId.of("Asia/Kolkata")
        val start = LocalDateTime.of(2020, 1, 31, 9, 0).atZone(zone).toInstant().toEpochMilli()
        val now = LocalDateTime.of(2026, 12, 17, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val next = Recurrence.MONTHLY.nextAfter(start, now, zone)!!
        val d = java.time.Instant.ofEpochMilli(next).atZone(zone)
        assertEquals(2026, d.year); assertEquals(12, d.monthValue); assertEquals(31, d.dayOfMonth); assertEquals(9, d.hour)
        val y = Recurrence.YEARLY.nextAfter(start, now, zone)!!
        assertEquals(2027, java.time.Instant.ofEpochMilli(y).atZone(zone).year)
        assertNull(Recurrence.NONE.nextAfter(start, now, zone))
        assertTrue(Recurrence.DAILY.nextAfter(start, now, zone)!! > now)
    }
}
