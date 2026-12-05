package com.taskflow.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks") fun observeAll(): Flow<List<TaskEntity>>
    @Query("SELECT * FROM tasks") suspend fun getAll(): List<TaskEntity>
    @Query("SELECT * FROM tasks WHERE id = :id") suspend fun get(id: Long): TaskEntity?
    @Insert suspend fun insert(task: TaskEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(tasks: List<TaskEntity>)
    @Update suspend fun update(task: TaskEntity)
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY position, id") fun observeAll(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories ORDER BY position, id") suspend fun getAll(): List<CategoryEntity>
    @Query("SELECT COUNT(*) FROM categories") suspend fun count(): Int
    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM categories") suspend fun nextPosition(): Int
    @Insert suspend fun insert(c: CategoryEntity): Long
    @Insert suspend fun insertAll(c: List<CategoryEntity>)
    @Query("UPDATE categories SET name = :name, color = :color WHERE id = :id") suspend fun update(id: Long, name: String, color: Long)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface TaskCategoryDao {
    @Query("SELECT * FROM task_categories") fun observeAll(): Flow<List<TaskCategoryEntity>>
    @Query("SELECT * FROM task_categories WHERE taskId = :taskId") suspend fun getFor(taskId: Long): List<TaskCategoryEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(rows: List<TaskCategoryEntity>)
    @Query("DELETE FROM task_categories WHERE taskId = :taskId") suspend fun clear(taskId: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders") fun observeAll(): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders WHERE taskId = :taskId ORDER BY triggerAt") suspend fun getFor(taskId: Long): List<ReminderEntity>
    @Insert suspend fun insert(r: ReminderEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(r: List<ReminderEntity>)
    @Query("DELETE FROM reminders WHERE taskId = :taskId") suspend fun clear(taskId: Long)
}
