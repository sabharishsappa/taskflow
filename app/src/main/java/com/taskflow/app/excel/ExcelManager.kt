package com.taskflow.app.excel

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.taskflow.app.data.repo.SettingsRepository
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import android.net.Uri
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.SubtaskDraft
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.domain.CategoryPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

enum class DuplicateMode(val label: String, val detail: String) {
    ADD_NEW("Add as new", "Import them as new copies"),
    UPDATE("Update existing", "Overwrite the matching tasks"),
    SKIP("Skip", "Leave the existing tasks as they are"),
}

data class ImportPreview(
    val rows: List<ImportRow>,
    /** IDs in the file that match tasks already in the app. */
    val existingIds: Set<String>,
    val newCategories: List<String>,
) {
    val valid get() = rows.filter { it.valid }
    val invalid get() = rows.filter { !it.valid }
    val duplicates get() = valid.count { it.id != null && it.id.lowercase() in existingIds }
    val withWarnings get() = valid.count { it.warnings.isNotEmpty() }
}

data class ImportOutcome(val created: Int, val updated: Int, val skipped: Int, val failed: Int) {
    val message: String
        get() = buildList {
            if (created > 0) add("$created added")
            if (updated > 0) add("$updated updated")
            if (skipped > 0) add("$skipped skipped")
            if (failed > 0) add("$failed failed")
        }.ifEmpty { listOf("Nothing to import") }.joinToString(", ")
}

/** Export, sample template and import of .xlsx files through the system file picker. */
class ExcelManager(private val context: Context, private val db: AppDatabase, private val repo: TaskRepository) {
    private companion object {
        const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        const val KEEP = 10
    }


    suspend fun export(uri: Uri): Int = withContext(Dispatchers.IO) {
        val tasks = repo.tasks.first()
        context.contentResolver.openOutputStream(uri, "wt")?.use { XlsxWriter.write(it, TaskSheet.exportSheets(tasks)) }
            ?: error("Couldn't open the file for writing.")
        tasks.size
    }

