package com.taskflow.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "habits", indices = [Index(value = ["uuid"], unique = true)])
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = newUuid(),
    val name: String,
    val icon: String,
    val color: Long,
    val schedule: String,
    val target: Int = 1,
    val reminderMinutes: Int? = null,
    val archived: Boolean = false,
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "habit_logs",
    primaryKeys = ["habitId", "date"],
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("date")],
)
data class HabitLogEntity(
    val habitId: Long,
    val date: Long,      // epoch day
    val count: Int,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY position, id") fun observeAll(): Flow<List<HabitEntity>>
    @Query("SELECT * FROM habits ORDER BY position, id") suspend fun getAll(): List<HabitEntity>
    @Query("SELECT * FROM habits WHERE id = :id") suspend fun get(id: Long): HabitEntity?
    @Query("SELECT * FROM habits WHERE uuid = :uuid") suspend fun getByUuid(uuid: String): HabitEntity?
    @Query("SELECT COUNT(*) FROM habits") suspend fun count(): Int
    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM habits") suspend fun nextPosition(): Int
    @Insert suspend fun insert(h: HabitEntity): Long
    @Update suspend fun update(h: HabitEntity)
    @Query("DELETE FROM habits WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM habits") suspend fun deleteAll()

    @Query("SELECT * FROM habit_logs WHERE date >= :from") fun observeLogs(from: Long): Flow<List<HabitLogEntity>>
    @Query("SELECT * FROM habit_logs") suspend fun allLogs(): List<HabitLogEntity>
    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND date >= :from") suspend fun logsFor(habitId: Long, from: Long): List<HabitLogEntity>
    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND date = :date") suspend fun log(habitId: Long, date: Long): HabitLogEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertLog(l: HabitLogEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertLogs(l: List<HabitLogEntity>)
    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND date = :date") suspend fun deleteLog(habitId: Long, date: Long)
}
