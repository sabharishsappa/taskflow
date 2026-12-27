package com.sappa.sable.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sappa.sable.model.AppDisplay
import com.sappa.sable.model.AppKey
import com.sappa.sable.model.ClockFormat
import com.sappa.sable.model.DrawerSort
import com.sappa.sable.model.LauncherAction
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.Library
import com.sappa.sable.model.TextAlignment
import com.sappa.sable.model.ThemeMode
import com.sappa.sable.model.Usage

/**
 * Turns the settings into preferences and back. Each setting is one line, so a new one can't be saved
 * and then forgotten when loading. Unknown or damaged values fall back to the default.
 */
internal object SettingsCodec {

    private class Field<T : Any>(
        val key: Preferences.Key<T>,
        val load: LauncherSettings.(T) -> LauncherSettings,
        val save: LauncherSettings.() -> T?,
    ) {
        fun loadInto(settings: LauncherSettings, prefs: Preferences): LauncherSettings =
            prefs[key]?.let { settings.load(it) } ?: settings

        fun saveTo(prefs: MutablePreferences, settings: LauncherSettings) {
            val value = settings.save()
            if (value == null) prefs.remove(key) else prefs[key] = value
        }
    }

    private fun bool(
        name: String,
        load: LauncherSettings.(Boolean) -> LauncherSettings,
        save: LauncherSettings.() -> Boolean,
    ) = Field(booleanPreferencesKey(name), load, save)

    private fun int(name: String, load: LauncherSettings.(Int) -> LauncherSettings, save: LauncherSettings.() -> Int?) =
        Field(intPreferencesKey(name), load, save)

    private fun float(
        name: String,
        load: LauncherSettings.(Float) -> LauncherSettings,
        save: LauncherSettings.() -> Float,
    ) = Field(floatPreferencesKey(name), load, save)

    private inline fun <reified E : Enum<E>> enum(
        name: String,
        crossinline load: LauncherSettings.(E) -> LauncherSettings,
        crossinline save: LauncherSettings.() -> E,
    ) = Field(
        stringPreferencesKey(name),
        { text -> enumValues<E>().firstOrNull { it.name == text }?.let { load(it) } ?: this },
        { save().name },
    )

    private fun action(
        name: String,
        load: LauncherSettings.(LauncherAction) -> LauncherSettings,
        save: LauncherSettings.() -> LauncherAction,
    ) = Field(
        stringPreferencesKey(name),
        { id -> LauncherAction.parse(id)?.let { load(it) } ?: this },
        { save().id },
    )

    private val fields: List<Field<*>> = listOf(
        bool("keypad", { copy(keypad = it) }, { keypad }),

        enum<ThemeMode>("theme", { copy(theme = it) }, { theme }),
        int("accent", { copy(accent = it) }, { accent }),
        int("background", { copy(background = it) }, { background }),
        int("text", { copy(text = it) }, { text }),
        float("wallpaper", { copy(wallpaper = it) }, { wallpaper }),
        Field(stringPreferencesKey("font"), { copy(font = it) }, { font }),
        int("font_weight", { copy(fontWeight = it) }, { fontWeight }),
        float("font_scale", { copy(fontScale = it) }, { fontScale }),
        float("line_spacing", { copy(lineSpacing = it) }, { lineSpacing }),
        bool("grey_icons", { copy(greyIcons = it) }, { greyIcons }),
        bool("show_status_bar", { copy(showStatusBar = it) }, { showStatusBar }),

        enum<ClockFormat>("clock_format", { copy(clockFormat = it) }, { clockFormat }),
        bool("show_seconds", { copy(showSeconds = it) }, { showSeconds }),
        int("clock_size", { copy(clockSize = it) }, { clockSize }),
        int("clock_weight", { copy(clockWeight = it) }, { clockWeight }),
        float("clock_position", { copy(clockPosition = it) }, { clockPosition }),
        bool("show_date", { copy(showDate = it) }, { showDate }),
        int("home_slots", { copy(homeSlots = it) }, { homeSlots }),
        bool("home_scroll", { copy(homeScroll = it) }, { homeScroll }),
        enum<AppDisplay>("home_display", { copy(homeDisplay = it) }, { homeDisplay }),
        enum<TextAlignment>("home_alignment", { copy(homeAlignment = it) }, { homeAlignment }),
        int("home_text_size", { copy(homeTextSize = it) }, { homeTextSize }),
        int("home_spacing", { copy(homeSpacing = it) }, { homeSpacing }),
        float("apps_position", { copy(appsPosition = it) }, { appsPosition }),
        bool("show_quick_actions", { copy(showQuickActions = it) }, { showQuickActions }),
        action("quick_start", { copy(quickStart = it) }, { quickStart }),
        action("quick_end", { copy(quickEnd = it) }, { quickEnd }),

        enum<DrawerSort>("drawer_sort", { copy(drawerSort = it) }, { drawerSort }),
        enum<AppDisplay>("drawer_display", { copy(drawerDisplay = it) }, { drawerDisplay }),
        int("drawer_text_size", { copy(drawerTextSize = it) }, { drawerTextSize }),
        int("drawer_spacing", { copy(drawerSpacing = it) }, { drawerSpacing }),
        bool("show_recent", { copy(showRecent = it) }, { showRecent }),
        bool("show_frequent", { copy(showFrequent = it) }, { showFrequent }),
        bool("show_index", { copy(showIndex = it) }, { showIndex }),
        bool("search_hidden", { copy(searchHidden = it) }, { searchHidden }),

        action("swipe_up", { copy(swipeUp = it) }, { swipeUp }),
        action("swipe_down", { copy(swipeDown = it) }, { swipeDown }),
        action("swipe_left", { copy(swipeLeft = it) }, { swipeLeft }),
        action("swipe_right", { copy(swipeRight = it) }, { swipeRight }),
        action("double_tap", { copy(doubleTap = it) }, { doubleTap }),
        action("long_press", { copy(longPress = it) }, { longPress }),
        action("tap_clock", { copy(tapClock = it) }, { tapClock }),
        action("tap_date", { copy(tapDate = it) }, { tapDate }),

        bool("auto_launch", { copy(autoLaunch = it) }, { autoLaunch }),
        bool("search_keyboard", { copy(searchKeyboard = it) }, { searchKeyboard }),
        bool("drawer_keyboard", { copy(drawerKeyboard = it) }, { drawerKeyboard }),
        bool("haptics", { copy(haptics = it) }, { haptics }),
        bool("animations", { copy(animations = it) }, { animations }),
        float("animation_speed", { copy(animationSpeed = it) }, { animationSpeed }),
        action("back_action", { copy(backAction = it) }, { backAction }),
        action("home_action", { copy(homeAction = it) }, { homeAction }),
        bool("rotate", { copy(rotate = it) }, { rotate }),

        bool("hidden_lock", { copy(hiddenLock = it) }, { hiddenLock }),
        bool("welcomed", { copy(welcomed = it) }, { welcomed }),
    )

