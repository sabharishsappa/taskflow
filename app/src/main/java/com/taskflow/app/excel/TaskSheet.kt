package com.taskflow.app.excel

import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceEngine
import com.taskflow.app.domain.RecurrenceEngine.short
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

/** One spreadsheet row after validation: the values to import, plus anything that was wrong with it. */
data class ImportRow(
    val rowNumber: Int,
    val id: String?,
    val seriesId: String?,
    val title: String,
    val description: String,
    val dueDate: Long?,
    val dueTime: Int?,
    val reminderAt: Long?,
    val priority: Priority,
    val status: TaskStatus,
    val important: Boolean,
    val archived: Boolean,
    val categories: List<String>,
    val rule: RecurrenceRule,
    val subtasks: List<Pair<String, Boolean>>,
    val createdAt: Long?,
    val completedAt: Long?,
    val errors: List<String>,
    val warnings: List<String>,
) {
    val valid: Boolean get() = errors.isEmpty()
}

/**
 * The Taskflow spreadsheet format: column definitions, export to rows and parsing rows back with validation. Pure
 * Kotlin, so the round trip is unit tested without a device.
 */
object TaskSheet {
    const val SHEET = "Tasks"

    enum class Col(val header: String, val width: Double, val required: Boolean, val format: String, val example: String) {
        ID("ID", 38.0, false, "Taskflow's unique ID. Leave empty for new tasks; keep it to update a task on import.", ""),
        SERIES("Series ID", 38.0, false, "Links occurrences of the same repeating task. Leave empty for new tasks.", ""),
        TITLE("Title", 34.0, true, "Text. The only required column.", "Pay electricity bill"),
        DESCRIPTION("Description", 40.0, false, "Text, any length.", "Account 1234, pay online"),
        DUE_DATE("Due Date", 12.0, false, "Date (YYYY-MM-DD, or any Excel date).", "2026-12-15"),
        DUE_TIME("Due Time", 9.0, false, "Time, 24-hour HH:MM. Needs a due date.", "18:30"),
        REMINDER("Reminder", 17.0, false, "Date and time (YYYY-MM-DD HH:MM).", "2026-12-15 09:00"),
        PRIORITY("Priority", 10.0, false, "Low, Medium, High or Urgent. Default Medium.", "High"),
        STATUS("Status", 12.0, false, "Pending, In progress, Completed or Skipped. Default Pending.", "Pending"),
        IMPORTANT("Important", 10.0, false, "Yes or No.", "Yes"),
        CATEGORIES("Categories", 20.0, false, "Category names separated by commas. Unknown names are created.", "Finance, Family"),
        REPEAT("Repeat", 10.0, false, "None, Daily, Weekly, Monthly, Yearly or Custom.", "Monthly"),
        REPEAT_EVERY("Repeat Every", 12.0, false, "Number. For Custom: repeat every N units.", "1"),
        REPEAT_UNIT("Repeat Unit", 11.0, false, "Days, Weeks, Months or Years (for Custom).", ""),
        REPEAT_ON("Repeat On", 16.0, false, "Weekdays for weekly repeats, e.g. Mon, Wed, Fri.", ""),
        REPEAT_DAY("Repeat Day Of Month", 10.0, false, "1 to 31 for monthly repeats. Short months use their last day.", "15"),
        REPEAT_UNTIL("Repeat Until", 12.0, false, "Date the series ends (inclusive).", ""),
        REPEAT_COUNT("Repeat Count", 11.0, false, "Total number of occurrences.", "12"),
        SUBTASKS("Subtasks", 40.0, false, "Separated by \" | \". Prefix with [x] for done.", "[x] Check meter | Pay"),
        ARCHIVED("Archived", 9.0, false, "Yes or No.", "No"),
        CREATED("Created", 17.0, false, "Date and time. Filled in by Taskflow.", ""),
        MODIFIED("Modified", 17.0, false, "Date and time. Filled in by Taskflow; ignored on import.", ""),
        COMPLETED_ON("Completed On", 17.0, false, "Date and time the task was completed.", ""),
    }

