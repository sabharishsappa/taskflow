package com.taskflow.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.domain.TaskStatus

@Entity(tableName = "categories", indices = [Index(value = ["uuid"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Long,
    val icon: String = "category",
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    /** Stable identifier for backups, Excel and future sync; never reused. */
    @ColumnInfo(defaultValue = "''") val uuid: String = newUuid(),
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = System.currentTimeMillis(),
)

fun newUuid(): String = java.util.UUID.randomUUID().toString()

/**
 * One activity. Columns from version 1 (parentId, categoryId, priority, archived, position) are kept so
 * existing installs upgrade without rebuilding the table; categories now live in [TaskCategoryEntity].
 */
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["parentId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index("parentId"), Index("categoryId"), Index("dueDate"), Index("status"),
        Index(value = ["uuid"], unique = true),
        // One occurrence per series per scheduled date: the database itself refuses duplicates.
        Index(value = ["seriesId", "occurrenceDate"], unique = true),
    ],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentId: Long? = null,
    val title: String,
    val description: String = "",
    val categoryId: Long? = null,
    val dueDate: Long? = null,
    val dueTime: Int? = null,
    val priority: Priority = Priority.MEDIUM,
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val archived: Boolean = false,
    val position: Int = 0,
    @ColumnInfo(defaultValue = "'NONE'") val recurrence: Recurrence = Recurrence.NONE,
    @ColumnInfo(defaultValue = "1") val recurrenceInterval: Int = 1,
    @ColumnInfo(defaultValue = "'DAY'") val recurrenceUnit: RecurrenceUnit = RecurrenceUnit.DAY,
    @ColumnInfo(defaultValue = "''") val uuid: String = newUuid(),
    @ColumnInfo(defaultValue = "0") val important: Boolean = false,
    /** The repeating series this task is an occurrence of, if any. */
    val seriesId: Long? = null,
    /** The date the series scheduled this occurrence for (the due date may later be moved). */
    val occurrenceDate: Long? = null,
    /** Pending snooze alarm, kept in the database so it survives reboots. */
    val snoozeAt: Long? = null,
)

@Entity(
    tableName = "subtasks",
    foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId"), Index(value = ["uuid"], unique = true)],
)
data class SubtaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = newUuid(),
    val taskId: Long,
    val title: String,
    val done: Boolean = false,
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * The template and rule of a repeating task. Occurrences are ordinary tasks pointing here; the next one is generated
 * from this template, so editing "this occurrence only" never changes the rest of the series.
 */
@Entity(tableName = "series", indices = [Index(value = ["uuid"], unique = true)])
data class SeriesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = newUuid(),
    val title: String,
    val description: String = "",
    val priority: Priority = Priority.MEDIUM,
    val important: Boolean = false,
    val dueTime: Int? = null,
    /** Reminder as a lead time before each occurrence's due moment; null for no reminder. */
    val reminderLeadMillis: Long? = null,
    val categoryIds: String = "",
    val subtaskTitles: String = "",
    val frequency: Recurrence,
    val interval: Int = 1,
    val unit: RecurrenceUnit = RecurrenceUnit.DAY,
    val weekdays: Int = 0,
    val monthDay: Int? = null,
    val startDate: Long,
    val endDate: Long? = null,
    val maxCount: Int? = null,
    val generatedCount: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Records deletions so a future sync can propagate them. */
@Entity(tableName = "tombstones", indices = [Index("uuid")])
data class TombstoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entity: String,
    val uuid: String,
    val deletedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "task_categories",
    primaryKeys = ["taskId", "categoryId"],
    foreignKeys = [
        ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("categoryId")],
)
data class TaskCategoryEntity(val taskId: Long, val categoryId: Long)

@Entity(
    tableName = "reminders",
    foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val triggerAt: Long,
)

class Converters {
    @TypeConverter fun priorityToString(p: Priority): String = p.name
    @TypeConverter fun stringToPriority(s: String): Priority = runCatching { Priority.valueOf(s) }.getOrDefault(Priority.MEDIUM)
    @TypeConverter fun statusToString(s: TaskStatus): String = s.name
    @TypeConverter fun stringToStatus(s: String): TaskStatus = runCatching { TaskStatus.valueOf(s) }.getOrDefault(TaskStatus.NOT_STARTED)
    @TypeConverter fun recurrenceToString(r: Recurrence): String = r.name
    @TypeConverter fun stringToRecurrence(s: String): Recurrence = runCatching { Recurrence.valueOf(s) }.getOrDefault(Recurrence.NONE)
    @TypeConverter fun unitToString(u: RecurrenceUnit): String = u.name
    @TypeConverter fun stringToUnit(s: String): RecurrenceUnit = runCatching { RecurrenceUnit.valueOf(s) }.getOrDefault(RecurrenceUnit.DAY)
}