    val keys: Map<String, Preferences.Key<*>> = fields.associate { it.key.name to it.key }

    fun read(prefs: Preferences): LauncherSettings =
        fields.fold(LauncherSettings()) { settings, field -> field.loadInto(settings, prefs) }.coerced()

    fun write(prefs: MutablePreferences, settings: LauncherSettings) = fields.forEach { it.saveTo(prefs, settings) }
}

/** App lists are stored as one line per app, in a form that is easy to read and to repair. */
internal object LibraryCodec {
    val FAVOURITES = stringPreferencesKey("favourites")
    val HIDDEN = stringPreferencesKey("hidden")
    val NAMES = stringPreferencesKey("names")
    val ORDER = stringPreferencesKey("order")
    val PHONE = stringPreferencesKey("phone_apps")
    val SEEDED = booleanPreferencesKey("seeded")
    val USAGE = stringPreferencesKey("usage")

    val keys: Map<String, Preferences.Key<*>> =
        listOf(FAVOURITES, HIDDEN, NAMES, ORDER, PHONE, SEEDED).associateBy { it.name }

    fun read(prefs: Preferences) = Library(
        favourites = decodeKeys(prefs[FAVOURITES]),
        hidden = decodeKeys(prefs[HIDDEN]).toSet(),
        names = decodeNames(prefs[NAMES]),
        order = decodeKeys(prefs[ORDER]),
        phoneApps = decodeKeys(prefs[PHONE]),
        seeded = prefs[SEEDED] ?: false,
    )

    fun write(prefs: MutablePreferences, library: Library) {
        prefs[FAVOURITES] = encodeKeys(library.favourites)
        prefs[HIDDEN] = encodeKeys(library.hidden)
        prefs[NAMES] = library.names.entries.joinToString("\n") { (key, name) -> "$key\t${name.oneLine()}" }
        prefs[ORDER] = encodeKeys(library.order)
        prefs[PHONE] = encodeKeys(library.phoneApps)
        prefs[SEEDED] = library.seeded
    }

    fun encodeKeys(keys: Collection<AppKey>): String = keys.joinToString("\n")

    fun decodeKeys(text: String?): List<AppKey> =
        text.orEmpty().lineSequence().mapNotNull(AppKey::parse).distinct().toList()

    private fun decodeNames(text: String?): Map<AppKey, String> = buildMap {
        text.orEmpty().lineSequence().forEach { line ->
            val key = AppKey.parse(line.substringBefore('\t'))
            val name = line.substringAfter('\t', "")
            if (key != null && name.isNotBlank()) put(key, name)
        }
    }

    fun encodeUsage(usage: Map<AppKey, Usage>): String =
        usage.entries.joinToString("\n") { (key, use) -> "$key\t${use.score}\t${use.lastUsed}" }

    fun decodeUsage(text: String?): Map<AppKey, Usage> = buildMap {
        text.orEmpty().lineSequence().forEach { line ->
            val parts = line.split('\t')
            val key = AppKey.parse(parts[0])
            val score = parts.getOrNull(1)?.toFloatOrNull()
            val last = parts.getOrNull(2)?.toLongOrNull()
            if (key != null && score != null && last != null) put(key, Usage(score, last))
        }
    }

    private fun String.oneLine() = replace('\n', ' ').replace('\t', ' ')
}