    private val zone get() = ZoneId.systemDefault()
    private val EXCEL_EPOCH = LocalDate.of(1899, 12, 30)

    // ------------------------------------------------------------------ export

    fun exportSheets(tasks: List<TaskItem>): List<XSheet> {
        val header = Col.entries.map { XCell.Text(it.header, XStyle.HEADER) }
        val rows = tasks.sortedWith(compareBy<TaskItem> { it.archived }.thenBy { it.createdAt }).map(::row)
        return listOf(XSheet(SHEET, listOf(header) + rows, Col.entries.map { it.width }), instructions())
    }

    fun templateSheets(): List<XSheet> {
        val header = Col.entries.map { XCell.Text(it.header, XStyle.HEADER) }
        val examples = listOf(
            mapOf(Col.TITLE to "Pay electricity bill", Col.DESCRIPTION to "Account 1234", Col.DUE_DATE to "2026-12-15", Col.PRIORITY to "High",
                Col.CATEGORIES to "Finance", Col.REPEAT to "Monthly", Col.REPEAT_DAY to "15", Col.REMINDER to "2026-12-15 09:00"),
            mapOf(Col.TITLE to "Gym", Col.DUE_DATE to "2026-12-14", Col.DUE_TIME to "07:00", Col.CATEGORIES to "Health",
                Col.REPEAT to "Weekly", Col.REPEAT_ON to "Mon, Wed, Fri", Col.REPEAT_COUNT to "24"),
            mapOf(Col.TITLE to "Plan family trip", Col.PRIORITY to "Medium", Col.IMPORTANT to "Yes", Col.CATEGORIES to "Family, Personal",
                Col.SUBTASKS to "[x] Pick dates | Book hotel | Buy tickets", Col.STATUS to "In progress"),
            mapOf(Col.TITLE to "Water plants", Col.DUE_DATE to "2026-12-10", Col.REPEAT to "Custom", Col.REPEAT_EVERY to "3", Col.REPEAT_UNIT to "Days"),
        ).map { ex -> Col.entries.map { c -> ex[c]?.let { XCell.Text(it) } ?: XCell.Blank } }
        return listOf(XSheet(SHEET, listOf(header) + examples, Col.entries.map { it.width }), instructions())
    }

    private fun instructions(): XSheet {
        val head = listOf("Column", "Required", "Format", "Example").map { XCell.Text(it, XStyle.HEADER) }
        val intro = listOf(
            listOf("How to import", "", "Fill one task per row on the Tasks sheet, keeping the header row. In Taskflow open Settings, Import from Excel, " +
                "pick the file and review the preview. Rows with problems are listed with the reason; nothing is saved until you confirm.", ""),
            listOf("Existing tasks", "", "Rows whose ID matches a task already in the app can be added as new copies, update the existing task, or be skipped.", ""),
            listOf("", "", "", ""),
        ).map { r -> r.map { XCell.Text(it, XStyle.WRAP) } }
        val cols = Col.entries.map { c -> listOf(c.header, if (c.required) "Yes" else "No", c.format, c.example).map { XCell.Text(it, XStyle.WRAP) } }
        return XSheet("Instructions", listOf(head) + intro + cols, listOf(22.0, 10.0, 70.0, 28.0))
    }

