package com.taskflow.app.domain

import java.time.LocalDate

data class ActivityGroup(val key: String, val title: String, val overdue: Boolean, val color: Long?, val items: List<Activity>)

/** Pure filtering, grouping and recurrence rules, shared by the UI and covered by unit tests. */
object ActivityLogic {

    fun matches(a: Activity, f: ActivityFilter): Boolean {
        when (f.completion) {
            CompletionFilter.PENDING -> if (a.completed) return false
            CompletionFilter.COMPLETED -> if (!a.completed) return false
            CompletionFilter.ALL -> Unit
        }
        if (f.categoryIds.isNotEmpty() && a.categories.none { it.id in f.categoryIds }) return false
        if (f.dateFrom != null && (a.dueDate == null || a.dueDate < f.dateFrom)) return false
        if (f.dateTo != null && (a.dueDate == null || a.dueDate > f.dateTo)) return false
        return true
    }

    /** Pending first, then by due moment (undated last), then oldest first. */
    val order: Comparator<Activity> = compareBy<Activity>({ it.completed }, { it.dueDate == null })
        .thenBy { a -> a.dueDate?.let { DateUtils.dueInstant(it, a.dueTime) } ?: 0L }
        .thenBy { it.createdAt }

    fun filter(all: List<Activity>, f: ActivityFilter): List<Activity> = all.filter { matches(it, f) }.sortedWith(order)

    fun groupByDate(items: List<Activity>, today: Long = DateUtils.today(), now: Long = System.currentTimeMillis()): List<ActivityGroup> {
        val buckets = linkedMapOf<String, MutableList<Activity>>()
        val titles = mutableMapOf<String, String>()
        fun put(key: String, title: String, a: Activity) { buckets.getOrPut(key) { mutableListOf() }.add(a); titles[key] = title }
        val ordered = listOf("overdue", "today", "tomorrow", "upcoming", "later", "earlier", "none")
        items.forEach { a ->
            val d = a.dueDate
            when {
                DateUtils.isOverdue(a, now) -> put("overdue", "Overdue", a)
                d == null -> put("none", "No date", a)
                d == today -> put("today", "Today", a)
                d == today + 1 -> put("tomorrow", "Tomorrow", a)
                d in (today + 2)..(today + 7) -> put("upcoming", "Upcoming", a)
                d > today + 7 -> put("later", "Later", a)
                else -> put("earlier", "Earlier", a)   // completed items from past days
            }
        }
        return ordered.filter { it in buckets }.map { k -> ActivityGroup(k, titles[k]!!, k == "overdue", null, buckets[k]!!) }
    }

    /** An activity with several categories appears under each of them. */
    fun groupByCategory(items: List<Activity>, categories: List<Category>): List<ActivityGroup> {
        val groups = categories.mapNotNull { c ->
            val list = items.filter { a -> a.categories.any { it.id == c.id } }
            if (list.isEmpty()) null else ActivityGroup("c${c.id}", c.name, false, c.color, list)
        }
        val none = items.filter { it.categories.isEmpty() }
        return if (none.isEmpty()) groups else groups + ActivityGroup("none", "No category", false, null, none)
    }

    fun nextDate(from: LocalDate, recurrence: Recurrence, interval: Int, unit: RecurrenceUnit): LocalDate {
        val n = interval.coerceAtLeast(1).toLong()
        return when (recurrence) {
            Recurrence.NONE -> from
            Recurrence.DAILY -> from.plusDays(1)
            Recurrence.WEEKLY -> from.plusWeeks(1)
            Recurrence.MONTHLY -> from.plusMonths(1)
            Recurrence.YEARLY -> from.plusYears(1)
            Recurrence.CUSTOM -> when (unit) {
                RecurrenceUnit.DAY -> from.plusDays(n)
                RecurrenceUnit.WEEK -> from.plusWeeks(n)
                RecurrenceUnit.MONTH -> from.plusMonths(n)
                RecurrenceUnit.YEAR -> from.plusYears(n)
            }
        }
    }

    /** Next occurrence after completing: steps from the due date (or today) until it is today or later. */
    fun nextOccurrence(dueDate: Long?, today: Long, recurrence: Recurrence, interval: Int, unit: RecurrenceUnit): Long {
        var d = LocalDate.ofEpochDay(dueDate ?: today)
        val t = LocalDate.ofEpochDay(today)
        var guard = 0
        do { d = nextDate(d, recurrence, interval, unit); guard++ } while (d.isBefore(t) && guard < 10_000)
        return d.toEpochDay()
    }

    fun recurrenceLabel(r: Recurrence, interval: Int, unit: RecurrenceUnit): String =
        if (r != Recurrence.CUSTOM) r.label
        else if (interval <= 1) "Every ${unit.singular}" else "Every $interval ${unit.plural}"
}
