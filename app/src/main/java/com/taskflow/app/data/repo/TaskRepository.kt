package com.taskflow.app.data.repo

import androidx.room.withTransaction
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.db.CategoryEntity
import com.taskflow.app.data.db.ReminderEntity
import com.taskflow.app.data.db.SeriesEntity
import com.taskflow.app.data.db.SubtaskEntity
import com.taskflow.app.data.db.TaskCategoryEntity
import com.taskflow.app.data.db.TaskEntity
import com.taskflow.app.data.db.TombstoneEntity
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.EditScope
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.RecurrenceEngine
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.SeriesInfo
import com.taskflow.app.domain.Subtask
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate

data class SubtaskDraft(val id: Long? = null, val title: String, val done: Boolean = false)

data class TaskDraft(
    val title: String,
    val description: String = "",
    val dueDate: Long? = null,
    val dueTime: Int? = null,
    val reminderAt: Long? = null,
    val priority: Priority = Priority.MEDIUM,
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val important: Boolean = false,
    val archived: Boolean = false,
    val categoryIds: List<Long> = emptyList(),
    val subtasks: List<SubtaskDraft> = emptyList(),
    val rule: RecurrenceRule = RecurrenceRule.NONE,
)

/** Result of completing or skipping; a repeating task produces its next occurrence. */
data class CompletionResult(val id: Long, val previousStatus: TaskStatus, val nextId: Long?, val nextDate: Long?)

/** Everything needed to undo a delete. */
data class DeletedSnapshot(
    val tasks: List<TaskEntity>,
    val links: List<TaskCategoryEntity>,
    val reminders: List<ReminderEntity>,
    val subtasks: List<SubtaskEntity>,
    val series: SeriesEntity?,
    /** An occurrence generated because the deleted one was part of a series; removed again on undo. */
    val generatedId: Long?,
    /** History rows that were detached from a deleted series. */
    val detachedIds: List<Long>,
)

/**
 * The single write path for all task data. Every change goes through here so timestamps, stable IDs and deletion records
 * stay consistent; a future sync layer can hook in at this one place.
 */
class TaskRepository(private val db: AppDatabase, private val scheduler: ReminderScheduler) {
    private val taskDao = db.taskDao()
    private val categoryDao = db.categoryDao()
    private val linkDao = db.taskCategoryDao()
    private val reminderDao = db.reminderDao()
    private val subtaskDao = db.subtaskDao()
    private val seriesDao = db.seriesDao()
    private val tombstoneDao = db.tombstoneDao()

    val categories: Flow<List<Category>> = categoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    private data class Parts(
        val tasks: List<TaskEntity>, val cats: List<Category>, val links: List<TaskCategoryEntity>,
        val reminders: List<ReminderEntity>, val subtasks: List<SubtaskEntity>,
    )

    val tasks: Flow<List<TaskItem>> = combine(
        combine(taskDao.observeAll(), categories, linkDao.observeAll(), reminderDao.observeAll(), subtaskDao.observeAll()) { t, c, l, r, s ->
            Parts(t, c, l, r, s)
        },
        seriesDao.observeAll(),
    ) { p, series ->
        val catMap = p.cats.associateBy { it.id }
        val linksByTask = p.links.groupBy { it.taskId }
        val remindersByTask = p.reminders.groupBy { it.taskId }
        val subsByTask = p.subtasks.groupBy { it.taskId }
        val seriesMap = series.associateBy { it.id }
        val now = System.currentTimeMillis()
        p.tasks.map { t ->
            val r = remindersByTask[t.id].orEmpty().map { it.triggerAt }.sorted()
            val snooze = t.snoozeAt?.takeIf { it > now }
            t.toDomain(
                categories = linksByTask[t.id].orEmpty().mapNotNull { catMap[it.categoryId] }.sortedBy { it.position },
                subtasks = subsByTask[t.id].orEmpty().map { Subtask(it.id, it.title, it.done, it.position) },
                reminderAt = snooze ?: r.firstOrNull { it > now } ?: r.lastOrNull(),
                series = t.seriesId?.let { seriesMap[it] }?.let { SeriesInfo(it.id, it.rule(), t.occurrenceDate, it.generatedCount, it.uuid) },
            )
        }
    }

