package com.taskflow.app.data.repo

import androidx.room.withTransaction
import com.taskflow.app.data.db.ActivityEntity
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.db.AttachmentEntity
import com.taskflow.app.data.db.CategoryEntity
import com.taskflow.app.data.db.ReminderEntity
import com.taskflow.app.data.db.SavedViewEntity
import com.taskflow.app.data.db.TaskEntity
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.format.DateTimeFormatter

data class SubtaskDraft(val id: Long? = null, val title: String, val done: Boolean = false)

data class TaskDraft(
    val title: String,
    val description: String = "",
    val categoryId: Long? = null,
    val dueDate: Long? = null,
    val dueTime: Int? = null,
    val priority: Priority = Priority.MEDIUM,
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val reminders: List<Long> = emptyList(),
    val subtasks: List<SubtaskDraft> = emptyList(),
    val parentId: Long? = null,
    val completedAt: Long? = null,
)

@Serializable
data class TaskSnapshot(
    val tasks: List<TaskEntity>,
    val reminders: List<ReminderEntity>,
    val attachments: List<AttachmentEntity>,
    val activities: List<ActivityEntity>,
)

data class SavedView(val id: Long, val name: String, val filter: TaskFilter)

object ActivityType {
    const val CREATED = "created"
    const val UPDATED = "updated"
    const val STATUS = "status"
    const val COMPLETED = "completed"
    const val RESCHEDULED = "rescheduled"
    const val SUBTASK = "subtask"
    const val ARCHIVED = "archived"
    const val REMINDER = "reminder"
    const val ATTACHMENT = "attachment"
    const val DUPLICATED = "duplicated"
}

