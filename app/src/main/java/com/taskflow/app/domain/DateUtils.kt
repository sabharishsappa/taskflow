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

    /** Moment an activity becomes due. Activities without a time are due at the end of the day. */
    fun dueInstant(dueDate: Long, dueTime: Int?): Long {
        val date = dateOf(dueDate)
        val dt = if (dueTime != null) LocalDateTime.of(date, timeOf(dueTime)) else date.atTime(23, 59, 59)
        return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun toLocalDateTime(millis: Long): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())

    fun millisOf(date: LocalDate, minutes: Int): Long =
        LocalDateTime.of(date, timeOf(minutes)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun isOverdueDate(dueDate: Long, dueTime: Int?, now: Long = System.currentTimeMillis()): Boolean = dueInstant(dueDate, dueTime) < now

    fun isOverdue(a: TaskItem, now: Long = System.currentTimeMillis()): Boolean =
        !a.completed && a.dueDate != null && dueInstant(a.dueDate, a.dueTime) < now
}
