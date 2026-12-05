package com.taskflow.app.domain

/** Pure filtering and sorting so every view (list, board, timeline, calendar) behaves identically. */
object TaskQuery {

    fun matches(task: TaskItem, filter: TaskFilter, today: Long = DateUtils.today(), now: Long = System.currentTimeMillis()): Boolean {
        val q = filter.query.trim()
        if (q.isNotEmpty() && !task.title.contains(q, true) && !task.description.contains(q, true)) return false
        if (filter.categoryIds.isNotEmpty() && (task.category == null || task.category.id !in filter.categoryIds)) return false
        if (filter.priorities.isNotEmpty() && task.priority !in filter.priorities) return false
        if (filter.statuses.isNotEmpty() && task.status !in filter.statuses) return false
        when (filter.completion) {
            CompletionFilter.ALL -> Unit
            CompletionFilter.PENDING -> if (task.status.isClosed) return false
            CompletionFilter.COMPLETED -> if (task.status != TaskStatus.COMPLETED) return false
        }
        when (filter.timing) {
            TimingFilter.ANY -> Unit
            TimingFilter.OVERDUE -> if (!DateUtils.isOverdue(task, now)) return false
            TimingFilter.TODAY -> if (task.dueDate != today) return false
            TimingFilter.UPCOMING -> if (task.dueDate == null || task.status.isClosed || DateUtils.dueInstant(task.dueDate, task.dueTime) < now) return false
            TimingFilter.NO_DATE -> if (task.dueDate != null) return false
        }
        if (filter.dateFrom != null && (task.dueDate == null || task.dueDate < filter.dateFrom)) return false
        if (filter.dateTo != null && (task.dueDate == null || task.dueDate > filter.dateTo)) return false
        if (filter.hasReminder && task.reminderCount == 0) return false
        if (filter.hasSubtasks && task.subtaskTotal == 0) return false
        return true
    }

    fun comparator(sort: SortOption): Comparator<TaskItem> {
        val base: Comparator<TaskItem> = when (sort.field) {
            SortField.DUE_DATE -> Comparator { a, b ->
                // Tasks without a due date always go last regardless of direction.
                val ad = a.dueDate?.let { DateUtils.dueInstant(it, a.dueTime) }
                val bd = b.dueDate?.let { DateUtils.dueInstant(it, b.dueTime) }
                when {
                    ad == null && bd == null -> 0
                    ad == null -> if (sort.ascending) 1 else -1
                    bd == null -> if (sort.ascending) -1 else 1
                    else -> ad.compareTo(bd)
                }
            }
            SortField.PRIORITY -> compareBy { it.priority.level }
            SortField.CREATED -> compareBy { it.createdAt }
            SortField.UPDATED -> compareBy { it.updatedAt }
            SortField.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        }
        val directed = if (sort.ascending) base else base.reversed()
        return directed.thenByDescending { it.priority.level }.thenBy { it.id }
    }

    fun apply(tasks: List<TaskItem>, filter: TaskFilter, sort: SortOption): List<TaskItem> {
        val today = DateUtils.today()
        val now = System.currentTimeMillis()
        return tasks.filter { matches(it, filter, today, now) }.sortedWith(comparator(sort))
    }
}
