package com.taskflow.app.domain

data class TaskGroup(val key: String, val title: String, val overdue: Boolean, val color: Long?, val items: List<TaskItem>)

/** Pure filtering, searching, sorting and grouping shared by every list in the app. Unit tested. */
object TaskLogic {

    fun inView(t: TaskItem, view: TaskView, today: Long, now: Long): Boolean = when (view) {
        TaskView.ARCHIVED -> t.archived
        TaskView.COMPLETED -> !t.archived && t.completed
        else -> !t.archived && !t.completed && when (view) {
            TaskView.ALL -> true
            TaskView.TODAY -> t.dueDate == today
            TaskView.UPCOMING -> t.dueDate != null && t.dueDate > today
            TaskView.OVERDUE -> DateUtils.isOverdue(t, now)
            TaskView.IMPORTANT -> t.important
            else -> false
        }
    }

    fun matchesSearch(t: TaskItem, q: String): Boolean {
        val s = q.trim()
        if (s.isEmpty()) return true
        return s.split(Regex("\\s+")).all { w ->
            t.title.contains(w, true) || t.description.contains(w, true) || t.subtasks.any { it.title.contains(w, true) }
        }
    }

    fun matchesFilter(t: TaskItem, f: TaskFilter, today: Long, now: Long): Boolean {
        if (f.categoryIds.isNotEmpty() && t.categories.none { it.id in f.categoryIds }) return false
        if (f.dateFrom != null && (t.dueDate == null || t.dueDate < f.dateFrom)) return false
        if (f.dateTo != null && (t.dueDate == null || t.dueDate > f.dateTo)) return false
        if (f.priorities.isNotEmpty() && t.priority !in f.priorities) return false
        if (f.statuses.isNotEmpty() && normalized(t.status) !in f.statuses) return false
        if (f.recurring != null && t.repeats != f.recurring) return false
        if (f.scheduled != null && (t.dueDate != null) != f.scheduled) return false
        if (f.timings.isNotEmpty()) {
            val ok = f.timings.any {
                when (it) {
                    Timing.OVERDUE -> DateUtils.isOverdue(t, now)
                    Timing.UPCOMING -> !t.completed && t.dueDate != null && t.dueDate >= today && !DateUtils.isOverdue(t, now)
                    Timing.COMPLETED -> t.completed
                }
            }
            if (!ok) return false
        }
        return true
    }

    private fun normalized(s: TaskStatus) = if (s == TaskStatus.ON_HOLD) TaskStatus.NOT_STARTED else s

    fun comparator(sort: SortField, view: TaskView): Comparator<TaskItem> {
        val due = compareBy<TaskItem>({ it.dueDate == null }, { t -> t.dueDate?.let { DateUtils.dueInstant(it, t.dueTime) } ?: 0L })
        val base = when (sort) {
            SortField.DUE -> due.thenByDescending { it.priority.rank }
            SortField.PRIORITY -> compareByDescending<TaskItem> { it.priority.rank }.then(due)
            SortField.CREATED -> compareByDescending { it.createdAt }
            SortField.TITLE -> compareBy { it.title.lowercase() }
        }
        val c = if (view == TaskView.COMPLETED) compareByDescending<TaskItem> { it.completedAt ?: it.updatedAt }
        else compareBy<TaskItem> { it.completed }.then(base)
        return c.thenBy { it.createdAt }
    }

    /** True when a filter already decides what's shown, so the view's own status rule shouldn't hide completed work. */
    private fun filterIncludesDone(f: TaskFilter) =
        Timing.COMPLETED in f.timings || f.statuses.any { it.isDone }

    fun apply(all: List<TaskItem>, q: TaskQuery, today: Long = DateUtils.today(), now: Long = System.currentTimeMillis()): List<TaskItem> {
        val searching = q.search.isNotBlank()
        return all.asSequence()
            .filter { t ->
                when {
                    // Global search spans every list except the archive.
                    searching && q.view == TaskView.ALL -> !t.archived
                    q.view == TaskView.ALL && filterIncludesDone(q.filter) -> !t.archived
                    q.includeCompleted && t.completed && q.view != TaskView.COMPLETED && q.view != TaskView.ARCHIVED ->
                        inView(t.copy(status = TaskStatus.NOT_STARTED), q.view, today, now)
                    else -> inView(t, q.view, today, now)
                }
            }
            .filter { matchesSearch(it, q.search) && matchesFilter(it, q.filter, today, now) }
            .sortedWith(comparator(q.sort, q.view))
            .toList()
    }

    fun group(items: List<TaskItem>, grouping: Grouping, categories: List<Category>, view: TaskView, today: Long = DateUtils.today(), now: Long = System.currentTimeMillis()): List<TaskGroup> =
        when {
            grouping == Grouping.NONE || items.isEmpty() -> if (items.isEmpty()) emptyList() else listOf(TaskGroup("all", "", false, null, items))
            grouping == Grouping.CATEGORY -> groupByCategory(items, categories)
            view == TaskView.COMPLETED -> groupByCompletion(items, today)
            else -> groupByDate(items, today, now)
        }

    fun groupByDate(items: List<TaskItem>, today: Long, now: Long): List<TaskGroup> {
        val order = listOf("overdue", "today", "tomorrow", "week", "later", "none", "done")
        val titles = mapOf(
            "overdue" to "Overdue", "today" to "Today", "tomorrow" to "Tomorrow", "week" to "Next 7 days",
            "later" to "Later", "none" to "No date", "done" to "Completed",
        )
        val buckets = items.groupBy { t ->
            val d = t.dueDate
            when {
                t.completed -> "done"
                DateUtils.isOverdue(t, now) -> "overdue"
                d == null -> "none"
                d <= today -> "today"
                d == today + 1 -> "tomorrow"
                d <= today + 7 -> "week"
                else -> "later"
            }
        }
        return order.filter { it in buckets }.map { TaskGroup(it, titles.getValue(it), it == "overdue", null, buckets.getValue(it)) }
    }

    private fun groupByCompletion(items: List<TaskItem>, today: Long): List<TaskGroup> {
        val zone = java.time.ZoneId.systemDefault()
        fun day(t: TaskItem) = java.time.Instant.ofEpochMilli(t.completedAt ?: t.updatedAt).atZone(zone).toLocalDate().toEpochDay()
        val buckets = linkedMapOf<String, MutableList<TaskItem>>()
        items.forEach { t ->
            val d = day(t)
            val k = when {
                d >= today -> "Today"
                d == today - 1 -> "Yesterday"
                d > today - 7 -> "This week"
                d > today - 31 -> "This month"
                else -> "Earlier"
            }
            buckets.getOrPut(k) { mutableListOf() }.add(t)
        }
        return buckets.map { (k, v) -> TaskGroup("c-$k", k, false, null, v) }
    }

    /** A task with several categories appears under each of them. */
    fun groupByCategory(items: List<TaskItem>, categories: List<Category>): List<TaskGroup> {
        val groups = categories.mapNotNull { c ->
            val list = items.filter { t -> t.categories.any { it.id == c.id } }
            if (list.isEmpty()) null else TaskGroup("cat${c.id}", c.name, false, c.color, list)
        }
        val none = items.filter { it.categories.isEmpty() }
        return if (none.isEmpty()) groups else groups + TaskGroup("cat-none", "No category", false, null, none)
    }

    fun counts(all: List<TaskItem>, today: Long = DateUtils.today(), now: Long = System.currentTimeMillis()): Map<TaskView, Int> =
        TaskView.entries.associateWith { v -> all.count { inView(it, v, today, now) } }
}
