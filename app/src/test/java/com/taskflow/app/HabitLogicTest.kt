package com.taskflow.app

import com.taskflow.app.domain.Habit
import com.taskflow.app.domain.HabitLogic
import com.taskflow.app.domain.HabitSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class HabitLogicTest {
    // 2026-12-14 is a Monday.
    private val monday = LocalDate.of(2026, 12, 14).toEpochDay()
    private val created = LocalDate.ofEpochDay(monday - 60).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun habit(s: HabitSchedule = HabitSchedule.Daily, target: Int = 1, log: Map<Long, Int> = emptyMap()) =
        Habit(1, "u", "H", "✅", 0, s, target, null, false, 0, created, log)

    @Test fun scheduleRoundTrips() {
        val s = listOf(HabitSchedule.Daily, HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)), HabitSchedule.TimesPerWeek(3))
        s.forEach { assertEquals(it, HabitSchedule.decode(it.encode())) }
        assertEquals(HabitSchedule.Daily, HabitSchedule.decode("garbage"))
    }

    @Test fun dailyStreakCountsBackFromYesterdayWhenTodayIsOpen() {
        val today = monday + 3
        val h = habit(log = mapOf(today - 1 to 1, today - 2 to 1, today - 3 to 1, today - 5 to 1))
        assertEquals(3, HabitLogic.stats(h, today, 30).currentStreak)
        assertTrue(HabitLogic.isOpenToday(h, today))
        val done = habit(log = h.log + (today to 1))
        assertEquals(4, HabitLogic.stats(done, today, 30).currentStreak)
        assertFalse(HabitLogic.isOpenToday(done, today))
    }

    @Test fun targetCountsMustBeReached() {
        val h = habit(target = 8, log = mapOf(monday to 5))
        assertFalse(h.doneOn(monday))
        assertTrue(habit(target = 8, log = mapOf(monday to 8)).doneOn(monday))
    }

    @Test fun specificDaysSkipOffDays() {
        val mwf = HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        val today = monday + 7 // next Monday
        val h = habit(mwf, log = mapOf(monday to 1, monday + 2 to 1, monday + 4 to 1, today to 1))
        assertEquals(4, HabitLogic.stats(h, today, 30).currentStreak)
        assertFalse(HabitLogic.isDue(h, monday + 1))
    }

    @Test fun timesPerWeekClosesOnceGoalMet() {
        val h = habit(HabitSchedule.TimesPerWeek(2), log = mapOf(monday to 1, monday + 1 to 1))
        assertFalse(HabitLogic.isOpenToday(h, monday + 2))
        assertTrue(HabitLogic.isOpenToday(habit(HabitSchedule.TimesPerWeek(3), log = h.log), monday + 2))
    }

    @Test fun rateIgnoresUnfinishedToday() {
        val today = monday + 3
        val h = habit(log = mapOf(today - 1 to 1, today - 2 to 1, today - 3 to 1))
        val s = HabitLogic.stats(h, today, 4)
        assertEquals(3, s.expected)
        assertTrue(s.rate == 1f)
    }
}

class TimelineLogicTest {
    private val today = 20_000L
    private val created = 0L

    @Test fun ordersByTimeWithUntimedLastAndOverdueFirst() {
        val tasks = listOf(
            task(1, "Late", due = today, time = 18 * 60),
            task(2, "No time", due = today),
            task(3, "Early", due = today, time = 9 * 60),
            task(4, "Old", due = today - 2),
            task(5, "Unscheduled", due = null),
            task(6, "Tomorrow", due = today + 1, time = 8 * 60),
        )
        val habit = Habit(9, "u", "Walk", "🚶", 0, HabitSchedule.Daily, 1, 7 * 60, false, 0, created, emptyMap())
        val t = com.taskflow.app.domain.TimelineLogic.build(tasks, listOf(habit), today, 3)
        assertEquals(null, t[0].day)
        assertEquals(listOf(4L), t[0].entries.map { it.task!!.id })
        assertEquals(today, t[1].day)
        assertEquals(listOf("h-9", "t-3", "t-1", "t-2"), t[1].entries.map { it.key })
        assertEquals(listOf("h-9", "t-6"), t[2].entries.map { it.key })
        assertTrue(t.none { d -> d.entries.any { it.task?.id == 5L } })
    }
}
