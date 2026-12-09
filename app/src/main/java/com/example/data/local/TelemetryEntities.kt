package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "telemetry_snapshots",
    indices = [Index(value = ["timestampMillis"])]
)
data class TelemetrySnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val ramPercent: Float,
    val batteryPercent: Int,
    val batteryTempCelsius: Float,
    val batteryVoltageMv: Int,
    val batteryCurrentMa: Float?,
    val isCharging: Boolean,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long,
    val storageUsedBytes: Long,
    val storageTotalBytes: Long,
    val cpuPercent: Float?,
    val thermalStatus: Int
)

@Entity(
    tableName = "boot_events",
    indices = [Index(value = ["bootTimestampMillis"], unique = true)]
)
data class BootEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bootTimestampMillis: Long,
    val recordedAtMillis: Long,
    val androidVersion: String,
    val securityPatch: String,
    val kernelVersion: String
)
