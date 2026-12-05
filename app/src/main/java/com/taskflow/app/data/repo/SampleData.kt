package com.taskflow.app.data.repo

import com.taskflow.app.data.db.CategoryEntity
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Recurrence
import java.time.LocalDate

/** Starter content for a brand-new install only. */
object SampleData {
    fun defaultCategories(): List<CategoryEntity> = listOf(
        CategoryEntity(name = "Work", color = 0xFF4F5BD5, position = 0),
        CategoryEntity(name = "Personal", color = 0xFF8B5CF6, position = 1),
        CategoryEntity(name = "Finance", color = 0xFF10B981, position = 2),
        CategoryEntity(name = "Family", color = 0xFFF97316, position = 3),
        CategoryEntity(name = "Health", color = 0xFFEF4444, position = 4),
        CategoryEntity(name = "Shopping", color = 0xFFEC4899, position = 5),
        CategoryEntity(name = "Learning", color = 0xFF0EA5E9, position = 6),
        CategoryEntity(name = "Others", color = 0xFF64748B, position = 7),
    )

    fun activities(c: Map<String, CategoryEntity>): List<ActivityDraft> {
        val today = LocalDate.now()
        fun d(offset: Long) = today.plusDays(offset).toEpochDay()
        fun ids(vararg names: String) = names.mapNotNull { c[it]?.id }
        val now = System.currentTimeMillis()
        fun reminder(offset: Long, minutes: Int) = DateUtils.millisOf(today.plusDays(offset), minutes).takeIf { it > now }
        return listOf(
            ActivityDraft("Pay credit card bill", "Statement balance", d(-1), 18 * 60, categoryIds = ids("Finance")),
            ActivityDraft("Finalize Q1 roadmap", "Share with leadership after review", d(0), 16 * 60, reminder(0, 15 * 60 + 30), categoryIds = ids("Work")),
            ActivityDraft("Weekly grocery run", "Vegetables, oat milk, coffee beans", d(0), 18 * 60 + 30, recurrence = Recurrence.WEEKLY, categoryIds = ids("Shopping", "Family")),
            ActivityDraft("Evening walk", "", d(0), 19 * 60, recurrence = Recurrence.DAILY, categoryIds = ids("Health")),
            ActivityDraft("Client presentation", "Northwind renewal", d(1), 10 * 60 + 30, reminder(1, 9 * 60 + 30), categoryIds = ids("Work")),
            ActivityDraft("Call the plumber", "Kitchen sink is leaking", d(1), 9 * 60, categoryIds = ids("Others")),
            ActivityDraft("Book health check-up", "", d(3), null, categoryIds = ids("Health", "Personal")),
            ActivityDraft("Mom's birthday dinner", "Table for 8, order the cake", d(6), 19 * 60, reminder(5, 10 * 60), categoryIds = ids("Family")),
            ActivityDraft("Pay rent", "", d(9), null, recurrence = Recurrence.MONTHLY, categoryIds = ids("Finance")),
            ActivityDraft("Kotlin course, module 5", "", d(14), null, categoryIds = ids("Learning")),
            ActivityDraft("Renew passport", "Photos are ready", null, null, categoryIds = ids("Personal")),
            ActivityDraft("Morning run", "", d(0), 7 * 60, categoryIds = ids("Health"), completed = true),
        )
    }
}
