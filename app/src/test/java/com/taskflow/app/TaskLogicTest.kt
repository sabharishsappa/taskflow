package com.taskflow.app

import com.taskflow.app.domain.Grouping
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.Subtask
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskLogic
import com.taskflow.app.domain.TaskQuery
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TaskView
import com.taskflow.app.domain.Timing
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TaskLogicTest {
    private val today = 20_000L
    private val now = LocalDate.ofEpochDay(today).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val all = listOf(
        task(1, "Pay rent", due = today - 2, priority = Priority.HIGH, categories = listOf(HOME)),
        task(2, "Standup", due = today, time = 9 * 60, categories = listOf(WORK)),            // earlier today: overdue
        task(3, "Review deck", due = today, time = 18 * 60, categories = listOf(WORK), important = true),
        task(4, "Plan trip", due = today + 3, subtasks = listOf(Subtask(1, "Book hotel", false, 0))),
        task(5, "Someday", due = null, priority = Priority.LOW),
        task(6, "Done thing", due = today - 1, status = TaskStatus.COMPLETED, completedAt = now - 1000),
        task(7, "Old archive", archived = true),
        task(8, "Gym", due = today + 1, rule = RecurrenceRule(Recurrence.WEEKLY), categories = listOf(HOME)),
        task(9, "Skipped gym", due = today - 7, status = TaskStatus.CANCELLED, completedAt = now - 5000, rule = RecurrenceRule(Recurrence.WEEKLY)),
    )

    private fun ids(q: TaskQuery) = TaskLogic.apply(all, q, today, now).map { it.id }

    @Test fun scheduledAndUnscheduledCombineWithCategoryAndPriority() {
        assertEquals(listOf(5L), ids(TaskQuery(filter = TaskFilter(scheduled = false))))
        assertEquals(listOf(1L, 2L, 3L, 8L, 4L), ids(TaskQuery(filter = TaskFilter(scheduled = true))))
        assertEquals(listOf(2L, 3L), ids(TaskQuery(filter = TaskFilter(scheduled = true, categoryIds = setOf(WORK.id)))))
        assertEquals(listOf(1L, 2L, 3L, 8L), ids(TaskQuery(filter = TaskFilter(categoryIds = setOf(WORK.id, HOME.id)))))
        assertEquals(emptyList<Long>(), ids(TaskQuery(filter = TaskFilter(scheduled = false, priorities = setOf(Priority.HIGH)))))
    }

    @Test fun builtInViews() {
        assertEquals(listOf(2L, 3L), ids(TaskQuery(view = TaskView.TODAY)))
        assertEquals(listOf(8L, 4L), ids(TaskQuery(view = TaskView.UPCOMING)))
        assertEquals(listOf(1L, 2L), ids(TaskQuery(view = TaskView.OVERDUE)))
        assertEquals(listOf(3L), ids(TaskQuery(view = TaskView.IMPORTANT)))
        assertEquals(listOf(7L), ids(TaskQuery(view = TaskView.ARCHIVED)))
        // Completed view: newest completion first, skipped occurrences included.
        assertEquals(listOf(6L, 9L), ids(TaskQuery(view = TaskView.COMPLETED)))
    }

    @Test fun allViewSortsByDueThenPriority() {
        assertEquals(listOf(1L, 2L, 3L, 8L, 4L, 5L), ids(TaskQuery()))
        assertEquals(1L, ids(TaskQuery(sort = SortField.PRIORITY)).first())
        assertEquals(5L, ids(TaskQuery(sort = SortField.PRIORITY)).last())
        assertEquals(listOf(8L, 1L, 4L, 3L, 5L, 2L), ids(TaskQuery(sort = SortField.TITLE)))
    }

    @Test fun searchCoversTitlesNotesAndSubtasksAcrossLists() {
        assertEquals(listOf(4L), ids(TaskQuery(search = "hotel")))
        assertEquals(listOf(9L, 8L).sorted(), ids(TaskQuery(search = "gym")).sorted())
        assertEquals(emptyList<Long>(), ids(TaskQuery(search = "archive"))) // archive is excluded from global search
    }

    @Test fun filtersCombine() {
        assertEquals(listOf(2L, 3L), ids(TaskQuery(filter = TaskFilter(categoryIds = setOf(WORK.id)))))
        assertEquals(listOf(1L, 2L, 3L, 8L), ids(TaskQuery(filter = TaskFilter(categoryIds = setOf(WORK.id, HOME.id)))))
        assertEquals(listOf(1L), ids(TaskQuery(filter = TaskFilter(categoryIds = setOf(HOME.id), priorities = setOf(Priority.HIGH)))))
        assertEquals(listOf(8L), ids(TaskQuery(filter = TaskFilter(recurring = true))))
        assertEquals(listOf(3L, 8L, 4L), ids(TaskQuery(filter = TaskFilter(dateFrom = today, dateTo = today + 3, timings = setOf(Timing.UPCOMING)))))
        assertEquals(listOf(9L, 6L), ids(TaskQuery(filter = TaskFilter(statuses = setOf(TaskStatus.COMPLETED, TaskStatus.CANCELLED)))))
    }

    @Test fun groupsByDateCategoryAndNone() {
        val pending = TaskLogic.apply(all, TaskQuery(), today, now)
        assertEquals(listOf("overdue", "today", "tomorrow", "week", "none"), TaskLogic.group(pending, Grouping.DATE, listOf(WORK, HOME), TaskView.ALL, today, now).map { it.key })
        val byCat = TaskLogic.group(pending, Grouping.CATEGORY, listOf(WORK, HOME), TaskView.ALL, today, now)
        assertEquals(listOf("Work", "Home", "No category"), byCat.map { it.title })
        assertEquals(WORK.color, byCat.first().color)
        assertEquals(1, TaskLogic.group(pending, Grouping.NONE, emptyList(), TaskView.ALL, today, now).size)
    }

    @Test fun countsPerView() {
        val c = TaskLogic.counts(all, today, now)
        assertEquals(6, c[TaskView.ALL])
        assertEquals(2, c[TaskView.OVERDUE])
        assertEquals(2, c[TaskView.COMPLETED])
    }
}
