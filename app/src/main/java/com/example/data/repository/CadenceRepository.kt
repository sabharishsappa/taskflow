package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.backup.BackupExportManager
import com.example.data.backup.BackupScheduler
import com.example.data.backup.LocalBackupEntry
import com.example.data.backup.RestoreSummary
import com.example.data.local.ActivityEntity
import com.example.data.local.CadenceDatabase
import com.example.data.local.CategoryEntity
import com.example.data.local.OccurrenceEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.data.model.ActivityStatus
import com.example.data.model.AnalyticsTimeframe
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplaySize
import com.example.data.model.AppFontStyle
import com.example.data.model.BackupScheduleFrequency
import com.example.data.model.DateTimeUtil
import com.example.data.model.FrequencyType
import com.example.data.model.OccurrenceRecordStatus
import com.example.data.model.ThemeMode
import com.example.data.model.TimelineViewMode
import com.example.notifications.ReminderScheduler
import kotlinx.coroutines.flow.Flow

class CadenceRepository(
    private val database: CadenceDatabase,
    private val preferencesRepository: PreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val backupExportManager: BackupExportManager,
    private val backupScheduler: BackupScheduler
) {
    private val categoryDao = database.categoryDao()
    private val activityDao = database.activityDao()
    private val occurrenceDao = database.occurrenceDao()

    val categoriesFlow: Flow<List<CategoryEntity>> = categoryDao.observeAll()
    val activitiesFlow: Flow<List<ActivityEntity>> = activityDao.observeAll()
    val occurrencesFlow: Flow<List<OccurrenceEntity>> = occurrenceDao.observeAll()
    val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferencesFlow

    suspend fun ensureDefaultCategories() {
        if (categoryDao.count() == 0) {
            categoryDao.insertAll(defaultCategories())
        }
    }

    private fun defaultCategories(): List<CategoryEntity> = listOf(
        CategoryEntity(
            name = "Fitness",
            iconKey = "fitness",
            colorArgb = 0xFF10B981,
            isDefault = true,
            sortOrder = 0
        ),
        CategoryEntity(
            name = "Medication",
            iconKey = "medication",
            colorArgb = 0xFF3B82F6,
            isDefault = true,
            sortOrder = 1
        ),
        CategoryEntity(
            name = "Hair Care",
            iconKey = "hair_care",
            colorArgb = 0xFFF59E0B,
            isDefault = true,
            sortOrder = 2
        ),
        CategoryEntity(
            name = "Personal Care",
            iconKey = "skincare",
            colorArgb = 0xFFEC4899,
            isDefault = true,
            sortOrder = 3
        )
    )

    // --- Category Operations ---

    suspend fun saveCategory(category: CategoryEntity): Long {
        val id = if (category.id == 0L) {
            categoryDao.insert(category)
        } else {
            categoryDao.update(category)
            category.id
        }
        syncReminders()
        return id
    }

    suspend fun deleteCategory(categoryId: Long): Boolean {
        val allCats = categoryDao.getAll()
        if (allCats.size <= 1) return false
        val fallback = allCats.firstOrNull { it.id != categoryId } ?: return false
        database.withTransaction {
            activityDao.reassignCategory(oldCategoryId = categoryId, newCategoryId = fallback.id)
            categoryDao.deleteById(categoryId)
        }
        syncReminders()
        return true
    }

    // --- Activity Operations ---

    suspend fun saveActivity(activity: ActivityEntity): Long {
        val now = System.currentTimeMillis()
        val toSave = activity.copy(updatedAtMillis = now)
        val id = if (toSave.id == 0L) {
            activityDao.insert(toSave.copy(createdAtMillis = now))
        } else {
            activityDao.update(toSave)
            toSave.id
        }
        syncReminders()
        return id
    }

    suspend fun updateActivityStatus(activityId: Long, newStatus: ActivityStatus) {
        val existing = activityDao.getById(activityId) ?: return
        val today = DateTimeUtil.todayEpochDay()
        val updated = when (newStatus) {
            ActivityStatus.ACTIVE -> existing.copy(
                status = ActivityStatus.ACTIVE.name,
                discontinuedAtEpochDay = null,
                updatedAtMillis = System.currentTimeMillis()
            )
            ActivityStatus.PAUSED -> existing.copy(
                status = ActivityStatus.PAUSED.name,
                updatedAtMillis = System.currentTimeMillis()
            )
            ActivityStatus.DISCONTINUED -> existing.copy(
                status = ActivityStatus.DISCONTINUED.name,
                discontinuedAtEpochDay = existing.discontinuedAtEpochDay ?: today,
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        activityDao.update(updated)
        syncReminders()
    }

    suspend fun deleteActivityPermanently(activityId: Long) {
        activityDao.deleteById(activityId)
        syncReminders()
    }

    // --- Occurrence Operations (Zero Duplicates Enforced by Unique Composite Index) ---

    suspend fun markOccurrenceComplete(activityId: Long, originalDateEpochDay: Long) {
        val activity = activityDao.getById(activityId) ?: return
        val existing = occurrenceDao.getOccurrence(activityId, originalDateEpochDay)
        val now = System.currentTimeMillis()
        val updated = OccurrenceEntity(
            id = existing?.id ?: 0,
            activityId = activityId,
            originalDateEpochDay = originalDateEpochDay,
            effectiveDateEpochDay = existing?.effectiveDateEpochDay ?: originalDateEpochDay,
            effectiveHour = existing?.effectiveHour ?: activity.scheduledHour,
            effectiveMinute = existing?.effectiveMinute ?: activity.scheduledMinute,
            status = OccurrenceRecordStatus.COMPLETED.name,
            wasRescheduled = existing?.wasRescheduled ?: false,
            completedAtMillis = now,
            note = existing?.note ?: "",
            updatedAtMillis = now
        )
        occurrenceDao.upsert(updated)
        reminderScheduler.cancelNotification(activityId, originalDateEpochDay)
        syncReminders()
    }

    suspend fun markOccurrenceSkipped(activityId: Long, originalDateEpochDay: Long) {
        val activity = activityDao.getById(activityId) ?: return
        val existing = occurrenceDao.getOccurrence(activityId, originalDateEpochDay)
        val now = System.currentTimeMillis()
        val updated = OccurrenceEntity(
            id = existing?.id ?: 0,
            activityId = activityId,
            originalDateEpochDay = originalDateEpochDay,
            effectiveDateEpochDay = existing?.effectiveDateEpochDay ?: originalDateEpochDay,
            effectiveHour = existing?.effectiveHour ?: activity.scheduledHour,
            effectiveMinute = existing?.effectiveMinute ?: activity.scheduledMinute,
            status = OccurrenceRecordStatus.SKIPPED.name,
            wasRescheduled = existing?.wasRescheduled ?: false,
            completedAtMillis = null,
            note = existing?.note ?: "",
            updatedAtMillis = now
        )
        occurrenceDao.upsert(updated)
        reminderScheduler.cancelNotification(activityId, originalDateEpochDay)
        syncReminders()
    }

    suspend fun rescheduleOccurrence(
        activityId: Long,
        originalDateEpochDay: Long,
        newDateEpochDay: Long,
        newHour: Int?,
        newMinute: Int?
    ) {
        val existing = occurrenceDao.getOccurrence(activityId, originalDateEpochDay)
        val now = System.currentTimeMillis()
        val updated = OccurrenceEntity(
            id = existing?.id ?: 0,
            activityId = activityId,
            originalDateEpochDay = originalDateEpochDay,
            effectiveDateEpochDay = newDateEpochDay,
            effectiveHour = newHour,
            effectiveMinute = newMinute,
            status = OccurrenceRecordStatus.RESCHEDULED.name,
            wasRescheduled = true,
            completedAtMillis = null,
            note = existing?.note ?: "",
            updatedAtMillis = now
        )
        occurrenceDao.upsert(updated)
        reminderScheduler.cancelNotification(activityId, originalDateEpochDay)
        syncReminders()
    }

    suspend fun resetOccurrenceToPending(activityId: Long, originalDateEpochDay: Long) {
        val existing = occurrenceDao.getOccurrence(activityId, originalDateEpochDay) ?: return
        val now = System.currentTimeMillis()
        if (existing.wasRescheduled) {
            occurrenceDao.upsert(
                existing.copy(
                    status = OccurrenceRecordStatus.RESCHEDULED.name,
                    completedAtMillis = null,
                    updatedAtMillis = now
                )
            )
        } else {
            occurrenceDao.deleteOccurrence(activityId, originalDateEpochDay)
        }
        syncReminders()
    }

    suspend fun getAllOccurrences(): List<OccurrenceEntity> = occurrenceDao.getAll()

    // --- Preferences ---

    suspend fun setThemeMode(mode: ThemeMode) = preferencesRepository.setThemeMode(mode)

    suspend fun setColorTheme(colorTheme: AppColorTheme) = preferencesRepository.setColorTheme(colorTheme)

    suspend fun setDisplaySize(displaySize: AppDisplaySize) = preferencesRepository.setDisplaySize(displaySize)

    suspend fun setFontStyle(fontStyle: AppFontStyle) = preferencesRepository.setFontStyle(fontStyle)

    suspend fun setUpcomingEventsCount(count: Int) = preferencesRepository.setUpcomingEventsCount(count)

    suspend fun setUse24HourFormat(use24Hour: Boolean) {
        preferencesRepository.setUse24HourFormat(use24Hour)
        syncReminders()
    }

    suspend fun setRemindersGloballyEnabled(enabled: Boolean) {
        preferencesRepository.setRemindersGloballyEnabled(enabled)
        syncReminders()
    }

    suspend fun setAlwaysOnTimelineEnabled(enabled: Boolean) {
        preferencesRepository.setAlwaysOnTimelineEnabled(enabled)
        syncReminders()
    }

    suspend fun setDefaultReminderOffsetMinutes(minutes: Int) =
        preferencesRepository.setDefaultReminderOffsetMinutes(minutes)

    suspend fun setShowCompletedInTimeline(show: Boolean) =
        preferencesRepository.setShowCompletedInTimeline(show)

    suspend fun setShowSkippedInTimeline(show: Boolean) =
        preferencesRepository.setShowSkippedInTimeline(show)

    suspend fun setTimelineViewMode(mode: TimelineViewMode) =
        preferencesRepository.setTimelineViewMode(mode)

    suspend fun setDefaultAnalyticsTimeframe(timeframe: AnalyticsTimeframe) =
        preferencesRepository.setDefaultAnalyticsTimeframe(timeframe)

    suspend fun setBackupScheduleFrequency(frequency: BackupScheduleFrequency) {
        preferencesRepository.setBackupScheduleFrequency(frequency)
        syncBackupSchedule()
    }

    suspend fun setBackupScheduleTime(hour: Int, minute: Int) {
        preferencesRepository.setBackupScheduleTime(hour, minute)
        syncBackupSchedule()
    }

    suspend fun setBackupRetentionCount(count: Int) {
        preferencesRepository.setBackupRetentionCount(count)
    }

    suspend fun setBackupFolder(uri: String?, label: String?) {
        preferencesRepository.setBackupFolder(uri, label)
    }

    // --- Notifications ---

    suspend fun syncReminders() {
        val prefs = preferencesRepository.getCurrentPreferences()
        val activities = activityDao.getAll()
        val categories = categoryDao.getAll()
        val occurrences = occurrenceDao.getAll()
        reminderScheduler.syncUpcomingAlarms(
            activities = activities,
            categories = categories,
            occurrences = occurrences,
            globallyEnabled = prefs.remindersGloballyEnabled,
            use24HourFormat = prefs.use24HourFormat
        )
        reminderScheduler.updateAlwaysOnTimelineNotification(
            activities = activities,
            categories = categories,
            occurrences = occurrences,
            enabled = prefs.alwaysOnTimelineEnabled,
            use24HourFormat = prefs.use24HourFormat
        )
    }

    fun sendTestNotification(): Boolean = reminderScheduler.sendTestNotification()

    fun hasNotificationPermission(): Boolean = reminderScheduler.hasNotificationPermission()

    // --- Backup, Restore & Scheduled Auto-Backup ---

    suspend fun syncBackupSchedule() {
        val prefs = preferencesRepository.getCurrentPreferences()
        backupScheduler.syncSchedule(prefs)
    }

    suspend fun syncBackupScheduleAndCatchUp() {
        val prefs = preferencesRepository.getCurrentPreferences()
        if (BackupScheduler.isBackupOverdue(prefs)) {
            runCatching { backupExportManager.createManagedBackup(isScheduled = true) }
        }
        syncBackupSchedule()
    }

    suspend fun runScheduledBackupNow(): LocalBackupEntry {
        val entry = backupExportManager.createManagedBackup(isScheduled = true)
        syncBackupSchedule()
        return entry
    }

    suspend fun createManualBackupSnapshot(): LocalBackupEntry {
        val entry = backupExportManager.createManagedBackup(isScheduled = false)
        syncBackupSchedule()
        return entry
    }

    suspend fun listManagedBackups(): List<LocalBackupEntry> =
        backupExportManager.listManagedBackups()

    suspend fun readManagedBackup(fileName: String): String =
        backupExportManager.readManagedBackup(fileName)

    suspend fun deleteManagedBackup(fileName: String): Boolean =
        backupExportManager.deleteManagedBackup(fileName)

    suspend fun restoreManagedBackup(fileName: String): RestoreSummary {
        val json = backupExportManager.readManagedBackup(fileName)
        return restoreBackupJson(json)
    }

    suspend fun exportCsv(): String = backupExportManager.exportHistoryToCsv()

    suspend fun importCsv(csv: String): RestoreSummary {
        val result = backupExportManager.importHistoryFromCsv(csv)
        syncReminders()
        return result
    }

    suspend fun exportBackupJson(): String {
        val json = backupExportManager.exportFullBackupJson(isScheduled = false)
        preferencesRepository.setLastBackupAtMillis(System.currentTimeMillis())
        syncBackupSchedule()
        return json
    }

    suspend fun restoreBackupJson(json: String): RestoreSummary {
        val result = backupExportManager.restoreFullBackupJson(json)
        ensureDefaultCategories()
        syncReminders()
        syncBackupSchedule()
        return result
    }

    /**
     * Automatically seeds one dummy event per category (max 4) once on initial launch when
     * no activities exist yet.
     */
    suspend fun ensureInitialDummyEvents() {
        ensureDefaultCategories()
        if (preferencesRepository.hasSeededDummyEvents()) return
        if (activityDao.getAll().isEmpty()) {
            loadStarterRoutine()
        }
        preferencesRepository.markDummyEventsSeeded()
    }

    /**
     * Creates one dummy event in each category (max 4) with clean recent history so Today,
     * Upcoming Queue, and Insights are immediately ready to explore.
     */
    suspend fun loadStarterRoutine() {
        ensureDefaultCategories()
        val categories = categoryDao.getAll().take(4)
        if (categories.isEmpty()) return

        val today = DateTimeUtil.todayEpochDay()
        val startDay = today - 6L // Even offset so alternate-day activities also land on today

        val starterActivities = categories.mapIndexed { index, cat ->
            when (cat.name.lowercase()) {
                "fitness" -> ActivityEntity(
                    name = "Morning Brisk Walk",
                    notes = "30 minutes outdoor pace walk",
                    categoryId = cat.id,
                    iconKey = "walk",
                    colorArgb = cat.colorArgb,
                    frequencyType = FrequencyType.DAILY.name,
                    scheduledHour = 7,
                    scheduledMinute = 30,
                    startDateEpochDay = startDay,
                    reminderEnabled = true,
                    reminderOffsetsCsv = "0,15"
                )
                "medication" -> ActivityEntity(
                    name = "Daily Multivitamin",
                    notes = "Take after breakfast with water",
                    categoryId = cat.id,
                    iconKey = "medication",
                    colorArgb = cat.colorArgb,
                    frequencyType = FrequencyType.DAILY.name,
                    scheduledHour = 9,
                    scheduledMinute = 0,
                    startDateEpochDay = startDay,
                    reminderEnabled = true,
                    reminderOffsetsCsv = "0"
                )
                "hair care" -> ActivityEntity(
                    name = "Warm Rosemary Hair Oil",
                    notes = "Gentle scalp massage before wash",
                    categoryId = cat.id,
                    iconKey = "hair_care",
                    colorArgb = cat.colorArgb,
                    frequencyType = FrequencyType.ALTERNATE_DAYS.name,
                    scheduledHour = 18,
                    scheduledMinute = 30,
                    startDateEpochDay = startDay,
                    reminderEnabled = true,
                    reminderOffsetsCsv = "0,15"
                )
                "personal care" -> ActivityEntity(
                    name = "Night Skincare Routine",
                    notes = "Cleanser, serum, and moisturizer",
                    categoryId = cat.id,
                    iconKey = "skincare",
                    colorArgb = cat.colorArgb,
                    frequencyType = FrequencyType.DAILY.name,
                    scheduledHour = 21,
                    scheduledMinute = 30,
                    startDateEpochDay = startDay,
                    reminderEnabled = true,
                    reminderOffsetsCsv = "0"
                )
                else -> ActivityEntity(
                    name = "${cat.name} Session",
                    notes = "Scheduled ${cat.name.lowercase()} routine",
                    categoryId = cat.id,
                    iconKey = cat.iconKey,
                    colorArgb = cat.colorArgb,
                    frequencyType = FrequencyType.DAILY.name,
                    scheduledHour = (8 + index * 3).coerceIn(7, 21),
                    scheduledMinute = 0,
                    startDateEpochDay = startDay,
                    reminderEnabled = true,
                    reminderOffsetsCsv = "0"
                )
            }
        }

        database.withTransaction {
            val insertedIds = starterActivities.map { activityDao.insert(it) }
            val acts = starterActivities.zip(insertedIds).map { (a, id) -> a.copy(id = id) }

            // Seed past 6 days of completions/skips, leaving today ready to interact with
            val occs = mutableListOf<OccurrenceEntity>()
            for ((idx, act) in acts.withIndex()) {
                for (d in startDay until today) {
                    if (!com.example.domain.ScheduleEngine.isScheduledOnOriginalDay(act, d)) continue
                    val seed = ((d * 31 + idx * 17) % 10 + 10) % 10
                    val status = when {
                        seed < 7L -> OccurrenceRecordStatus.COMPLETED
                        seed == 7L -> OccurrenceRecordStatus.SKIPPED
                        else -> null
                    }
                    if (status != null) {
                        occs.add(
                            OccurrenceEntity(
                                activityId = act.id,
                                originalDateEpochDay = d,
                                effectiveDateEpochDay = d,
                                effectiveHour = act.scheduledHour,
                                effectiveMinute = act.scheduledMinute,
                                status = status.name,
                                completedAtMillis = if (status == OccurrenceRecordStatus.COMPLETED) {
                                    DateTimeUtil.epochMillisFor(d, act.scheduledHour ?: 12, act.scheduledMinute ?: 0)
                                } else null
                            )
                        )
                    }
                }
            }
            occurrenceDao.upsertAll(occs)
        }
        preferencesRepository.markDummyEventsSeeded()
        syncReminders()
    }
}
