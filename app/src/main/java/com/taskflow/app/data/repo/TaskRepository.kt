package com.taskflow.app.data.repo

import androidx.room.withTransaction
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.db.CategoryEntity
import com.taskflow.app.data.db.ReminderEntity
import com.taskflow.app.data.db.TaskCategoryEntity
import com.taskflow.app.data.db.TaskEntity
import com.taskflow.app.domain.Activity
import com.taskflow.app.domain.ActivityLogic
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class ActivityDraft(
    val title: String,
    val description: String = "",
    val dueDate: Long? = null,
    val dueTime: Int? = null,
    val reminderAt: Long? = null,
    val recurrence: Recurrence = Recurrence.NONE,
    val interval: Int = 1,
    val unit: RecurrenceUnit = RecurrenceUnit.DAY,
    val categoryIds: List<Long> = emptyList(),
    val completed: Boolean = false,
    val completedAt: Long? = null,
)

/** Everything needed to undo a delete. */
data class DeletedActivity(val task: TaskEntity, val categories: List<TaskCategoryEntity>, val reminders: List<ReminderEntity>)

/** Result of completing an activity; a repeating one spawns its next occurrence. */
data class CompletionResult(val id: Long, val nextId: Long?, val nextDate: Long?)

class TaskRepository(private val db: AppDatabase, private val scheduler: ReminderScheduler) {
    private val taskDao = db.taskDao()
    private val categoryDao = db.categoryDao()
    private val linkDao = db.taskCategoryDao()
    private val reminderDao = db.reminderDao()

    val categories: Flow<List<Category>> = categoryDao.observeAll().map { list -> list.map { Category(it.id, it.name, it.color, it.position) } }

    val activities: Flow<List<Activity>> = combine(
        taskDao.observeAll(), categories, linkDao.observeAll(), reminderDao.observeAll(),
    ) { tasks, cats, links, reminders ->
        val catMap = cats.associateBy { it.id }
        val linksByTask = links.groupBy { it.taskId }
        val now = System.currentTimeMillis()
        val remindersByTask = reminders.groupBy { it.taskId }
        tasks.map { t ->
            val r = remindersByTask[t.id].orEmpty().map { it.triggerAt }.sorted()
            Activity(
                id = t.id, title = t.title, description = t.description,
                categories = linksByTask[t.id].orEmpty().mapNotNull { catMap[it.categoryId] }.sortedBy { it.position },
                dueDate = t.dueDate, dueTime = t.dueTime,
                completed = t.status == TaskStatus.COMPLETED,
                createdAt = t.createdAt, updatedAt = t.updatedAt, completedAt = t.completedAt,
                reminderAt = r.firstOrNull { it > now } ?: r.lastOrNull(),
                recurrence = t.recurrence, interval = t.recurrenceInterval, unit = t.recurrenceUnit,
            )
        }
    }

    suspend fun save(id: Long?, d: ActivityDraft): Long {
        val now = System.currentTimeMillis()
        val taskId = db.withTransaction {
            val status = if (d.completed) TaskStatus.COMPLETED else TaskStatus.NOT_STARTED
            val existing = id?.let { taskDao.get(it) }
            val taskId = if (existing == null) {
                taskDao.insert(
                    TaskEntity(
                        title = d.title.trim(), description = d.description.trim(), dueDate = d.dueDate, dueTime = d.dueTime,
                        status = status, createdAt = now, updatedAt = now, completedAt = if (d.completed) (d.completedAt ?: now) else null,
                        recurrence = d.recurrence, recurrenceInterval = d.interval.coerceAtLeast(1), recurrenceUnit = d.unit,
                    )
                )
            } else {
                taskDao.update(
                    existing.copy(
                        title = d.title.trim(), description = d.description.trim(), dueDate = d.dueDate, dueTime = d.dueTime,
                        status = status, updatedAt = now,
                        completedAt = if (d.completed) (existing.completedAt ?: now) else null,
                        recurrence = d.recurrence, recurrenceInterval = d.interval.coerceAtLeast(1), recurrenceUnit = d.unit,
                        categoryId = null,
                    )
                )
                existing.id
            }
            linkDao.clear(taskId)
            linkDao.insertAll(d.categoryIds.distinct().map { TaskCategoryEntity(taskId, it) })
            if (existing != null) reminderDao.getFor(taskId).forEach { scheduler.cancelReminder(it.id) }
            reminderDao.clear(taskId)
            d.reminderAt?.let { reminderDao.insert(ReminderEntity(taskId = taskId, triggerAt = it)) }
            taskId
        }
        scheduler.rescheduleTask(taskId)
        return taskId
    }

