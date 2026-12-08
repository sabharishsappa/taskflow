package com.taskflow.app

import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceEngine
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.RecurrenceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate

class RecurrenceEngineTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun next(rule: RecurrenceRule, anchor: String, after: String, generated: Int = 0) = RecurrenceEngine.next(rule, d(anchor), d(after), generated)

    @Test fun daily() {
        assertEquals(d("2026-01-02"), next(RecurrenceRule(Recurrence.DAILY), "2026-01-01", "2026-01-01"))
        // Catching up from far behind lands on the next slot after "after", not a past one.
        assertEquals(d("2026-03-11"), next(RecurrenceRule(Recurrence.DAILY), "2026-01-01", "2026-03-10"))
    }

    @Test fun everyThreeDaysStaysOnTheAnchorGrid() {
        val r = RecurrenceRule(Recurrence.CUSTOM, interval = 3, unit = RecurrenceUnit.DAY)
        assertEquals(d("2026-01-07"), next(r, "2026-01-01", "2026-01-05"))
        assertEquals(d("2026-01-04"), next(r, "2026-01-01", "2026-01-01"))
    }

    @Test fun weeklyOnSpecificWeekdays() {
        val r = RecurrenceRule(Recurrence.WEEKLY, weekdays = setOf(MONDAY, WEDNESDAY, FRIDAY))
        assertEquals(d("2026-01-07"), next(r, "2026-01-05", "2026-01-05"))
        assertEquals(d("2026-01-09"), next(r, "2026-01-05", "2026-01-07"))
        assertEquals(d("2026-01-12"), next(r, "2026-01-05", "2026-01-09"))
    }

    @Test fun everyTwoWeeksOnTuesday() {
        val r = RecurrenceRule(Recurrence.CUSTOM, interval = 2, unit = RecurrenceUnit.WEEK, weekdays = setOf(TUESDAY))
        assertEquals(d("2026-01-20"), next(r, "2026-01-06", "2026-01-06"))
        assertEquals(d("2026-02-03"), next(r, "2026-01-06", "2026-01-20"))
    }

    @Test fun weeklyWithoutWeekdaysUsesAnchorDay() {
        assertEquals(d("2026-01-15"), next(RecurrenceRule(Recurrence.WEEKLY), "2026-01-08", "2026-01-08"))
    }

    @Test fun monthlyOnThe31stClampsToShortMonths() {
        val r = RecurrenceRule(Recurrence.MONTHLY, monthDay = 31)
        assertEquals(d("2026-02-28"), next(r, "2026-01-31", "2026-01-31"))
        assertEquals(d("2026-03-31"), next(r, "2026-01-31", "2026-02-28"))
        assertEquals(d("2026-04-30"), next(r, "2026-01-31", "2026-03-31"))
    }

    @Test fun everyTwoMonthsOnDay15() {
        val r = RecurrenceRule(Recurrence.CUSTOM, interval = 2, unit = RecurrenceUnit.MONTH, monthDay = 15)
        assertEquals(d("2026-03-15"), next(r, "2026-01-15", "2026-01-15"))
        assertEquals(d("2026-05-15"), next(r, "2026-01-15", "2026-04-01"))
    }

    @Test fun yearly() {
        assertEquals(d("2027-06-01"), next(RecurrenceRule(Recurrence.YEARLY), "2026-06-01", "2026-06-01"))
        assertEquals(d("2025-02-28"), next(RecurrenceRule(Recurrence.YEARLY), "2024-02-29", "2024-03-01"))
    }

    @Test fun endDateAndCountStopTheSeries() {
        val until = RecurrenceRule(Recurrence.DAILY, endDate = d("2026-01-03").toEpochDay())
        assertEquals(d("2026-01-03"), next(until, "2026-01-01", "2026-01-02"))
        assertNull(next(until, "2026-01-01", "2026-01-03"))
        val count = RecurrenceRule(Recurrence.DAILY, maxCount = 3)
        assertEquals(d("2026-01-03"), next(count, "2026-01-01", "2026-01-02", generated = 2))
        assertNull(next(count, "2026-01-01", "2026-01-03", generated = 3))
    }

    @Test fun firstOccurrenceMovesToTheNextChosenWeekday() {
        val r = RecurrenceRule(Recurrence.WEEKLY, weekdays = setOf(MONDAY, WEDNESDAY))
        // 1 Jan 2026 is a Thursday.
        assertEquals(d("2026-01-05"), RecurrenceEngine.firstOnOrAfter(r, d("2026-01-01"), d("2026-01-01")))
        assertTrue(RecurrenceEngine.matches(r, d("2026-01-01"), d("2026-01-07")))
    }

    @Test fun nonRepeatingHasNoNext() {
        assertNull(next(RecurrenceRule.NONE, "2026-01-01", "2026-01-01"))
    }

    @Test fun describesRules() {
        assertEquals("Weekly", RecurrenceEngine.describe(RecurrenceRule(Recurrence.WEEKLY)))
        assertEquals(
            "Every 2 weeks on Mon, Wed, 10 times",
            RecurrenceEngine.describe(RecurrenceRule(Recurrence.CUSTOM, 2, RecurrenceUnit.WEEK, setOf(WEDNESDAY, MONDAY), maxCount = 10)),
        )
        assertEquals("Every month on day 15", RecurrenceEngine.describe(RecurrenceRule(Recurrence.MONTHLY, monthDay = 15)))
    }

    @Test fun weekdayMaskRoundTrip() {
        val days = setOf(MONDAY, FRIDAY)
        assertEquals(days, RecurrenceEngine.maskToWeekdays(RecurrenceEngine.weekdaysToMask(days)))
        assertEquals(MONDAY, RecurrenceEngine.parseWeekday("mon"))
        assertEquals(WEDNESDAY, RecurrenceEngine.parseWeekday("Wednesday"))
    }
}
