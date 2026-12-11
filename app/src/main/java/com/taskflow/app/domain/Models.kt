package com.taskflow.app.domain

import java.time.DayOfWeek

/**
 * Stored status. NOT_STARTED is shown as "Pending"; CANCELLED is shown as "Skipped" (a recurring occurrence that was
 * passed over). ON_HOLD is kept only so databases from version 1 still load.
 */
enum class TaskStatus(val label: String) {
    NOT_STARTED("Pending"), IN_PROGRESS("In progress"), ON_HOLD("Pending"), COMPLETED("Completed"), CANCELLED("Skipped");

    val isDone: Boolean get() = this == COMPLETED || this == CANCELLED

    companion object {
        /** Statuses a user can pick. */
        val editable = listOf(NOT_STARTED, IN_PROGRESS, COMPLETED)
    }
}

enum class Priority(val label: String, val rank: Int) { LOW("Low", 0), MEDIUM("Medium", 1), HIGH("High", 2), URGENT("Urgent", 3) }

enum class Recurrence(val label: String) {
    NONE("Does not repeat"), DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly"), YEARLY("Yearly"), CUSTOM("Custom")
}

enum class RecurrenceUnit(val singular: String, val plural: String) {
    DAY("day", "days"), WEEK("week", "weeks"), MONTH("month", "months"), YEAR("year", "years")
}

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class Grouping(val label: String) { DATE("Date"), CATEGORY("Category"), NONE("None") }

enum class SortField(val label: String) { DUE("Due date"), PRIORITY("Priority"), CREATED("Created"), TITLE("Title") }

/** The built-in lists on the Tasks screen. */
enum class TaskView(val label: String) {
    ALL("All"), TODAY("Today"), UPCOMING("Upcoming"), OVERDUE("Overdue"), IMPORTANT("Important"), COMPLETED("Completed"), ARCHIVED("Archived")
}

enum class Timing(val label: String) { OVERDUE("Overdue"), UPCOMING("Upcoming"), COMPLETED("Completed") }

/** Which occurrences an edit or delete of a repeating task applies to. */
enum class EditScope { THIS, SERIES }

data class RecurrenceRule(
    val frequency: Recurrence = Recurrence.NONE,
    val interval: Int = 1,
    val unit: RecurrenceUnit = RecurrenceUnit.DAY,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val monthDay: Int? = null,
    val endDate: Long? = null,     // epoch day, inclusive
    val maxCount: Int? = null,
) {
    val repeats: Boolean get() = frequency != Recurrence.NONE

    /** The unit and step the rule actually advances by. Presets step by one of their unit. */
    val effectiveUnit: RecurrenceUnit
        get() = when (frequency) {
            Recurrence.DAILY -> RecurrenceUnit.DAY
            Recurrence.WEEKLY -> RecurrenceUnit.WEEK
            Recurrence.MONTHLY -> RecurrenceUnit.MONTH
            Recurrence.YEARLY -> RecurrenceUnit.YEAR
            else -> unit
        }
    val effectiveInterval: Int get() = if (frequency == Recurrence.CUSTOM) interval.coerceAtLeast(1) else 1

    companion object {
        val NONE = RecurrenceRule()
    }
}

data class Category(val id: Long, val uuid: String, val name: String, val color: Long, val icon: String, val position: Int)

data class Subtask(val id: Long, val title: String, val done: Boolean, val position: Int)

data class SeriesInfo(val id: Long, val rule: RecurrenceRule, val occurrenceDate: Long?, val generatedCount: Int, val uuid: String = "")

data class TaskItem(
    val id: Long,
    val uuid: String,
    val title: String,
    val description: String,
    val dueDate: Long?,        // epoch day
    val dueTime: Int?,         // minutes of day
    val reminderAt: Long?,     // epoch millis
    val priority: Priority,
    val status: TaskStatus,
    val important: Boolean,
    val archived: Boolean,
    val categories: List<Category>,
    val subtasks: List<Subtask>,
    val series: SeriesInfo?,
    val createdAt: Long,
    val updatedAt: Long,
    val completedAt: Long?,
) {
    val completed: Boolean get() = status.isDone
    val repeats: Boolean get() = series != null
    val subtaskDone: Int get() = subtasks.count { it.done }
}

data class TaskFilter(
    val categoryIds: Set<Long> = emptySet(),
    val dateFrom: Long? = null,
    val dateTo: Long? = null,
    val priorities: Set<Priority> = emptySet(),
    val statuses: Set<TaskStatus> = emptySet(),
    val recurring: Boolean? = null,
    val timings: Set<Timing> = emptySet(),
    /** true: only tasks with a due date; false: only tasks without one ("Unscheduled"). */
    val scheduled: Boolean? = null,
) {
    val activeCount: Int
        get() = listOf(
            categoryIds.isNotEmpty(), dateFrom != null || dateTo != null, priorities.isNotEmpty(),
            statuses.isNotEmpty(), recurring != null, timings.isNotEmpty(), scheduled != null,
        ).count { it }
    val isEmpty: Boolean get() = activeCount == 0
}

data class TaskQuery(
    val view: TaskView = TaskView.ALL,
    val search: String = "",
    val filter: TaskFilter = TaskFilter(),
    val sort: SortField = SortField.DUE,
    val grouping: Grouping = Grouping.DATE,
)

/** A named combination of view, filters and sort the user saved. */
data class SavedView(val id: String, val name: String, val query: TaskQuery)
