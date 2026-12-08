package com.taskflow.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Pure date maths for repeating tasks. A series has an anchor (its first date) and a rule; occurrences are the dates the
 * rule produces from the anchor. Generating from the anchor (rather than from the last completed date) keeps the series
 * on schedule when an occurrence is moved, skipped or completed late.
 */
object RecurrenceEngine {

    /** First occurrence strictly after [after], or null when the series has ended. [generated] counts occurrences made so far. */
    fun next(rule: RecurrenceRule, anchor: LocalDate, after: LocalDate, generated: Int = 0): LocalDate? {
        if (!rule.repeats) return null
        if (rule.maxCount != null && generated >= rule.maxCount) return null
        val n = rule.effectiveInterval.toLong()
        val result: LocalDate? = when (rule.effectiveUnit) {
            RecurrenceUnit.DAY -> {
                val days = ChronoUnit.DAYS.between(anchor, after)
                val k = if (days < 0) 0 else days / n + 1
                anchor.plusDays(k * n)
            }
            RecurrenceUnit.WEEK -> nextWeekly(rule, anchor, after, n)
            RecurrenceUnit.MONTH -> nextMonthly(anchor, after, n, rule.monthDay ?: anchor.dayOfMonth)
            RecurrenceUnit.YEAR -> {
                var k = maxOf(0L, ChronoUnit.YEARS.between(anchor, after) / n)
                var d: LocalDate
                do { d = anchor.plusYears(k * n); k++ } while (!d.isAfter(after))
                d
            }
        }
        if (result == null) return null
        if (rule.endDate != null && result.toEpochDay() > rule.endDate) return null
        return result
    }

    /** The first occurrence on or after [from] (used to place a new series on a valid day, e.g. the next selected weekday). */
    fun firstOnOrAfter(rule: RecurrenceRule, anchor: LocalDate, from: LocalDate): LocalDate? =
        if (matches(rule, anchor, from)) from else next(rule, anchor, from)

    fun matches(rule: RecurrenceRule, anchor: LocalDate, date: LocalDate): Boolean {
        if (!rule.repeats || date.isBefore(anchor)) return date == anchor
        return next(rule, anchor, date.minusDays(1)) == date
    }

    private fun nextWeekly(rule: RecurrenceRule, anchor: LocalDate, after: LocalDate, n: Long): LocalDate {
        val days = rule.weekdays.ifEmpty { setOf(anchor.dayOfWeek) }
        val anchorWeek = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var d = maxOf(after.plusDays(1), anchor)
        // Jump straight to the right block of weeks instead of walking day by day across long gaps.
        val weeks = ChronoUnit.WEEKS.between(anchorWeek, d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
        val rem = weeks % n
        if (rem != 0L) d = anchorWeek.plusWeeks(weeks - rem + n)
        repeat(7 * (n.toInt() + 1)) {
            val w = ChronoUnit.WEEKS.between(anchorWeek, d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
            if (w % n == 0L && d.dayOfWeek in days && !d.isBefore(anchor)) return d
            d = d.plusDays(1)
        }
        return d
    }

    private fun nextMonthly(anchor: LocalDate, after: LocalDate, n: Long, day: Int): LocalDate {
        val start = YearMonth.from(anchor)
        var k = maxOf(0L, ChronoUnit.MONTHS.between(start, YearMonth.from(after)) / n - 1)
        while (true) {
            val ym = start.plusMonths(k * n)
            val d = ym.atDay(day.coerceIn(1, ym.lengthOfMonth()))
            if (d.isAfter(after) && !d.isBefore(anchor)) return d
            k++
        }
    }

    fun describe(rule: RecurrenceRule, anchor: LocalDate? = null): String {
        if (!rule.repeats) return Recurrence.NONE.label
        val n = rule.effectiveInterval
        val unit = rule.effectiveUnit
        val base = when {
            rule.frequency != Recurrence.CUSTOM && rule.weekdays.isEmpty() && rule.monthDay == null -> rule.frequency.label
            n == 1 -> "Every ${unit.singular}"
            else -> "Every $n ${unit.plural}"
        }
        val detail = when {
            unit == RecurrenceUnit.WEEK && rule.weekdays.isNotEmpty() && rule.weekdays.size < 7 ->
                " on " + rule.weekdays.sorted().joinToString(", ") { it.short() }
            unit == RecurrenceUnit.WEEK && rule.weekdays.size == 7 -> " on every day"
            unit == RecurrenceUnit.MONTH && rule.monthDay != null -> " on day ${rule.monthDay}"
            else -> ""
        }
        val end = when {
            rule.maxCount != null -> ", ${rule.maxCount} times"
            rule.endDate != null -> ", until " + LocalDate.ofEpochDay(rule.endDate).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
            else -> ""
        }
        return base + detail + end
    }

    fun DayOfWeek.short(): String = when (this) {
        DayOfWeek.MONDAY -> "Mon"; DayOfWeek.TUESDAY -> "Tue"; DayOfWeek.WEDNESDAY -> "Wed"; DayOfWeek.THURSDAY -> "Thu"
        DayOfWeek.FRIDAY -> "Fri"; DayOfWeek.SATURDAY -> "Sat"; DayOfWeek.SUNDAY -> "Sun"
    }

    fun weekdaysToMask(days: Set<DayOfWeek>): Int = days.fold(0) { acc, d -> acc or (1 shl (d.value - 1)) }
    fun maskToWeekdays(mask: Int): Set<DayOfWeek> = DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()

    fun parseWeekday(s: String): DayOfWeek? {
        val t = s.trim().lowercase()
        if (t.length < 2) return null
        return DayOfWeek.entries.firstOrNull { it.name.lowercase().startsWith(t.take(3)) }
    }
}
