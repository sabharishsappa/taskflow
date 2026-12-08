package com.taskflow.app

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.taskflow.app.backup.BackupManager
import com.taskflow.app.backup.ParseResult
import com.taskflow.app.backup.RestoreMode
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.SettingsRepository
import com.taskflow.app.data.repo.SubtaskDraft
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.excel.DuplicateMode
import com.taskflow.app.excel.ExcelManager
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Backup/restore and Excel export/import end to end, between two separate databases ("devices"). */
@RunWith(AndroidJUnit4::class)
class BackupAndExcelTest {
    private lateinit var ctx: Context
    private val dbs = mutableListOf<AppDatabase>()
    private val today = DateUtils.today()

    private class Device(val db: AppDatabase, val repo: TaskRepository, val backups: BackupManager, val excel: ExcelManager)

    private fun device(): Device {
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build().also { dbs += it }
        val scheduler = ReminderScheduler(ctx, db)
        val repo = TaskRepository(db, scheduler)
        return Device(db, repo, BackupManager(ctx, db, scheduler, SettingsRepository(ctx)), ExcelManager(ctx, db, repo))
    }

    @Before fun setUp() { ctx = ApplicationProvider.getApplicationContext() }
    @After fun tearDown() { dbs.forEach { it.close() } }

    private suspend fun fill(d: Device) {
        val work = d.repo.createCategory("Work", 0xFF4F6BD8, "work")
        val fin = d.repo.createCategory("Finance", 0xFF2F9E7A, "wallet")
        d.repo.create(TaskDraft("Quarterly report", "Numbers", today + 2, 600, System.currentTimeMillis() + 86_400_000, Priority.HIGH,
            important = true, categoryIds = listOf(work), subtasks = listOf(SubtaskDraft(title = "Collect", done = true), SubtaskDraft(title = "Write"))))
        val rent = d.repo.create(TaskDraft("Pay rent", dueDate = today, categoryIds = listOf(fin), rule = RecurrenceRule(Recurrence.MONTHLY, monthDay = LocalDay.dayOfMonth(today))))
        d.repo.complete(rent) // history + next occurrence
        d.repo.create(TaskDraft("Old note", status = TaskStatus.NOT_STARTED, archived = true))
    }

    private object LocalDay { fun dayOfMonth(e: Long) = java.time.LocalDate.ofEpochDay(e).dayOfMonth }

    private fun key(t: TaskItem) = listOf(t.uuid, t.title, t.description, t.dueDate, t.dueTime, t.priority, t.status, t.important, t.archived,
        t.categories.map { it.name }, t.subtasks.map { it.title to it.done }, t.series?.rule, t.series?.uuid, t.completedAt != null)

    @Test fun backupRestoresEverythingOnAnotherDevice() = runBlocking<Unit> {
        val a = device(); fill(a)
        val text = a.backups.encode(a.backups.snapshot())
        val parsed = a.backups.parse(text)
        assertTrue(parsed is ParseResult.Ok)

        val b = device()
        b.repo.create(TaskDraft("Something already here"))
        b.backups.restore((parsed as ParseResult.Ok).preview.data, RestoreMode.REPLACE)
        assertEquals(a.repo.tasks.first().map(::key).toSet(), b.repo.tasks.first().map(::key).toSet())
        assertEquals(a.repo.categories.first().map { Triple(it.uuid, it.color, it.icon) }, b.repo.categories.first().map { Triple(it.uuid, it.color, it.icon) })

        // The restored series keeps working.
        val next = b.repo.tasks.first().first { it.title == "Pay rent" && !it.completed }
        assertNotNull(b.repo.complete(next.id)!!.nextId)

        // Merging the same backup again adds nothing twice.
        val before = b.repo.tasks.first().size
        val merge = b.backups.restore(parsed.preview.data, RestoreMode.MERGE)
        assertEquals(0, merge.tasks)
        assertEquals(before, b.repo.tasks.first().size)
    }

    @Test fun damagedBackupsAreRejected() = runBlocking<Unit> {
        val a = device(); fill(a)
        val text = a.backups.encode(a.backups.snapshot())
        val tampered = text.replace("Quarterly report", "Quarterly rep0rt")
        assertTrue(a.backups.parse(tampered) is ParseResult.Invalid)
        assertTrue(a.backups.parse("{\"hello\":1}") is ParseResult.Invalid)
        assertTrue(a.backups.parse("not json") is ParseResult.Invalid)
    }

    @Test fun excelExportImportCreatesRealWorkingTasks() = runBlocking<Unit> {
        val a = device(); fill(a)
        val file = File(ctx.cacheDir, "export-test.xlsx").apply { delete() }
        val uri = Uri.fromFile(file)
        assertEquals(a.repo.tasks.first().size, a.excel.export(uri))

        val b = device()
        val preview = b.excel.preview(uri)
        assertEquals(a.repo.tasks.first().size, preview.valid.size)
        assertEquals(listOf("Work", "Finance"), preview.newCategories)
        val outcome = b.excel.import(preview, DuplicateMode.UPDATE)
        assertEquals(preview.valid.size, outcome.created)
        assertEquals(a.repo.tasks.first().map(::key).toSet(), b.repo.tasks.first().map(::key).toSet())

        // Imported repeating task is a live series.
        val rent = b.repo.tasks.first().first { it.title == "Pay rent" && !it.completed }
        val r = b.repo.complete(rent.id)!!
        assertNotNull(r.nextId)

        // Importing again: duplicates are detected by ID.
        val again = b.excel.preview(uri)
        assertEquals(again.valid.size, again.duplicates)
        val skip = b.excel.import(again, DuplicateMode.SKIP)
        assertEquals(again.valid.size, skip.skipped)
        val before = b.repo.tasks.first().size
        val add = b.excel.import(b.excel.preview(uri), DuplicateMode.ADD_NEW)
        assertEquals(before + add.created, b.repo.tasks.first().size)
        file.delete()
    }
}
