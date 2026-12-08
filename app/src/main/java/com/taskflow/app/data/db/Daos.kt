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
    @Query("SELECT * FROM tasks WHERE uuid = :uuid") suspend fun getByUuid(uuid: String): TaskEntity?
    @Query("SELECT * FROM tasks WHERE seriesId = :seriesId") suspend fun forSeries(seriesId: Long): List<TaskEntity>
    @Query("SELECT COUNT(*) FROM tasks WHERE seriesId = :seriesId AND occurrenceDate = :date") suspend fun occurrenceCount(seriesId: Long, date: Long): Int
    @Insert suspend fun insert(task: TaskEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(tasks: List<TaskEntity>)
    @Update suspend fun update(task: TaskEntity)
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM tasks") suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY position, id") fun observeAll(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories ORDER BY position, id") suspend fun getAll(): List<CategoryEntity>
    @Query("SELECT * FROM categories WHERE id = :id") suspend fun get(id: Long): CategoryEntity?
    @Query("SELECT COUNT(*) FROM categories") suspend fun count(): Int
    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM categories") suspend fun nextPosition(): Int
    @Insert suspend fun insert(c: CategoryEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(c: List<CategoryEntity>)
    @Query("UPDATE categories SET name = :name, color = :color, icon = :icon, updatedAt = :now WHERE id = :id")
    suspend fun update(id: Long, name: String, color: Long, icon: String, now: Long = System.currentTimeMillis())
    @Query("DELETE FROM categories WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM categories") suspend fun deleteAll()
}

@Dao
interface TaskCategoryDao {
    @Query("SELECT * FROM task_categories") fun observeAll(): Flow<List<TaskCategoryEntity>>
    @Query("SELECT * FROM task_categories") suspend fun getAll(): List<TaskCategoryEntity>
    @Query("SELECT * FROM task_categories WHERE taskId = :taskId") suspend fun getFor(taskId: Long): List<TaskCategoryEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(rows: List<TaskCategoryEntity>)
    @Query("DELETE FROM task_categories WHERE taskId = :taskId") suspend fun clear(taskId: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders") fun observeAll(): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders") suspend fun getAll(): List<ReminderEntity>
    @Query("SELECT * FROM reminders WHERE taskId = :taskId ORDER BY triggerAt") suspend fun getFor(taskId: Long): List<ReminderEntity>
    @Insert suspend fun insert(r: ReminderEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(r: List<ReminderEntity>)
    @Query("DELETE FROM reminders WHERE taskId = :taskId") suspend fun clear(taskId: Long)
}

@Dao
interface SubtaskDao {
    @Query("SELECT * FROM subtasks ORDER BY position, id") fun observeAll(): Flow<List<SubtaskEntity>>
    @Query("SELECT * FROM subtasks ORDER BY position, id") suspend fun getAll(): List<SubtaskEntity>
    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY position, id") suspend fun getFor(taskId: Long): List<SubtaskEntity>
    @Insert suspend fun insert(s: SubtaskEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(s: List<SubtaskEntity>)
    @Update suspend fun update(s: SubtaskEntity)
    @Query("DELETE FROM subtasks WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM subtasks WHERE taskId = :taskId") suspend fun clear(taskId: Long)
}

@Dao
interface SeriesDao {
    @Query("SELECT * FROM series") fun observeAll(): Flow<List<SeriesEntity>>
    @Query("SELECT * FROM series") suspend fun getAll(): List<SeriesEntity>
    @Query("SELECT * FROM series WHERE id = :id") suspend fun get(id: Long): SeriesEntity?
    @Query("SELECT * FROM series WHERE uuid = :uuid") suspend fun getByUuid(uuid: String): SeriesEntity?
    @Insert suspend fun insert(s: SeriesEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(s: List<SeriesEntity>)
    @Update suspend fun update(s: SeriesEntity)
    @Query("DELETE FROM series WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM series") suspend fun deleteAll()
}

@Dao
interface TombstoneDao {
    @Insert suspend fun insert(t: TombstoneEntity): Long
    @Query("SELECT * FROM tombstones") suspend fun getAll(): List<TombstoneEntity>
    @Query("DELETE FROM tombstones WHERE uuid = :uuid") suspend fun forget(uuid: String)
    @Query("DELETE FROM tombstones WHERE deletedAt < :before") suspend fun purgeBefore(before: Long)
}
