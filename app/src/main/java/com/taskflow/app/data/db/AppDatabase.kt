package com.taskflow.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class, TaskEntity::class, TaskCategoryEntity::class, ReminderEntity::class,
        SubtaskEntity::class, SeriesEntity::class, TombstoneEntity::class, HabitEntity::class, HabitLogEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun categoryDao(): CategoryDao
    abstract fun taskCategoryDao(): TaskCategoryDao
    abstract fun reminderDao(): ReminderDao
    abstract fun subtaskDao(): SubtaskDao
    abstract fun seriesDao(): SeriesDao
    abstract fun tombstoneDao(): TombstoneDao
    abstract fun habitDao(): HabitDao

    companion object {
        /**
         * Version 1 (full task manager) to version 2 (lightweight activities). Keeps every task and category:
         * the single category becomes a category link, subtasks become standalone activities, archived ones
         * come back to the list, and statuses collapse to Pending or Completed.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `task_categories` (`taskId` INTEGER NOT NULL, `categoryId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`taskId`, `categoryId`), " +
                        "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_categories_categoryId` ON `task_categories` (`categoryId`)")
                db.execSQL("INSERT OR IGNORE INTO task_categories (taskId, categoryId) SELECT id, categoryId FROM tasks WHERE categoryId IS NOT NULL")
                db.execSQL("ALTER TABLE tasks ADD COLUMN `recurrence` TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE tasks ADD COLUMN `recurrenceInterval` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE tasks ADD COLUMN `recurrenceUnit` TEXT NOT NULL DEFAULT 'DAY'")
                db.execSQL("UPDATE tasks SET parentId = NULL, archived = 0")
                db.execSQL("UPDATE tasks SET status = 'COMPLETED', completedAt = COALESCE(completedAt, updatedAt) WHERE status = 'CANCELLED'")
                db.execSQL("UPDATE tasks SET status = 'NOT_STARTED' WHERE status IN ('IN_PROGRESS', 'ON_HOLD')")
                db.execSQL("DROP TABLE IF EXISTS attachments")
                db.execSQL("DROP TABLE IF EXISTS activity")
                db.execSQL("DROP TABLE IF EXISTS saved_views")
            }
        }

        /**
         * Version 2 (lightweight) to version 3 (full task manager). Adds stable IDs and sync timestamps, importance,
         * subtasks, repeating series and deletion records. Every existing task, category and reminder is kept, and
         * repeating tasks become series so their schedule continues unchanged.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val uuidSql = "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || substr(hex(randomblob(2)), 2) || '-' || " +
                    "substr('89ab', 1 + (abs(random()) % 4), 1) || substr(hex(randomblob(2)), 2) || '-' || hex(randomblob(6)))"
                db.execSQL("ALTER TABLE categories ADD COLUMN `uuid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE categories ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE categories SET uuid = $uuidSql, updatedAt = createdAt")
                listOf("Work" to "work", "Personal" to "person", "Finance" to "wallet", "Family" to "family", "Health" to "health",
                    "Shopping" to "shopping", "Learning" to "school").forEach { (name, icon) ->
                    db.execSQL("UPDATE categories SET icon = ? WHERE name = ? AND icon = 'category'", arrayOf<Any>(icon, name))
                }
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_uuid` ON `categories` (`uuid`)")

                db.execSQL("ALTER TABLE tasks ADD COLUMN `uuid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN `important` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tasks ADD COLUMN `seriesId` INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN `occurrenceDate` INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN `snoozeAt` INTEGER")
                db.execSQL("UPDATE tasks SET uuid = $uuidSql")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tasks_uuid` ON `tasks` (`uuid`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tasks_seriesId_occurrenceDate` ON `tasks` (`seriesId`, `occurrenceDate`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subtasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, " +
                        "`taskId` INTEGER NOT NULL, `title` TEXT NOT NULL, `done` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_subtasks_taskId` ON `subtasks` (`taskId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_subtasks_uuid` ON `subtasks` (`uuid`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `series` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `description` TEXT NOT NULL, `priority` TEXT NOT NULL, `important` INTEGER NOT NULL, " +
                        "`dueTime` INTEGER, `reminderLeadMillis` INTEGER, `categoryIds` TEXT NOT NULL, `subtaskTitles` TEXT NOT NULL, " +
                        "`frequency` TEXT NOT NULL, `interval` INTEGER NOT NULL, `unit` TEXT NOT NULL, `weekdays` INTEGER NOT NULL, " +
                        "`monthDay` INTEGER, `startDate` INTEGER NOT NULL, `endDate` INTEGER, `maxCount` INTEGER, " +
                        "`generatedCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_series_uuid` ON `series` (`uuid`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tombstones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entity` TEXT NOT NULL, " +
                        "`uuid` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tombstones_uuid` ON `tombstones` (`uuid`)")

                // Turn each pending repeating task into a series anchored on its current date.
                val today = java.time.LocalDate.now().toEpochDay()
                val rows = mutableListOf<LongArray>()
                val meta = mutableListOf<Array<Any?>>()
                db.query(
                    "SELECT id, title, description, priority, dueDate, dueTime, recurrence, recurrenceInterval, recurrenceUnit, createdAt " +
                        "FROM tasks WHERE recurrence != 'NONE' AND status NOT IN ('COMPLETED', 'CANCELLED')"
                ).use { c ->
                    while (c.moveToNext()) {
                        rows += longArrayOf(c.getLong(0))
                        meta += arrayOf(
                            c.getString(1), c.getString(2), c.getString(3),
                            if (c.isNull(4)) null else c.getLong(4), if (c.isNull(5)) null else c.getInt(5),
                            c.getString(6), c.getInt(7), c.getString(8), c.getLong(9),
                        )
                    }
                }
                rows.forEachIndexed { i, r ->
                    val id = r[0]
                    val m = meta[i]
                    val date = (m[3] as Long?) ?: today
                    val time = m[4] as Int?
                    val reminder = db.query("SELECT MAX(triggerAt) FROM reminders WHERE taskId = ?", arrayOf<Any>(id)).use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
                    }
                    val lead = reminder?.let { com.taskflow.app.domain.DateUtils.dueInstant(date, time) - it }
                    val cats = db.query("SELECT categoryId FROM task_categories WHERE taskId = ?", arrayOf<Any>(id)).use { c ->
                        buildList { while (c.moveToNext()) add(c.getLong(0)) }
                    }.joinToString(",")
                    val now = System.currentTimeMillis()
                    db.execSQL(
                        "INSERT INTO series (uuid, title, description, priority, important, dueTime, reminderLeadMillis, categoryIds, subtaskTitles, " +
                            "frequency, `interval`, unit, weekdays, monthDay, startDate, endDate, maxCount, generatedCount, createdAt, updatedAt) " +
                            "VALUES ($uuidSql, ?, ?, ?, 0, ?, ?, ?, '', ?, ?, ?, 0, NULL, ?, NULL, NULL, 1, ?, ?)",
                        arrayOf<Any?>(m[0], m[1], m[2], time, lead, cats, m[5], m[6], m[7], date, m[8], now),
                    )
                    val seriesId = db.query("SELECT last_insert_rowid()").use { c -> c.moveToFirst(); c.getLong(0) }
                    db.execSQL("UPDATE tasks SET seriesId = ?, occurrenceDate = ?, dueDate = ? WHERE id = ?", arrayOf<Any>(seriesId, date, date, id))
                }
            }
        }

        /** Version 3 to 4: adds the habit tracker. Nothing existing changes. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL, `schedule` TEXT NOT NULL, `target` INTEGER NOT NULL, " +
                        "`reminderMinutes` INTEGER, `archived` INTEGER NOT NULL, `position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habits_uuid` ON `habits` (`uuid`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `habit_logs` (`habitId` INTEGER NOT NULL, `date` INTEGER NOT NULL, `count` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`habitId`, `date`), " +
                        "FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_logs_date` ON `habit_logs` (`date`)")
            }
        }

        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "taskflow.db")
                .addMigrations(*ALL_MIGRATIONS)
                .build()
    }
}
