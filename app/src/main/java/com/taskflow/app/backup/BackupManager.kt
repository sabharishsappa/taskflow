package com.taskflow.app.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import com.taskflow.app.BuildConfig
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.db.CategoryEntity
import com.taskflow.app.data.db.ReminderEntity
import com.taskflow.app.data.db.SeriesEntity
import com.taskflow.app.data.db.SubtaskEntity
import com.taskflow.app.data.db.TaskCategoryEntity
import com.taskflow.app.data.db.TaskEntity
import com.taskflow.app.data.repo.SettingsRepository
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Everything in the database, in a stable format independent of Room. */
@Serializable
data class BackupData(
    val categories: List<CategoryDto> = emptyList(),
    val tasks: List<TaskDto> = emptyList(),
    val links: List<LinkDto> = emptyList(),
    val reminders: List<ReminderDto> = emptyList(),
    val subtasks: List<SubtaskDto> = emptyList(),
    val series: List<SeriesDto> = emptyList(),
    val habits: List<HabitDto> = emptyList(),
    val habitLogs: List<HabitLogDto> = emptyList(),
)

@Serializable data class HabitDto(
    val id: Long, val uuid: String, val name: String, val icon: String, val color: Long, val schedule: String, val target: Int,
    val reminderMinutes: Int?, val archived: Boolean, val position: Int, val createdAt: Long, val updatedAt: Long,
)
@Serializable data class HabitLogDto(val habitId: Long, val date: Long, val count: Int, val updatedAt: Long)

@Serializable data class CategoryDto(val id: Long, val uuid: String, val name: String, val color: Long, val icon: String, val position: Int, val createdAt: Long, val updatedAt: Long)
@Serializable data class TaskDto(
    val id: Long, val uuid: String, val title: String, val description: String, val dueDate: Long?, val dueTime: Int?,
    val priority: String, val status: String, val important: Boolean, val archived: Boolean, val createdAt: Long, val updatedAt: Long,
    val completedAt: Long?, val seriesId: Long?, val occurrenceDate: Long?,
)
@Serializable data class LinkDto(val taskId: Long, val categoryId: Long)
@Serializable data class ReminderDto(val taskId: Long, val triggerAt: Long)
@Serializable data class SubtaskDto(val id: Long, val uuid: String, val taskId: Long, val title: String, val done: Boolean, val position: Int, val createdAt: Long, val updatedAt: Long)
@Serializable data class SeriesDto(
    val id: Long, val uuid: String, val title: String, val description: String, val priority: String, val important: Boolean,
    val dueTime: Int?, val reminderLeadMillis: Long?, val categoryIds: String, val subtaskTitles: String, val frequency: String,
    val interval: Int, val unit: String, val weekdays: Int, val monthDay: Int?, val startDate: Long, val endDate: Long?,
    val maxCount: Int?, val generatedCount: Int, val createdAt: Long, val updatedAt: Long,
)

/** The file on disk: metadata plus the data as a string, so its checksum can be verified byte for byte. */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val formatVersion: Int = 1,
    val appVersion: String,
    val createdAt: Long,
    val counts: Map<String, Int>,
    val sha256: String,
    val payload: String,
) {
    companion object { const val FORMAT = "taskflow-backup" }
}

data class BackupPreview(val createdAt: Long, val appVersion: String, val counts: Map<String, Int>, val data: BackupData)

sealed interface ParseResult {
    data class Ok(val preview: BackupPreview) : ParseResult
    data class Invalid(val reason: String) : ParseResult
}

enum class RestoreMode { REPLACE, MERGE }

data class RestoreSummary(val tasks: Int, val categories: Int, val skipped: Int)

