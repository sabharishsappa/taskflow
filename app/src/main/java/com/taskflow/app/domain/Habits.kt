package com.taskflow.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** When a habit is expected. Stored as text: "DAILY", "DAYS:1,3,5" (ISO weekdays) or "WEEKLY:3" (times per week). */
sealed class HabitSchedule {
    data object Daily : HabitSchedule()
    data class Days(val days: Set<DayOfWeek>) : HabitSchedule()
    data class TimesPerWeek(val times: Int) : HabitSchedule()

    fun encode(): String = when (this) {
        Daily -> "DAILY"
        is Days -> "DAYS:" + days.sorted().joinToString(",") { it.value.toString() }
        is TimesPerWeek -> "WEEKLY:$times"
    }

    fun label(): String = when (this) {
        Daily -> "Every day"
        is Days -> if (days.size == 7) "Every day" else if (days == WEEKDAYS) "Weekdays" else
            days.sorted().joinToString(" ") { it.name.take(1) + it.name.substring(1, 3).lowercase() }
        is TimesPerWeek -> "$times× a week"
    }

    companion object {
        val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

        fun decode(s: String): HabitSchedule = runCatching {
            when {
                s.startsWith("DAYS:") -> Days(s.removePrefix("DAYS:").split(",").filter { it.isNotBlank() }.map { DayOfWeek.of(it.trim().toInt()) }.toSet())
                    .let { if (it.days.isEmpty()) Daily else it }
                s.startsWith("WEEKLY:") -> TimesPerWeek(s.removePrefix("WEEKLY:").toInt().coerceIn(1, 7))
                else -> Daily
            }
        }.getOrDefault(Daily)
    }
}

data class Habit(
    val id: Long,
    val uuid: String,
    val name: String,
    val icon: String,          // an emoji
    val color: Long,
    val schedule: HabitSchedule,
    val target: Int,           // check-ins per day that count as done
    val reminderMinutes: Int?, // minutes of day
    val archived: Boolean,
    val position: Int,
    val createdAt: Long,
    /** epochDay -> count */
    val log: Map<Long, Int>,
) {
    fun countOn(day: Long): Int = log[day] ?: 0
    fun doneOn(day: Long): Boolean = countOn(day) >= target
}

data class HabitStats(val currentStreak: Int, val bestStreak: Int, val rate: Float, val done: Int, val expected: Int)

/** Pure habit rules: what's due, streaks and completion rates. Unit tested. */
object HabitLogic {
    private fun dateOf(d: Long) = LocalDate.ofEpochDay(d)
    private fun weekStart(d: Long): Long = dateOf(d).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()

    /** Whether the habit is expected on [day]. Times-per-week habits are open every day until the week's goal is met. */
    fun isDue(h: Habit, day: Long): Boolean = when (val s = h.schedule) {
        HabitSchedule.Daily -> true
        is HabitSchedule.Days -> dateOf(day).dayOfWeek in s.days
        is HabitSchedule.TimesPerWeek -> true
    }

    /** Days in the week of [day] (Mon-Sun) the habit was completed. */
    fun doneInWeek(h: Habit, day: Long): Int {
        val start = weekStart(day)
        return (start..start + 6).count { h.doneOn(it) }
    }

    /** Due today and not yet finished. For times-per-week habits, finished means the week's goal is met. */
    fun isOpenToday(h: Habit, today: Long): Boolean {
        if (h.archived || h.doneOn(today)) return false
        return when (val s = h.schedule) {
            is HabitSchedule.TimesPerWeek -> doneInWeek(h, today) < s.times
            else -> isDue(h, today)
        }
    }

    fun stats(h: Habit, today: Long, days: Int): HabitStats {
        val from = maxOf(today - days + 1, h.createdDay())
        return when (val s = h.schedule) {
            is HabitSchedule.TimesPerWeek -> {
                var expected = 0; var done = 0
                var w = weekStart(from)
                while (w <= today) {
                    val inRange = (maxOf(w, from)..minOf(w + 6, today))
                    val daysInRange = inRange.count()
                    val goal = if (w + 6 <= today && w >= from) s.times else minOf(s.times, daysInRange)
                    expected += goal
                    done += minOf(goal, inRange.count { h.doneOn(it) })
                    w += 7
                }
                HabitStats(weekStreak(h, today, s.times, current = true), weekStreak(h, today, s.times, current = false), rate(done, expected), done, expected)
            }
            else -> {
                val due = (from..today).filter { isDue(h, it) }
                // Today only counts against the rate once it is done.
                val expected = due.count { it != today || h.doneOn(it) }
                val done = due.count { h.doneOn(it) }
                HabitStats(dayStreak(h, today), bestDayStreak(h, today), rate(done, expected), done, expected)
            }
        }
    }

    private fun rate(done: Int, expected: Int) = if (expected == 0) 0f else done.toFloat() / expected

    private fun Habit.createdDay(): Long = java.time.Instant.ofEpochMilli(createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()

    /** Consecutive due days done, ending today (or yesterday if today isn't done yet). */
    fun dayStreak(h: Habit, today: Long): Int {
        var d = if (h.doneOn(today)) today else today - 1
        var n = 0
        var guard = 0
        while (guard++ < 3660) {
            if (isDue(h, d)) { if (h.doneOn(d)) n++ else break }
            d--
            if (d < h.createdDay() - 1 && !h.doneOn(d)) break
        }
        return n
    }

    private fun bestDayStreak(h: Habit, today: Long): Int {
        val first = (h.log.keys.minOrNull() ?: today)
        var best = 0; var run = 0
        for (d in first..today) {
            if (!isDue(h, d)) continue
            if (h.doneOn(d)) { run++; best = maxOf(best, run) } else if (d != today) run = 0
        }
        return best
    }

    private fun weekStreak(h: Habit, today: Long, times: Int, current: Boolean): Int {
        val thisWeek = weekStart(today)
        if (current) {
            var w = if (doneInWeek(h, thisWeek) >= times) thisWeek else thisWeek - 7
            var n = 0
            while (n < 520 && doneInWeek(h, w) >= times) { n++; w -= 7 }
            return n
        }
        val first = weekStart(h.log.keys.minOrNull() ?: today)
        var best = 0; var run = 0; var w = first
        while (w <= thisWeek) {
            if (doneInWeek(h, w) >= times) { run++; best = maxOf(best, run) } else if (w != thisWeek) run = 0
            w += 7
        }
        return best
    }

    /** Share of open habit check-ins done on each of the last [days] days, oldest first. */
    fun dailyRates(habits: List<Habit>, today: Long, days: Int): List<Float> = (today - days + 1..today).map { d ->
        val due = habits.filter { !it.archived && isDue(it, d) && it.schedule !is HabitSchedule.TimesPerWeek }
        val weekly = habits.filter { !it.archived && it.schedule is HabitSchedule.TimesPerWeek && it.doneOn(d) }
        val total = due.size + weekly.size
        if (total == 0) 0f else (due.count { it.doneOn(d) } + weekly.size).toFloat() / total
    }
}
