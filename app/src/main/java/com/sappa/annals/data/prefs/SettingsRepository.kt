package com.sappa.annals.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sappa.annals.core.time.DateStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("annals_settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class BackupFrequency(val label: String, val days: Long) { OFF("Off", 0), DAILY("Daily", 1), WEEKLY("Weekly", 7), MONTHLY("Monthly", 30) }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: String = "INK",
    val dateStyle: DateStyle = DateStyle.MEDIUM,
    val use24h: Boolean = false,
    val timelineNewestFirst: Boolean = true,
    val timelineCompact: Boolean = false,
    // Security (app lock)
    val lockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val lockTimeoutSec: Int = 60,
    val secureScreen: Boolean = true,
    // Backups
    val backupFrequency: BackupFrequency = BackupFrequency.OFF,
    val backupTreeUri: String? = null,
    val backupKeepCount: Int = 10,
    val lastBackupAt: Long? = null,
    val lastBackupStatus: String? = null,
    // Reminders
    val snoozeMinutes: Int = 60,
    val trashDays: Int = 30,
    val onboarded: Boolean = false,
    // "On this day" memories
    val memoriesEnabled: Boolean = true,
    /** Minutes after midnight for the daily memories notification. */
    val memoriesTime: Int = 9 * 60,
)

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val accent = stringPreferencesKey("accent")
        val dateStyle = stringPreferencesKey("date_style")
        val use24h = booleanPreferencesKey("use_24h")
        val newestFirst = booleanPreferencesKey("timeline_newest_first")
        val compact = booleanPreferencesKey("timeline_compact")
        val lock = booleanPreferencesKey("lock_enabled")
        val bio = booleanPreferencesKey("biometric_enabled")
        val lockTimeout = intPreferencesKey("lock_timeout")
        val secure = booleanPreferencesKey("secure_screen")
        val backupFreq = stringPreferencesKey("backup_frequency")
        val backupTree = stringPreferencesKey("backup_tree")
        val backupKeep = intPreferencesKey("backup_keep")
        val lastBackupAt = longPreferencesKey("last_backup_at")
        val lastBackupStatus = stringPreferencesKey("last_backup_status")
        val snooze = intPreferencesKey("snooze_minutes")
        val trashDays = intPreferencesKey("trash_days")
        val onboarded = booleanPreferencesKey("onboarded")
        val memories = booleanPreferencesKey("memories_enabled")
        val memoriesTime = intPreferencesKey("memories_time")
        val vaultCompact = booleanPreferencesKey("vault_compact")
    }

    /** Vault list: compact (group names only) or detailed. */
    val vaultCompact: Flow<Boolean> = context.dataStore.data.map { it[K.vaultCompact] ?: false }
    suspend fun setVaultCompact(v: Boolean) = context.dataStore.edit { it[K.vaultCompact] = v }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p -> p.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings() = AppSettings(
        themeMode = runCatching { ThemeMode.valueOf(this[K.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
        accent = this[K.accent] ?: "INK",
        dateStyle = DateStyle.of(this[K.dateStyle]),
        use24h = this[K.use24h] ?: false,
        timelineNewestFirst = this[K.newestFirst] ?: true,
        timelineCompact = this[K.compact] ?: false,
        lockEnabled = this[K.lock] ?: false,
        biometricEnabled = this[K.bio] ?: false,
        lockTimeoutSec = this[K.lockTimeout] ?: 60,
        secureScreen = this[K.secure] ?: true,
        backupFrequency = runCatching { BackupFrequency.valueOf(this[K.backupFreq] ?: "OFF") }.getOrDefault(BackupFrequency.OFF),
        backupTreeUri = this[K.backupTree],
        backupKeepCount = this[K.backupKeep] ?: 10,
        lastBackupAt = this[K.lastBackupAt],
        lastBackupStatus = this[K.lastBackupStatus],
        snoozeMinutes = this[K.snooze] ?: 60,
        trashDays = this[K.trashDays] ?: 30,
        onboarded = this[K.onboarded] ?: false,
        memoriesEnabled = this[K.memories] ?: true,
        memoriesTime = this[K.memoriesTime] ?: (9 * 60),
    )

    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[K.theme] = v.name }
    suspend fun setAccent(v: String) = context.dataStore.edit { it[K.accent] = v }
    suspend fun setDateStyle(v: DateStyle) = context.dataStore.edit { it[K.dateStyle] = v.name }
    suspend fun setUse24h(v: Boolean) = context.dataStore.edit { it[K.use24h] = v }
    suspend fun setNewestFirst(v: Boolean) = context.dataStore.edit { it[K.newestFirst] = v }
    suspend fun setCompact(v: Boolean) = context.dataStore.edit { it[K.compact] = v }
    suspend fun setLockEnabled(v: Boolean) = context.dataStore.edit { it[K.lock] = v }
    suspend fun setBiometric(v: Boolean) = context.dataStore.edit { it[K.bio] = v }
    suspend fun setLockTimeout(v: Int) = context.dataStore.edit { it[K.lockTimeout] = v }
    suspend fun setSecureScreen(v: Boolean) = context.dataStore.edit { it[K.secure] = v }
    suspend fun setBackupFrequency(v: BackupFrequency) = context.dataStore.edit { it[K.backupFreq] = v.name }
    suspend fun setBackupTree(v: String?) = context.dataStore.edit { if (v == null) it.remove(K.backupTree) else it[K.backupTree] = v }
    suspend fun setBackupKeep(v: Int) = context.dataStore.edit { it[K.backupKeep] = v }
    suspend fun setSnooze(v: Int) = context.dataStore.edit { it[K.snooze] = v }
    suspend fun setTrashDays(v: Int) = context.dataStore.edit { it[K.trashDays] = v }
    suspend fun setMemories(v: Boolean) = context.dataStore.edit { it[K.memories] = v }
    suspend fun setMemoriesTime(v: Int) = context.dataStore.edit { it[K.memoriesTime] = v }
    suspend fun setOnboarded() = context.dataStore.edit { it[K.onboarded] = true }
    suspend fun recordBackup(at: Long, status: String) = context.dataStore.edit { it[K.lastBackupAt] = at; it[K.lastBackupStatus] = status }
    suspend fun recordBackupFailure(status: String) = context.dataStore.edit { it[K.lastBackupStatus] = status }

    /** Portable preferences included in backups. Security and device-specific values are excluded on purpose. */
    suspend fun exportPortable(): Map<String, String> {
        val s = current()
        return mapOf(
            "theme" to s.themeMode.name, "accent" to s.accent, "date_style" to s.dateStyle.name,
            "use_24h" to s.use24h.toString(), "timeline_newest_first" to s.timelineNewestFirst.toString(),
            "timeline_compact" to s.timelineCompact.toString(), "snooze_minutes" to s.snoozeMinutes.toString(),
            "trash_days" to s.trashDays.toString(), "backup_frequency" to s.backupFrequency.name,
            "backup_keep" to s.backupKeepCount.toString(), "memories_enabled" to s.memoriesEnabled.toString(),
            "memories_time" to s.memoriesTime.toString(),
        )
    }

    suspend fun importPortable(m: Map<String, String>) {
        context.dataStore.edit { p ->
            m["theme"]?.let { p[K.theme] = it }
            m["accent"]?.let { p[K.accent] = it }
            m["date_style"]?.let { p[K.dateStyle] = it }
            m["use_24h"]?.toBooleanStrictOrNull()?.let { p[K.use24h] = it }
            m["timeline_newest_first"]?.toBooleanStrictOrNull()?.let { p[K.newestFirst] = it }
            m["timeline_compact"]?.toBooleanStrictOrNull()?.let { p[K.compact] = it }
            m["snooze_minutes"]?.toIntOrNull()?.let { p[K.snooze] = it }
            m["trash_days"]?.toIntOrNull()?.let { p[K.trashDays] = it }
            m["memories_enabled"]?.toBooleanStrictOrNull()?.let { p[K.memories] = it }
            m["memories_time"]?.toIntOrNull()?.let { p[K.memoriesTime] = it }
            m["backup_keep"]?.toIntOrNull()?.let { p[K.backupKeep] = it }
            p[K.onboarded] = true
        }
    }
}
