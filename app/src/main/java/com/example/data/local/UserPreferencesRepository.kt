package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ramLensDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ram_lens_settings"
)

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Obsidian Dark"),
    LIGHT("Studio Light")
}

enum class NotificationLayoutStyle(val label: String) {
    COMPACT("Compact"),
    EXPANDED("Expanded")
}

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val persistentNotificationEnabled: Boolean = false,
    val notificationLayoutStyle: NotificationLayoutStyle = NotificationLayoutStyle.EXPANDED,
    val notifShowRam: Boolean = true,
    val notifShowRamDetails: Boolean = true,
    val notifShowBattery: Boolean = true,
    val notifShowBatteryTemp: Boolean = true,
    val notifShowNetwork: Boolean = true,
    val notifShowCpu: Boolean = false,
    val notifShowStorage: Boolean = false,
    val notifShowScreenTime: Boolean = false,
    val refreshIntervalSeconds: Int = 3,
    val inspectedFolderUri: String? = null
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val NOTIF_STYLE = stringPreferencesKey("notif_style")
        val NOTIF_RAM = booleanPreferencesKey("notif_ram")
        val NOTIF_RAM_DETAILS = booleanPreferencesKey("notif_ram_details")
        val NOTIF_BATTERY = booleanPreferencesKey("notif_battery")
        val NOTIF_BATTERY_TEMP = booleanPreferencesKey("notif_battery_temp")
        val NOTIF_NETWORK = booleanPreferencesKey("notif_network")
        val NOTIF_CPU = booleanPreferencesKey("notif_cpu")
        val NOTIF_STORAGE = booleanPreferencesKey("notif_storage")
        val NOTIF_SCREEN_TIME = booleanPreferencesKey("notif_screen_time")
        val REFRESH_INTERVAL = intPreferencesKey("refresh_interval_sec")
        val INSPECTED_FOLDER_URI = stringPreferencesKey("inspected_folder_uri")
    }

    val preferences: Flow<UserPreferences> = context.ramLensDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                AppThemeMode.entries.firstOrNull { it.name == name }
            } ?: AppThemeMode.DARK,
            persistentNotificationEnabled = prefs[Keys.NOTIF_ENABLED] ?: false,
            notificationLayoutStyle = prefs[Keys.NOTIF_STYLE]?.let { name ->
                NotificationLayoutStyle.entries.firstOrNull { it.name == name }
            } ?: NotificationLayoutStyle.EXPANDED,
            notifShowRam = prefs[Keys.NOTIF_RAM] ?: true,
            notifShowRamDetails = prefs[Keys.NOTIF_RAM_DETAILS] ?: true,
            notifShowBattery = prefs[Keys.NOTIF_BATTERY] ?: true,
            notifShowBatteryTemp = prefs[Keys.NOTIF_BATTERY_TEMP] ?: true,
            notifShowNetwork = prefs[Keys.NOTIF_NETWORK] ?: true,
            notifShowCpu = prefs[Keys.NOTIF_CPU] ?: false,
            notifShowStorage = prefs[Keys.NOTIF_STORAGE] ?: false,
            notifShowScreenTime = prefs[Keys.NOTIF_SCREEN_TIME] ?: false,
            refreshIntervalSeconds = prefs[Keys.REFRESH_INTERVAL] ?: 3,
            inspectedFolderUri = prefs[Keys.INSPECTED_FOLDER_URI]
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.ramLensDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setNotificationEnabled(enabled: Boolean) {
        context.ramLensDataStore.edit { it[Keys.NOTIF_ENABLED] = enabled }
    }

    suspend fun setNotificationLayoutStyle(style: NotificationLayoutStyle) {
        context.ramLensDataStore.edit { it[Keys.NOTIF_STYLE] = style.name }
    }

    suspend fun setNotificationMetric(metric: String, enabled: Boolean) {
        context.ramLensDataStore.edit { prefs ->
            when (metric) {
                "ram" -> prefs[Keys.NOTIF_RAM] = enabled
                "ram_details" -> prefs[Keys.NOTIF_RAM_DETAILS] = enabled
                "battery" -> prefs[Keys.NOTIF_BATTERY] = enabled
                "battery_temp" -> prefs[Keys.NOTIF_BATTERY_TEMP] = enabled
                "network" -> prefs[Keys.NOTIF_NETWORK] = enabled
                "cpu" -> prefs[Keys.NOTIF_CPU] = enabled
                "storage" -> prefs[Keys.NOTIF_STORAGE] = enabled
                "screen_time" -> prefs[Keys.NOTIF_SCREEN_TIME] = enabled
            }
        }
    }

    suspend fun setRefreshIntervalSeconds(seconds: Int) {
        context.ramLensDataStore.edit { it[Keys.REFRESH_INTERVAL] = seconds.coerceIn(2, 30) }
    }

    suspend fun setInspectedFolderUri(uri: String?) {
        context.ramLensDataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.INSPECTED_FOLDER_URI)
            else prefs[Keys.INSPECTED_FOLDER_URI] = uri
        }
    }
}
