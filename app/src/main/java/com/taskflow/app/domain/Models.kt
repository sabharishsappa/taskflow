package com.taskflow.app.domain

import kotlinx.serialization.Serializable

/** Kept for database compatibility. The app only uses NOT_STARTED (pending) and COMPLETED. */
@Serializable
enum class TaskStatus { NOT_STARTED, IN_PROGRESS, ON_HOLD, COMPLETED, CANCELLED }

/** Kept for database compatibility; priorities are no longer shown. */
@Serializable
enum class Priority { LOW, MEDIUM, HIGH, URGENT }

enum class Recurrence(val label: String) {
    NONE("Does not repeat"), DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly"), YEARLY("Yearly"), CUSTOM("Custom")
}

enum class RecurrenceUnit(val singular: String, val plural: String) {
    DAY("day", "days"), WEEK("week", "weeks"), MONTH("month", "months"), YEAR("year", "years")
}

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class Grouping(val label: String) { DATE("Date"), CATEGORY("Category") }

enum class CompletionFilter(val label: String) { PENDING("Pending"), COMPLETED("Completed"), ALL("All") }

data class ActivityFilter(
    val categoryIds: Set<Long> = emptySet(),
    val dateFrom: Long? = null,   // epoch day, inclusive
    val dateTo: Long? = null,     // epoch day, inclusive
    val completion: CompletionFilter = CompletionFilter.PENDING,
) {
    val activeCount: Int
        get() = listOf(categoryIds.isNotEmpty(), dateFrom != null || dateTo != null, completion != CompletionFilter.PENDING).count { it }
    val isDefault: Boolean get() = activeCount == 0
}

data class Category(val id: Long, val name: String, val color: Long, val position: Int)

data class Activity(
    val id: Long,
    val title: String,
    val description: String,
    val categories: List<Category>,
    val dueDate: Long?,        // epoch day
    val dueTime: Int?,         // minutes of day
    val completed: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val completedAt: Long?,
    val reminderAt: Long?,     // epoch millis
    val recurrence: Recurrence,
    val interval: Int,
    val unit: RecurrenceUnit,
) {
    val repeats: Boolean get() = recurrence != Recurrence.NONE
}
