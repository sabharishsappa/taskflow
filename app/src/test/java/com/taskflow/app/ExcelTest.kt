package com.taskflow.app

import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.domain.Subtask
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.excel.TaskSheet
import com.taskflow.app.excel.XCell
import com.taskflow.app.excel.XSheet
import com.taskflow.app.excel.XlsxReader
import com.taskflow.app.excel.XlsxWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExcelTest {
    private fun bytes(sheets: List<XSheet>) = ByteArrayOutputStream().also { XlsxWriter.write(it, sheets) }.toByteArray()
    private fun read(b: ByteArray) = XlsxReader.read(ByteArrayInputStream(b), TaskSheet.SHEET)
    private val day = LocalDate.of(2026, 12, 14).toEpochDay()
    private val reminder = LocalDate.of(2026, 12, 14).atTime(8, 15).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun exportThenImportKeepsEverything() {
        val weekly = RecurrenceRule(Recurrence.WEEKLY, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), maxCount = 12)
        val custom = RecurrenceRule(Recurrence.CUSTOM, interval = 2, unit = RecurrenceUnit.MONTH, monthDay = 15, endDate = day + 365)
        val tasks = listOf(
            task(1, "Gym & stretch <daily>", due = day, time = 7 * 60 + 30, rule = weekly, categories = listOf(HOME), important = true,
                reminderAt = reminder, description = "Line one\nLine two", priority = Priority.HIGH),
            task(2, "Pay card", due = day + 1, rule = custom, categories = listOf(HOME, WORK), priority = Priority.URGENT),
            task(3, "Write report", status = TaskStatus.IN_PROGRESS, subtasks = listOf(Subtask(1, "Outline", true, 0), Subtask(2, "Draft", false, 1))),
            task(4, "Old", status = TaskStatus.COMPLETED, archived = true, priority = Priority.LOW),
            task(5, "Skipped one", status = TaskStatus.CANCELLED, due = day - 7, rule = weekly),
        )
        val rows = TaskSheet.parse(read(bytes(TaskSheet.exportSheets(tasks))))
        assertEquals(5, rows.size)
        assertTrue(rows.all { it.valid && it.warnings.isEmpty() })
        val byId = rows.associateBy { it.id }

        val gym = byId.getValue("uuid-1")
        assertEquals("Gym & stretch <daily>", gym.title)
        assertEquals("Line one\nLine two", gym.description)
        assertEquals(day, gym.dueDate)
        assertEquals(450, gym.dueTime)
        assertEquals(reminder, gym.reminderAt)
        assertEquals(Priority.HIGH, gym.priority)
        assertTrue(gym.important)
        assertEquals(listOf("Home"), gym.categories)
        assertEquals(weekly, gym.rule)
        assertEquals("series-1", gym.seriesId)

        val card = byId.getValue("uuid-2")
        assertEquals(custom, card.rule)
        assertEquals(listOf("Home", "Work"), card.categories)
        assertEquals(Priority.URGENT, card.priority)

        val report = byId.getValue("uuid-3")
        assertEquals(TaskStatus.IN_PROGRESS, report.status)
        assertEquals(listOf("Outline" to true, "Draft" to false), report.subtasks)
        assertEquals(RecurrenceRule.NONE, report.rule)

        val old = byId.getValue("uuid-4")
        assertEquals(TaskStatus.COMPLETED, old.status)
        assertTrue(old.archived)
        assertTrue(old.completedAt != null)
        assertEquals(TaskStatus.CANCELLED, byId.getValue("uuid-5").status)
    }

    @Test fun validatesAndRecoversFromBadValues() {
        val header = listOf("Name", "Due", "Priority", "Status", "Repeat", "Repeat On", "Category", "Subtasks", "Reminder")
        val data = listOf(
            listOf("Good row", "2026-12-20", "high", "done", "weekly", "Tue, Thu", "Work; Errands", "a | [x] b", "2026-12-20 9:30 pm"),
            listOf("", "2026-12-20", "", "", "", "", "", "", ""),
            listOf("Bad values", "31/02/2026", "mega", "??", "fortnightly", "", "", "", "tomorrow"),
            listOf("Excel serial", "46371", "", "", "", "", "", "", ""),
            listOf("", "", "", "", "", "", "", "", ""),
        )
        val sheet = XSheet(TaskSheet.SHEET, (listOf(header) + data).map { r -> r.map { if (it.isEmpty()) XCell.Blank else XCell.Text(it) } })
        val rows = TaskSheet.parse(read(bytes(listOf(sheet))))
        assertEquals(4, rows.size) // the blank row is ignored

        val good = rows[0]
        assertTrue(good.valid)
        assertEquals(LocalDate.of(2026, 12, 20).toEpochDay(), good.dueDate)
        assertEquals(Priority.HIGH, good.priority)
        assertEquals(TaskStatus.COMPLETED, good.status)
        assertEquals(setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY), good.rule.weekdays)
        assertEquals(listOf("Work", "Errands"), good.categories)
        assertEquals(listOf("a" to false, "b" to true), good.subtasks)
        assertEquals(21, LocalDate.ofEpochDay(0).let { java.time.Instant.ofEpochMilli(good.reminderAt!!).atZone(ZoneId.systemDefault()).hour })

        assertFalse(rows[1].valid)
        assertEquals(3, rows[1].rowNumber)
        assertTrue(rows[1].errors.single().contains("Title"))

        val bad = rows[2]
        assertTrue(bad.valid)
        assertNull(bad.dueDate)
        assertEquals(Priority.MEDIUM, bad.priority)
        assertEquals(TaskStatus.NOT_STARTED, bad.status)
        assertEquals(RecurrenceRule.NONE, bad.rule)
        assertNull(bad.reminderAt)
        assertEquals(5, bad.warnings.size)

        assertEquals(LocalDate.of(2026, 12, 15).toEpochDay(), rows[3].dueDate)
    }

    @Test fun templateIsImportable() {
        val rows = TaskSheet.parse(read(bytes(TaskSheet.templateSheets())))
        assertEquals(4, rows.size)
        assertTrue(rows.all { it.valid })
        assertEquals(Recurrence.CUSTOM, rows[3].rule.frequency)
        assertEquals(3, rows[3].rule.interval)
    }

    @Test fun readsSharedStringWorkbooksFromOtherApps() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("xl/workbook.xml", """<x:workbook xmlns:x="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><x:sheets><x:sheet name="Sheet1" sheetId="1" r:id="rId1"/></x:sheets></x:workbook>""")
            put("xl/_rels/workbook.xml.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="worksheet" Target="/xl/worksheets/data.xml"/></Relationships>""")
            put("xl/sharedStrings.xml", """<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><si><t>Title</t></si><si><t>Due Date</t></si><si><r><t>Rich </t></r><r><t>text</t></r></si></sst>""")
            put("xl/worksheets/data.xml", """<x:worksheet xmlns:x="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><x:sheetData><x:row r="1"><x:c r="A1" t="s"><x:v>0</x:v></x:c><x:c r="C1" t="s"><x:v>1</x:v></x:c></x:row><x:row r="3"><x:c r="A3" t="s"><x:v>2</x:v></x:c><x:c r="C3"><x:v>46371</x:v></x:c></x:row></x:sheetData></x:worksheet>""")
        }
        val rows = TaskSheet.parse(XlsxReader.read(ByteArrayInputStream(out.toByteArray())))
        assertEquals(1, rows.size)
        assertEquals("Rich text", rows[0].title)
        assertEquals(3, rows[0].rowNumber)
        assertEquals(LocalDate.of(2026, 12, 15).toEpochDay(), rows[0].dueDate)
    }

    @Test fun rejectsNonWorkbooks() {
        val e = runCatching { XlsxReader.read(ByteArrayInputStream("hello".toByteArray())) }.exceptionOrNull()
        assertTrue(e is XlsxReader.XlsxException)
    }

    @Test fun parsesLenientValues() {
        assertEquals(LocalDate.of(2026, 3, 4), TaskSheet.parseDate("4 Mar 2026"))
        assertEquals(LocalDate.of(2026, 3, 4), TaskSheet.parseDate("2026/3/4"))
        assertEquals(LocalDate.of(2026, 3, 4), TaskSheet.parseDate("04/03/2026"))
        assertEquals(12 * 60, TaskSheet.parseTime("0.5"))
        assertEquals(13 * 60 + 5, TaskSheet.parseTime("1:05 PM"))
        assertNull(TaskSheet.parseTime("25:00"))
        assertEquals(Priority.URGENT, TaskSheet.parsePriority("Critical"))
        assertEquals(TaskStatus.IN_PROGRESS, TaskSheet.parseStatus("In Progress"))
    }
}
