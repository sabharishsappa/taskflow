package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val iconKey: String,
    val colorArgb: Long,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "activities",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["categoryId"]), Index(value = ["status"])]
)
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val notes: String = "",
    val categoryId: Long,
    val iconKey: String,
    val colorArgb: Long,
    val frequencyType: String, // FrequencyType.name
    val weekdaysMask: Int = 0b1111111, // bit 0 = Mon .. bit 6 = Sun
    val intervalDays: Int = 1,
    val dayOfMonth: Int = 1,
    val isFlexibleTime: Boolean = false,
    val scheduledHour: Int? = 8,
    val scheduledMinute: Int? = 0,
    val startDateEpochDay: Long,
    val endDateEpochDay: Long? = null,
    val discontinuedAtEpochDay: Long? = null,
    val reminderEnabled: Boolean = true,
    val reminderOffsetsCsv: String = "0", // e.g., "0,15" -> at time & 15m before
    val status: String = "ACTIVE", // ActivityStatus.name
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "activity_occurrences",
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["activityId", "originalDateEpochDay"], unique = true),
        Index(value = ["effectiveDateEpochDay"]),
        Index(value = ["status"])
    ]
)
data class OccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activityId: Long,
    val originalDateEpochDay: Long,
    val effectiveDateEpochDay: Long,
    val effectiveHour: Int? = null,
    val effectiveMinute: Int? = null,
    val status: String, // OccurrenceRecordStatus.name
    val wasRescheduled: Boolean = false,
    val completedAtMillis: Long? = null,
    val note: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)
