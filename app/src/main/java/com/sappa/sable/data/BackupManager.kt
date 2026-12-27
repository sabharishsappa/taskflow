package com.sappa.sable.data

import android.content.ContentResolver
import android.net.Uri
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** Saves the settings to a file the user picks, and loads them back. Nothing leaves the phone by itself. */
class BackupManager(private val resolver: ContentResolver, private val store: DataStoreManager) {

    suspend fun save(target: Uri): Boolean = withContext(Dispatchers.IO) {
        val (settings, library) = store.snapshot()
        val text = BackupFormat.encode(settings, library)
        try {
            val stream = resolver.openOutputStream(target, "wt") ?: return@withContext false
            stream.use { it.write(text.toByteArray()) }
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    suspend fun load(source: Uri): Boolean = withContext(Dispatchers.IO) {
        val text = try {
            resolver.openInputStream(source)?.use { stream ->
                val bytes = ByteArray(MAX_BYTES + 1)
                var size = 0
                while (size < bytes.size) {
                    val read = stream.read(bytes, size, bytes.size - size)
                    if (read < 0) break
                    size += read
                }
                if (size > MAX_BYTES) null else String(bytes, 0, size)
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } ?: return@withContext false

        val (settings, library) = BackupFormat.decode(text) ?: return@withContext false
        // Someone restoring has already used Sable, so the welcome and the first-run favourites stay away.
        store.restore(
            SettingsCodec.read(settings).copy(welcomed = true),
            LibraryCodec.read(library).copy(seeded = true),
        )
        true
    }

    private companion object {
        const val MAX_BYTES = 1_000_000
    }
}

internal object BackupFormat {
    private const val APP = "sable"
    private const val VERSION = 1

    fun encode(settings: Preferences, library: Preferences): String = JSONObject()
        .put("app", APP)
        .put("version", VERSION)
        .put("settings", toJson(settings, SettingsCodec.keys))
        .put("library", toJson(library, LibraryCodec.keys))
        .toString(2)

    /** Returns null if [text] is not a Sable backup. Values of the wrong type are skipped. */
    fun decode(text: String): Pair<Preferences, Preferences>? {
        val root = try {
            JSONObject(text)
        } catch (_: JSONException) {
            return null
        }
        if (root.optString("app") != APP || root.optInt("version") !in 1..VERSION) return null
        return fromJson(root.optJSONObject("settings"), SettingsCodec.keys) to
            fromJson(root.optJSONObject("library"), LibraryCodec.keys)
    }

    private fun toJson(prefs: Preferences, keys: Map<String, Preferences.Key<*>>) = JSONObject().apply {
        prefs.asMap().forEach { (key, value) ->
            // JSON has one number type, so the stored type is written next to the value.
            if (key.name in keys) put(key.name, JSONObject().put("type", typeOf(value)).put("value", value))
        }
    }

    private fun typeOf(value: Any) = when (value) {
        is Boolean -> "bool"
        is Int -> "int"
        is Float -> "float"
        else -> "text"
    }

    @Suppress("UNCHECKED_CAST")
    private fun fromJson(json: JSONObject?, keys: Map<String, Preferences.Key<*>>): Preferences {
        val prefs: MutablePreferences = mutablePreferencesOf()
        if (json == null) return prefs
        val expected = expectedTypes
        for ((name, key) in keys) {
            val entry = json.optJSONObject(name) ?: continue
            if (!entry.has("value") || expected[name] != entry.optString("type")) continue
            try {
                when (entry.optString("type")) {
                    "bool" -> prefs[key as Preferences.Key<Boolean>] = entry.getBoolean("value")
                    "int" -> prefs[key as Preferences.Key<Int>] = entry.getInt("value")
                    "float" -> prefs[key as Preferences.Key<Float>] = entry.getDouble("value").toFloat()
                    "text" -> prefs[key as Preferences.Key<String>] = entry.getString("value")
                }
            } catch (_: JSONException) {
                continue
            }
        }
        return prefs
    }

    /** The type each key holds, read from a fully filled-in set of preferences. */
    private val expectedTypes: Map<String, String> by lazy {
        val settings = mutablePreferencesOf()
        SettingsCodec.write(
            settings,
            LauncherSettings(accent = 0, background = 0, text = 0),
        )
        val library = mutablePreferencesOf()
        LibraryCodec.write(library, Library())
        (settings.asMap() + library.asMap()).entries.associate { (key, value) -> key.name to typeOf(value) }
    }
}
