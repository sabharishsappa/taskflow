package com.sappa.sable.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.sappa.sable.model.AppKey
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.Library
import com.sappa.sable.model.Usage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * The only place that reads or writes stored data. Three small files are used, so that counting an app
 * launch never touches the settings, and a damaged file can only lose its own contents.
 */
class DataStoreManager(context: Context, scope: CoroutineScope) {

    private val settingsStore = store(context, scope, "settings")
    private val libraryStore = store(context, scope, "library")
    private val usageStore = store(context, scope, "usage")

    val settings: Flow<LauncherSettings> =
        settingsStore.safeData().map(SettingsCodec::read).distinctUntilChanged()

    val library: Flow<Library> =
        libraryStore.safeData().map(LibraryCodec::read).distinctUntilChanged()

    val usage: Flow<Map<AppKey, Usage>> =
        usageStore.safeData().map { LibraryCodec.decodeUsage(it[LibraryCodec.USAGE]) }.distinctUntilChanged()

    suspend fun updateSettings(change: (LauncherSettings) -> LauncherSettings) {
        settingsStore.edit { SettingsCodec.write(it, change(SettingsCodec.read(it)).coerced()) }
    }

    suspend fun updateLibrary(change: (Library) -> Library) {
        libraryStore.edit { LibraryCodec.write(it, change(LibraryCodec.read(it))) }
    }

    suspend fun recordLaunch(key: AppKey, now: Long = System.currentTimeMillis()) {
        usageStore.edit { prefs ->
            val usage = LibraryCodec.decodeUsage(prefs[LibraryCodec.USAGE])
            val next = usage + (key to (usage[key] ?: Usage(0f, now)).launchedAt(now))
            prefs[LibraryCodec.USAGE] = LibraryCodec.encodeUsage(next)
        }
    }

    suspend fun clearUsage() {
        usageStore.edit { it.clear() }
    }

    /** The stored settings and app choices, for a backup file. Launch counts are left out. */
    internal suspend fun snapshot(): Pair<Preferences, Preferences> =
        settingsStore.data.first() to libraryStore.data.first()

    internal suspend fun restore(settings: LauncherSettings, library: Library) {
        updateSettings { settings }
        updateLibrary { library }
    }

    private companion object {
        fun store(context: Context, scope: CoroutineScope, name: String): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
            ) { context.preferencesDataStoreFile(name) }

        /** A read error shows the defaults instead of crashing the home screen. */
        fun DataStore<Preferences>.safeData(): Flow<Preferences> =
            data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }
    }
}
