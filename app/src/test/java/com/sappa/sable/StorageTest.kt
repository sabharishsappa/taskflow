package com.sappa.sable

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import com.sappa.sable.data.BackupFormat
import com.sappa.sable.data.LibraryCodec
import com.sappa.sable.data.SettingsCodec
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StorageTest {
    private val app = LauncherAction.OpenApp(AppKey("com.example", "com.example.Main", 10))

    /** Every value differs from its default, so a setting that isn't stored makes a test fail. */
    private val changed = LauncherSettings(
        keypad = false, theme = ThemeMode.LIGHT, accent = 1, background = 2, text = 3, wallpaper = 0.5f, font = "serif",
        fontWeight = 600, fontScale = 1.2f, lineSpacing = 1.5f, greyIcons = true, showStatusBar = false,
        clockFormat = ClockFormat.H12, showSeconds = true, clockSize = 90, clockWeight = 700, clockPosition = 0.4f,
        showDate = false, homeSlots = 9, homeScroll = false, homeDisplay = AppDisplay.ICON_AND_TEXT,
        homeAlignment = TextAlignment.END, homeTextSize = 30, homeSpacing = 12, appsPosition = 0.9f,
        showQuickActions = false, quickStart = app, quickEnd = LauncherAction.System.TORCH,
        drawerSort = DrawerSort.CUSTOM, drawerDisplay = AppDisplay.ICON_AND_TEXT, drawerTextSize = 18,
        drawerSpacing = 10, showRecent = true, showFrequent = true, showIndex = false, searchHidden = true,
        swipeUp = app, swipeDown = app, swipeLeft = app, swipeRight = app, doubleTap = app, longPress = app,
        tapClock = app, tapDate = app, autoLaunch = true, searchKeyboard = false, drawerKeyboard = true,
        haptics = false, animations = false, animationSpeed = 1.6f, backAction = app, homeAction = app,
        rotate = true, hiddenLock = true, welcomed = true,
    )

    private val library = Library(
        favourites = listOf(app.key, AppKey("b", "B", 0)),
        hidden = setOf(AppKey("c", "C", 0)),
        names = mapOf(app.key to "My app"),
        order = listOf(AppKey("b", "B", 0)),
        phoneApps = listOf(AppKey("c", "C", 0), app.key),
        seeded = true,
    )

    @Test fun `the sample changes every setting`() {
        val defaults = LauncherSettings()
        LauncherSettings::class.java.declaredFields
            .filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }
            .forEach {
                it.isAccessible = true
                assertNotEquals(it.name, it.get(defaults), it.get(changed))
            }
    }

    @Test fun `every setting survives saving and loading`() {
        val prefs = mutablePreferencesOf()
        SettingsCodec.write(prefs, changed)
        assertEquals(changed, SettingsCodec.read(prefs))
    }

    @Test fun `clearing a custom colour is stored`() {
        val prefs = mutablePreferencesOf()
        SettingsCodec.write(prefs, changed)
        SettingsCodec.write(prefs, changed.copy(accent = null))
        assertNull(SettingsCodec.read(prefs).accent)
    }

    @Test fun `damaged values fall back to defaults`() {
        val prefs = mutablePreferencesOf(
            stringPreferencesKey("theme") to "PURPLE",
            stringPreferencesKey("swipe_up") to "app:broken",
            intPreferencesKey("clock_size") to 9000,
        )
        val settings = SettingsCodec.read(prefs)
        assertEquals(ThemeMode.AMOLED, settings.theme)
        assertEquals(LauncherAction.System.DRAWER, settings.swipeUp)
        assertEquals(LauncherSettings.CLOCK_SIZES.last, settings.clockSize)
    }

    @Test fun `app choices survive saving and loading`() {
        val prefs = mutablePreferencesOf()
        LibraryCodec.write(prefs, library)
        assertEquals(library, LibraryCodec.read(prefs))
    }

    @Test fun `launch counts survive saving and loading`() {
        val usage = mapOf(app.key to Usage(2.5f, 123L))
        assertEquals(usage, LibraryCodec.decodeUsage(LibraryCodec.encodeUsage(usage)))
    }

    @Test fun `a backup restores everything`() {
        val settings = mutablePreferencesOf().also { SettingsCodec.write(it, changed) }
        val apps = mutablePreferencesOf().also { LibraryCodec.write(it, library) }
        val (readSettings, readApps) = checkNotNull(BackupFormat.decode(BackupFormat.encode(settings, apps)))
        assertEquals(changed, SettingsCodec.read(readSettings))
        assertEquals(library, LibraryCodec.read(readApps))
    }

    @Test fun `other files are refused`() {
        assertNull(BackupFormat.decode("hello"))
        assertNull(BackupFormat.decode("{}"))
        assertNull(BackupFormat.decode("""{"app":"other","version":1}"""))
        assertNull(BackupFormat.decode("""{"app":"sable","version":99}"""))
    }

    @Test fun `a backup with wrong types is read without them`() {
        val text = """{"app":"sable","version":1,"settings":{
            "theme":{"type":"int","value":3},"haptics":{"type":"bool","value":"maybe"},
            "home_slots":{"type":"int","value":4}}}"""
        val (settings, _) = checkNotNull(BackupFormat.decode(text))
        assertEquals(LauncherSettings(homeSlots = 4), SettingsCodec.read(settings))
    }

    @Test fun `app keys can be read back`() {
        assertEquals(app.key, AppKey.parse(app.key.toString()))
        listOf("", "a", "a/b", "/b#0", "a/#0", "a/b#x").forEach { assertNull(it, AppKey.parse(it)) }
    }
}
