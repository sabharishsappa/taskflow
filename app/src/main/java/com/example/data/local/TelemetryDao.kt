package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TelemetryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: TelemetrySnapshotEntity)

    @Query(
        "SELECT * FROM telemetry_snapshots " +
            "WHERE timestampMillis >= :sinceMillis " +
            "ORDER BY timestampMillis ASC"
    )
    fun observeSnapshotsSince(sinceMillis: Long): Flow<List<TelemetrySnapshotEntity>>

    @Query("SELECT * FROM telemetry_snapshots ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeLatestSnapshots(limit: Int): Flow<List<TelemetrySnapshotEntity>>

    @Query("SELECT COUNT(*) FROM telemetry_snapshots")
    fun observeSnapshotCount(): Flow<Int>

    @Query("DELETE FROM telemetry_snapshots WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneSnapshotsBefore(cutoffMillis: Long)

    @Query("DELETE FROM telemetry_snapshots")
    suspend fun clearSnapshots()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBootEvent(event: BootEventEntity)

    @Query("SELECT * FROM boot_events ORDER BY bootTimestampMillis DESC LIMIT 20")
    fun observeBootEvents(): Flow<List<BootEventEntity>>
}