    /** Marks complete or pending. Completing a repeating activity creates its next occurrence. */
    suspend fun setCompleted(id: Long, completed: Boolean): CompletionResult? {
        val t = taskDao.get(id) ?: return null
        val wasCompleted = t.status == TaskStatus.COMPLETED
        if (wasCompleted == completed) return CompletionResult(id, null, null)
        val now = System.currentTimeMillis()
        var nextId: Long? = null
        var nextDate: Long? = null
        db.withTransaction {
            taskDao.update(
                t.copy(
                    status = if (completed) TaskStatus.COMPLETED else TaskStatus.NOT_STARTED,
                    completedAt = if (completed) now else null, updatedAt = now,
                )
            )
            if (completed && t.recurrence != Recurrence.NONE) {
                val next = ActivityLogic.nextOccurrence(t.dueDate, DateUtils.today(), t.recurrence, t.recurrenceInterval, t.recurrenceUnit)
                val shiftDays = next - (t.dueDate ?: DateUtils.today())
                val newId = taskDao.insert(
                    t.copy(id = 0, dueDate = next, status = TaskStatus.NOT_STARTED, completedAt = null, createdAt = now, updatedAt = now)
                )
                linkDao.insertAll(linkDao.getFor(id).map { TaskCategoryEntity(newId, it.categoryId) })
                reminderDao.getFor(id).maxByOrNull { it.triggerAt }?.let { r ->
                    reminderDao.insert(ReminderEntity(taskId = newId, triggerAt = r.triggerAt + shiftDays * 86_400_000L))
                }
                // The finished occurrence no longer repeats; the new one carries the rule forward.
                taskDao.update(taskDao.get(id)!!.copy(recurrence = Recurrence.NONE))
                nextId = newId; nextDate = next
            }
        }
        if (completed) { scheduler.cancelTaskAlarms(id); scheduler.cancelNotification(id) } else scheduler.rescheduleTask(id)
        nextId?.let { scheduler.rescheduleTask(it) }
        return CompletionResult(id, nextId, nextDate)
    }

    /** Reverts a completion, including removing a spawned next occurrence. */
    suspend fun undoCompletion(result: CompletionResult, original: Activity) {
        result.nextId?.let { delete(it) }
        val t = taskDao.get(result.id) ?: return
        taskDao.update(
            t.copy(status = TaskStatus.NOT_STARTED, completedAt = null, recurrence = original.recurrence,
                recurrenceInterval = original.interval, recurrenceUnit = original.unit)
        )
        scheduler.rescheduleTask(result.id)
    }

    suspend fun delete(id: Long): DeletedActivity? {
        val t = taskDao.get(id) ?: return null
        val snapshot = DeletedActivity(t, linkDao.getFor(id), reminderDao.getFor(id))
        scheduler.cancelTaskAlarms(id)
        scheduler.cancelNotification(id)
        taskDao.delete(id)
        return snapshot
    }

    suspend fun restore(d: DeletedActivity) {
        db.withTransaction {
            taskDao.insertAll(listOf(d.task))
            linkDao.insertAll(d.categories)
            reminderDao.insertAll(d.reminders)
        }
        scheduler.rescheduleTask(d.task.id)
    }

    suspend fun createCategory(name: String, color: Long): Long =
        categoryDao.insert(CategoryEntity(name = name.trim(), color = color, position = categoryDao.nextPosition()))

    suspend fun updateCategory(id: Long, name: String, color: Long) = categoryDao.update(id, name.trim(), color)
    suspend fun deleteCategory(id: Long) = categoryDao.delete(id)

    /** First-run starter content. Skipped when any data already exists (e.g. upgraded installs). */
    suspend fun seedIfEmpty() {
        if (categoryDao.count() > 0 || taskDao.getAll().isNotEmpty()) return
        categoryDao.insertAll(SampleData.defaultCategories())
        val cats = categoryDao.getAll().associateBy { it.name }
        SampleData.activities(cats).forEach { save(null, it) }
    }
}
