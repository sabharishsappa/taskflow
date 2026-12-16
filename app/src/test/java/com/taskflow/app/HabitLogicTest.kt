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
