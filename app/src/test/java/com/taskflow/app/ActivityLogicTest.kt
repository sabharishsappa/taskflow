package com.taskflow.app

import com.taskflow.app.domain.Activity
import com.taskflow.app.domain.ActivityFilter
import com.taskflow.app.domain.ActivityLogic
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.CompletionFilter
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ActivityLogicTest {
    private val work = Category(1, "Work", 0xFF0000FF, 0)
    private val home = Category(2, "Home", 0xFF00FF00, 1)
    private val today = LocalDate.of(2026, 3, 10).toEpochDay()
    private val noon = DateUtils.millisOf(LocalDate.ofEpochDay(today), 12 * 60)

    private fun a(
        id: Long, due: Long? = null, time: Int? = null, done: Boolean = false, cats: List<Category> = emptyList(),
    ) = Activity(id, "A$id", "", cats, due, time, done, id, id, null, null, Recurrence.NONE, 1, RecurrenceUnit.DAY)

    @Test fun defaultFilterShowsOnlyPending() {
        val list = listOf(a(1, today), a(2, today, done = true))
        assertEquals(listOf(1L), ActivityLogic.filter(list, ActivityFilter()).map { it.id })
        assertEquals(listOf(2L), ActivityLogic.filter(list, ActivityFilter(completion = CompletionFilter.COMPLETED)).map { it.id })
        assertEquals(2, ActivityLogic.filter(list, ActivityFilter(completion = CompletionFilter.ALL)).size)
    }

    @Test fun categoryFilterMatchesAnySelected() {
        val list = listOf(a(1, cats = listOf(work)), a(2, cats = listOf(home)), a(3, cats = listOf(work, home)), a(4))
        assertEquals(setOf(1L, 3L), ActivityLogic.filter(list, ActivityFilter(categoryIds = setOf(1))).map { it.id }.toSet())
        assertEquals(setOf(1L, 2L, 3L), ActivityLogic.filter(list, ActivityFilter(categoryIds = setOf(1, 2))).map { it.id }.toSet())
    }

    @Test fun dateRangeIsInclusiveAndExcludesUndated() {
        val list = listOf(a(1, today - 1), a(2, today), a(3, today + 3), a(4, today + 4), a(5))
        val r = ActivityLogic.filter(list, ActivityFilter(dateFrom = today, dateTo = today + 3)).map { it.id }
        assertEquals(listOf(2L, 3L), r)
    }

    @Test fun clearedFilterIsDefault() {
        val f = ActivityFilter(setOf(1), today, today, CompletionFilter.ALL)
        assertEquals(3, f.activeCount)
        assertTrue(ActivityFilter().isDefault)
    }

    @Test fun groupsByDateInFixedOrder() {
        val list = listOf(
            a(1, today + 20), a(2), a(3, today + 1), a(4, today, 18 * 60), a(5, today - 2), a(6, today + 5), a(7, today, 9 * 60),
        )
        val groups = ActivityLogic.groupByDate(list, today, noon)
        assertEquals(listOf("overdue", "today", "tomorrow", "upcoming", "later", "none"), groups.map { it.key })
        // 09:00 today has passed at noon, so it is overdue alongside the item from two days ago.
        assertEquals(setOf(5L, 7L), groups[0].items.map { it.id }.toSet())
        assertTrue(groups[0].overdue)
        assertEquals(listOf(4L), groups[1].items.map { it.id })
    }

    @Test fun dateOnlyActivityIsNotOverdueUntilEndOfDay() {
        assertFalse(DateUtils.isOverdue(a(1, today), noon))
        assertTrue(DateUtils.isOverdue(a(1, today - 1), noon))
        assertFalse(DateUtils.isOverdue(a(1, today - 1, done = true), noon))
    }

    @Test fun categoryGroupingListsActivityUnderEachCategory() {
        val list = listOf(a(1, cats = listOf(work, home)), a(2, cats = listOf(home)), a(3))
        val groups = ActivityLogic.groupByCategory(list, listOf(work, home))
        assertEquals(listOf("Work", "Home", "No category"), groups.map { it.title })
        assertEquals(listOf(1L), groups[0].items.map { it.id })
        assertEquals(listOf(1L, 2L), groups[1].items.map { it.id })
    }

    @Test fun recurrenceSteps() {
        val d = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 1), ActivityLogic.nextDate(d, Recurrence.DAILY, 1, RecurrenceUnit.DAY))
        assertEquals(LocalDate.of(2026, 2, 7), ActivityLogic.nextDate(d, Recurrence.WEEKLY, 1, RecurrenceUnit.DAY))
        assertEquals(LocalDate.of(2026, 2, 28), ActivityLogic.nextDate(d, Recurrence.MONTHLY, 1, RecurrenceUnit.DAY))
        assertEquals(LocalDate.of(2027, 1, 31), ActivityLogic.nextDate(d, Recurrence.YEARLY, 1, RecurrenceUnit.DAY))
        assertEquals(LocalDate.of(2026, 2, 3), ActivityLogic.nextDate(d, Recurrence.CUSTOM, 3, RecurrenceUnit.DAY))
        assertEquals(LocalDate.of(2026, 3, 14), ActivityLogic.nextDate(d, Recurrence.CUSTOM, 6, RecurrenceUnit.WEEK))
    }

    @Test fun nextOccurrenceSkipsPastDates() {
        // A daily activity last due a week ago comes back today, not seven times.
        assertEquals(today, ActivityLogic.nextOccurrence(today - 7, today, Recurrence.DAILY, 1, RecurrenceUnit.DAY))
        // Completing early moves it to the following slot.
        assertEquals(today + 7, ActivityLogic.nextOccurrence(today, today, Recurrence.WEEKLY, 1, RecurrenceUnit.DAY))
        assertEquals(today + 1, ActivityLogic.nextOccurrence(null, today, Recurrence.DAILY, 1, RecurrenceUnit.DAY))
    }

    @Test fun recurrenceLabels() {
        assertEquals("Weekly", ActivityLogic.recurrenceLabel(Recurrence.WEEKLY, 1, RecurrenceUnit.DAY))
        assertEquals("Every 3 days", ActivityLogic.recurrenceLabel(Recurrence.CUSTOM, 3, RecurrenceUnit.DAY))
        assertEquals("Every month", ActivityLogic.recurrenceLabel(Recurrence.CUSTOM, 1, RecurrenceUnit.MONTH))
    }
}