    // ---------------------------------------------------------------- create & edit

    suspend fun create(d: TaskDraft): Long {
        val id = db.withTransaction {
            val now = System.currentTimeMillis()
            var date = d.dueDate
            var seriesId: Long? = null
            if (d.rule.repeats) {
                val anchor = LocalDate.ofEpochDay(d.dueDate ?: DateUtils.today())
                date = (RecurrenceEngine.firstOnOrAfter(d.rule, anchor, anchor) ?: anchor).toEpochDay()
                seriesId = seriesDao.insert(seriesFrom(d, date, now))
            }
            val taskId = taskDao.insert(
                TaskEntity(
                    title = d.title.trim(), description = d.description.trim(), dueDate = date, dueTime = if (date == null) null else d.dueTime,
                    priority = d.priority, status = d.status, important = d.important, archived = d.archived,
                    createdAt = now, updatedAt = now, completedAt = if (d.status.isDone) now else null,
                    seriesId = seriesId, occurrenceDate = if (seriesId != null) date else null,
                )
            )
            writeChildren(taskId, d, shiftReminderDays = if (d.dueDate != null && date != null) date - d.dueDate else 0)
            taskId
        }
        scheduler.rescheduleTask(id)
        return id
    }

    /**
     * Saves an edit. For an occurrence of a repeating task, [scope] decides whether only this occurrence changes or the
     * whole series (its template and rule) changes too.
     */
    suspend fun update(id: Long, d: TaskDraft, scope: EditScope = EditScope.SERIES) {
        db.withTransaction {
            val t = taskDao.get(id) ?: return@withTransaction
            val now = System.currentTimeMillis()
            val series = t.seriesId?.let { seriesDao.get(it) }
            var seriesId = t.seriesId
            var occurrence = t.occurrenceDate
            when {
                series == null && d.rule.repeats -> {
                    val date = d.dueDate ?: DateUtils.today()
                    seriesId = seriesDao.insert(seriesFrom(d, date, now))
                    occurrence = date
                }
                series != null && scope == EditScope.SERIES && !d.rule.repeats -> {
                    // Repeat turned off: this becomes a normal task and the series ends.
                    endSeries(series, keepTaskId = t.id)
                    seriesId = null; occurrence = null
                }
                series != null && scope == EditScope.SERIES -> {
                    val ruleChanged = series.rule() != d.rule
                    val date = d.dueDate ?: occurrence ?: DateUtils.today()
                    val updated = seriesFrom(d, if (ruleChanged) date else series.startDate, now).copy(
                        id = series.id, uuid = series.uuid, createdAt = series.createdAt,
                        generatedCount = if (ruleChanged) 1 else series.generatedCount,
                    )
                    seriesDao.update(updated)
                    if (ruleChanged || occurrence == null) {
                        occurrence = if (taskDao.occurrenceCount(series.id, date) > 0 && t.occurrenceDate != date) null else date
                    }
                }
            }
            taskDao.update(
                t.copy(
                    title = d.title.trim(), description = d.description.trim(), dueDate = d.dueDate,
                    dueTime = if (d.dueDate == null) null else d.dueTime, priority = d.priority, status = d.status,
                    important = d.important, archived = d.archived, updatedAt = now, categoryId = null,
                    completedAt = if (d.status.isDone) (t.completedAt ?: now) else null,
                    seriesId = seriesId, occurrenceDate = occurrence, snoozeAt = null,
                )
            )
            reminderDao.getFor(id).forEach { scheduler.cancelReminder(it.id) }
            linkDao.clear(id)
            reminderDao.clear(id)
            writeChildren(id, d, 0, replaceSubtasks = true)
        }
        scheduler.cancelNotification(id)
        scheduler.rescheduleTask(id)
    }