    /**
     * Scheduled export: writes taskflow-tasks-<date>.xlsx to the folder the user chose, or to Downloads/Taskflow
     * (Android 10+, no permission needed) and keeps the 10 newest files.
     */
    suspend fun runAutomaticExport(settings: SettingsRepository): kotlin.Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val tasks = repo.tasks.first()
            val name = "taskflow-tasks-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".xlsx"
            val folder = settings.current().excelFolder
            val r = context.contentResolver
            val where = if (folder != null) {
                val tree = Uri.parse(folder)
                val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                val doc = DocumentsContract.createDocument(r, parent, XLSX_MIME, name) ?: error("Couldn't create a file in the chosen folder.")
                r.openOutputStream(doc, "wt")?.use { XlsxWriter.write(it, TaskSheet.exportSheets(tasks)) } ?: error("Couldn't write to the chosen folder.")
                runCatching {
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                    val found = mutableListOf<Pair<String, String>>()
                    r.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                        ?.use { c -> while (c.moveToNext()) found += c.getString(0) to c.getString(1) }
                    found.filter { it.second.startsWith("taskflow-tasks-") && it.second.endsWith(".xlsx") }.sortedByDescending { it.second }.drop(KEEP)
                        .forEach { (id, _) -> DocumentsContract.deleteDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
                }
                "chosen folder"
            } else if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, XLSX_MIME)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Taskflow")
                }
                val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Couldn't create the file in Downloads.")
                r.openOutputStream(uri, "wt")?.use { XlsxWriter.write(it, TaskSheet.exportSheets(tasks)) } ?: error("Couldn't write to Downloads.")
                runCatching {
                    val found = mutableListOf<Pair<Long, String>>()
                    r.query(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
                        "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE 'taskflow-tasks-%'", null, null,
                    )?.use { c -> while (c.moveToNext()) found += c.getLong(0) to c.getString(1) }
                    found.sortedByDescending { it.second }.drop(KEEP)
                        .forEach { (id, _) -> r.delete(android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id), null, null) }
                }
                "Downloads/Taskflow"
            } else {
                val dir = java.io.File(context.getExternalFilesDir(null) ?: context.filesDir, "exports").apply { mkdirs() }
                java.io.File(dir, name).outputStream().use { XlsxWriter.write(it, TaskSheet.exportSheets(tasks)) }
                dir.listFiles()?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { it.delete() }
                "app folder"
            }
            "Exported ${tasks.size} tasks to $where"
        }.also { res -> settings.setLastExcel(System.currentTimeMillis(), res.fold({ it }, { "Failed: ${it.message}" })) }
    }

    suspend fun writeTemplate(uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { XlsxWriter.write(it, TaskSheet.templateSheets()) }
            ?: error("Couldn't open the file for writing.")
    }

    /** Reads and validates a file without changing anything. Throws with a readable message when the file can't be used. */
    suspend fun preview(uri: Uri): ImportPreview = withContext(Dispatchers.IO) {
        val rows = context.contentResolver.openInputStream(uri)?.use { XlsxReader.read(it, TaskSheet.SHEET) }
            ?: error("Couldn't open the file.")
        val parsed = TaskSheet.parse(rows)
        if (parsed.isEmpty()) error("The sheet has no task rows.")
        val existing = db.taskDao().getAll().map { it.uuid.lowercase() }.toSet()
        val known = db.categoryDao().getAll().map { it.name.lowercase() }.toSet()
        ImportPreview(
            rows = parsed,
            existingIds = parsed.mapNotNull { it.id?.lowercase() }.filter { it in existing }.toSet(),
            newCategories = parsed.filter { it.valid }.flatMap { it.categories }.distinctBy { it.lowercase() }.filter { it.lowercase() !in known },
        )
    }

    suspend fun import(preview: ImportPreview, mode: DuplicateMode): ImportOutcome = withContext(Dispatchers.IO) {
        val catIds = db.categoryDao().getAll().associate { it.name.lowercase() to it.id }.toMutableMap()
        var paletteIndex = db.categoryDao().count()
        preview.newCategories.forEach { name ->
            if (name.lowercase() !in catIds) {
                catIds[name.lowercase()] = repo.createCategory(name.take(40), CategoryPalette.colors[paletteIndex++ % CategoryPalette.colors.size], "category")
            }
        }
        var created = 0; var updated = 0; var skipped = 0; var failed = preview.invalid.size
        val touchedTasks = ArrayList<Long>()
        // Copies of existing repeating tasks stay grouped: rows of one series become one new series.
        val newSeriesIds = HashMap<String, String>()
        preview.valid.forEach { row ->
            runCatching {
                val draft = TaskDraft(
                    title = row.title, description = row.description, dueDate = row.dueDate, dueTime = row.dueTime,
                    reminderAt = row.reminderAt, priority = row.priority, status = row.status, important = row.important,
                    archived = row.archived, categoryIds = row.categories.mapNotNull { catIds[it.lowercase()] },
                    subtasks = row.subtasks.map { SubtaskDraft(title = it.first, done = it.second) }, rule = row.rule,
                )
                val existing = row.id?.let { db.taskDao().getByUuid(it) }
                when {
                    existing == null -> { touchedTasks += repo.importNew(draft, row.id, row.seriesId, row.createdAt, row.completedAt); created++ }
                    mode == DuplicateMode.SKIP -> skipped++
                    mode == DuplicateMode.UPDATE -> {
                        // Keep subtasks matched by title so their IDs survive the update.
                        val pool = db.subtaskDao().getFor(existing.id).toMutableList()
                        val withIds = draft.subtasks.map { s ->
                            val match = pool.firstOrNull { it.title.equals(s.title, true) }?.also { pool.remove(it) }
                            s.copy(id = match?.id)
                        }
                        repo.importUpdate(existing.id, draft.copy(subtasks = withIds), row.completedAt); touchedTasks += existing.id; updated++
                    }
                    else -> {
                        val series = row.seriesId?.let { newSeriesIds.getOrPut(it) { com.taskflow.app.data.db.newUuid() } }
                        touchedTasks += repo.importNew(draft, null, series, row.createdAt, row.completedAt); created++
                    }
                }
            }.onFailure { failed++ }
        }
        // A series imported only as history still continues with its next occurrence.
        touchedTasks.mapNotNull { db.taskDao().get(it)?.seriesId }.distinct().forEach { repo.ensureNextOccurrence(it) }
        ImportOutcome(created, updated, skipped, failed)
    }
}
