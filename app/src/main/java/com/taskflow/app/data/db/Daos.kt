package com.taskflow.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class CountRow(val taskId: Long, val count: Int)

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks")
    suspend fun getAll(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun observe(id: Long): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks WHERE parentId = :parentId ORDER BY position, id")
    suspend fun children(parentId: Long): List<TaskEntity>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM tasks WHERE parentId IS :parentId")
    suspend fun nextPosition(parentId: Long?): Int

    @Insert suspend fun insert(task: TaskEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(tasks: List<TaskEntity>)
    @Update suspend fun update(task: TaskEntity)
    @Update suspend fun updateAll(tasks: List<TaskEntity>)
    @Delete suspend fun delete(task: TaskEntity)
    @Query("DELETE FROM tasks") suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY position, id")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY position, id")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories") suspend fun count(): Int
    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM categories") suspend fun nextPosition(): Int
    @Insert suspend fun insert(c: CategoryEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(c: List<CategoryEntity>)
    @Update suspend fun update(c: CategoryEntity)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM categories") suspend fun deleteAll()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders") fun observeAll(): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders") suspend fun getAll(): List<ReminderEntity>
    @Query("SELECT * FROM reminders WHERE taskId = :taskId ORDER BY triggerAt") fun observeFor(taskId: Long): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders WHERE taskId = :taskId ORDER BY triggerAt") suspend fun getFor(taskId: Long): List<ReminderEntity>
    @Query("SELECT * FROM reminders WHERE id = :id") suspend fun get(id: Long): ReminderEntity?
    @Insert suspend fun insert(r: ReminderEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(r: List<ReminderEntity>)
    @Query("DELETE FROM reminders WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM reminders") suspend fun deleteAll()
}

@Dao
interface AttachmentDao {
    @Query("SELECT taskId, COUNT(*) AS count FROM attachments GROUP BY taskId") fun observeCounts(): Flow<List<CountRow>>
    @Query("SELECT * FROM attachments WHERE taskId = :taskId ORDER BY addedAt") fun observeFor(taskId: Long): Flow<List<AttachmentEntity>>
    @Query("SELECT * FROM attachments WHERE taskId = :taskId") suspend fun getFor(taskId: Long): List<AttachmentEntity>
    @Query("SELECT * FROM attachments") suspend fun getAll(): List<AttachmentEntity>
    @Insert suspend fun insert(a: AttachmentEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(a: List<AttachmentEntity>)
    @Query("DELETE FROM attachments WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM attachments") suspend fun deleteAll()
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity WHERE taskId = :taskId ORDER BY timestamp DESC, id DESC") fun observeFor(taskId: Long): Flow<List<ActivityEntity>>
    @Query("SELECT * FROM activity WHERE taskId = :taskId") suspend fun getFor(taskId: Long): List<ActivityEntity>
    @Query("SELECT * FROM activity") suspend fun getAll(): List<ActivityEntity>
    @Insert suspend fun insert(a: ActivityEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(a: List<ActivityEntity>)
    @Query("DELETE FROM activity") suspend fun deleteAll()
}

@Dao
interface SavedViewDao {
    @Query("SELECT * FROM saved_views ORDER BY createdAt") fun observeAll(): Flow<List<SavedViewEntity>>
    @Query("SELECT * FROM saved_views") suspend fun getAll(): List<SavedViewEntity>
    @Insert suspend fun insert(v: SavedViewEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(v: List<SavedViewEntity>)
    @Query("DELETE FROM saved_views WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM saved_views") suspend fun deleteAll()
}