class TaskRepository(
    private val db: AppDatabase,
    private val scheduler: ReminderScheduler,
) {
    private val taskDao = db.taskDao()
    private val categoryDao = db.categoryDao()
    private val reminderDao = db.reminderDao()
    private val attachmentDao = db.attachmentDao()
    private val activityDao = db.activityDao()
    private val savedViewDao = db.savedViewDao()
    private val json = Json { ignoreUnknownKeys = true }

    val categories: Flow<List<Category>> = categoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    val tasks: Flow<List<TaskItem>> = combine(
        taskDao.observeAll(), categories, reminderDao.observeAll(), attachmentDao.observeCounts(),
    ) { tasks, cats, reminders, attachments ->
        val catMap = cats.associateBy { it.id }
        val byId = tasks.associateBy { it.id }
        val children = tasks.filter { it.parentId != null }.groupBy { it.parentId!! }
        val reminderCounts = reminders.groupingBy { it.taskId }.eachCount()
        val attachCounts = attachments.associate { it.taskId to it.count }
        tasks.map { t ->
            val kids = children[t.id].orEmpty().filter { it.status != TaskStatus.CANCELLED }
            TaskItem(
                id = t.id, parentId = t.parentId, parentTitle = t.parentId?.let { byId[it]?.title },
                title = t.title, description = t.description,
                category = t.categoryId?.let { catMap[it] },
                dueDate = t.dueDate, dueTime = t.dueTime, priority = t.priority, status = t.status,
                createdAt = t.createdAt, updatedAt = t.updatedAt, completedAt = t.completedAt,
                archived = t.archived, position = t.position,
                subtaskTotal = kids.size, subtaskDone = kids.count { it.status == TaskStatus.COMPLETED },
                reminderCount = reminderCounts[t.id] ?: 0, attachmentCount = attachCounts[t.id] ?: 0,
            )
        }
    }

    val savedViews: Flow<List<SavedView>> = savedViewDao.observeAll().map { list ->
        list.mapNotNull { v -> runCatching { SavedView(v.id, v.name, json.decodeFromString<TaskFilter>(v.filterJson)) }.getOrNull() }
    }

    fun observeTask(id: Long): Flow<TaskItem?> = tasks.map { list -> list.firstOrNull { it.id == id } }.distinctUntilChanged()
    fun observeSubtasks(parentId: Long): Flow<List<TaskItem>> =
        tasks.map { list -> list.filter { it.parentId == parentId }.sortedWith(compareBy({ it.position }, { it.id })) }.distinctUntilChanged()
    fun observeReminders(taskId: Long) = reminderDao.observeFor(taskId)
    fun observeAttachments(taskId: Long) = attachmentDao.observeFor(taskId)
    fun observeActivity(taskId: Long) = activityDao.observeFor(taskId)

    suspend fun getTask(id: Long) = taskDao.get(id)
    suspend fun getChildren(id: Long) = taskDao.children(id)
    suspend fun getReminders(id: Long) = reminderDao.getFor(id)

    private suspend fun log(taskId: Long, type: String, message: String) {
        activityDao.insert(ActivityEntity(taskId = taskId, type = type, message = message))
    }

    // ---------------------------------------------------------------- tasks

    suspend fun createTask(draft: TaskDraft): Long {
        val id = db.withTransaction {
            val now = System.currentTimeMillis()
            val status = draft.status
            val id = taskDao.insert(
                TaskEntity(
                    parentId = draft.parentId, title = draft.title.trim(), description = draft.description.trim(),
                    categoryId = draft.categoryId, dueDate = draft.dueDate, dueTime = draft.dueTime,
                    priority = draft.priority, status = status, createdAt = now, updatedAt = now,
                    completedAt = if (status == TaskStatus.COMPLETED) (draft.completedAt ?: now) else null,
                    position = taskDao.nextPosition(draft.parentId),
                )
            )
            log(id, ActivityType.CREATED, "Task created")
            draft.reminders.distinct().forEach { reminderDao.insert(ReminderEntity(taskId = id, triggerAt = it)) }
            draft.subtasks.filter { it.title.isNotBlank() }.forEachIndexed { index, s ->
                taskDao.insert(
                    TaskEntity(
                        parentId = id, title = s.title.trim(), categoryId = draft.categoryId, priority = draft.priority,
                        status = if (s.done) TaskStatus.COMPLETED else TaskStatus.NOT_STARTED,
                        completedAt = if (s.done) now else null, position = index, createdAt = now, updatedAt = now,
                    )
                )
            }
            if (draft.parentId != null) log(draft.parentId, ActivityType.SUBTASK, "Subtask added: ${draft.title.trim()}")
            id
        }
        draft.parentId?.let { syncParentStatus(it) }
        scheduler.rescheduleTask(id)
        return id
    }

    suspend fun updateTask(id: Long, draft: TaskDraft) {
        val old = taskDao.get(id) ?: return
        db.withTransaction {
            val now = System.currentTimeMillis()
            val updated = old.copy(
                title = draft.title.trim(), description = draft.description.trim(), categoryId = draft.categoryId,
                dueDate = draft.dueDate, dueTime = draft.dueTime, priority = draft.priority, status = draft.status,
                updatedAt = now,
                completedAt = when {
                    draft.status == TaskStatus.COMPLETED && old.status != TaskStatus.COMPLETED -> now
                    draft.status != TaskStatus.COMPLETED -> null
                    else -> old.completedAt
                },
            )
            taskDao.update(updated)
            describeChanges(old, updated).forEach { (type, msg) -> log(id, type, msg) }

            // Reminders: replace with the draft set.
            val existing = reminderDao.getFor(id)
            val wanted = draft.reminders.distinct()
            existing.filter { it.triggerAt !in wanted }.forEach { scheduler.cancelReminder(it.id); reminderDao.delete(it.id) }
            wanted.filter { w -> existing.none { it.triggerAt == w } }.forEach { reminderDao.insert(ReminderEntity(taskId = id, triggerAt = it)) }

            // Subtasks: diff against existing children.
            val children = taskDao.children(id)
            val keptIds = draft.subtasks.mapNotNull { it.id }.toSet()
            children.filter { it.id !in keptIds }.forEach {
                taskDao.delete(it); log(id, ActivityType.SUBTASK, "Subtask removed: ${it.title}")
            }
            draft.subtasks.filter { it.title.isNotBlank() }.forEachIndexed { index, s ->
                val existingChild = s.id?.let { sid -> children.firstOrNull { it.id == sid } }
                if (existingChild == null) {
                    taskDao.insert(
                        TaskEntity(
                            parentId = id, title = s.title.trim(), categoryId = draft.categoryId, priority = draft.priority,
                            status = if (s.done) TaskStatus.COMPLETED else TaskStatus.NOT_STARTED,
                            completedAt = if (s.done) now else null, position = index, createdAt = now, updatedAt = now,
                        )
                    )
                    log(id, ActivityType.SUBTASK, "Subtask added: ${s.title.trim()}")
                } else {
                    val newStatus = when {
                        s.done -> TaskStatus.COMPLETED
                        existingChild.status == TaskStatus.COMPLETED -> TaskStatus.NOT_STARTED
                        else -> existingChild.status
                    }
                    if (existingChild.title != s.title.trim() || existingChild.position != index || existingChild.status != newStatus) {
                        taskDao.update(
                            existingChild.copy(
                                title = s.title.trim(), position = index, status = newStatus, updatedAt = now,
                                completedAt = if (newStatus == TaskStatus.COMPLETED) (existingChild.completedAt ?: now) else null,
                            )
                        )
                    }
                }
            }
        }
        old.parentId?.let { syncParentStatus(it) }
        scheduler.rescheduleTask(id)
    }

    private fun describeChanges(old: TaskEntity, new: TaskEntity): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val fields = mutableListOf<String>()
        if (old.title != new.title) fields += "title"
        if (old.description != new.description) fields += "notes"
        if (old.categoryId != new.categoryId) fields += "category"
        if (old.priority != new.priority) out += ActivityType.UPDATED to "Priority changed to ${new.priority.label}"
        if (old.status != new.status) out += statusMessage(new.status)
        if (old.dueDate != new.dueDate || old.dueTime != new.dueTime) out += ActivityType.RESCHEDULED to dueMessage(new.dueDate, new.dueTime)
        if (fields.isNotEmpty()) out += ActivityType.UPDATED to "Updated ${fields.joinToString(", ")}"
        return out
    }

    private fun statusMessage(s: TaskStatus) =
        (if (s == TaskStatus.COMPLETED) ActivityType.COMPLETED else ActivityType.STATUS) to "Status changed to ${s.label}"

    private fun dueMessage(date: Long?, time: Int?): String {
        if (date == null) return "Due date removed"
        val d = DateUtils.dateOf(date).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
        val t = time?.let { " at " + DateUtils.timeOf(it).format(DateTimeFormatter.ofPattern("HH:mm")) } ?: ""
        return "Due date set to $d$t"
    }

    suspend fun setStatus(id: Long, status: TaskStatus) {
        val old = taskDao.get(id) ?: return
        if (old.status == status) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            taskDao.update(old.copy(status = status, updatedAt = now, completedAt = if (status == TaskStatus.COMPLETED) now else null))
            log(id, statusMessage(status).first, statusMessage(status).second)
            if (status == TaskStatus.COMPLETED) {
                // Completing a parent completes every open subtask beneath it.
                completeDescendants(id, now)
            }
        }
        old.parentId?.let { syncParentStatus(it) }
        scheduler.rescheduleTask(id)
        if (status.isClosed) scheduler.cancelNotification(id)
    }

    private suspend fun completeDescendants(id: Long, now: Long) {
        taskDao.children(id).forEach { child ->
            if (!child.status.isClosed) {
                taskDao.update(child.copy(status = TaskStatus.COMPLETED, completedAt = now, updatedAt = now))
                scheduler.cancelTaskAlarms(child.id)
            }
            completeDescendants(child.id, now)
        }
    }

    suspend fun toggleComplete(id: Long) {
        val t = taskDao.get(id) ?: return
        setStatus(id, if (t.status == TaskStatus.COMPLETED) TaskStatus.NOT_STARTED else TaskStatus.COMPLETED)
    }

    /** Keeps the parent's status consistent with its subtasks' progress. */
    private suspend fun syncParentStatus(parentId: Long) {
        val parent = taskDao.get(parentId) ?: return
        val kids = taskDao.children(parentId).filter { it.status != TaskStatus.CANCELLED }
        if (kids.isEmpty()) return
        val done = kids.count { it.status == TaskStatus.COMPLETED }
        val started = kids.any { it.status == TaskStatus.COMPLETED || it.status == TaskStatus.IN_PROGRESS }
        val now = System.currentTimeMillis()
        when {
            parent.status == TaskStatus.NOT_STARTED && started -> {
                taskDao.update(parent.copy(status = TaskStatus.IN_PROGRESS, updatedAt = now))
                log(parentId, ActivityType.STATUS, "Status changed to In progress (subtask activity)")
            }
            parent.status == TaskStatus.COMPLETED && done < kids.size -> {
                taskDao.update(parent.copy(status = TaskStatus.IN_PROGRESS, completedAt = null, updatedAt = now))
                log(parentId, ActivityType.STATUS, "Reopened because a subtask was reopened")
            }
            else -> taskDao.update(parent.copy(updatedAt = now))
        }
        if (done == kids.size && parent.status != TaskStatus.COMPLETED) {
            log(parentId, ActivityType.SUBTASK, "All ${kids.size} subtasks completed")
        }
        parent.parentId?.let { syncParentStatus(it) }
    }

    suspend fun reschedule(id: Long, date: Long?, time: Int?) {
        val old = taskDao.get(id) ?: return
        taskDao.update(old.copy(dueDate = date, dueTime = if (date == null) null else time, updatedAt = System.currentTimeMillis()))
        log(id, ActivityType.RESCHEDULED, dueMessage(date, if (date == null) null else time))
        scheduler.rescheduleTask(id)
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val old = taskDao.get(id) ?: return
        taskDao.update(old.copy(archived = archived, updatedAt = System.currentTimeMillis()))
        log(id, ActivityType.ARCHIVED, if (archived) "Task archived" else "Task restored from archive")
        if (archived) scheduler.cancelTaskAlarms(id) else scheduler.rescheduleTask(id)
    }

    suspend fun duplicate(id: Long): Long? {
        val source = taskDao.get(id) ?: return null
        val newId = db.withTransaction { copyTree(source, source.parentId, "${source.title} (copy)", isRoot = true) }
        scheduler.rescheduleTask(newId)
        return newId
    }

    private suspend fun copyTree(source: TaskEntity, parentId: Long?, title: String, isRoot: Boolean): Long {
        val now = System.currentTimeMillis()
        val newId = taskDao.insert(
            source.copy(
                id = 0, parentId = parentId, title = title, createdAt = now, updatedAt = now,
                position = if (isRoot) taskDao.nextPosition(parentId) else source.position, archived = false,
            )
        )
        log(newId, ActivityType.DUPLICATED, "Duplicated from \"${source.title}\"")
        reminderDao.getFor(source.id).filter { it.triggerAt > now }.forEach { reminderDao.insert(it.copy(id = 0, taskId = newId)) }
        attachmentDao.getFor(source.id).forEach { attachmentDao.insert(it.copy(id = 0, taskId = newId, addedAt = now)) }
        taskDao.children(source.id).forEach { copyTree(it, newId, it.title, isRoot = false) }
        return newId
    }

    suspend fun delete(id: Long): TaskSnapshot? {
        val root = taskDao.get(id) ?: return null
        val snapshot = snapshot(root)
        snapshot.tasks.forEach { scheduler.cancelTaskAlarms(it.id) }
        taskDao.delete(root)
        root.parentId?.let {
            log(it, ActivityType.SUBTASK, "Subtask deleted: ${root.title}")
            syncParentStatus(it)
        }
        return snapshot
    }

    private suspend fun snapshot(root: TaskEntity): TaskSnapshot {
        val all = mutableListOf<TaskEntity>()
        suspend fun walk(t: TaskEntity) { all += t; taskDao.children(t.id).forEach { walk(it) } }
        walk(root)
        return TaskSnapshot(
            tasks = all,
            reminders = all.flatMap { reminderDao.getFor(it.id) },
            attachments = all.flatMap { attachmentDao.getFor(it.id) },
            activities = all.flatMap { activityDao.getFor(it.id) },
        )
    }

    suspend fun restore(snapshot: TaskSnapshot) {
        db.withTransaction {
            taskDao.insertAll(snapshot.tasks) // parents come before children in the snapshot
            reminderDao.insertAll(snapshot.reminders)
            attachmentDao.insertAll(snapshot.attachments)
            activityDao.insertAll(snapshot.activities)
        }
        snapshot.tasks.firstOrNull()?.parentId?.let { syncParentStatus(it) }
        snapshot.tasks.forEach { scheduler.rescheduleTask(it.id) }
    }

    // ------------------------------------------------------------- subtasks

    suspend fun addSubtask(parentId: Long, title: String): Long? {
        val parent = taskDao.get(parentId) ?: return null
        if (title.isBlank()) return null
        return createTask(TaskDraft(title = title, parentId = parentId, categoryId = parent.categoryId, priority = parent.priority))
    }

    suspend fun reorderSubtasks(parentId: Long, orderedIds: List<Long>) {
        val children = taskDao.children(parentId).associateBy { it.id }
        val updates = orderedIds.mapIndexedNotNull { index, id -> children[id]?.takeIf { it.position != index }?.copy(position = index) }
        if (updates.isNotEmpty()) {
            taskDao.updateAll(updates)
            log(parentId, ActivityType.SUBTASK, "Subtasks reordered")
        }
    }

    // ------------------------------------------------------------ reminders

    suspend fun addReminder(taskId: Long, at: Long) {
        if (reminderDao.getFor(taskId).any { it.triggerAt == at }) return
        reminderDao.insert(ReminderEntity(taskId = taskId, triggerAt = at))
        log(taskId, ActivityType.REMINDER, "Reminder added")
        scheduler.rescheduleTask(taskId)
    }

    suspend fun deleteReminder(reminder: ReminderEntity) {
        scheduler.cancelReminder(reminder.id)
        reminderDao.delete(reminder.id)
        log(reminder.taskId, ActivityType.REMINDER, "Reminder removed")
    }

    // ---------------------------------------------------------- attachments

    suspend fun addAttachment(taskId: Long, uri: String, name: String, mime: String?, size: Long) {
        attachmentDao.insert(AttachmentEntity(taskId = taskId, uri = uri, name = name, mimeType = mime, size = size))
        log(taskId, ActivityType.ATTACHMENT, "Attached $name")
        touch(taskId)
    }

    suspend fun deleteAttachment(a: AttachmentEntity) {
        attachmentDao.delete(a.id)
        log(a.taskId, ActivityType.ATTACHMENT, "Removed attachment ${a.name}")
        touch(a.taskId)
    }

    private suspend fun touch(id: Long) {
        taskDao.get(id)?.let { taskDao.update(it.copy(updatedAt = System.currentTimeMillis())) }
    }

    // ----------------------------------------------------------- categories

    suspend fun createCategory(name: String, color: Long, icon: String): Long =
        categoryDao.insert(CategoryEntity(name = name.trim(), color = color, icon = icon, position = categoryDao.nextPosition()))

    suspend fun updateCategory(c: Category) {
        categoryDao.update(CategoryEntity(id = c.id, name = c.name.trim(), color = c.color, icon = c.icon, position = c.position))
    }

    suspend fun deleteCategory(id: Long) = categoryDao.delete(id)

    // ---------------------------------------------------------- saved views

    suspend fun saveView(name: String, filter: TaskFilter) {
        savedViewDao.insert(SavedViewEntity(name = name.trim(), filterJson = json.encodeToString(filter)))
    }

    suspend fun deleteView(id: Long) = savedViewDao.delete(id)

    // ------------------------------------------------------------- seeding

    suspend fun ensureDefaultCategories() {
        if (categoryDao.count() == 0) categoryDao.insertAll(SampleData.defaultCategories())
    }

    suspend fun seedSampleData() {
        ensureDefaultCategories()
        val cats = categoryDao.getAll().associateBy { it.name }
        SampleData.seed(this, cats)
    }
}

fun CategoryEntity.toDomain() = Category(id = id, name = name, color = color, icon = icon, position = position)
