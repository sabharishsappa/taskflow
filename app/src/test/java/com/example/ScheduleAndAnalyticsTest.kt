package com.example

import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.OccurrenceEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.AnalyticsTimeframe
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.FrequencyType
import com.example.data.model.OccurrenceRecordStatus
import com.example.domain.AnalyticsEngine
import com.example.domain.ScheduleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleAndAnalyticsTest {

    private val fitnessCat = CategoryEntity(id = 1L, name = "Fitness", iconKey = "fitness", colorArgb = 0xFF10B981)
    private val catMap = mapOf(1L to fitnessCat)

    @Test
    fun `civil date roundtrip and leap years are exact`() {
        val leapDay = DateTimeUtil.daysFromCivil(2024, 2, 29)
        val roundtrip = DateTimeUtil.civilFromDays(leapDay)
        assertEquals(2024, roundtrip.year)
        assertEquals(2, roundtrip.month)
        assertEquals(29, roundtrip.day)

        val epoch = DateTimeUtil.daysFromCivil(1970, 1, 1)
        assertEquals(0L, epoch)
        assertEquals(3, DateTimeUtil.dayOfWeekFromEpochDay(epoch)) // Thursday = 3 (Mon=0)
    }

    @Test
    fun `monthly recurrence clamps 31st to Feb 28 in non-leap year`() {
        val start = DateTimeUtil.daysFromCivil(2026, 1, 31)
        val act = ActivityEntity(
            id = 10L,
            name = "Monthly Review",
            categoryId = 1L,
            iconKey = "star",
            colorArgb = 0xFF0F766E,
            frequencyType = FrequencyType.MONTHLY.name,
            dayOfMonth = 31,
            startDateEpochDay = start
        )
        assertTrue(ScheduleEngine.isScheduledOnOriginalDay(act, DateTimeUtil.daysFromCivil(2026, 1, 31)))
        assertTrue(ScheduleEngine.isScheduledOnOriginalDay(act, DateTimeUtil.daysFromCivil(2026, 2, 28)))
        assertFalse(ScheduleEngine.isScheduledOnOriginalDay(act, DateTimeUtil.daysFromCivil(2026, 2, 27)))
    }

    @Test
    fun `rolling upcoming queue replenishes automatically when top event completes`() {
        val baseDay = DateTimeUtil.daysFromCivil(2026, 12, 12)
        val nowMillis = DateTimeUtil.epochMillisFor(baseDay, 6, 0)
        val dailyWalk = ActivityEntity(
            id = 1L,
            name = "Morning Walk",
            categoryId = 1L,
            iconKey = "walk",
            colorArgb = 0xFF10B981,
            frequencyType = FrequencyType.DAILY.name,
            scheduledHour = 8,
            scheduledMinute = 0,
            startDateEpochDay = baseDay
        )

        val initialQueue = ScheduleEngine.buildUpcomingQueue(
            limit = 5,
            activities = listOf(dailyWalk),
            categories = catMap,
            occurrences = emptyList(),
            nowMillis = nowMillis
        )
        assertEquals(5, initialQueue.size)
        assertEquals(baseDay, initialQueue.first().effectiveDateEpochDay)
        assertEquals(baseDay + 4, initialQueue.last().effectiveDateEpochDay)

        // Complete the first occurrence
        val completedFirst = OccurrenceEntity(
            id = 1L,
            activityId = 1L,
            originalDateEpochDay = baseDay,
            effectiveDateEpochDay = baseDay,
            effectiveHour = 8,
            effectiveMinute = 0,
            status = OccurrenceRecordStatus.COMPLETED.name,
            completedAtMillis = nowMillis
        )

        val nextQueue = ScheduleEngine.buildUpcomingQueue(
            limit = 5,
            activities = listOf(dailyWalk),
            categories = catMap,
            occurrences = listOf(completedFirst),
            nowMillis = nowMillis
        )
        assertEquals(5, nextQueue.size)
        assertEquals(baseDay + 1, nextQueue.first().effectiveDateEpochDay)
        assertEquals(baseDay + 5, nextQueue.last().effectiveDateEpochDay)
    }

    @Test
    fun `rescheduling across days moves occurrence without duplicating or inflating analytics`() {
        val day1 = DateTimeUtil.daysFromCivil(2026, 12, 10)
        val day2 = day1 + 1
        val nowMillis = DateTimeUtil.epochMillisFor(day2, 12, 0)

        val act = ActivityEntity(
            id = 2L,
            name = "Hair Oil",
            categoryId = 1L,
            iconKey = "hair_care",
            colorArgb = 0xFFF59E0B,
            frequencyType = FrequencyType.ALTERNATE_DAYS.name,
            scheduledHour = 9,
            scheduledMinute = 0,
            startDateEpochDay = day1
        )

        // Move day1 occurrence to day2 at 18:00 and complete it
        val resched = OccurrenceEntity(
            id = 1L,
            activityId = 2L,
            originalDateEpochDay = day1,
            effectiveDateEpochDay = day2,
            effectiveHour = 18,
            effectiveMinute = 0,
            status = OccurrenceRecordStatus.COMPLETED.name,
            wasRescheduled = true,
            completedAtMillis = nowMillis
        )

        val timelineDay1 = ScheduleEngine.buildTimelineForDate(day1, listOf(act), catMap, listOf(resched), nowMillis)
        val timelineDay2 = ScheduleEngine.buildTimelineForDate(day2, listOf(act), catMap, listOf(resched), nowMillis)

        assertTrue(timelineDay1.isEmpty())
        assertEquals(1, timelineDay2.size)
        assertEquals(DisplayOccurrenceStatus.COMPLETED, timelineDay2.first().displayStatus)
        assertTrue(timelineDay2.first().wasRescheduled)

        val analytics = AnalyticsEngine.compute(
            timeframe = AnalyticsTimeframe.WEEK,
            activities = listOf(act),
            categories = listOf(fitnessCat),
            occurrences = listOf(resched),
            nowMillis = nowMillis
        )
        // Only 1 total scheduled occurrence in [day1..day2], completed -> 100%
        assertEquals(1, analytics.totalScheduled)
        assertEquals(1, analytics.totalCompleted)
        assertEquals(100, analytics.overallConsistencyPct)
    }

    @Test
    fun `discontinued activity preserves past history without generating future occurrences`() {
        val start = DateTimeUtil.daysFromCivil(2026, 12, 1)
        val discontinuedDay = DateTimeUtil.daysFromCivil(2026, 12, 5)
        val futureDay = DateTimeUtil.daysFromCivil(2026, 12, 10)
        val nowMillis = DateTimeUtil.epochMillisFor(futureDay, 10, 0)

        val act = ActivityEntity(
            id = 3L,
            name = "Antibiotic Course",
            categoryId = 1L,
            iconKey = "medication",
            colorArgb = 0xFF3B82F6,
            frequencyType = FrequencyType.DAILY.name,
            scheduledHour = 8,
            scheduledMinute = 0,
            startDateEpochDay = start,
            discontinuedAtEpochDay = discontinuedDay,
            status = ActivityStatus.DISCONTINUED.name
        )

        val completed5Days = (start..discontinuedDay).mapIndexed { i, d ->
            OccurrenceEntity(
                id = i.toLong() + 1,
                activityId = 3L,
                originalDateEpochDay = d,
                effectiveDateEpochDay = d,
                effectiveHour = 8,
                effectiveMinute = 0,
                status = OccurrenceRecordStatus.COMPLETED.name,
                completedAtMillis = DateTimeUtil.epochMillisFor(d, 8, 5)
            )
        }

        val futureTimeline = ScheduleEngine.buildTimelineForDate(futureDay, listOf(act), catMap, completed5Days, nowMillis)
        assertTrue(futureTimeline.isEmpty())

        val analytics = AnalyticsEngine.compute(
            timeframe = AnalyticsTimeframe.MONTH,
            activities = listOf(act),
            categories = listOf(fitnessCat),
            occurrences = completed5Days,
            nowMillis = nowMillis
        )
        assertEquals(5, analytics.totalScheduled)
        assertEquals(5, analytics.totalCompleted)
        assertEquals(100, analytics.overallConsistencyPct)
    }
}
