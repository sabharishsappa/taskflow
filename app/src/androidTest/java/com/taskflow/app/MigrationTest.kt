package com.taskflow.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Builds a database exactly as Taskflow 1.0.0 created it (SQL copied from the 1.0.0 APK's generated Room code),
 * then opens it with the current app database to prove upgrades keep every activity.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test.db"
    private lateinit var ctx: Context

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.deleteDatabase(name)
        val db = SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name), null)
        V1_SCHEMA.forEach { db.execSQL(it) }
        db.execSQL("INSERT INTO categories VALUES (1,'Work',${0xFF4F5BD5},'work',0,0), (2,'Home',${0xFF10B981},'home',1,0)")
        val cols = "(id,parentId,title,description,categoryId,dueDate,dueTime,priority,status,createdAt,updatedAt,completedAt,archived,position)"
        db.execSQL("INSERT INTO tasks $cols VALUES (1,NULL,'Report','Q1 numbers',1,20000,600,'HIGH','IN_PROGRESS',1,1,NULL,0,0)")
        db.execSQL("INSERT INTO tasks $cols VALUES (2,1,'Collect data','',1,NULL,NULL,'LOW','COMPLETED',1,2,2,0,1)")
        db.execSQL("INSERT INTO tasks $cols VALUES (3,NULL,'Old idea','',NULL,NULL,NULL,'MEDIUM','CANCELLED',1,5,NULL,1,2)")
        db.execSQL("INSERT INTO tasks $cols VALUES (4,NULL,'Fix tap','',2,20001,NULL,'URGENT','ON_HOLD',1,1,NULL,0,3)")
        db.execSQL("INSERT INTO reminders VALUES (1,1,99999999999)")
        db.execSQL("INSERT INTO attachments VALUES (1,1,'content://x','x.pdf',NULL,10,1)")
        db.execSQL("INSERT INTO activity VALUES (1,1,'CREATED','Created',1)")
        db.execSQL("INSERT INTO saved_views VALUES (1,'Mine','{}',1)")
        db.version = 1
        db.close()
    }

    @After fun tearDown() { ctx.deleteDatabase(name) }

    @Test fun upgradeKeepsActivitiesCategoriesAndReminders() = runBlocking {
        val db = Room.databaseBuilder(ctx, AppDatabase::class.java, name).addMigrations(AppDatabase.MIGRATION_1_2).build()
        val repo = TaskRepository(db, ReminderScheduler(ctx, db))
        val all = repo.activities.first().associateBy { it.id }

        assertEquals(setOf(1L, 2L, 3L, 4L), all.keys)
        val report = all.getValue(1)
        assertEquals("Report", report.title)
        assertEquals("Q1 numbers", report.description)
        assertEquals(20000L, report.dueDate)
        assertEquals(600, report.dueTime)
        assertFalse(report.completed) // in progress -> pending
        assertEquals(listOf("Work"), report.categories.map { it.name })
        assertEquals(99999999999L, report.reminderAt)
        assertEquals(Recurrence.NONE, report.recurrence)

        assertTrue(all.getValue(2).completed)          // former subtask is now its own activity
        assertTrue(all.getValue(3).completed)          // cancelled + archived -> completed, visible in history
        assertFalse(all.getValue(4).completed)         // on hold -> pending
        assertEquals(listOf("Home"), all.getValue(4).categories.map { it.name })
        assertEquals(listOf("Work", "Home"), repo.categories.first().map { it.name })

        // Removed features leave no tables behind.
        val c = db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('attachments','activity','saved_views')")
        assertEquals(0, c.count)
        c.close()

        // The upgraded database is fully writable with the new features.
        val id = repo.save(null, com.taskflow.app.data.repo.ActivityDraft("New", categoryIds = listOf(1, 2), recurrence = Recurrence.WEEKLY))
        assertEquals(2, repo.activities.first().first { it.id == id }.categories.size)
        db.close()
    }

    companion object {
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