    private fun row(t: TaskItem): List<XCell> {
        val r = t.series?.rule ?: RecurrenceRule.NONE
        return Col.entries.map { c ->
            when (c) {
                Col.ID -> text(t.uuid)
                Col.SERIES -> text(t.series?.uuid.orEmpty())
                Col.TITLE -> text(t.title)
                Col.DESCRIPTION -> text(t.description)
                Col.DUE_DATE -> t.dueDate?.let { XCell.Num(serialOf(LocalDate.ofEpochDay(it)), XStyle.DATE) } ?: XCell.Blank
                Col.DUE_TIME -> t.dueTime?.let { XCell.Text("%02d:%02d".format(it / 60, it % 60)) } ?: XCell.Blank
                Col.REMINDER -> t.reminderAt?.let(::dateTimeCell) ?: XCell.Blank
                Col.PRIORITY -> text(t.priority.label)
                Col.STATUS -> text(t.status.label)
                Col.IMPORTANT -> text(if (t.important) "Yes" else "No")
                Col.CATEGORIES -> text(t.categories.joinToString(", ") { it.name })
                Col.REPEAT -> text(if (r.repeats) r.frequency.label else "None")
                Col.REPEAT_EVERY -> if (r.frequency == Recurrence.CUSTOM) XCell.Num(r.interval.toDouble()) else XCell.Blank
                Col.REPEAT_UNIT -> if (r.frequency == Recurrence.CUSTOM) text(r.unit.plural.replaceFirstChar { it.uppercase() }) else XCell.Blank
                Col.REPEAT_ON -> text(r.weekdays.sorted().joinToString(", ") { it.short() })
                Col.REPEAT_DAY -> r.monthDay?.let { XCell.Num(it.toDouble()) } ?: XCell.Blank
                Col.REPEAT_UNTIL -> r.endDate?.let { XCell.Num(serialOf(LocalDate.ofEpochDay(it)), XStyle.DATE) } ?: XCell.Blank
                Col.REPEAT_COUNT -> r.maxCount?.let { XCell.Num(it.toDouble()) } ?: XCell.Blank
                Col.SUBTASKS -> text(t.subtasks.sortedBy { it.position }.joinToString(" | ") { (if (it.done) "[x] " else "") + it.title.replace("|", "/") })
                Col.ARCHIVED -> text(if (t.archived) "Yes" else "No")
                Col.CREATED -> dateTimeCell(t.createdAt)
                Col.MODIFIED -> dateTimeCell(t.updatedAt)
                Col.COMPLETED_ON -> t.completedAt?.let(::dateTimeCell) ?: XCell.Blank
            }
        }
    }

    private fun text(s: String): XCell = if (s.isEmpty()) XCell.Blank else XCell.Text(s)

