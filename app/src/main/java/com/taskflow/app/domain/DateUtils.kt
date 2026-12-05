package com.taskflow.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object DateUtils {
    fun today(): Long = LocalDate.now().toEpochDay()
    fun dateOf(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)
    fun timeOf(minutes: Int): LocalTime = LocalTime.of(minutes / 60, minutes % 60)

    /** Moment a task becomes due. Tasks without a time are due at the end of the day. */
    fun dueInstant(dueDate: Long, dueTime: Int?): Long {
        val date = dateOf(dueDate)
        val dt = if (dueTime != null) LocalDateTime.of(date, timeOf(dueTime)) else date.atTime(23, 59, 59)
        return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    /** Moment the "task is due" notification should fire. Date-only tasks notify at the digest time. */
    fun dueNotifyInstant(dueDate: Long, dueTime: Int?, fallbackMinutes: Int): Long {
        val t = dueTime ?: fallbackMinutes
        return LocalDateTime.of(dateOf(dueDate), timeOf(t)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun toLocalDateTime(millis: Long): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())

    fun epochDayOfMillis(millis: Long): Long = toLocalDateTime(millis).toLocalDate().toEpochDay()

    fun millisOf(date: LocalDate, minutes: Int): Long =
        LocalDateTime.of(date, timeOf(minutes)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun isOverdue(task: TaskItem, now: Long = System.currentTimeMillis()): Boolean =
        task.dueDate != null && !task.status.isClosed && dueInstant(task.dueDate, task.dueTime) < now
}
