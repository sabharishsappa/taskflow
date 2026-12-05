package com.taskflow.app.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.taskflow.app.data.db.ActivityEntity
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.db.AttachmentEntity
import com.taskflow.app.data.db.CategoryEntity
import com.taskflow.app.data.db.ReminderEntity
import com.taskflow.app.data.db.SavedViewEntity
import com.taskflow.app.data.db.TaskEntity
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.format.DateTimeFormatter

@Serializable
data class BackupFile(
    val app: String = "Taskflow",
    val formatVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val categories: List<CategoryEntity>,
    val tasks: List<TaskEntity>,
    val reminders: List<ReminderEntity>,
    val attachments: List<AttachmentEntity>,
    val activity: List<ActivityEntity>,
    val savedViews: List<SavedViewEntity>,
)

class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val scheduler: ReminderScheduler,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun exportJson(uri: Uri): Int = withContext(Dispatchers.IO) {
        val backup = BackupFile(
            categories = db.categoryDao().getAll(),
            tasks = db.taskDao().getAll(),
            reminders = db.reminderDao().getAll(),
            attachments = db.attachmentDao().getAll(),
            activity = db.activityDao().getAll(),
            savedViews = db.savedViewDao().getAll(),
        )
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.encodeToString(backup).toByteArray()) }
            ?: error("Could not open the selected file")
        backup.tasks.size
    }

    /** Replaces all local data with the backup's contents. */
    suspend fun importJson(uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: error("Could not open the selected file")
        val backup = runCatching { json.decodeFromString<BackupFile>(text) }
            .getOrElse { throw IllegalArgumentException("This file is not a valid Taskflow backup") }
        require(backup.app == "Taskflow") { "This file is not a Taskflow backup" }

        db.taskDao().getAll().forEach { scheduler.cancelTaskAlarms(it.id) }
        db.withTransaction {
            db.savedViewDao().deleteAll()
            db.activityDao().deleteAll()
            db.attachmentDao().deleteAll()
            db.reminderDao().deleteAll()
            db.taskDao().deleteAll()
            db.categoryDao().deleteAll()
            db.categoryDao().insertAll(backup.categories)
            // Insert parents before children so foreign keys resolve.
            val byParent = backup.tasks.groupBy { it.parentId }
            val ordered = mutableListOf<TaskEntity>()
            fun walk(parent: Long?) { byParent[parent].orEmpty().forEach { ordered += it; walk(it.id) } }
            walk(null)
            db.taskDao().insertAll(ordered)
            val ids = ordered.map { it.id }.toSet()
            db.reminderDao().insertAll(backup.reminders.filter { it.taskId in ids })
            db.attachmentDao().insertAll(backup.attachments.filter { it.taskId in ids })
            db.activityDao().insertAll(backup.activity.filter { it.taskId in ids })
            db.savedViewDao().insertAll(backup.savedViews)
        }
        scheduler.rescheduleAll()
        backup.tasks.size
    }

    /** CSV opens directly in Excel, Google Sheets and Numbers. */
    suspend fun exportCsv(uri: Uri): Int = withContext(Dispatchers.IO) {
        val tasks = db.taskDao().getAll()
        val byId = tasks.associateBy { it.id }
        val cats = db.categoryDao().getAll().associateBy { it.id }
        val reminders = db.reminderDao().getAll().groupBy { it.taskId }
        val dateFmt = DateTimeFormatter.ISO_LOCAL_DATE
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        val dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val header = listOf("ID", "Parent task", "Title", "Description", "Category", "Priority", "Status", "Due date", "Due time",
            "Subtasks done", "Subtasks total", "Reminders", "Archived", "Created", "Last modified", "Completed")
        val rows = tasks.sortedWith(compareBy({ it.parentId ?: it.id }, { it.parentId != null }, { it.position })).map { t ->
            val kids = tasks.filter { it.parentId == t.id }
            listOf(
                t.id.toString(), t.parentId?.let { byId[it]?.title } ?: "", t.title, t.description,
                t.categoryId?.let { cats[it]?.name } ?: "", t.priority.label, t.status.label,
                t.dueDate?.let { DateUtils.dateOf(it).format(dateFmt) } ?: "",
                t.dueTime?.let { DateUtils.timeOf(it).format(timeFmt) } ?: "",
                kids.count { it.status.name == "COMPLETED" }.toString(), kids.size.toString(),
                reminders[t.id].orEmpty().joinToString("; ") { DateUtils.toLocalDateTime(it.triggerAt).format(dtFmt) },
                if (t.archived) "Yes" else "No",
                DateUtils.toLocalDateTime(t.createdAt).format(dtFmt),
                DateUtils.toLocalDateTime(t.updatedAt).format(dtFmt),
                t.completedAt?.let { DateUtils.toLocalDateTime(it).format(dtFmt) } ?: "",
            )
        }
        val csv = buildString {
            append('﻿') // BOM so Excel detects UTF-8
            append(header.joinToString(",") { escape(it) }).append("\r\n")
            rows.forEach { append(it.joinToString(",") { v -> escape(v) }).append("\r\n") }
        }
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(csv.toByteArray()) }
            ?: error("Could not open the selected file")
        tasks.size
    }

    companion object {
        fun escape(value: String): String {
            // Neutralise spreadsheet formula injection, then quote as needed.
            val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
            return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
        }
    }
}
