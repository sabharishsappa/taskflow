package com.taskflow.app.domain

import kotlinx.serialization.Serializable

@Serializable
enum class Priority(val level: Int, val label: String) {
    LOW(0, "Low"), MEDIUM(1, "Medium"), HIGH(2, "High"), URGENT(3, "Urgent");
}

@Serializable
enum class TaskStatus(val label: String) {
    NOT_STARTED("Not started"),
    IN_PROGRESS("In progress"),
    ON_HOLD("On hold"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    val isClosed: Boolean get() = this == COMPLETED || this == CANCELLED
}

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

enum class TaskViewMode(val label: String) { LIST("List"), BOARD("Board"), TIMELINE("Timeline") }

@Serializable
enum class SortField(val label: String) {
    DUE_DATE("Due date"), PRIORITY("Priority"), CREATED("Creation date"), UPDATED("Recently updated"), TITLE("Title")
}

@Serializable
data class SortOption(val field: SortField = SortField.DUE_DATE, val ascending: Boolean = true)

@Serializable
enum class CompletionFilter(val label: String) { ALL("All"), PENDING("Pending"), COMPLETED("Completed") }

@Serializable
enum class TimingFilter(val label: String) { ANY("Any time"), OVERDUE("Overdue"), TODAY("Today"), UPCOMING("Upcoming"), NO_DATE("No date") }

@Serializable
data class TaskFilter(
    val query: String = "",
    val categoryIds: Set<Long> = emptySet(),
    val priorities: Set<Priority> = emptySet(),
    val statuses: Set<TaskStatus> = emptySet(),
    val completion: CompletionFilter = CompletionFilter.ALL,
    val timing: TimingFilter = TimingFilter.ANY,
    val dateFrom: Long? = null,
    val dateTo: Long? = null,
    val hasReminder: Boolean = false,
    val hasSubtasks: Boolean = false,
) {
    /** Number of active criteria, excluding the free-text query. */
    val activeCount: Int
        get() = listOf(
            categoryIds.isNotEmpty(), priorities.isNotEmpty(), statuses.isNotEmpty(),
            completion != CompletionFilter.ALL, timing != TimingFilter.ANY,
            dateFrom != null || dateTo != null, hasReminder, hasSubtasks,
        ).count { it }

    val isEmpty: Boolean get() = activeCount == 0 && query.isBlank()
}

/** A fully resolved task with its relations, used everywhere in the UI. */
data class TaskItem(
    val id: Long,
    val parentId: Long?,
    val parentTitle: String?,
    val title: String,
    val description: String,
    val category: Category?,
    val dueDate: Long?,        // epoch day
    val dueTime: Int?,         // minutes of day
    val priority: Priority,
    val status: TaskStatus,
    val createdAt: Long,
    val updatedAt: Long,
    val completedAt: Long?,
    val archived: Boolean,
    val position: Int,
    val subtaskTotal: Int,
    val subtaskDone: Int,
    val reminderCount: Int,
    val attachmentCount: Int,
) {
    val isCompleted get() = status == TaskStatus.COMPLETED
    val hasSubtasks get() = subtaskTotal > 0
    val progress: Float
        get() = when {
            subtaskTotal > 0 -> subtaskDone.toFloat() / subtaskTotal
            isCompleted -> 1f
            else -> 0f
        }
}

data class Category(
    val id: Long,
    val name: String,
    val color: Long,
    val icon: String,
    val position: Int,
)
