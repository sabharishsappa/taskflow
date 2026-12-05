package com.taskflow.app.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.SortOption
import com.taskflow.app.domain.TaskViewMode
import com.taskflow.app.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultView: TaskViewMode = TaskViewMode.LIST,
    val defaultSort: SortOption = SortOption(),
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val datePattern: String = DATE_PATTERNS.first(),
    val use24Hour: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val dueNotifications: Boolean = true,
    val digestEnabled: Boolean = true,
    val digestMinutes: Int = 8 * 60,
    val defaultReminderOffset: Int = 30,   // minutes before due; -1 = none
    val snoozeMinutes: Int = 10,
    val showCompleted: Boolean = true,
    val seeded: Boolean = false,
) {
    companion object {
        val DATE_PATTERNS = listOf("EEE, MMM d", "MMM d, yyyy", "dd/MM/yyyy", "MM/dd/yyyy", "yyyy-MM-dd", "d MMM yyyy")
        val REMINDER_OFFSETS = listOf(-1, 0, 5, 10, 15, 30, 60, 120, 1440)
        val SNOOZE_OPTIONS = listOf(5, 10, 15, 30, 60)
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val view = stringPreferencesKey("default_view")
        val sortField = stringPreferencesKey("sort_field")
        val sortAsc = booleanPreferencesKey("sort_asc")
        val weekStart = stringPreferencesKey("week_start")
        val datePattern = stringPreferencesKey("date_pattern")
        val use24 = booleanPreferencesKey("use_24h")
        val notif = booleanPreferencesKey("notifications")
        val dueNotif = booleanPreferencesKey("due_notifications")
        val digest = booleanPreferencesKey("digest")
        val digestMinutes = intPreferencesKey("digest_minutes")
        val reminderOffset = intPreferencesKey("reminder_offset")
        val snooze = intPreferencesKey("snooze")
        val showCompleted = booleanPreferencesKey("show_completed")
        val seeded = booleanPreferencesKey("seeded")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            defaultView = p[Keys.view]?.let { runCatching { TaskViewMode.valueOf(it) }.getOrNull() } ?: d.defaultView,
            defaultSort = SortOption(
                p[Keys.sortField]?.let { runCatching { SortField.valueOf(it) }.getOrNull() } ?: d.defaultSort.field,
                p[Keys.sortAsc] ?: d.defaultSort.ascending,
            ),
            weekStart = p[Keys.weekStart]?.let { runCatching { DayOfWeek.valueOf(it) }.getOrNull() } ?: d.weekStart,
            datePattern = p[Keys.datePattern] ?: d.datePattern,
            use24Hour = p[Keys.use24] ?: d.use24Hour,
            notificationsEnabled = p[Keys.notif] ?: d.notificationsEnabled,
            dueNotifications = p[Keys.dueNotif] ?: d.dueNotifications,
            digestEnabled = p[Keys.digest] ?: d.digestEnabled,
            digestMinutes = p[Keys.digestMinutes] ?: d.digestMinutes,
            defaultReminderOffset = p[Keys.reminderOffset] ?: d.defaultReminderOffset,
            snoozeMinutes = p[Keys.snooze] ?: d.snoozeMinutes,
            showCompleted = p[Keys.showCompleted] ?: d.showCompleted,
            seeded = p[Keys.seeded] ?: false,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[Keys.theme] = v.name }
    suspend fun setDefaultView(v: TaskViewMode) = context.dataStore.edit { it[Keys.view] = v.name }
    suspend fun setDefaultSort(v: SortOption) = context.dataStore.edit { it[Keys.sortField] = v.field.name; it[Keys.sortAsc] = v.ascending }
    suspend fun setWeekStart(v: DayOfWeek) = context.dataStore.edit { it[Keys.weekStart] = v.name }
    suspend fun setDatePattern(v: String) = context.dataStore.edit { it[Keys.datePattern] = v }
    suspend fun setUse24Hour(v: Boolean) = context.dataStore.edit { it[Keys.use24] = v }
    suspend fun setNotifications(v: Boolean) = context.dataStore.edit { it[Keys.notif] = v }
    suspend fun setDueNotifications(v: Boolean) = context.dataStore.edit { it[Keys.dueNotif] = v }
    suspend fun setDigest(v: Boolean) = context.dataStore.edit { it[Keys.digest] = v }
    suspend fun setDigestMinutes(v: Int) = context.dataStore.edit { it[Keys.digestMinutes] = v }
    suspend fun setReminderOffset(v: Int) = context.dataStore.edit { it[Keys.reminderOffset] = v }
    suspend fun setSnooze(v: Int) = context.dataStore.edit { it[Keys.snooze] = v }
    suspend fun setShowCompleted(v: Boolean) = context.dataStore.edit { it[Keys.showCompleted] = v }
    suspend fun setSeeded() = context.dataStore.edit { it[Keys.seeded] = true }
}
