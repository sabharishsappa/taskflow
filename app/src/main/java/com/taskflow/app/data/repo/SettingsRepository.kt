package com.taskflow.app.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.taskflow.app.domain.Grouping
import com.taskflow.app.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val grouping: Grouping = Grouping.DATE,
    val use24Hour: Boolean = false,
    val seeded: Boolean = false,
) {
    companion object { const val SNOOZE_MINUTES = 10 }
}

class SettingsRepository(private val context: Context) {
    private val theme = stringPreferencesKey("theme")
    private val grouping = stringPreferencesKey("grouping")
    private val use24 = booleanPreferencesKey("use_24h")
    private val seeded = booleanPreferencesKey("seeded")

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            themeMode = p[theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            grouping = p[grouping]?.let { runCatching { Grouping.valueOf(it) }.getOrNull() } ?: Grouping.DATE,
            use24Hour = p[use24] ?: false,
            seeded = p[seeded] ?: false,
        )
    }

    suspend fun current(): AppSettings = settings.first()
    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[theme] = v.name }
    suspend fun setGrouping(v: Grouping) = context.dataStore.edit { it[grouping] = v.name }
    suspend fun setUse24Hour(v: Boolean) = context.dataStore.edit { it[use24] = v }
    suspend fun setSeeded() = context.dataStore.edit { it[seeded] = true }
}
