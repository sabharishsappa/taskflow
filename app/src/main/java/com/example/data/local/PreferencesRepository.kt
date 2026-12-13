package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AnalyticsTimeframe
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplaySize
import com.example.data.model.AppFontStyle
import com.example.data.model.BackupScheduleFrequency
import com.example.data.model.ThemeMode
import com.example.data.model.TimelineViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.cadenceDataStore: DataStore<Preferences> by preferencesDataStore(name = "cadence_preferences")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: AppColorTheme = AppColorTheme.FOREST_GREEN,
    val displaySize: AppDisplaySize = AppDisplaySize.DEFAULT,
    val fontStyle: AppFontStyle = AppFontStyle.CADENCE,
    val upcomingEventsCount: Int = 5,
    val use24HourFormat: Boolean = false,
    val remindersGloballyEnabled: Boolean = true,
    val alwaysOnTimelineEnabled: Boolean = true,
    val defaultReminderOffsetMinutes: Int = 0,
    val showCompletedInTimeline: Boolean = true,
    val showSkippedInTimeline: Boolean = true,
    val timelineViewMode: TimelineViewMode = TimelineViewMode.DAY,
    val defaultAnalyticsTimeframe: AnalyticsTimeframe = AnalyticsTimeframe.MONTH,
    val backupScheduleFrequency: BackupScheduleFrequency = BackupScheduleFrequency.OFF,
    val backupScheduleHour: Int = 22,
    val backupScheduleMinute: Int = 0,
    val backupRetentionCount: Int = 5,
    val lastBackupAtMillis: Long = 0L,
    val backupFolderUri: String? = null,
    val backupFolderLabel: String? = null
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_THEME = stringPreferencesKey("color_theme")
        val DISPLAY_SIZE = stringPreferencesKey("display_size")
        val FONT_STYLE = stringPreferencesKey("font_style")
        val UPCOMING_COUNT = intPreferencesKey("upcoming_events_count")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour_format")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_globally_enabled")
        val ALWAYS_ON_TIMELINE = booleanPreferencesKey("always_on_timeline_enabled")
        val DEFAULT_REMINDER_OFFSET = intPreferencesKey("default_reminder_offset_minutes")
        val SHOW_COMPLETED = booleanPreferencesKey("show_completed_in_timeline")
        val SHOW_SKIPPED = booleanPreferencesKey("show_skipped_in_timeline")
        val TIMELINE_VIEW_MODE = stringPreferencesKey("timeline_view_mode")
        val DEFAULT_ANALYTICS_TIMEFRAME = stringPreferencesKey("default_analytics_timeframe")
        val BACKUP_SCHEDULE_FREQ = stringPreferencesKey("backup_schedule_frequency")
        val BACKUP_SCHEDULE_HOUR = intPreferencesKey("backup_schedule_hour")
        val BACKUP_SCHEDULE_MINUTE = intPreferencesKey("backup_schedule_minute")
        val BACKUP_RETENTION_COUNT = intPreferencesKey("backup_retention_count")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at_millis")
        val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val BACKUP_FOLDER_LABEL = stringPreferencesKey("backup_folder_label")
        val DUMMY_SEEDED = booleanPreferencesKey("dummy_events_seeded")
    }

    val preferencesFlow: Flow<UserPreferences> = context.cadenceDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name),
            colorTheme = AppColorTheme.fromName(prefs[Keys.COLOR_THEME] ?: AppColorTheme.FOREST_GREEN.name),
            displaySize = AppDisplaySize.fromName(prefs[Keys.DISPLAY_SIZE] ?: AppDisplaySize.DEFAULT.name),
            fontStyle = AppFontStyle.fromName(prefs[Keys.FONT_STYLE] ?: AppFontStyle.CADENCE.name),
            upcomingEventsCount = (prefs[Keys.UPCOMING_COUNT] ?: 5).coerceIn(1, 50),
            use24HourFormat = prefs[Keys.USE_24_HOUR] ?: false,
            remindersGloballyEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            alwaysOnTimelineEnabled = prefs[Keys.ALWAYS_ON_TIMELINE] ?: true,
            defaultReminderOffsetMinutes = (prefs[Keys.DEFAULT_REMINDER_OFFSET] ?: 0).coerceIn(0, 120),
            showCompletedInTimeline = prefs[Keys.SHOW_COMPLETED] ?: true,
            showSkippedInTimeline = prefs[Keys.SHOW_SKIPPED] ?: true,
            timelineViewMode = TimelineViewMode.fromName(
                prefs[Keys.TIMELINE_VIEW_MODE] ?: TimelineViewMode.DAY.name
            ),
            defaultAnalyticsTimeframe = AnalyticsTimeframe.fromName(
                prefs[Keys.DEFAULT_ANALYTICS_TIMEFRAME] ?: AnalyticsTimeframe.MONTH.name
            ),
            backupScheduleFrequency = BackupScheduleFrequency.fromName(
                prefs[Keys.BACKUP_SCHEDULE_FREQ] ?: BackupScheduleFrequency.OFF.name
            ),
            backupScheduleHour = (prefs[Keys.BACKUP_SCHEDULE_HOUR] ?: 22).coerceIn(0, 23),
            backupScheduleMinute = (prefs[Keys.BACKUP_SCHEDULE_MINUTE] ?: 0).coerceIn(0, 59),
            backupRetentionCount = (prefs[Keys.BACKUP_RETENTION_COUNT] ?: 5).coerceIn(1, 30),
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT] ?: 0L,
            backupFolderUri = prefs[Keys.BACKUP_FOLDER_URI]?.takeIf { it.isNotBlank() },
            backupFolderLabel = prefs[Keys.BACKUP_FOLDER_LABEL]?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun getCurrentPreferences(): UserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.cadenceDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setColorTheme(colorTheme: AppColorTheme) {
        context.cadenceDataStore.edit { it[Keys.COLOR_THEME] = colorTheme.name }
    }

    suspend fun setDisplaySize(displaySize: AppDisplaySize) {
        context.cadenceDataStore.edit { it[Keys.DISPLAY_SIZE] = displaySize.name }
    }

    suspend fun setFontStyle(fontStyle: AppFontStyle) {
        context.cadenceDataStore.edit { it[Keys.FONT_STYLE] = fontStyle.name }
    }

    suspend fun setUpcomingEventsCount(count: Int) {
        context.cadenceDataStore.edit { it[Keys.UPCOMING_COUNT] = count.coerceIn(1, 50) }
    }

    suspend fun setUse24HourFormat(use24Hour: Boolean) {
        context.cadenceDataStore.edit { it[Keys.USE_24_HOUR] = use24Hour }
    }

    suspend fun setRemindersGloballyEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit { it[Keys.REMINDERS_ENABLED] = enabled }
    }

    suspend fun setAlwaysOnTimelineEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit { it[Keys.ALWAYS_ON_TIMELINE] = enabled }
    }

    suspend fun setDefaultReminderOffsetMinutes(minutes: Int) {
        context.cadenceDataStore.edit { it[Keys.DEFAULT_REMINDER_OFFSET] = minutes.coerceIn(0, 120) }
    }

    suspend fun setShowCompletedInTimeline(show: Boolean) {
        context.cadenceDataStore.edit { it[Keys.SHOW_COMPLETED] = show }
    }

    suspend fun setShowSkippedInTimeline(show: Boolean) {
        context.cadenceDataStore.edit { it[Keys.SHOW_SKIPPED] = show }
    }

    suspend fun setTimelineViewMode(mode: TimelineViewMode) {
        context.cadenceDataStore.edit { it[Keys.TIMELINE_VIEW_MODE] = mode.name }
    }

    suspend fun setDefaultAnalyticsTimeframe(timeframe: AnalyticsTimeframe) {
        context.cadenceDataStore.edit { it[Keys.DEFAULT_ANALYTICS_TIMEFRAME] = timeframe.name }
    }

    suspend fun setBackupScheduleFrequency(frequency: BackupScheduleFrequency) {
        context.cadenceDataStore.edit { it[Keys.BACKUP_SCHEDULE_FREQ] = frequency.name }
    }

    suspend fun setBackupScheduleTime(hour: Int, minute: Int) {
        context.cadenceDataStore.edit {
            it[Keys.BACKUP_SCHEDULE_HOUR] = hour.coerceIn(0, 23)
            it[Keys.BACKUP_SCHEDULE_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setBackupRetentionCount(count: Int) {
        context.cadenceDataStore.edit { it[Keys.BACKUP_RETENTION_COUNT] = count.coerceIn(1, 30) }
    }

    suspend fun setLastBackupAtMillis(timestampMillis: Long) {
        context.cadenceDataStore.edit { it[Keys.LAST_BACKUP_AT] = timestampMillis }
    }

    suspend fun setBackupFolder(uri: String?, label: String?) {
        context.cadenceDataStore.edit {
            if (uri.isNullOrBlank()) {
                it.remove(Keys.BACKUP_FOLDER_URI)
                it.remove(Keys.BACKUP_FOLDER_LABEL)
            } else {
                it[Keys.BACKUP_FOLDER_URI] = uri
                it[Keys.BACKUP_FOLDER_LABEL] = label?.takeIf { l -> l.isNotBlank() } ?: "Selected Folder"
            }
        }
    }

    suspend fun hasSeededDummyEvents(): Boolean =
        context.cadenceDataStore.data.map { it[Keys.DUMMY_SEEDED] ?: false }.first()

    suspend fun markDummyEventsSeeded() {
        context.cadenceDataStore.edit { it[Keys.DUMMY_SEEDED] = true }
    }

    suspend fun restorePreferences(prefs: UserPreferences) {
        context.cadenceDataStore.edit {
            it[Keys.THEME_MODE] = prefs.themeMode.name
            it[Keys.COLOR_THEME] = prefs.colorTheme.name
            it[Keys.DISPLAY_SIZE] = prefs.displaySize.name
            it[Keys.FONT_STYLE] = prefs.fontStyle.name
            it[Keys.UPCOMING_COUNT] = prefs.upcomingEventsCount.coerceIn(1, 50)
            it[Keys.USE_24_HOUR] = prefs.use24HourFormat
            it[Keys.REMINDERS_ENABLED] = prefs.remindersGloballyEnabled
            it[Keys.ALWAYS_ON_TIMELINE] = prefs.alwaysOnTimelineEnabled
            it[Keys.DEFAULT_REMINDER_OFFSET] = prefs.defaultReminderOffsetMinutes.coerceIn(0, 120)
            it[Keys.SHOW_COMPLETED] = prefs.showCompletedInTimeline
            it[Keys.SHOW_SKIPPED] = prefs.showSkippedInTimeline
            it[Keys.TIMELINE_VIEW_MODE] = prefs.timelineViewMode.name
            it[Keys.DEFAULT_ANALYTICS_TIMEFRAME] = prefs.defaultAnalyticsTimeframe.name
            it[Keys.BACKUP_SCHEDULE_FREQ] = prefs.backupScheduleFrequency.name
            it[Keys.BACKUP_SCHEDULE_HOUR] = prefs.backupScheduleHour.coerceIn(0, 23)
            it[Keys.BACKUP_SCHEDULE_MINUTE] = prefs.backupScheduleMinute.coerceIn(0, 59)
            it[Keys.BACKUP_RETENTION_COUNT] = prefs.backupRetentionCount.coerceIn(1, 30)
            it[Keys.DUMMY_SEEDED] = true
        }
    }
}
