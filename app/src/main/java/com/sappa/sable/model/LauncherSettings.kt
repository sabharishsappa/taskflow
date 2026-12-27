package com.sappa.sable.model

import androidx.compose.runtime.Immutable
import com.sappa.sable.model.LauncherAction.System

enum class ThemeMode { AMOLED, DARK, LIGHT, SYSTEM }
enum class ClockFormat { H24, H12 }
enum class TextAlignment { START, CENTER, END }
enum class AppDisplay { TEXT, ICON_AND_TEXT }
enum class DrawerSort { NAME, NAME_REVERSED, MOST_USED, NEWEST, CUSTOM }

/** Where a gesture is configured. Each one stores its own action. */
enum class Gesture { SWIPE_UP, SWIPE_DOWN, SWIPE_LEFT, SWIPE_RIGHT, DOUBLE_TAP, LONG_PRESS, TAP_CLOCK, TAP_DATE }

/** Every preference, with its default. The defaults are the product: they should need no changes. */
@Immutable
data class LauncherSettings(
    /** The keypad phone with only the chosen apps. When off, the home screen with every app is used. */
    val keypad: Boolean = true,

    // Appearance
    val theme: ThemeMode = ThemeMode.AMOLED,
    val accent: Int? = null,
    val background: Int? = null,
    val text: Int? = null,
    val wallpaper: Float = 0f,
    val font: String = FONT_GEIST,
    val fontWeight: Int = 400,
    val fontScale: Float = 1f,
    val lineSpacing: Float = 1.2f,
    val greyIcons: Boolean = false,
    val showStatusBar: Boolean = true,

    // Home
    val clockFormat: ClockFormat = ClockFormat.H24,
    val showSeconds: Boolean = false,
    val clockSize: Int = 76,
    val clockWeight: Int = 300,
    val clockPosition: Float = 0.12f,
    val showDate: Boolean = true,
    val homeSlots: Int = 6,
    val homeScroll: Boolean = true,
    val homeDisplay: AppDisplay = AppDisplay.TEXT,
    val homeAlignment: TextAlignment = TextAlignment.START,
    val homeTextSize: Int = 26,
    val homeSpacing: Int = 6,
    val appsPosition: Float = 0.6f,
    val showQuickActions: Boolean = true,
    val quickStart: LauncherAction = System.PHONE,
    val quickEnd: LauncherAction = System.CAMERA,

    // Drawer
    val drawerSort: DrawerSort = DrawerSort.NAME,
    val drawerDisplay: AppDisplay = AppDisplay.TEXT,
    val drawerTextSize: Int = 20,
    val drawerSpacing: Int = 4,
    val showRecent: Boolean = false,
    val showFrequent: Boolean = false,
    val showIndex: Boolean = true,
    val searchHidden: Boolean = false,

    // Gestures
    val swipeUp: LauncherAction = System.DRAWER,
    val swipeDown: LauncherAction = System.SEARCH,
    val swipeLeft: LauncherAction = System.NONE,
    val swipeRight: LauncherAction = System.NONE,
    val doubleTap: LauncherAction = System.REST,
    val longPress: LauncherAction = System.LAUNCHER_SETTINGS,
    val tapClock: LauncherAction = System.CLOCK,
    val tapDate: LauncherAction = System.CALENDAR,

    // Behaviour
    val autoLaunch: Boolean = false,
    val searchKeyboard: Boolean = true,
    val drawerKeyboard: Boolean = false,
    val haptics: Boolean = true,
    val animations: Boolean = true,
    val animationSpeed: Float = 1f,
    val backAction: LauncherAction = System.NONE,
    val homeAction: LauncherAction = System.NONE,
    val rotate: Boolean = false,

    // State
    val hiddenLock: Boolean = false,
    val welcomed: Boolean = false,
) {
    fun action(gesture: Gesture): LauncherAction = when (gesture) {
        Gesture.SWIPE_UP -> swipeUp
        Gesture.SWIPE_DOWN -> swipeDown
        Gesture.SWIPE_LEFT -> swipeLeft
        Gesture.SWIPE_RIGHT -> swipeRight
        Gesture.DOUBLE_TAP -> doubleTap
        Gesture.LONG_PRESS -> longPress
        Gesture.TAP_CLOCK -> tapClock
        Gesture.TAP_DATE -> tapDate
    }

    fun withAction(gesture: Gesture, action: LauncherAction): LauncherSettings = when (gesture) {
        Gesture.SWIPE_UP -> copy(swipeUp = action)
        Gesture.SWIPE_DOWN -> copy(swipeDown = action)
        Gesture.SWIPE_LEFT -> copy(swipeLeft = action)
        Gesture.SWIPE_RIGHT -> copy(swipeRight = action)
        Gesture.DOUBLE_TAP -> copy(doubleTap = action)
        Gesture.LONG_PRESS -> copy(longPress = action)
        Gesture.TAP_CLOCK -> copy(tapClock = action)
        Gesture.TAP_DATE -> copy(tapDate = action)
    }

    /** Launches are only counted while something on screen uses the counts. */
    val usesLaunchCounts: Boolean
        get() = showRecent || showFrequent || drawerSort == DrawerSort.MOST_USED

    /** Brings values from a file or an older version back into the supported ranges. */
    fun coerced(): LauncherSettings = copy(
        wallpaper = wallpaper.orIn(0f, 0.9f, 0f),
        fontWeight = weightIn(fontWeight),
        fontScale = fontScale.orIn(0.8f, 1.4f, 1f),
        lineSpacing = lineSpacing.orIn(1f, 1.8f, 1.2f),
        clockSize = clockSize.coerceIn(CLOCK_SIZES),
        clockWeight = weightIn(clockWeight),
        clockPosition = clockPosition.orIn(0f, 1f, 0.12f),
        homeSlots = homeSlots.coerceIn(HOME_SLOTS),
        homeTextSize = homeTextSize.coerceIn(TEXT_SIZES),
        homeSpacing = homeSpacing.coerceIn(SPACINGS),
        appsPosition = appsPosition.orIn(0f, 1f, 0.6f),
        drawerTextSize = drawerTextSize.coerceIn(TEXT_SIZES),
        drawerSpacing = drawerSpacing.coerceIn(SPACINGS),
        animationSpeed = animationSpeed.orIn(0.5f, 2f, 1f),
    )

    companion object {
        const val FONT_GEIST = "geist"
        val CLOCK_SIZES = 40..128
        val HOME_SLOTS = 1..12
        val TEXT_SIZES = 14..40
        val SPACINGS = 0..32

        private fun weightIn(weight: Int) = (weight / 100 * 100).coerceIn(100, 900)

        private fun Float.orIn(min: Float, max: Float, default: Float) =
            if (isNaN()) default else coerceIn(min, max)
    }
}