    private fun dateTimeCell(millis: Long): XCell {
        val dt = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), zone)
        return XCell.Num(serialOf(dt.toLocalDate()) + dt.toLocalTime().toSecondOfDay() / 86_400.0, XStyle.DATETIME)
    }

    fun serialOf(d: LocalDate): Double = java.time.temporal.ChronoUnit.DAYS.between(EXCEL_EPOCH, d).toDouble()

    // ------------------------------------------------------------------ import

    class FormatException(message: String) : Exception(message)

    /** Validates every row. Throws [FormatException] only when the sheet as a whole can't be understood. */
    fun parse(rows: List<Map<Int, String>>): List<ImportRow> {
        val titleKeys = setOf("title") + aliases.filterValues { it == Col.TITLE }.keys
        val headerIndex = rows.indexOfFirst { r -> r.values.any { norm(it) in titleKeys } }
        if (headerIndex < 0) throw FormatException("No \"Title\" column found. Use the sample template for the expected columns.")
        val header = rows[headerIndex]
        val colOf = HashMap<Col, Int>()
        header.forEach { (i, name) ->
            val n = norm(name)
            Col.entries.firstOrNull { norm(it.header) == n || aliases[n] == it }?.let { colOf.putIfAbsent(it, i) }
        }
        val seenIds = HashSet<String>()
        return rows.drop(headerIndex + 1).mapIndexedNotNull { i, r ->
            if (r.values.all { it.isBlank() }) return@mapIndexedNotNull null
            parseRow(headerIndex + i + 2, r, colOf, seenIds)
        }
    }

    private val aliases = mapOf(
        "name" to Col.TITLE, "task" to Col.TITLE, "notes" to Col.DESCRIPTION, "note" to Col.DESCRIPTION, "details" to Col.DESCRIPTION,
        "due" to Col.DUE_DATE, "date" to Col.DUE_DATE, "time" to Col.DUE_TIME, "category" to Col.CATEGORIES,
        "recurrence" to Col.REPEAT, "repeats" to Col.REPEAT, "completed" to Col.COMPLETED_ON, "completedat" to Col.COMPLETED_ON,
        "createdat" to Col.CREATED, "updated" to Col.MODIFIED, "updatedat" to Col.MODIFIED, "taskid" to Col.ID, "uuid" to Col.ID,
        "starred" to Col.IMPORTANT, "flagged" to Col.IMPORTANT, "repeatinterval" to Col.REPEAT_EVERY, "repeatweekdays" to Col.REPEAT_ON,
        "repeatondays" to Col.REPEAT_ON, "repeatonweekdays" to Col.REPEAT_ON, "repeatdayofmonth" to Col.REPEAT_DAY, "repeatenddate" to Col.REPEAT_UNTIL,
        "repeattimes" to Col.REPEAT_COUNT,
    )

    private fun norm(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    private fun parseRow(rowNumber: Int, r: Map<Int, String>, colOf: Map<Col, Int>, seenIds: MutableSet<String>): ImportRow {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        fun v(c: Col): String = colOf[c]?.let { r[it] }?.trim().orEmpty()

        val title = v(Col.TITLE)
        if (title.isEmpty()) errors += "Title is missing"
        var id = v(Col.ID).ifEmpty { null }
        if (id != null && !seenIds.add(id.lowercase())) { warnings += "ID appears twice in the file; imported as a new task"; id = null }

        fun date(c: Col): Long? = v(c).takeIf { it.isNotEmpty() }?.let { raw ->
            parseDate(raw)?.toEpochDay() ?: run { warnings += "${c.header} \"$raw\" isn't a date; left empty"; null }
        }
        fun dateTime(c: Col): Long? = v(c).takeIf { it.isNotEmpty() }?.let { raw ->
            parseDateTime(raw) ?: run { warnings += "${c.header} \"$raw\" isn't a date and time; left empty"; null }
        }

        val dueDate = date(Col.DUE_DATE)
        var dueTime = v(Col.DUE_TIME).takeIf { it.isNotEmpty() }?.let { raw ->
            parseTime(raw) ?: run { warnings += "Due Time \"$raw\" isn't a time; left empty"; null }
        }
        if (dueTime != null && dueDate == null) { warnings += "Due Time ignored because there's no due date"; dueTime = null }

        val priority = v(Col.PRIORITY).takeIf { it.isNotEmpty() }?.let { raw ->
            parsePriority(raw) ?: run { warnings += "Priority \"$raw\" not recognised; set to Medium"; Priority.MEDIUM }
        } ?: Priority.MEDIUM
        val status = v(Col.STATUS).takeIf { it.isNotEmpty() }?.let { raw ->
            parseStatus(raw) ?: run { warnings += "Status \"$raw\" not recognised; set to Pending"; TaskStatus.NOT_STARTED }
        } ?: if (v(Col.COMPLETED_ON).isNotEmpty()) TaskStatus.COMPLETED else TaskStatus.NOT_STARTED

        val rule = parseRule({ v(it) }, dueDate, warnings)
        val subtasks = v(Col.SUBTASKS).split("|", "\n").map { it.trim() }.filter { it.isNotEmpty() }.map { s ->
            val m = Regex("""^\[( |x|X|✓)?]\s*""").find(s)
            val done = m != null && m.groupValues[1].isNotBlank()
            (if (m != null) s.substring(m.range.last + 1) else s).trim() to done
        }.filter { it.first.isNotEmpty() }

        return ImportRow(
            rowNumber = rowNumber, id = id, seriesId = v(Col.SERIES).ifEmpty { null }, title = title.take(500),
            description = v(Col.DESCRIPTION), dueDate = dueDate, dueTime = dueTime, reminderAt = dateTime(Col.REMINDER),
            priority = priority, status = status, important = parseBool(v(Col.IMPORTANT)), archived = parseBool(v(Col.ARCHIVED)),
            categories = v(Col.CATEGORIES).split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() },
            rule = rule, subtasks = subtasks, createdAt = dateTime(Col.CREATED),
            completedAt = dateTime(Col.COMPLETED_ON).takeIf { status.isDone },
            errors = errors, warnings = warnings,
        )
    }

    private fun parseRule(v: (Col) -> String, dueDate: Long?, warnings: MutableList<String>): RecurrenceRule {
        val raw = v(Col.REPEAT)
        var freq = when (norm(raw)) {
            "", "none", "no", "never", "doesnotrepeat", "once" -> Recurrence.NONE
            "daily", "everyday", "day" -> Recurrence.DAILY
            "weekly", "everyweek", "week" -> Recurrence.WEEKLY
            "monthly", "everymonth", "month" -> Recurrence.MONTHLY
            "yearly", "annually", "annual", "everyyear", "year" -> Recurrence.YEARLY
            "custom" -> Recurrence.CUSTOM
            else -> { warnings += "Repeat \"$raw\" not recognised; task won't repeat"; return RecurrenceRule.NONE }
        }
        if (freq == Recurrence.NONE) return RecurrenceRule.NONE
        val everyRaw = v(Col.REPEAT_EVERY)
        var interval = everyRaw.toDoubleOrNull()?.toInt() ?: 1
        if (everyRaw.isNotEmpty() && (everyRaw.toDoubleOrNull() == null || interval < 1)) { warnings += "Repeat Every \"$everyRaw\" isn't a positive number; using 1"; interval = 1 }
        interval = interval.coerceAtMost(999)
        val unitRaw = norm(v(Col.REPEAT_UNIT))
        var unit = when {
            unitRaw.startsWith("day") -> RecurrenceUnit.DAY
            unitRaw.startsWith("week") -> RecurrenceUnit.WEEK
            unitRaw.startsWith("month") -> RecurrenceUnit.MONTH
            unitRaw.startsWith("year") -> RecurrenceUnit.YEAR
            else -> null
        }
        if (freq == Recurrence.CUSTOM && unit == null) {
            if (unitRaw.isNotEmpty()) warnings += "Repeat Unit \"${v(Col.REPEAT_UNIT)}\" not recognised; using days"
            unit = RecurrenceUnit.DAY
        }
        // "Weekly, every 2" is a custom rule of 2 weeks.
        if (freq != Recurrence.CUSTOM && interval > 1) {
            unit = when (freq) { Recurrence.DAILY -> RecurrenceUnit.DAY; Recurrence.WEEKLY -> RecurrenceUnit.WEEK; Recurrence.MONTHLY -> RecurrenceUnit.MONTH; else -> RecurrenceUnit.YEAR }
            freq = Recurrence.CUSTOM
        }
        val effectiveUnit = if (freq == Recurrence.CUSTOM) unit!! else RecurrenceRule(freq).effectiveUnit
        val weekdays = v(Col.REPEAT_ON).split(",", ";", " ", "/").filter { it.isNotBlank() }.mapNotNull { d ->
            RecurrenceEngine.parseWeekday(d) ?: run { warnings += "Weekday \"$d\" not recognised"; null }
        }.toSet()
        val dayRaw = v(Col.REPEAT_DAY)
        val monthDay = dayRaw.takeIf { it.isNotEmpty() }?.let { d ->
            d.toDoubleOrNull()?.toInt()?.takeIf { it in 1..31 } ?: run { warnings += "Repeat Day Of Month \"$d\" must be 1 to 31; ignored"; null }
        }
        val until = v(Col.REPEAT_UNTIL).takeIf { it.isNotEmpty() }?.let { raw ->
            parseDate(raw)?.toEpochDay() ?: run { warnings += "Repeat Until \"$raw\" isn't a date; ignored"; null }
        }
        val countRaw = v(Col.REPEAT_COUNT)
        val count = countRaw.takeIf { it.isNotEmpty() }?.let { c ->
            c.toDoubleOrNull()?.toInt()?.takeIf { it >= 1 } ?: run { warnings += "Repeat Count \"$c\" isn't a positive number; ignored"; null }
        }
        if (until != null && dueDate != null && until < dueDate) warnings += "Repeat Until is before the due date"
        if (dueDate == null) warnings += "Repeating task has no due date; it starts today"
        return RecurrenceRule(
            frequency = freq, interval = if (freq == Recurrence.CUSTOM) interval else 1, unit = unit ?: RecurrenceUnit.DAY,
            weekdays = if (effectiveUnit == RecurrenceUnit.WEEK) weekdays else emptySet(),
            monthDay = if (effectiveUnit == RecurrenceUnit.MONTH) monthDay else null,
            endDate = until, maxCount = count,
        )
    }

    // ------------------------------------------------------------------ value parsing (lenient)

    private val dateFormats = listOf("uuuu-M-d", "uuuu/M/d", "d/M/uuuu", "d-M-uuuu", "d.M.uuuu", "d MMM uuuu", "d MMMM uuuu", "MMM d uuuu", "MMM d, uuuu", "MMMM d, uuuu", "EEE, MMM d, uuuu")
        .map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT) }

    fun parseDate(raw: String): LocalDate? {
        val s = raw.trim()
        s.toDoubleOrNull()?.let { n -> return if (n in 1.0..2_958_465.0) EXCEL_EPOCH.plusDays(n.toLong()) else null }
        val datePart = s.substringBefore('T').let { if (Regex("""\d{1,2}:\d{2}""").containsMatchIn(it)) it.substringBeforeLast(' ').trim() else it }
        for (f in dateFormats) runCatching { return LocalDate.parse(datePart, f) }
        return null
    }

    fun parseTime(raw: String): Int? {
        val s = raw.trim()
        // Excel stores times as a fraction of a day.
        s.toDoubleOrNull()?.takeIf { it >= 0.0 && it < 1.0 }?.let { return Math.round(it * 1440).toInt().coerceAtMost(1439) }
        val m = Regex("""^(\d{1,2})[:.](\d{2})(?::\d{2})?\s*([aApP][mM])?$""").find(s) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        val ampm = m.groupValues[3].lowercase()
        if (ampm == "pm" && h < 12) h += 12
        if (ampm == "am" && h == 12) h = 0
        return if (h in 0..23 && min in 0..59) h * 60 + min else null
    }

    fun parseDateTime(raw: String): Long? {
        val s = raw.trim()
        s.toDoubleOrNull()?.let { n ->
            if (n !in 1.0..2_958_465.0) return null
            val date = EXCEL_EPOCH.plusDays(n.toLong())
            val secs = Math.round((n - Math.floor(n)) * 86_400).toInt().coerceAtMost(86_399)
            return LocalDateTime.of(date, LocalTime.ofSecondOfDay(secs.toLong())).atZone(zone).toInstant().toEpochMilli()
        }
        val norm = s.replace('T', ' ')
        val timeMatch = Regex("""(\d{1,2}[:.]\d{2}(?::\d{2})?\s*([aApP][mM])?)\s*$""").find(norm)
        val date = parseDate(if (timeMatch != null) norm.substring(0, timeMatch.range.first).trim() else norm) ?: return null
        val minutes = timeMatch?.let { parseTime(it.groupValues[1]) } ?: if (timeMatch == null) 9 * 60 else return null
        return LocalDateTime.of(date, LocalTime.of(minutes / 60, minutes % 60)).atZone(zone).toInstant().toEpochMilli()
    }

    fun parsePriority(raw: String): Priority? = when (norm(raw)) {
        "low", "l", "4", "p4" -> Priority.LOW
        "medium", "med", "normal", "m", "3", "p3" -> Priority.MEDIUM
        "high", "h", "2", "p2" -> Priority.HIGH
        "urgent", "critical", "highest", "u", "1", "p1" -> Priority.URGENT
        else -> null
    }

    fun parseStatus(raw: String): TaskStatus? = when (norm(raw)) {
        "pending", "notstarted", "todo", "open", "new", "onhold" -> TaskStatus.NOT_STARTED
        "inprogress", "doing", "started", "active", "wip" -> TaskStatus.IN_PROGRESS
        "completed", "complete", "done", "finished", "closed" -> TaskStatus.COMPLETED
        "skipped", "cancelled", "canceled" -> TaskStatus.CANCELLED
        else -> null
    }

    fun parseBool(raw: String) = norm(raw) in setOf("yes", "y", "true", "1", "x", "important", "starred") || raw.trim() == "✓"
}
