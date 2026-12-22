package com.taskflow.app.domain

import java.time.LocalDate

/** A reminder set as "N minutes before" a task's due time, so it moves when the time moves. */
object ReminderLead {
    const val NONE = -1
    /** Choices offered when creating a task and in Settings. */
    val CHOICES = listOf(0, 5, 10, 15, 30, 60, 120, 1440)

    fun label(minutes: Int): String = when {
        minutes < 0 -> "No reminder"
        minutes == 0 -> "At the time"
        minutes == 1440 -> "1 day before"
        minutes == 60 -> "1 hour before"
        minutes % 60 == 0 -> "${minutes / 60} hours before"
        else -> "$minutes min before"
    }

    fun at(dueDate: Long, dueTime: Int, minutes: Int): Long =
        DateUtils.millisOf(LocalDate.ofEpochDay(dueDate), dueTime) - minutes * 60_000L

    /** The lead a reminder matches, if it is one of the choices for this due date and time. */
    fun of(reminderAt: Long?, dueDate: Long?, dueTime: Int?): Int? {
        if (reminderAt == null || dueDate == null || dueTime == null) return null
        return CHOICES.firstOrNull { at(dueDate, dueTime, it) == reminderAt }
    }
}
