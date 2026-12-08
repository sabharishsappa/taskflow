package com.taskflow.app.data.repo

import com.taskflow.app.data.db.CategoryEntity
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.domain.TaskStatus
import java.time.DayOfWeek
import java.time.LocalDate

/** Starter content for a brand-new install only. */
object SampleData {
    /** Muted, premium-looking hues that hold up in light and dark themes. */
    fun defaultCategories(): List<CategoryEntity> = listOf(
        CategoryEntity(name = "Personal", color = 0xFF7C6FE0, icon = "person", position = 0),
        CategoryEntity(name = "Work", color = 0xFF4F6BD8, icon = "work", position = 1),
        CategoryEntity(name = "Finance", color = 0xFF2F9E7A, icon = "wallet", position = 2),
        CategoryEntity(name = "Family", color = 0xFFE07A4F, icon = "family", position = 3),
        CategoryEntity(name = "Health", color = 0xFFD9576B, icon = "health", position = 4),
        CategoryEntity(name = "Shopping", color = 0xFFC9609E, icon = "shopping", position = 5),
        CategoryEntity(name = "Learning", color = 0xFF3A9BC4, icon = "school", position = 6),
        CategoryEntity(name = "Others", color = 0xFF7A8496, icon = "category", position = 7),
    )

    fun tasks(c: Map<String, CategoryEntity>): List<TaskDraft> {
        val today = LocalDate.now()
        fun d(offset: Long) = today.plusDays(offset).toEpochDay()
        fun ids(vararg names: String) = names.mapNotNull { c[it]?.id }
        val now = System.currentTimeMillis()
        fun reminder(offset: Long, minutes: Int) = DateUtils.millisOf(today.plusDays(offset), minutes).takeIf { it > now }
        fun subs(vararg t: String) = t.map { SubtaskDraft(title = it) }
        return listOf(
            TaskDraft("Pay credit card bill", "Statement balance", d(-1), 18 * 60, priority = Priority.URGENT, categoryIds = ids("Finance")),
            TaskDraft(
                "Finalize Q1 roadmap", "Share with leadership after review", d(0), 16 * 60, reminder(0, 15 * 60 + 30),
                priority = Priority.HIGH, status = TaskStatus.IN_PROGRESS, important = true, categoryIds = ids("Work"),
                subtasks = subs("Collect team input", "Draft priorities", "Review with design").let { s -> listOf(s[0].copy(done = true)) + s.drop(1) },
            ),
            TaskDraft(
                "Weekly grocery run", "", d(0), 18 * 60 + 30, priority = Priority.MEDIUM, categoryIds = ids("Shopping", "Family"),
                subtasks = subs("Vegetables", "Oat milk", "Coffee beans"), rule = RecurrenceRule(Recurrence.WEEKLY),
            ),
            TaskDraft("Evening walk", "", d(0), 19 * 60, priority = Priority.LOW, categoryIds = ids("Health"), rule = RecurrenceRule(Recurrence.DAILY)),
            TaskDraft("Client presentation", "Northwind renewal", d(1), 10 * 60 + 30, reminder(1, 9 * 60 + 30), priority = Priority.HIGH, important = true, categoryIds = ids("Work")),
            TaskDraft(
                "Team stand-up notes", "", d(1), 9 * 60 + 30, priority = Priority.LOW, categoryIds = ids("Work"),
                rule = RecurrenceRule(Recurrence.CUSTOM, 1, RecurrenceUnit.WEEK, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
            ),
            TaskDraft("Book health check-up", "", d(3), null, priority = Priority.MEDIUM, categoryIds = ids("Health", "Personal")),
            TaskDraft("Mom's birthday dinner", "Table for 8, order the cake", d(6), 19 * 60, reminder(5, 10 * 60), priority = Priority.HIGH, categoryIds = ids("Family")),
            TaskDraft(
                "Pay rent", "", d(9), null, priority = Priority.HIGH, categoryIds = ids("Finance"),
                rule = RecurrenceRule(Recurrence.MONTHLY, monthDay = today.plusDays(9).dayOfMonth),
            ),
            TaskDraft("Kotlin course, module 5", "", d(14), null, priority = Priority.LOW, categoryIds = ids("Learning"), subtasks = subs("Watch lectures", "Exercises")),
            TaskDraft("Renew passport", "Photos are ready", null, null, priority = Priority.MEDIUM, categoryIds = ids("Personal")),
            TaskDraft("Morning run", "", d(0), 7 * 60, priority = Priority.LOW, status = TaskStatus.COMPLETED, categoryIds = ids("Health")),
        )
    }
}
