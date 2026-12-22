package com.taskflow.app.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.taskflow.app.domain.Grouping
import com.taskflow.app.domain.SavedView
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.AccentColor
import com.taskflow.app.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** How often a scheduled backup or Excel export runs. Names are stored, so keep existing ones. */
enum class BackupFrequency(val label: String, val hours: Int) {
    OFF("Off", 0), HOURS_6("Every 6 hours", 6), HOURS_12("Every 12 hours", 12), DAILY("Daily", 24), DAYS_3("Every 3 days", 72),
    WEEKLY("Weekly", 168), WEEKS_2("Every 2 weeks", 336), MONTHLY("Monthly", 720)
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val grouping: Grouping = Grouping.DATE,
    val sort: SortField = SortField.DUE,
    val use24Hour: Boolean = false,
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val snoozeMinutes: Int = 10,
    val seeded: Boolean = false,
    val savedViews: List<SavedView> = emptyList(),
    val backupFrequency: BackupFrequency = BackupFrequency.OFF,
    /** A folder the user picked (document tree URI), or null for the app's own storage. */
    val backupFolder: String? = null,
    val lastBackupAt: Long? = null,
    val lastBackupMessage: String? = null,
    val tasksEnabled: Boolean = true,
    val habitsEnabled: Boolean = true,
    val agendaEnabled: Boolean = true,
    val showCompleted: Boolean = false,
    val samplesCleaned: Boolean = false,
    val accent: AccentColor = AccentColor.INDIGO,
    /** Minutes before a timed task to remind by default; -1 means no reminder. */
    val reminderLead: Int = 15,
    val compact: Boolean = false,
    val habitsSeeded: Boolean = false,
    val excelFrequency: BackupFrequency = BackupFrequency.OFF,
    val excelFolder: String? = null,
    val lastExcelAt: Long? = null,
    val lastExcelMessage: String? = null,
) {
    companion object {
        val SNOOZE_CHOICES = listOf(5, 10, 15, 30, 60)
    }
}

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val grouping = stringPreferencesKey("grouping")
        val sort = stringPreferencesKey("sort")
        val use24 = booleanPreferencesKey("use_24h")
        val weekStart = stringPreferencesKey("week_start")
        val snooze = intPreferencesKey("snooze")
        val seeded = booleanPreferencesKey("seeded")
        val views = stringPreferencesKey("saved_views")
        val backupFreq = stringPreferencesKey("backup_frequency")
        val backupFolder = stringPreferencesKey("backup_folder")
        val lastBackupAt = longPreferencesKey("last_backup_at")
        val lastBackupMsg = stringPreferencesKey("last_backup_message")
        val tasksOn = booleanPreferencesKey("module_tasks")
        val habitsOn = booleanPreferencesKey("module_habits")
        val agendaOn = booleanPreferencesKey("agenda_notification")
        val showDone = booleanPreferencesKey("show_completed")
        val accent = stringPreferencesKey("accent")
        val reminderLead = intPreferencesKey("reminder_lead")
        val compact = booleanPreferencesKey("compact_view")
        val samplesCleaned = booleanPreferencesKey("samples_cleaned")
        val habitsSeeded = booleanPreferencesKey("habits_seeded")
        val excelFreq = stringPreferencesKey("excel_frequency")
        val excelFolder = stringPreferencesKey("excel_folder")
        val lastExcelAt = longPreferencesKey("last_excel_at")
        val lastExcelMsg = stringPreferencesKey("last_excel_message")
    }

    private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
        this[key]?.let { v -> runCatching { enumValueOf<E>(v) }.getOrNull() } ?: default

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            themeMode = p.enum(K.theme, ThemeMode.SYSTEM),
            grouping = p.enum(K.grouping, Grouping.DATE),
            sort = p.enum(K.sort, SortField.DUE),
            use24Hour = p[K.use24] ?: false,
            weekStart = p.enum(K.weekStart, DayOfWeek.MONDAY),
            snoozeMinutes = p[K.snooze] ?: 10,
            seeded = p[K.seeded] ?: false,
            savedViews = p[K.views]?.let { SavedViewsCodec.decode(it) } ?: emptyList(),
            backupFrequency = p.enum(K.backupFreq, BackupFrequency.OFF),
            backupFolder = p[K.backupFolder],
            lastBackupAt = p[K.lastBackupAt],
            lastBackupMessage = p[K.lastBackupMsg],
            tasksEnabled = p[K.tasksOn] ?: true,
            habitsEnabled = p[K.habitsOn] ?: true,
            agendaEnabled = p[K.agendaOn] ?: true,
            showCompleted = p[K.showDone] ?: false,
            accent = p.enum(K.accent, AccentColor.INDIGO),
            reminderLead = p[K.reminderLead] ?: 15,
            compact = p[K.compact] ?: false,
            samplesCleaned = p[K.samplesCleaned] ?: false,
            habitsSeeded = p[K.habitsSeeded] ?: false,
            excelFrequency = p.enum(K.excelFreq, BackupFrequency.OFF),
            excelFolder = p[K.excelFolder],
            lastExcelAt = p[K.lastExcelAt],
            lastExcelMessage = p[K.lastExcelMsg],
        )
    }

    suspend fun current(): AppSettings = settings.first()
    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[K.theme] = v.name }
    suspend fun setGrouping(v: Grouping) = context.dataStore.edit { it[K.grouping] = v.name }
    suspend fun setSort(v: SortField) = context.dataStore.edit { it[K.sort] = v.name }
    suspend fun setUse24Hour(v: Boolean) = context.dataStore.edit { it[K.use24] = v }
    suspend fun setWeekStart(v: DayOfWeek) = context.dataStore.edit { it[K.weekStart] = v.name }
    suspend fun setSnooze(v: Int) = context.dataStore.edit { it[K.snooze] = v }
    suspend fun setSeeded() = context.dataStore.edit { it[K.seeded] = true }
    suspend fun setSavedViews(v: List<SavedView>) = context.dataStore.edit { it[K.views] = SavedViewsCodec.encode(v) }
    suspend fun setBackupFrequency(v: BackupFrequency) = context.dataStore.edit { it[K.backupFreq] = v.name }
    suspend fun setBackupFolder(v: String?) = context.dataStore.edit { if (v == null) it.remove(K.backupFolder) else it[K.backupFolder] = v }
    /** Turns a module on or off. At least one of the two stays on. */
    suspend fun setModules(tasks: Boolean, habits: Boolean) = context.dataStore.edit {
        it[K.tasksOn] = tasks || !habits; it[K.habitsOn] = habits
    }
    suspend fun setAgenda(v: Boolean) = context.dataStore.edit { it[K.agendaOn] = v }
    suspend fun setShowCompleted(v: Boolean) = context.dataStore.edit { it[K.showDone] = v }
    suspend fun setAccent(v: AccentColor) = context.dataStore.edit { it[K.accent] = v.name }
    suspend fun setReminderLead(v: Int) = context.dataStore.edit { it[K.reminderLead] = v }
    suspend fun setCompact(v: Boolean) = context.dataStore.edit { it[K.compact] = v }
    suspend fun setSamplesCleaned() = context.dataStore.edit { it[K.samplesCleaned] = true }
    suspend fun setHabitsSeeded() = context.dataStore.edit { it[K.habitsSeeded] = true }
    suspend fun setExcelFrequency(v: BackupFrequency) = context.dataStore.edit { it[K.excelFreq] = v.name }
    suspend fun setExcelFolder(v: String?) = context.dataStore.edit { if (v == null) it.remove(K.excelFolder) else it[K.excelFolder] = v }
    suspend fun setLastExcel(at: Long, message: String) = context.dataStore.edit { it[K.lastExcelAt] = at; it[K.lastExcelMsg] = message }
    suspend fun setLastBackup(at: Long, message: String) = context.dataStore.edit { it[K.lastBackupAt] = at; it[K.lastBackupMsg] = message }
}
