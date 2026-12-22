package com.taskflow.app.domain

/** One row on the timeline: a task or a habit, at a time of day or (minutes == null) at the end of the day. */
data class TimelineEntry(val minutes: Int?, val task: TaskItem? = null, val habit: Habit? = null) {
    val key: String get() = task?.let { "t-${it.id}" } ?: "h-${habit!!.id}"
}

/** A day on the timeline. day == null is the "Overdue" block of earlier tasks. */
data class TimelineDay(val day: Long?, val entries: List<TimelineEntry>)

/** Builds the timeline: overdue first, then each day in order, entries by time, untimed ones last. Unit tested. */
object TimelineLogic {
    fun build(
        tasks: List<TaskItem>, habits: List<Habit>, today: Long, days: Int,
        includeTasks: Boolean = true, includeHabits: Boolean = true, habitDays: Int = 7, includeDone: Boolean = true,
    ): List<TimelineDay> {
        val open = if (includeTasks) tasks.filter { !it.archived && it.dueDate != null } else emptyList()
        val out = mutableListOf<TimelineDay>()
        val overdue = open.filter { !it.completed && it.dueDate!! < today }
            .sortedWith(compareBy({ it.dueDate }, { it.dueTime ?: Int.MAX_VALUE }))
            .map { TimelineEntry(it.dueTime, task = it) }
        if (overdue.isNotEmpty()) out += TimelineDay(null, overdue)
        for (d in today until today + days) {
            val entries = mutableListOf<TimelineEntry>()
            open.filter { it.dueDate == d && (includeDone || !it.completed) }.forEach { entries += TimelineEntry(it.dueTime, task = it) }
            if (includeHabits && d < today + habitDays) {
                habits.filter { h ->
                    !h.archived && when {
                        d == today -> if (h.doneOn(d)) includeDone else HabitLogic.isOpenToday(h, d)
                        h.schedule is HabitSchedule.TimesPerWeek -> false
                        else -> HabitLogic.isDue(h, d)
                    }
                }.forEach { entries += TimelineEntry(it.reminderMinutes, habit = it) }
            }
            if (entries.isEmpty() && d != today) continue
            out += TimelineDay(d, entries.sortedWith(compareBy<TimelineEntry>({ it.minutes == null }, { it.minutes ?: 0 }, { it.habit != null }, { it.task?.title ?: it.habit?.name })))
        }
        return out
    }
}
