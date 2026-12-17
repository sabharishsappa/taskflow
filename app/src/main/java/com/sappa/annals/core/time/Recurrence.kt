package com.sappa.annals.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class Recurrence(val label: String) {
    NONE("Does not repeat"),
    DAILY("Every day"),
    WEEKLY("Every week"),
    MONTHLY("Every month"),
    QUARTERLY("Every 3 months"),
    HALF_YEARLY("Every 6 months"),
    YEARLY("Every year");

    /** Next occurrence strictly after [now], keeping wall-clock time across DST changes. */
    fun nextAfter(triggerAt: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (this == NONE) return null
        val start = ZonedDateTime.ofInstant(Instant.ofEpochMilli(triggerAt), zone)
        var n = 1L
        // Jump close to now first so very old reminders don't loop for long.
        val approx = when (this) {
            DAILY -> ChronoUnit.DAYS.between(start, ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone))
            WEEKLY -> ChronoUnit.WEEKS.between(start, ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone))
            MONTHLY -> ChronoUnit.MONTHS.between(start, ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone))
            QUARTERLY -> ChronoUnit.MONTHS.between(start, ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone)) / 3
            HALF_YEARLY -> ChronoUnit.MONTHS.between(start, ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone)) / 6
            YEARLY -> ChronoUnit.YEARS.between(start, ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone))
            NONE -> 0
        }
        if (approx > 1) n = approx - 1
        while (true) {
            val t = step(start, n).toInstant().toEpochMilli()
            if (t > now) return t
            n++
        }
    }

    private fun step(start: ZonedDateTime, n: Long): ZonedDateTime = when (this) {
        DAILY -> start.plusDays(n)
        WEEKLY -> start.plusWeeks(n)
        MONTHLY -> start.plusMonths(n)
        QUARTERLY -> start.plusMonths(3 * n)
        HALF_YEARLY -> start.plusMonths(6 * n)
        YEARLY -> start.plusYears(n)
        NONE -> start
    }

    companion object {
        fun of(name: String?): Recurrence = entries.firstOrNull { it.name == name } ?: NONE
    }
}

/** User selectable date formats. */
enum class DateStyle(val pattern: String, val label: String) {
    MEDIUM("d MMM yyyy", "17 Dec 2026"),
    LONG("EEEE, d MMMM yyyy", "Thursday, 17 December 2026"),
    DMY("dd/MM/yyyy", "17/12/2026"),
    MDY("MM/dd/yyyy", "12/17/2026"),
    ISO("yyyy-MM-dd", "2026-12-17");

    fun format(date: LocalDate): String = DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(date)

    companion object {
        fun of(name: String?): DateStyle = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

object Dates {
    fun today(): LocalDate = LocalDate.now()
    fun epochDay(d: LocalDate) = d.toEpochDay()
    fun date(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    fun formatTime(minutes: Int, use24h: Boolean): String {
        val h = minutes / 60; val m = minutes % 60
        return if (use24h) "%02d:%02d".format(h, m)
        else "%d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")
    }

    /** Words indexed for each entry date so "2023", "march", "2023-03" all find it. */
    fun searchableDate(d: LocalDate): String {
        val month = d.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
        val mon = d.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)
        return "${d.year} $month $mon ${"%02d".format(d.monthValue)} ${"%02d".format(d.dayOfMonth)} ${d.dayOfMonth} ${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)}"
    }

    fun relative(epochDay: Long, today: LocalDate = today()): String {
        val diff = epochDay - today.toEpochDay()
        return when {
            diff == 0L -> "Today"
            diff == -1L -> "Yesterday"
            diff == 1L -> "Tomorrow"
            diff in -6..-2 -> "${-diff} days ago"
            diff in 2..6 -> "In $diff days"
            else -> ""
        }
    }
}
