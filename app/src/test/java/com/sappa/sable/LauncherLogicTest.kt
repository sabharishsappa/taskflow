package com.sappa.sable

import androidx.compose.ui.graphics.Color
import com.sappa.sable.gesture.Swipes
import com.sappa.sable.model.AppKey
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.Gesture
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.Library
import com.sappa.sable.model.ThemeMode
import com.sappa.sable.theme.Palette
import com.sappa.sable.ui.common.moved
import com.sappa.sable.ui.settings.hex
import com.sappa.sable.ui.settings.parseHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherLogicTest {

    // Gestures

    @Test fun `small movements are not swipes`() = assertNull(Swipes.classify(5f, -7f, slop = 8f))

    @Test fun `swipes are told apart`() {
        assertEquals(Gesture.SWIPE_UP, Swipes.classify(2f, -20f, 8f))
        assertEquals(Gesture.SWIPE_DOWN, Swipes.classify(-3f, 20f, 8f))
        assertEquals(Gesture.SWIPE_LEFT, Swipes.classify(-20f, 4f, 8f))
        assertEquals(Gesture.SWIPE_RIGHT, Swipes.classify(20f, -4f, 8f))
    }

    @Test fun `a slanted swipe counts as up`() = assertEquals(Gesture.SWIPE_UP, Swipes.classify(20f, -18f, 8f))

    @Test fun `a flick decides over distance`() {
        assertTrue(Swipes.isCommitted(distance = 5f, velocity = 900f, needed = 100f, flick = 500f))
        assertFalse(Swipes.isCommitted(distance = 400f, velocity = -900f, needed = 100f, flick = 500f))
        assertTrue(Swipes.isCommitted(distance = 120f, velocity = 0f, needed = 100f, flick = 500f))
        assertFalse(Swipes.isCommitted(distance = 80f, velocity = 0f, needed = 100f, flick = 500f))
    }

    // Apps

    @Test fun `a pinned app is found after its launch activity changes`() {
        val updated = app("Chat", packageName = "chat", className = "NewMain")
        assertEquals(updated, Catalog.resolve(AppKey("chat", "OldMain", 0), listOf(updated)))
        assertNull(Catalog.resolve(AppKey("chat", "OldMain", 10), listOf(updated)))
    }

    @Test fun `hiding removes an app from home and restoring shows it`() {
        val key = AppKey("a", "A", 0)
        val hidden = Library().pin(key).hide(key)
        assertTrue(hidden.favourites.isEmpty())
        assertTrue(hidden.restore(key).hidden.isEmpty())
        assertTrue(hidden.pin(key).hidden.isEmpty())
    }

    @Test fun `uninstalling forgets only that app in that profile`() {
        val personal = AppKey("a", "A", 0)
        val work = AppKey("a", "A", 10)
        val library = Library(favourites = listOf(personal, work), names = mapOf(personal to "X")).without("a", 0)
        assertEquals(listOf(work), library.favourites)
        assertTrue(library.names.isEmpty())
    }

    @Test fun `moving an item keeps the rest in order`() {
        assertEquals(listOf("b", "c", "a"), moved(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("a", "b"), moved(listOf("a", "b"), 1, 5))
    }

    // Colours

    @Test fun `the default theme uses the colours from the brief`() {
        val palette = Palette.of(LauncherSettings(), systemIsDark = false)
        assertEquals(Color(0xFF000000), palette.background)
        assertEquals(Color(0xFFFFFFFF), palette.text)
        assertEquals(Color(0xFF888888), palette.secondary)
    }

    @Test fun `every theme is readable`() {
        ThemeMode.entries.flatMap { mode -> listOf(true, false).map { mode to it } }.forEach { (mode, dark) ->
            val palette = Palette.of(LauncherSettings(theme = mode), dark)
            assertTrue("$mode", Palette.contrast(palette.background, palette.text) >= 7f)
            assertTrue("$mode", Palette.contrast(palette.background, palette.secondary) >= Palette.MIN_CONTRAST)
            assertTrue("$mode", Palette.contrast(palette.raised, palette.secondary) >= Palette.MIN_CONTRAST)
        }
    }

    @Test fun `a custom background never hides the text`() {
        listOf(0xFFFFFFFF, 0xFF000000, 0xFF777777, 0xFFFFEE00, 0xFF0000FF).forEach { color ->
            val palette = Palette.of(LauncherSettings(background = color.toInt()), systemIsDark = true)
            assertTrue(Palette.contrast(palette.background, palette.text) >= Palette.MIN_CONTRAST)
        }
    }

    @Test fun `hex codes`() {
        assertEquals("#FF8A5B", hex(0xFFFF8A5B.toInt()))
        assertEquals(0xFFFF8A5B.toInt(), parseHex("ff8a5b"))
        assertEquals(0xFF000000.toInt(), parseHex(" #000000 "))
        listOf("", "#FFF", "#GGGGGG", "#FF8A5B00", "-12345").forEach { assertNull(it, parseHex(it)) }
    }
}
