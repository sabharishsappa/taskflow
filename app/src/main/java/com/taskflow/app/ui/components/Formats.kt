package com.taskflow.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.taskflow.app.domain.DateUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Formats dates and times according to the user's preferences. */
class Formats(
    datePattern: String, val use24Hour: Boolean,
    /** Default reminder for a timed task, in minutes before it; -1 for none. */
    val reminderLead: Int = 15,
    /** Compact view: tighter rows with less detail. */
    val compact: Boolean = false,
) {
    private val dateFmt = runCatching { DateTimeFormatter.ofPattern(datePattern) }.getOrDefault(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    private val timeFmt = DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a")
    private val dayFmt = DateTimeFormatter.ofPattern("EEEE")

    fun date(epochDay: Long, relative: Boolean = true): String {
        if (relative) {
            when (epochDay - DateUtils.today()) {
                0L -> return "Today"
                1L -> return "Tomorrow"
                -1L -> return "Yesterday"
                in 2L..6L -> return DateUtils.dateOf(epochDay).format(dayFmt)
            }
        }
        return DateUtils.dateOf(epochDay).format(dateFmt)
    }

    fun date(date: LocalDate): String = date.format(dateFmt)
    fun time(minutes: Int): String = DateUtils.timeOf(minutes).format(timeFmt)
    fun dateTime(millis: Long): String {
        val dt = DateUtils.toLocalDateTime(millis)
        return date(dt.toLocalDate().toEpochDay()) + ", " + dt.toLocalTime().format(timeFmt)
    }

    fun due(dueDate: Long?, dueTime: Int?): String? {
        dueDate ?: return null
        val d = date(dueDate)
        return if (dueTime != null) "$d, ${time(dueTime)}" else d
    }
}

val LocalFormats = staticCompositionLocalOf { Formats("EEE, MMM d", false) }
