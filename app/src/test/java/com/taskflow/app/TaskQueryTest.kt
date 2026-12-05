package com.taskflow.app

import com.taskflow.app.backup.BackupManager
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.CompletionFilter
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.SortOption
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskQuery
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TimingFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskQueryTest {
    private val work = Category(1, "Work", 0xFF4F5BD5, "work", 0)
    private val home = Category(2, "Personal", 0xFF8B5CF6, "person", 1)
    private val today = DateUtils.today()

    private fun task(
        id: Long, title: String = "Task $id", desc: String = "", cat: Category? = work, due: Long? = null, time: Int? = null,
        priority: Priority = Priority.MEDIUM, status: TaskStatus = TaskStatus.NOT_STARTED, created: Long = id,
        updated: Long = id, subTotal: Int = 0, subDone: Int = 0, reminders: Int = 0,
    ) = TaskItem(id, null, null, title, desc, cat, due, time, priority, status, created, updated, null, false, 0, subTotal, subDone, reminders, 0)

    private val tasks = listOf(
        task(1, "Write report", "quarterly numbers", due = today - 2, priority = Priority.HIGH),
        task(2, "Buy milk", cat = home, due = today, priority = Priority.LOW, reminders = 1),
        task(3, "Plan trip", cat = home, due = today + 5, priority = Priority.URGENT, subTotal = 4, subDone = 1),
        task(4, "Done thing", due = today - 1, status = TaskStatus.COMPLETED),
        task(5, "Someday idea", cat = null, priority = Priority.LOW),
    )

    @Test fun searchMatchesTitleAndDescription() {
        assertEquals(listOf(1L), TaskQuery.apply(tasks, TaskFilter(query = "QUARTERLY"), SortOption()).map { it.id })
        assertEquals(listOf(2L), TaskQuery.apply(tasks, TaskFilter(query = "milk"), SortOption()).map { it.id })
    }

    @Test fun combinesCategoryAndPriority() {
        val r = TaskQuery.apply(tasks, TaskFilter(categoryIds = setOf(2), priorities = setOf(Priority.URGENT)), SortOption())
        assertEquals(listOf(3L), r.map { it.id })
    }

    @Test fun overdueExcludesCompleted() {
        val r = TaskQuery.apply(tasks, TaskFilter(timing = TimingFilter.OVERDUE), SortOption())
        assertEquals(listOf(1L), r.map { it.id })
    }

    @Test fun pendingAndCompleted() {
        assertEquals(4, TaskQuery.apply(tasks, TaskFilter(completion = CompletionFilter.PENDING), SortOption()).size)
        assertEquals(listOf(4L), TaskQuery.apply(tasks, TaskFilter(completion = CompletionFilter.COMPLETED), SortOption()).map { it.id })
    }

    @Test fun reminderAndSubtaskFlags() {
        assertEquals(listOf(2L), TaskQuery.apply(tasks, TaskFilter(hasReminder = true), SortOption()).map { it.id })
        assertEquals(listOf(3L), TaskQuery.apply(tasks, TaskFilter(hasSubtasks = true), SortOption()).map { it.id })
    }

    @Test fun dateRange() {
        val r = TaskQuery.apply(tasks, TaskFilter(dateFrom = today - 1, dateTo = today + 1), SortOption())
        assertEquals(setOf(2L, 4L), r.map { it.id }.toSet())
    }

    @Test fun dueDateSortKeepsUndatedLast() {
        val asc = TaskQuery.apply(tasks, TaskFilter(), SortOption(SortField.DUE_DATE, true)).map { it.id }
        assertEquals(listOf(1L, 4L, 2L, 3L, 5L), asc)
        val desc = TaskQuery.apply(tasks, TaskFilter(), SortOption(SortField.DUE_DATE, false)).map { it.id }
        assertEquals(listOf(3L, 2L, 4L, 1L, 5L), desc)
    }

    @Test fun prioritySort() {
        val r = TaskQuery.apply(tasks, TaskFilter(), SortOption(SortField.PRIORITY, false)).map { it.id }
        assertEquals(3L, r.first())
    }

    @Test fun progressFromSubtasks() {
        assertEquals(0.25f, tasks[2].progress, 0.001f)
        assertEquals(1f, tasks[3].progress, 0.001f)
    }

    @Test fun activeFilterCount() {
        assertTrue(TaskFilter().isEmpty)
        val f = TaskFilter(priorities = setOf(Priority.HIGH), hasReminder = true)
        assertEquals(2, f.activeCount)
        assertFalse(f.isEmpty)
    }

    @Test fun csvEscaping() {
        assertEquals("plain", BackupManager.escape("plain"))
        assertEquals("\"a,b\"", BackupManager.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", BackupManager.escape("say \"hi\""))
        assertEquals("'=SUM(A1)", BackupManager.escape("=SUM(A1)"))
    }
}
