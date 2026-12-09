package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TelemetrySnapshotEntity::class, BootEventEntity::class],
    version = 1,
    exportSchema = false
)
abstract class RamLensDatabase : RoomDatabase() {
    abstract fun telemetryDao(): TelemetryDao

    companion object {
        @Volatile
        private var instance: RamLensDatabase? = null

        fun getInstance(context: Context): RamLensDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    RamLensDatabase::class.java,
                    "ram_lens_telemetry.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
