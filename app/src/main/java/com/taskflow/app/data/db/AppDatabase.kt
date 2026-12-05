package com.taskflow.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CategoryEntity::class, TaskEntity::class, TaskCategoryEntity::class, ReminderEntity::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun categoryDao(): CategoryDao
    abstract fun taskCategoryDao(): TaskCategoryDao
    abstract fun reminderDao(): ReminderDao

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

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "taskflow.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
