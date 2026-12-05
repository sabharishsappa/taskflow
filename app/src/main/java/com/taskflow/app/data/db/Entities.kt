package com.taskflow.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.TaskStatus
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Long,
    val icon: String,
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["parentId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("parentId"), Index("categoryId"), Index("dueDate"), Index("status")],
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
)

@Serializable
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

@Serializable
@Entity(
    tableName = "attachments",
    foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val uri: String,
    val name: String,
    val mimeType: String? = null,
    val size: Long = 0,
    val addedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "activity",
    foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val type: String,
    val message: String,
    @ColumnInfo(name = "timestamp") val timestamp: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "saved_views")
data class SavedViewEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val filterJson: String,
    val createdAt: Long = System.currentTimeMillis(),
)

class Converters {
    @TypeConverter fun priorityToString(p: Priority): String = p.name
    @TypeConverter fun stringToPriority(s: String): Priority = runCatching { Priority.valueOf(s) }.getOrDefault(Priority.MEDIUM)
    @TypeConverter fun statusToString(s: TaskStatus): String = s.name
    @TypeConverter fun stringToStatus(s: String): TaskStatus = runCatching { TaskStatus.valueOf(s) }.getOrDefault(TaskStatus.NOT_STARTED)
}