/** The user's choices about particular apps. */
@Immutable
data class Library(
    val favourites: List<AppKey> = emptyList(),
    val hidden: Set<AppKey> = emptySet(),
    val names: Map<AppKey, String> = emptyMap(),
    val order: List<AppKey> = emptyList(),
    /** The only apps the keypad phone shows, in the order of its number keys. */
    val phoneApps: List<AppKey> = emptyList(),
    /** True once the first-run favourites have been chosen. */
    val seeded: Boolean = false,
) {
    fun pin(key: AppKey) = if (key in favourites) this else copy(favourites = favourites + key, hidden = hidden - key)

    fun unpin(key: AppKey) = copy(favourites = favourites - key)

    fun hide(key: AppKey) = copy(hidden = hidden + key, favourites = favourites - key)

    fun restore(key: AppKey) = copy(hidden = hidden - key)

    fun rename(key: AppKey, name: String?) =
        copy(names = if (name.isNullOrBlank()) names - key else names + (key to name.trim()))

    /** Adds or removes an app of the keypad phone. It holds as many apps as there are number keys. */
    fun togglePhoneApp(key: AppKey): Library = when {
        key in phoneApps -> copy(phoneApps = phoneApps - key)
        phoneApps.size < MAX_PHONE_APPS -> copy(phoneApps = phoneApps + key)
        else -> this
    }

    /** Forgets an uninstalled package. */
    fun without(packageName: String, user: Long): Library {
        fun gone(key: AppKey) = key.packageName == packageName && key.user == user
        return copy(
            favourites = favourites.filterNot(::gone),
            hidden = hidden.filterNot(::gone).toSet(),
            names = names.filterKeys { !gone(it) },
            order = order.filterNot(::gone),
            phoneApps = phoneApps.filterNot(::gone),
        )
    }

    companion object {
        const val MAX_PHONE_APPS = 9
    }
}