    private suspend fun writeChildren(taskId: Long, d: TaskDraft, shiftReminderDays: Long, replaceSubtasks: Boolean = false) {
        linkDao.insertAll(d.categoryIds.distinct().map { TaskCategoryEntity(taskId, it) })
        d.reminderAt?.let { reminderDao.insert(ReminderEntity(taskId = taskId, triggerAt = it + shiftReminderDays * DAY)) }
        val now = System.currentTimeMillis()
        if (replaceSubtasks) {
            val existing = subtaskDao.getFor(taskId).associateBy { it.id }
            val keep = d.subtasks.mapNotNull { it.id }.toSet()
            existing.values.filter { it.id !in keep }.forEach { subtaskDao.delete(it.id); tombstone("subtask", it.uuid) }
            d.subtasks.forEachIndexed { i, s ->
                val old = s.id?.let { existing[it] }
                if (old != null) {
                    if (old.title != s.title || old.done != s.done || old.position != i) subtaskDao.update(old.copy(title = s.title.trim(), done = s.done, position = i, updatedAt = now))
                } else if (s.title.isNotBlank()) {
                    subtaskDao.insert(SubtaskEntity(taskId = taskId, title = s.title.trim(), done = s.done, position = i))
                }
            }
        } else {
            d.subtasks.filter { it.title.isNotBlank() }.forEachIndexed { i, s ->
                subtaskDao.insert(SubtaskEntity(taskId = taskId, title = s.title.trim(), done = s.done, position = i))
            }
        }
    }

    private fun seriesFrom(d: TaskDraft, start: Long, now: Long) = SeriesEntity(
        title = d.title.trim(), description = d.description.trim(), priority = d.priority, important = d.important,
        dueTime = d.dueTime,
        reminderLeadMillis = d.reminderAt?.let { r -> DateUtils.dueInstant(d.dueDate ?: start, d.dueTime) - r },
        categoryIds = d.categoryIds.joinToString(","),
        subtaskTitles = d.subtasks.filter { it.title.isNotBlank() }.joinToString("\n") { it.title.trim() },
        frequency = d.rule.frequency, interval = d.rule.interval.coerceAtLeast(1), unit = d.rule.unit,
        weekdays = RecurrenceEngine.weekdaysToMask(d.rule.weekdays), monthDay = d.rule.monthDay,
        startDate = start, endDate = d.rule.endDate, maxCount = d.rule.maxCount, generatedCount = 1,
        createdAt = now, updatedAt = now,
    )

    /** Ends a series: removes the template, keeps every task (history and [keepTaskId]) as plain tasks. */
    private suspend fun endSeries(series: SeriesEntity, keepTaskId: Long?) {
        taskDao.forSeries(series.id).forEach { taskDao.update(it.copy(seriesId = null, occurrenceDate = null, updatedAt = System.currentTimeMillis())) }
        seriesDao.delete(series.id)
        tombstone("series", series.uuid)
    }

    // ---------------------------------------------------------------- completion & recurrence

    suspend fun complete(id: Long): CompletionResult? = finish(id, TaskStatus.COMPLETED)

    /** Passes over one occurrence of a series without completing it; the series carries on. */
    suspend fun skip(id: Long): CompletionResult? = finish(id, TaskStatus.CANCELLED)

    private suspend fun finish(id: Long, status: TaskStatus): CompletionResult? {
        val result = db.withTransaction {
            val t = taskDao.get(id) ?: return@withTransaction null
            if (t.status.isDone) return@withTransaction CompletionResult(id, t.status, null, null)
            val now = System.currentTimeMillis()
            taskDao.update(t.copy(status = status, completedAt = now, updatedAt = now, snoozeAt = null))
            val next = t.seriesId?.let { generateNext(it, t) }
            CompletionResult(id, t.status, next?.first, next?.second)
        } ?: return null
        scheduler.cancelTaskAlarms(id)
        scheduler.cancelNotification(id)
        result.nextId?.let { scheduler.rescheduleTask(it) }
        return result
    }

