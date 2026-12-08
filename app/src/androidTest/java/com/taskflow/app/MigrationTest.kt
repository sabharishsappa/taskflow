package com.taskflow.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.SubtaskDraft
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Builds a database exactly as Taskflow 1.0.0 created it (SQL copied from the 1.0.0 APK's generated Room code),
 * then opens it with the current app database to prove upgrades (1 -> 3 and 2 -> 3) keep every task.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test.db"
    private lateinit var ctx: Context

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase(name)
    }

    @After fun tearDown() { ctx.deleteDatabase(name) }

    private fun createV1(): SQLiteDatabase {
        val db = SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name), null)
        V1_SCHEMA.forEach { db.execSQL(it) }
        db.execSQL("INSERT INTO categories VALUES (1,'Work',${0xFF4F5BD5},'category',0,0), (2,'Home',${0xFF10B981},'home',1,0)")
        val cols = "(id,parentId,title,description,categoryId,dueDate,dueTime,priority,status,createdAt,updatedAt,completedAt,archived,position)"
        db.execSQL("INSERT INTO tasks $cols VALUES (1,NULL,'Report','Q1 numbers',1,20000,600,'HIGH','IN_PROGRESS',1,1,NULL,0,0)")
        db.execSQL("INSERT INTO tasks $cols VALUES (2,1,'Collect data','',1,NULL,NULL,'LOW','COMPLETED',1,2,2,0,1)")
        db.execSQL("INSERT INTO tasks $cols VALUES (3,NULL,'Old idea','',NULL,NULL,NULL,'MEDIUM','CANCELLED',1,5,NULL,1,2)")
        db.execSQL("INSERT INTO tasks $cols VALUES (4,NULL,'Fix tap','',2,20001,NULL,'URGENT','ON_HOLD',1,1,NULL,0,3)")
        db.execSQL("INSERT INTO reminders VALUES (1,1,99999999999)")
        db.execSQL("INSERT INTO attachments VALUES (1,1,'content://x','x.pdf',NULL,10,1)")
        db.execSQL("INSERT INTO activity VALUES (1,1,'CREATED','Created',1)")
        db.execSQL("INSERT INTO saved_views VALUES (1,'Mine','{}',1)")
        return db
    }

    private fun open(): Pair<AppDatabase, TaskRepository> {
        val db = Room.databaseBuilder(ctx, AppDatabase::class.java, name).addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).build()
        return db to TaskRepository(db, ReminderScheduler(ctx, db))
    }

    @Test fun upgradeFromVersion1KeepsEverything() = runBlocking<Unit> {
        createV1().apply { version = 1; close() }
        val (db, repo) = open()
        val all = repo.tasks.first().associateBy { it.id }

        assertEquals(setOf(1L, 2L, 3L, 4L), all.keys)
        val report = all.getValue(1)
        assertEquals("Report", report.title)
        assertEquals("Q1 numbers", report.description)
        assertEquals(20000L, report.dueDate)
        assertEquals(600, report.dueTime)
        assertFalse(report.completed)
        assertEquals(listOf("Work"), report.categories.map { it.name })
        assertEquals("work", report.categories.single().icon) // default icon mapped for known names
        assertEquals(99999999999L, report.reminderAt)
        assertNull(report.series)

        assertTrue(all.getValue(2).completed)
        assertTrue(all.getValue(3).completed)
        assertFalse(all.getValue(4).completed)
        assertEquals(listOf("Home"), all.getValue(4).categories.map { it.name })
        assertEquals(listOf("Work", "Home"), repo.categories.first().map { it.name })

        // Every row gets its own stable ID.
        assertEquals(4, all.values.map { it.uuid }.filter { it.length == 36 }.toSet().size)
        assertEquals(2, repo.categories.first().map { it.uuid }.toSet().size)

        val c = db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('attachments','activity','saved_views')")
        assertEquals(0, c.count)
        c.close()

        // Fully writable with the new features.
        val id = repo.create(TaskDraft("New", categoryIds = listOf(1, 2), rule = RecurrenceRule(Recurrence.WEEKLY), subtasks = listOf(SubtaskDraft(title = "a"))))
        val created = repo.tasks.first().first { it.id == id }
        assertEquals(2, created.categories.size)
        assertNotNull(created.series)
        assertEquals(1, created.subtasks.size)
        db.close()
    }

    @Test fun upgradeFromVersion2TurnsRepeatingTasksIntoSeries() = runBlocking<Unit> {
        val today = DateUtils.today()
        createV1().apply {
            // Apply the 1 -> 2 changes exactly as version 2.0 did, then add a repeating task the way 2.0 stored it.
            V1_TO_V2.forEach { execSQL(it) }
            execSQL(
                "INSERT INTO tasks (id,parentId,title,description,categoryId,dueDate,dueTime,priority,status,createdAt,updatedAt,completedAt,archived,position,recurrence,recurrenceInterval,recurrenceUnit) " +
                    "VALUES (10,NULL,'Water plants','',NULL,$today,540,'MEDIUM','NOT_STARTED',1,1,NULL,0,4,'CUSTOM',3,'DAY')"
            )
            execSQL("INSERT INTO task_categories VALUES (10, 2)")
            execSQL("INSERT INTO reminders (taskId, triggerAt) VALUES (10, ${DateUtils.dueInstant(today, 540) - 3_600_000})")
            version = 2
            close()
        }
        val (db, repo) = open()
        val plants = repo.tasks.first().first { it.id == 10L }
        assertNotNull(plants.series)
        val series = plants.series!!
        assertEquals(Recurrence.CUSTOM, series.rule.frequency)
        assertEquals(3, series.rule.interval)
        assertEquals(RecurrenceUnit.DAY, series.rule.unit)
        assertEquals(today, series.occurrenceDate)

        // Completing continues the schedule with category and reminder carried over.
        val r = repo.complete(10)!!
        assertEquals(today + 3, r.nextDate)
        val next = repo.tasks.first().first { it.id == r.nextId }
        assertEquals(listOf("Home"), next.categories.map { it.name })
        assertEquals(DateUtils.dueInstant(today + 3, 540) - 3_600_000, next.reminderAt)
        db.close()
    }

    companion object {
        val V1_TO_V2 = listOf(
            "CREATE TABLE IF NOT EXISTS `task_categories` (`taskId` INTEGER NOT NULL, `categoryId` INTEGER NOT NULL, PRIMARY KEY(`taskId`, `categoryId`), FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_task_categories_categoryId` ON `task_categories` (`categoryId`)",
            "INSERT OR IGNORE INTO task_categories (taskId, categoryId) SELECT id, categoryId FROM tasks WHERE categoryId IS NOT NULL",
            "ALTER TABLE tasks ADD COLUMN `recurrence` TEXT NOT NULL DEFAULT 'NONE'",
            "ALTER TABLE tasks ADD COLUMN `recurrenceInterval` INTEGER NOT NULL DEFAULT 1",
            "ALTER TABLE tasks ADD COLUMN `recurrenceUnit` TEXT NOT NULL DEFAULT 'DAY'",
            "UPDATE tasks SET parentId = NULL, archived = 0",
            "DROP TABLE IF EXISTS attachments", "DROP TABLE IF EXISTS activity", "DROP TABLE IF EXISTS saved_views",
        )
        val V1_SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `color` INTEGER NOT NULL, `icon` TEXT NOT NULL, `position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `parentId` INTEGER, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `categoryId` INTEGER, `dueDate` INTEGER, `dueTime` INTEGER, `priority` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `completedAt` INTEGER, `archived` INTEGER NOT NULL, `position` INTEGER NOT NULL, FOREIGN KEY(`parentId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_tasks_parentId` ON `tasks` (`parentId`)",
            "CREATE INDEX IF NOT EXISTS `index_tasks_categoryId` ON `tasks` (`categoryId`)",
            "CREATE INDEX IF NOT EXISTS `index_tasks_dueDate` ON `tasks` (`dueDate`)",
            "CREATE INDEX IF NOT EXISTS `index_tasks_status` ON `tasks` (`status`)",
            "CREATE TABLE IF NOT EXISTS `reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` INTEGER NOT NULL, `triggerAt` INTEGER NOT NULL, FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_reminders_taskId` ON `reminders` (`taskId`)",
            "CREATE TABLE IF NOT EXISTS `attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` INTEGER NOT NULL, `uri` TEXT NOT NULL, `name` TEXT NOT NULL, `mimeType` TEXT, `size` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_attachments_taskId` ON `attachments` (`taskId`)",
            "CREATE TABLE IF NOT EXISTS `activity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` INTEGER NOT NULL, `type` TEXT NOT NULL, `message` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_activity_taskId` ON `activity` (`taskId`)",
            "CREATE TABLE IF NOT EXISTS `saved_views` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `filterJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        )
    }
}
