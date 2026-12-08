package com.taskflow.app

import com.taskflow.app.domain.Category
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.SeriesInfo
import com.taskflow.app.domain.Subtask
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus

val WORK = Category(1, "c-work", "Work", 0xFF4F6BD8, "work", 0)
val HOME = Category(2, "c-home", "Home", 0xFF2F9E7A, "home", 1)

fun task(
    id: Long,
    title: String = "Task $id",
    due: Long? = null,
    time: Int? = null,
    status: TaskStatus = TaskStatus.NOT_STARTED,
    priority: Priority = Priority.MEDIUM,
    categories: List<Category> = emptyList(),
    important: Boolean = false,
    archived: Boolean = false,
    description: String = "",
    subtasks: List<Subtask> = emptyList(),
    rule: RecurrenceRule? = null,
    createdAt: Long = id * 1000,
    completedAt: Long? = if (status.isDone) id * 1000 else null,
    reminderAt: Long? = null,
) = TaskItem(
    id = id, uuid = "uuid-$id", title = title, description = description, dueDate = due, dueTime = time, reminderAt = reminderAt,
    priority = priority, status = status, important = important, archived = archived, categories = categories, subtasks = subtasks,
    series = rule?.let { SeriesInfo(id * 10, it, due, 1, "series-$id") }, createdAt = createdAt, updatedAt = createdAt, completedAt = completedAt,
)