    /** Creates the occurrence after [from], unless the series has ended or that occurrence already exists. */
    private suspend fun generateNext(seriesId: Long, from: TaskEntity): Pair<Long, Long>? {
        val s = seriesDao.get(seriesId) ?: return null
        val rule = s.rule()
        val today = DateUtils.today()
        val base = from.occurrenceDate ?: from.dueDate ?: today
        // Catch up past missed slots so the next one is today or later.
        val after = LocalDate.ofEpochDay(maxOf(base, today - 1))
        val date = RecurrenceEngine.next(rule, LocalDate.ofEpochDay(s.startDate), after, s.generatedCount)?.toEpochDay() ?: return null
        if (taskDao.occurrenceCount(s.id, date) > 0) return null
        // Another pending occurrence already exists (e.g. completed twice quickly): don't stack a second one.
        if (taskDao.forSeries(s.id).any { !it.status.isDone && it.id != from.id && !it.archived }) return null
        val now = System.currentTimeMillis()
        val newId = taskDao.insert(
            TaskEntity(
                title = s.title, description = s.description, dueDate = date, dueTime = s.dueTime, priority = s.priority,
                important = s.important, createdAt = now, updatedAt = now, seriesId = s.id, occurrenceDate = date,
            )
        )
        val cats = s.categoryIds.split(",").mapNotNull { it.trim().toLongOrNull() }
        val existingCats = categoryDao.getAll().map { it.id }.toSet()
        linkDao.insertAll(cats.filter { it in existingCats }.map { TaskCategoryEntity(newId, it) })
        s.subtaskTitles.split("\n").filter { it.isNotBlank() }.forEachIndexed { i, title ->
            subtaskDao.insert(SubtaskEntity(taskId = newId, title = title, position = i))
        }
        s.reminderLeadMillis?.let { lead ->
            val at = DateUtils.dueInstant(date, s.dueTime) - lead
            if (at > now) reminderDao.insert(ReminderEntity(taskId = newId, triggerAt = at))
        }
        seriesDao.update(s.copy(generatedCount = s.generatedCount + 1))
        return newId to date
    }

    /** Reverts a completion or skip, removing an occurrence it generated. */
    suspend fun undoFinish(r: CompletionResult) {
        db.withTransaction {
            r.nextId?.let { nid ->
                val n = taskDao.get(nid)
                taskDao.delete(nid)
                n?.seriesId?.let { sid -> seriesDao.get(sid)?.let { seriesDao.update(it.copy(generatedCount = (it.generatedCount - 1).coerceAtLeast(1))) } }
            }
            r.nextId?.let { scheduler.cancelTaskAlarms(it) }
            val t = taskDao.get(r.id) ?: return@withTransaction
            taskDao.update(t.copy(status = r.previousStatus, completedAt = null, updatedAt = System.currentTimeMillis()))
        }
        scheduler.rescheduleTask(r.id)
    }

    /** Changes status from the editor or a list. Completing routes through [complete] so series keep going. */
    suspend fun setStatus(id: Long, status: TaskStatus): CompletionResult? {
        if (status == TaskStatus.COMPLETED) return complete(id)
        val t = taskDao.get(id) ?: return null
        taskDao.update(t.copy(status = status, completedAt = if (status.isDone) t.completedAt else null, updatedAt = System.currentTimeMillis()))
        scheduler.rescheduleTask(id)
        return null
    }

    // ---------------------------------------------------------------- quick actions

    suspend fun reschedule(id: Long, date: Long?) {
        val t = taskDao.get(id) ?: return
        db.withTransaction {
            val delta = if (t.dueDate != null && date != null) date - t.dueDate else 0
            taskDao.update(t.copy(dueDate = date, dueTime = if (date == null) null else t.dueTime, updatedAt = System.currentTimeMillis(), snoozeAt = null))
            if (delta != 0L) {
                val rs = reminderDao.getFor(id)
                rs.forEach { scheduler.cancelReminder(it.id) }
                reminderDao.clear(id)
                reminderDao.insertAll(rs.map { it.copy(id = 0, triggerAt = it.triggerAt + delta * DAY) })
            }
        }
        scheduler.rescheduleTask(id)
    }

