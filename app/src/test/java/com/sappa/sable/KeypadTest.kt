package com.sappa.sable

import com.sappa.sable.model.Library
import com.sappa.sable.ui.keypad.Contents
import com.sappa.sable.ui.keypad.Effect
import com.sappa.sable.ui.keypad.Key
import com.sappa.sable.ui.keypad.KeypadState
import com.sappa.sable.ui.keypad.KeypadState.Page
import com.sappa.sable.ui.keypad.Spelling
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeypadTest {
    private val contents = Contents(apps = 3, notices = 2, menu = 4, inboxAllowed = true)
    private val home = KeypadState()

    private fun KeypadState.type(keys: String) = keys.fold(this) { state, key -> state.press(Key.Digit(key), contents).state }

    @Test fun `the selection wraps around both ends`() {
        assertEquals(2, home.press(Key.Up, contents).state.selected)
        assertEquals(0, KeypadState(selected = 2).press(Key.Down, contents).state.selected)
    }

    @Test fun `ok opens the highlighted app`() {
        assertEquals(Effect.OpenApp(1), KeypadState(selected = 1).press(Key.Ok, contents).effect)
    }

    @Test fun `a list that got shorter never opens a missing row`() {
        assertEquals(Effect.OpenApp(2), KeypadState(selected = 7).press(Key.Ok, contents).effect)
        assertNull(home.press(Key.Ok, contents.copy(apps = 0)).effect)
        assertNull(home.press(Key.Down, contents.copy(apps = 0)).effect)
    }

    @Test fun `typed numbers are dialled`() {
        val typed = home.press(Key.HoldDigit('0'), contents).state.type("4420#*")
        assertEquals("+4420#*", typed.typed)
        assertEquals(Effect.Dial("+4420#*"), typed.press(Key.Call, contents).effect)
        assertEquals(Effect.Dial("+4420#*"), typed.press(Key.SoftLeft, contents).effect)
        assertEquals("+4420#", typed.press(Key.SoftMiddle, contents).state.typed)
        assertEquals(home, typed.press(Key.End, contents).state)
    }

    @Test fun `ok opens an app that the keys spell, and dials otherwise`() {
        val typed = home.type("226")
        assertEquals(Effect.OpenApp(2), typed.press(Key.Ok, contents.copy(match = 2)).effect)
        assertEquals(Effect.Dial("226"), typed.press(Key.Ok, contents).effect)
    }

    @Test fun `holding a number opens that app`() {
        assertEquals(Effect.OpenApp(0), home.press(Key.HoldDigit('1'), contents).effect)
        val missing = home.press(Key.HoldDigit('9'), contents)
        assertNull(missing.effect)
        assertEquals("9", missing.state.typed)
        // In the middle of a number, a long press is just that number.
        assertEquals("51", home.type("5").press(Key.HoldDigit('1'), contents).state.typed)
    }

    @Test fun `the green key opens the phone app when nothing is typed`() {
        assertEquals(Effect.OpenPhone, home.press(Key.Call, contents).effect)
    }

    @Test fun `the red key goes home, then rests`() {
        val inbox = home.press(Key.Left, contents).state
        assertEquals(Page.INBOX, inbox.page)
        val back = inbox.press(Key.End, contents)
        assertEquals(home, back.state)
        assertNull(back.effect)
        assertEquals(Effect.Rest, home.press(Key.End, contents).effect)
    }

    @Test fun `the inbox opens, clears and asks for access`() {
        val inbox = KeypadState(Page.INBOX, selected = 1)
        assertEquals(Effect.OpenNotice(1), inbox.press(Key.SoftLeft, contents).effect)
        assertEquals(Effect.ClearNotice(1), inbox.press(Key.SoftMiddle, contents).effect)
        assertNull(inbox.press(Key.SoftMiddle, contents.copy(notices = 0)).effect)
        assertEquals(Effect.AllowInbox, inbox.press(Key.Ok, contents.copy(notices = 0, inboxAllowed = false)).effect)
    }

    @Test fun `numbers choose lines in the menu`() {
        val menu = home.press(Key.SoftRight, contents).state
        assertEquals(Page.MENU, menu.page)
        assertEquals(Effect.RunMenu(3), menu.press(Key.Digit('4'), contents).effect)
        assertNull(menu.press(Key.Digit('5'), contents).effect)
        assertNull(menu.press(Key.Digit('0'), contents).effect)
        assertNull(menu.press(Key.Digit('*'), contents).effect)
    }

    @Test fun `number keys spell app names`() {
        val names = listOf("Phone", "Google Maps", "Calculator", "Camera", "Élan", "2048")
        assertEquals(2, Spelling.match(names, "22"))
        assertEquals(3, Spelling.match(names, "226"))
        assertEquals(1, Spelling.match(names, "627"))
        assertEquals(4, Spelling.match(names, "35"))
        assertEquals(5, Spelling.match(names, "204"))
        assertEquals(-1, Spelling.match(names, "999"))
        assertEquals(-1, Spelling.match(names, ""))
        assertEquals("PQRS", Spelling.lettersOn('7'))
        assertEquals("", Spelling.lettersOn('1'))
    }

    @Test fun `the phone holds nine apps`() {
        val full = (1..12).fold(Library()) { library, i -> library.togglePhoneApp(app("App $i").key) }
        assertEquals((1..9).map { app("App $it").key }, full.phoneApps)
        assertEquals(8, full.togglePhoneApp(app("App 1").key).phoneApps.size)
        assertEquals(8, full.without("test.App2", 0).phoneApps.size)
    }
}