class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val scheduler: ReminderScheduler,
    private val settings: SettingsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun snapshot(): BackupData = db.withTransaction {
        BackupData(
            categories = db.categoryDao().getAll().map { CategoryDto(it.id, it.uuid, it.name, it.color, it.icon, it.position, it.createdAt, it.updatedAt) },
            tasks = db.taskDao().getAll().map {
                TaskDto(it.id, it.uuid, it.title, it.description, it.dueDate, it.dueTime, it.priority.name, it.status.name, it.important,
                    it.archived, it.createdAt, it.updatedAt, it.completedAt, it.seriesId, it.occurrenceDate)
            },
            links = db.taskCategoryDao().getAll().map { LinkDto(it.taskId, it.categoryId) },
            reminders = db.reminderDao().getAll().map { ReminderDto(it.taskId, it.triggerAt) },
            subtasks = db.subtaskDao().getAll().map { SubtaskDto(it.id, it.uuid, it.taskId, it.title, it.done, it.position, it.createdAt, it.updatedAt) },
            series = db.seriesDao().getAll().map {
                SeriesDto(it.id, it.uuid, it.title, it.description, it.priority.name, it.important, it.dueTime, it.reminderLeadMillis,
                    it.categoryIds, it.subtaskTitles, it.frequency.name, it.interval, it.unit.name, it.weekdays, it.monthDay,
                    it.startDate, it.endDate, it.maxCount, it.generatedCount, it.createdAt, it.updatedAt)
            },
            habits = db.habitDao().getAll().map {
                HabitDto(it.id, it.uuid, it.name, it.icon, it.color, it.schedule, it.target, it.reminderMinutes, it.archived, it.position, it.createdAt, it.updatedAt)
            },
            habitLogs = db.habitDao().allLogs().map { HabitLogDto(it.habitId, it.date, it.count, it.updatedAt) },
        )
    }

    fun encode(data: BackupData, now: Long = System.currentTimeMillis()): String {
        val payload = json.encodeToString(BackupData.serializer(), data)
        return json.encodeToString(
            BackupFile.serializer(),
            BackupFile(appVersion = BuildConfig.VERSION_NAME, createdAt = now, counts = countsOf(data), sha256 = sha256(payload), payload = payload),
        )
    }

    /** Reads and verifies a backup without changing anything. */
    fun parse(text: String): ParseResult {
        val file = runCatching { json.decodeFromString(BackupFile.serializer(), text) }.getOrElse {
            return ParseResult.Invalid("This isn't a Taskflow backup file.")
        }
        if (file.format != BackupFile.FORMAT) return ParseResult.Invalid("This isn't a Taskflow backup file.")
        if (sha256(file.payload) != file.sha256) return ParseResult.Invalid("The backup is damaged: its checksum doesn't match.")
        val data = runCatching { json.decodeFromString(BackupData.serializer(), file.payload) }.getOrElse {
            return ParseResult.Invalid("The backup is damaged and can't be read.")
        }
        if (countsOf(data) != file.counts) return ParseResult.Invalid("The backup is incomplete: item counts don't match.")
        return ParseResult.Ok(BackupPreview(file.createdAt, file.appVersion, file.counts, data))
    }

    suspend fun writeTo(uri: Uri): Int {
        val data = snapshot()
        val text = encode(data)
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } ?: error("Couldn't open the file for writing.")
        // Verify what was written can be read back intact.
        val back = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        check(back != null && parse(back) is ParseResult.Ok) { "The saved backup failed verification." }
        return data.tasks.size
    }

    fun readFrom(uri: Uri): ParseResult = runCatching {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return ParseResult.Invalid("Couldn't open the file.")
        parse(text)
    }.getOrElse { ParseResult.Invalid("Couldn't read the file: ${it.message}") }

    // ------------------------------------------------------------------ automatic backups

    private val internalDir get() = File(context.filesDir, "backups").apply { mkdirs() }

    fun fileName(now: LocalDateTime = LocalDateTime.now()) = "taskflow-backup-" + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")) + ".json"

    /** Writes a backup to the chosen folder (or app storage), keeps the newest [KEEP], and records the outcome. */
    suspend fun runAutomaticBackup(): Result<String> = runCatching {
        val prefs = settings.current()
        val text = encode(snapshot())
        val name = fileName()
        val folder = prefs.backupFolder
        val where = if (folder != null) {
            val tree = Uri.parse(folder)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(context.contentResolver, parent, "application/json", name)
                ?: error("Couldn't create a file in the chosen folder.")
            context.contentResolver.openOutputStream(doc, "wt")?.use { it.write(text.toByteArray()) } ?: error("Couldn't write to the chosen folder.")
            val back = context.contentResolver.openInputStream(doc)?.use { it.readBytes().decodeToString() }
            check(back != null && parse(back) is ParseResult.Ok) { "The saved backup failed verification." }
            pruneTree(tree)
            "chosen folder"
        } else {
            val f = File(internalDir, name)
            f.writeText(text)
            check(parse(f.readText()) is ParseResult.Ok) { "The saved backup failed verification." }
            internalDir.listFiles { x -> x.name.startsWith("taskflow-backup-") }?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { it.delete() }
            "app storage"
        }
        "Saved to $where"
    }.also { r ->
        settings.setLastBackup(System.currentTimeMillis(), r.fold({ it }, { "Failed: ${it.message}" }))
    }

    fun internalBackups(): List<File> =
        internalDir.listFiles { x -> x.name.startsWith("taskflow-backup-") }?.sortedByDescending { it.name } ?: emptyList()

    fun readFile(f: File): ParseResult = runCatching { parse(f.readText()) }.getOrElse { ParseResult.Invalid("Couldn't read ${f.name}.") }

    private fun pruneTree(tree: Uri) = runCatching {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val found = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { c -> while (c.moveToNext()) found += c.getString(0) to c.getString(1) }
        found.filter { it.second.startsWith("taskflow-backup-") }.sortedByDescending { it.second }.drop(KEEP).forEach { (id, _) ->
            DocumentsContract.deleteDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, id))
        }
    }

    // ------------------------------------------------------------------ restore

    /**
     * REPLACE wipes current data and restores the backup exactly. MERGE keeps current data and adds anything from the
     * backup that isn't already here (matched by stable ID).
     */
    suspend fun restore(data: BackupData, mode: RestoreMode): RestoreSummary {
        val summary = db.withTransaction {
            if (mode == RestoreMode.REPLACE) {
                db.taskDao().getAll().forEach { scheduler.cancelTaskAlarms(it.id) }
                db.taskDao().deleteAll()
                db.seriesDao().deleteAll()
                db.categoryDao().deleteAll()
                db.categoryDao().insertAll(data.categories.map { it.entity() })
                db.seriesDao().insertAll(data.series.map { it.entity() })
                db.taskDao().insertAll(data.tasks.map { it.entity() })
                db.taskCategoryDao().insertAll(data.links.map { TaskCategoryEntity(it.taskId, it.categoryId) })
                db.reminderDao().insertAll(data.reminders.map { ReminderEntity(taskId = it.taskId, triggerAt = it.triggerAt) })
                db.subtaskDao().insertAll(data.subtasks.map { it.entity() })
                db.habitDao().getAll().forEach { scheduler.cancelHabit(it.id) }
                db.habitDao().deleteAll()
                data.habits.forEach { db.habitDao().insert(it.entity()) }
                db.habitDao().upsertLogs(data.habitLogs.map { it.entity() })
                RestoreSummary(data.tasks.size, data.categories.size, 0)
            } else merge(data)
        }
        scheduler.rescheduleAll()
        return summary
    }

    private suspend fun merge(data: BackupData): RestoreSummary {
        val catByUuid = db.categoryDao().getAll().associateBy { it.uuid }
        val catByName = db.categoryDao().getAll().associateBy { it.name.lowercase() }
        val catMap = mutableMapOf<Long, Long>()
        var newCats = 0
        data.categories.forEach { c ->
            val existing = catByUuid[c.uuid] ?: catByName[c.name.lowercase()]
            catMap[c.id] = existing?.id ?: run {
                newCats++
                db.categoryDao().insert(c.entity().copy(id = 0, position = db.categoryDao().nextPosition()))
            }
        }
        val seriesByUuid = db.seriesDao().getAll().associateBy { it.uuid }
        val seriesMap = mutableMapOf<Long, Long>()
        data.series.forEach { s ->
            seriesMap[s.id] = seriesByUuid[s.uuid]?.id ?: db.seriesDao().insert(
                s.entity().copy(id = 0, categoryIds = s.categoryIds.split(",").mapNotNull { it.trim().toLongOrNull()?.let(catMap::get) }.joinToString(","))
            )
        }
        val existingTasks = db.taskDao().getAll().map { it.uuid }.toSet()
        val taskMap = mutableMapOf<Long, Long>()
        var skipped = 0
        data.tasks.forEach { t ->
            if (t.uuid in existingTasks) { skipped++; return@forEach }
            val sid = t.seriesId?.let(seriesMap::get)
            val occ = if (sid != null && t.occurrenceDate != null && db.taskDao().occurrenceCount(sid, t.occurrenceDate) > 0) null else t.occurrenceDate
            taskMap[t.id] = db.taskDao().insert(t.entity().copy(id = 0, seriesId = sid, occurrenceDate = if (sid == null) null else occ))
        }
        db.taskCategoryDao().insertAll(data.links.mapNotNull { l -> taskMap[l.taskId]?.let { tid -> catMap[l.categoryId]?.let { TaskCategoryEntity(tid, it) } } })
        db.reminderDao().insertAll(data.reminders.mapNotNull { r -> taskMap[r.taskId]?.let { ReminderEntity(taskId = it, triggerAt = r.triggerAt) } })
        val existingSubs = db.subtaskDao().getAll().map { it.uuid }.toSet()
        db.subtaskDao().insertAll(data.subtasks.mapNotNull { s ->
            taskMap[s.taskId]?.let { tid -> s.entity().copy(id = 0, taskId = tid, uuid = if (s.uuid in existingSubs) com.taskflow.app.data.db.newUuid() else s.uuid) }
        })
        val habitByUuid = db.habitDao().getAll().associateBy { it.uuid }
        val habitMap = mutableMapOf<Long, Long>()
        data.habits.forEach { h ->
            if (h.uuid in habitByUuid) return@forEach
            habitMap[h.id] = db.habitDao().insert(h.entity().copy(id = 0, position = db.habitDao().nextPosition()))
        }
        db.habitDao().upsertLogs(data.habitLogs.mapNotNull { l -> habitMap[l.habitId]?.let { l.entity().copy(habitId = it) } })
        return RestoreSummary(taskMap.size, newCats, skipped)
    }

    companion object {
        const val KEEP = 10

        fun countsOf(d: BackupData) = mapOf(
            "tasks" to d.tasks.size, "categories" to d.categories.size, "subtasks" to d.subtasks.size,
            "series" to d.series.size, "reminders" to d.reminders.size, "links" to d.links.size,
        ) + (if (d.habits.isNotEmpty() || d.habitLogs.isNotEmpty()) mapOf("habits" to d.habits.size, "habitLogs" to d.habitLogs.size) else emptyMap())

        fun HabitDto.entity() = com.taskflow.app.data.db.HabitEntity(
            id, uuid, name, icon, color, schedule, target, reminderMinutes, archived, position, createdAt, updatedAt,
        )
        fun HabitLogDto.entity() = com.taskflow.app.data.db.HabitLogEntity(habitId, date, count, updatedAt)

        fun sha256(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

        private inline fun <reified E : Enum<E>> e(s: String, d: E): E = runCatching { enumValueOf<E>(s) }.getOrDefault(d)

        fun CategoryDto.entity() = CategoryEntity(id, name, color, icon, position, createdAt, uuid, updatedAt)
        fun TaskDto.entity() = TaskEntity(
            id = id, title = title, description = description, dueDate = dueDate, dueTime = dueTime,
            priority = e(priority, Priority.MEDIUM), status = e(status, TaskStatus.NOT_STARTED), createdAt = createdAt,
            updatedAt = updatedAt, completedAt = completedAt, archived = archived, uuid = uuid, important = important,
            seriesId = seriesId, occurrenceDate = occurrenceDate,
        )
        fun SubtaskDto.entity() = SubtaskEntity(id, uuid, taskId, title, done, position, createdAt, updatedAt)
        fun SeriesDto.entity() = SeriesEntity(
            id, uuid, title, description, e(priority, Priority.MEDIUM), important, dueTime, reminderLeadMillis, categoryIds, subtaskTitles,
            e(frequency, Recurrence.NONE), interval, e(unit, RecurrenceUnit.DAY), weekdays, monthDay, startDate, endDate, maxCount,
            generatedCount, createdAt, updatedAt,
        )
    }
}