    suspend fun setImportant(id: Long, important: Boolean) {
        val t = taskDao.get(id) ?: return
        taskDao.update(t.copy(important = important, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val t = taskDao.get(id) ?: return
        taskDao.update(t.copy(archived = archived, updatedAt = System.currentTimeMillis(), snoozeAt = null))
        if (archived) { scheduler.cancelTaskAlarms(id); scheduler.cancelNotification(id) } else scheduler.rescheduleTask(id)
    }

    suspend fun toggleSubtask(subtaskId: Long, done: Boolean) {
        val s = subtaskDao.getAll().firstOrNull { it.id == subtaskId } ?: return
        subtaskDao.update(s.copy(done = done, updatedAt = System.currentTimeMillis()))
        taskDao.get(s.taskId)?.let { taskDao.update(it.copy(updatedAt = System.currentTimeMillis())) }
    }

    /** Copies a task (with its subtasks, categories, reminder and repeat rule) as a new pending task. */
    suspend fun duplicate(id: Long, item: TaskItem): Long = create(
        TaskDraft(
            title = item.title, description = item.description, dueDate = item.dueDate, dueTime = item.dueTime,
            reminderAt = item.reminderAt?.takeIf { it > System.currentTimeMillis() }, priority = item.priority,
            important = item.important, categoryIds = item.categories.map { it.id },
            subtasks = item.subtasks.map { SubtaskDraft(title = it.title) }, rule = item.series?.rule ?: RecurrenceRule.NONE,
        )
    )

    suspend fun snooze(id: Long, at: Long) {
        val t = taskDao.get(id) ?: return
        taskDao.update(t.copy(snoozeAt = at))
        scheduler.cancelNotification(id)
        scheduler.rescheduleTask(id)
    }

    // ---------------------------------------------------------------- delete & restore

    /**
     * Deletes a task. For a pending occurrence of a series, [scope] THIS removes just this occurrence (the series continues
     * with its next date) and SERIES removes the series and all its pending occurrences, keeping completed history.
     */
    suspend fun delete(id: Long, scope: EditScope = EditScope.THIS): DeletedSnapshot? {
        val snapshot = db.withTransaction {
            val t = taskDao.get(id) ?: return@withTransaction null
            val series = t.seriesId?.let { seriesDao.get(it) }
            if (series != null && scope == EditScope.SERIES) {
                val all = taskDao.forSeries(series.id)
                val pending = all.filter { !it.status.isDone || it.id == id }
                val history = all.filter { it !in pending }
                val snap = DeletedSnapshot(
                    pending, pending.flatMap { linkDao.getFor(it.id) }, pending.flatMap { reminderDao.getFor(it.id) },
                    pending.flatMap { subtaskDao.getFor(it.id) }, series, null, history.map { it.id },
                )
                pending.forEach { removeTask(it) }
                history.forEach { taskDao.update(it.copy(seriesId = null, occurrenceDate = null)) }
                seriesDao.delete(series.id)
                tombstone("series", series.uuid)
                snap
            } else {
                val generated = if (series != null && !t.status.isDone) generateNext(series.id, t)?.first else null
                val snap = DeletedSnapshot(listOf(t), linkDao.getFor(id), reminderDao.getFor(id), subtaskDao.getFor(id), null, generated, emptyList())
                removeTask(t)
                snap
            }
        } ?: return null
        snapshot.generatedId?.let { scheduler.rescheduleTask(it) }
        return snapshot
    }

    private suspend fun removeTask(t: TaskEntity) {
        scheduler.cancelTaskAlarms(t.id)
        scheduler.cancelNotification(t.id)
        taskDao.delete(t.id)
        tombstone("task", t.uuid)
    }

    suspend fun restore(s: DeletedSnapshot) {
        db.withTransaction {
            s.generatedId?.let { gid ->
                taskDao.get(gid)?.seriesId?.let { sid -> seriesDao.get(sid)?.let { seriesDao.update(it.copy(generatedCount = (it.generatedCount - 1).coerceAtLeast(1))) } }
                taskDao.delete(gid)
            }
            s.series?.let { seriesDao.insertAll(listOf(it)); tombstoneDao.forget(it.uuid) }
            taskDao.insertAll(s.tasks)
            s.tasks.forEach { tombstoneDao.forget(it.uuid) }
            linkDao.insertAll(s.links)
            reminderDao.insertAll(s.reminders)
            subtaskDao.insertAll(s.subtasks)
            s.subtasks.forEach { tombstoneDao.forget(it.uuid) }
            if (s.series != null) s.detachedIds.forEach { hid ->
                taskDao.get(hid)?.let { taskDao.update(it.copy(seriesId = s.series.id)) }
            }
        }
        s.generatedId?.let { scheduler.cancelTaskAlarms(it) }
        s.tasks.forEach { scheduler.rescheduleTask(it.id) }
    }

    private suspend fun tombstone(entity: String, uuid: String) {
        if (uuid.isNotBlank()) tombstoneDao.insert(TombstoneEntity(entity = entity, uuid = uuid))
    }

    // ---------------------------------------------------------------- import

    /**
     * Creates a task from a spreadsheet row, keeping its stable ID, series link and timestamps when they are free. Rows
     * that share a series ID become occurrences of one series.
     */
    suspend fun importNew(d: TaskDraft, uuid: String?, seriesUuid: String?, createdAt: Long?, completedAt: Long?): Long {
        val existingSeries = seriesUuid?.takeIf { d.rule.repeats }?.let { seriesDao.getByUuid(it) }
        val id = if (existingSeries != null) {
            db.withTransaction {
                val now = System.currentTimeMillis()
                val date = d.dueDate ?: DateUtils.today()
                val occ = if (taskDao.occurrenceCount(existingSeries.id, date) > 0) null else date
                val tid = taskDao.insert(
                    TaskEntity(
                        title = d.title.trim(), description = d.description.trim(), dueDate = date, dueTime = d.dueTime,
                        priority = d.priority, status = d.status, important = d.important, archived = d.archived,
                        createdAt = now, updatedAt = now, completedAt = if (d.status.isDone) now else null,
                        seriesId = existingSeries.id, occurrenceDate = occ,
                    )
                )
                writeChildren(tid, d, 0)
                tid
            }
        } else create(d)
        db.withTransaction {
            val t = taskDao.get(id) ?: return@withTransaction
            val freeUuid = uuid?.takeIf { it.isNotBlank() && taskDao.getByUuid(it) == null }
            taskDao.update(
                t.copy(
                    uuid = freeUuid ?: t.uuid, createdAt = createdAt ?: t.createdAt,
                    completedAt = if (t.status.isDone) (completedAt ?: t.completedAt) else null,
                )
            )
            freeUuid?.let { tombstoneDao.forget(it) }
            if (existingSeries == null && seriesUuid != null && t.seriesId != null && seriesDao.getByUuid(seriesUuid) == null) {
                seriesDao.get(t.seriesId)?.let { seriesDao.update(it.copy(uuid = seriesUuid)) }
            }
        }
        scheduler.rescheduleTask(id)
        return id
    }

    /** Overwrites an existing task with a spreadsheet row. Completing through import still advances its series. */
    suspend fun importUpdate(id: Long, d: TaskDraft, completedAt: Long?) {
        val t = taskDao.get(id) ?: return
        val finishing = d.status.isDone && !t.status.isDone
        update(id, if (finishing) d.copy(status = t.status) else d, if (t.status.isDone) EditScope.THIS else EditScope.SERIES)
        if (finishing) finish(id, d.status)
        if (completedAt != null && d.status.isDone) taskDao.get(id)?.let { taskDao.update(it.copy(completedAt = completedAt)) }
    }

    /** Makes sure a live series has its pending occurrence (e.g. after importing only its history). */
    suspend fun ensureNextOccurrence(seriesId: Long) {
        val newId = db.withTransaction {
            val all = taskDao.forSeries(seriesId)
            if (all.isEmpty() || all.any { !it.status.isDone && !it.archived }) return@withTransaction null
            val latest = all.maxByOrNull { it.occurrenceDate ?: it.dueDate ?: 0 } ?: return@withTransaction null
            generateNext(seriesId, latest)?.first
        }
        newId?.let { scheduler.rescheduleTask(it) }
    }

    // ---------------------------------------------------------------- categories

    suspend fun createCategory(name: String, color: Long, icon: String = "category"): Long =
        categoryDao.insert(CategoryEntity(name = name.trim(), color = color, icon = icon, position = categoryDao.nextPosition()))

    suspend fun updateCategory(id: Long, name: String, color: Long, icon: String) = categoryDao.update(id, name.trim(), color, icon)

    suspend fun deleteCategory(id: Long) {
        val c = categoryDao.get(id) ?: return
        categoryDao.delete(id)
        tombstone("category", c.uuid)
    }

    // ---------------------------------------------------------------- first run

    /** First-run starter content. Skipped when any data already exists (e.g. upgraded installs). */
    suspend fun seedIfEmpty() {
        if (categoryDao.count() > 0 || taskDao.getAll().isNotEmpty()) return
        categoryDao.insertAll(SampleData.defaultCategories())
        val cats = categoryDao.getAll().associateBy { it.name }
        SampleData.tasks(cats).forEach { create(it) }
    }

    /** Starting lists for a new install, without example tasks. */
    suspend fun seedCategoriesIfEmpty() {
        if (categoryDao.count() > 0 || taskDao.getAll().isNotEmpty()) return
        categoryDao.insertAll(SampleData.defaultCategories())
    }

    /**
     * Removes the example tasks that earlier versions added on first run. A task counts as an example only when both its
     * title and its note are exactly the sample's, so the person's own tasks are never touched. Returns how many went.
     */
    suspend fun removeSampleTasks(): Int {
        val samples = SampleData.tasks(emptyMap()).map { it.title to it.description }.toSet()
        val doomed = taskDao.getAll().filter { (it.title to it.description) in samples }
        val seriesSeen = mutableSetOf<Long>()
        var n = 0
        doomed.forEach { t ->
            val sid = t.seriesId
            if (sid != null && !seriesSeen.add(sid)) return@forEach
            if (taskDao.get(t.id) != null) { delete(t.id, if (sid != null) EditScope.SERIES else EditScope.THIS); n++ }
        }
        return n
    }

    companion object {
        const val DAY = 86_400_000L
    }
}

fun CategoryEntity.toDomain() = Category(id, uuid, name, color, icon, position)

fun SeriesEntity.rule() = RecurrenceRule(
    frequency = frequency, interval = interval, unit = unit, weekdays = RecurrenceEngine.maskToWeekdays(weekdays),
    monthDay = monthDay, endDate = endDate, maxCount = maxCount,
)

fun TaskEntity.toDomain(categories: List<Category>, subtasks: List<Subtask>, reminderAt: Long?, series: SeriesInfo?) = TaskItem(
    id = id, uuid = uuid, title = title, description = description, dueDate = dueDate, dueTime = dueTime, reminderAt = reminderAt,
    priority = priority, status = if (status == TaskStatus.ON_HOLD) TaskStatus.NOT_STARTED else status, important = important,
    archived = archived, categories = categories, subtasks = subtasks, series = series,
    createdAt = createdAt, updatedAt = updatedAt, completedAt = completedAt,
)

/** Converts a task back to an editable draft. */
fun TaskItem.toDraft() = TaskDraft(
    title = title, description = description, dueDate = dueDate, dueTime = dueTime, reminderAt = reminderAt,
    priority = priority, status = status, important = important, archived = archived,
    categoryIds = categories.map { it.id }, subtasks = subtasks.map { SubtaskDraft(it.id, it.title, it.done) },
    rule = series?.rule ?: RecurrenceRule.NONE,
)
