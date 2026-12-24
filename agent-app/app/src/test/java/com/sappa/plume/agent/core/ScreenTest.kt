package com.sappa.plume.agent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTest {
    private val nodes = mutableListOf<UiNode>()
    private fun add(parent: Int = 0, text: String = "", desc: String = "", id: String = "", hint: String = "", click: Boolean = false, edit: Boolean = false, scroll: Boolean = false, password: Boolean = false, top: Int = 0, h: Int = 100, w: Int = 1080): Int {
        nodes += UiNode(nodes.size, if (nodes.isEmpty()) -1 else parent, text, desc, hint, id, "", click, edit, scroll, password, null, false, 0, top, w, top + h)
        return nodes.lastIndex
    }
    private fun screen() = Screen("com.example", nodes, 1080, 2400)

    private fun youtube() {
        add(h = 2400)
        add(desc = "Search", id = "app:id/menu_item_view", click = true, w = 120, top = 80)
        add(desc = "Search with your voice", click = true, w = 120, top = 80)
        val list = add(scroll = true, top = 200, h = 2000)
        add(list, desc = "Sponsored - Buy shoes - 1 minute - play video", click = true, top = 200, h = 600)
        add(list, desc = "Butta Bomma - 3 minutes, 25 seconds - Go to channel - Aditya Music - 900M views - play video", click = true, top = 800, h = 600)
        add(list, desc = "Making of Butta Bomma - 5 minutes - Go to channel - play video", click = true, top = 1400, h = 600)
        add(desc = "like this video along with 2,100,000 other people", click = true, w = 200, top = 2250)
    }

    @Test fun videosWithoutAdverts() {
        youtube()
        assertEquals(listOf("Butta Bomma", "Making of Butta Bomma"), screen().items().map { screen().title(it) })
    }

    @Test fun findsButtons() {
        youtube()
        assertEquals(1, screen().searchButton()?.index)
        assertEquals(7, screen().find("like")?.index)
        assertNull(screen().find("bluetooth"))
    }

    @Test fun plainListAndTapThroughTheRow() {
        add(h = 2400)
        val list = add(scroll = true, h = 2200)
        val row = add(list, click = true, top = 100, h = 200)
        add(row, text = "Network & internet", top = 120, w = 500)
        val row2 = add(list, click = true, top = 300, h = 200)
        val label = add(row2, text = "Connected devices", top = 320, w = 500)
        val s = screen()
        assertEquals(listOf(row, row2), s.items().map { it.index })
        assertEquals(label, s.find("connected devices")?.index)
        assertEquals(row2, s.clickTarget(nodes[label])?.index)
    }

    @Test fun staysAwayFromMoneyAndPins() {
        assertTrue(Screen.isMoneyApp("com.phonepe.app", "PhonePe"))
        assertTrue(Screen.isMoneyApp("com.google.android.apps.nbu.paisa.user", "Google Pay"))
        assertTrue(Screen.isMoneyApp("com.example.new", "Canara Bank"))
        assertTrue(Screen.isMoneyApp("com.unknown", "Amazon Pay"))
        assertFalse(Screen.isMoneyApp("com.android.vending", "Google Play Store"))
        assertFalse(Screen.isMoneyApp("com.google.android.youtube", "YouTube"))
        assertFalse(Screen.isMoneyApp("com.whatsapp", "WhatsApp"))
        add(h = 2400); add(edit = true, password = true)
        assertTrue(screen().isSensitive())
        assertNull(screen().input())
        nodes.clear(); add(h = 2400); add(text = "Enter UPI PIN")
        assertTrue(screen().isSensitive())
    }

    @Test fun asksBeforeRiskyButtons() {
        for (s in listOf("Send", "Buy now", "Place order", "Delete", "Log out", "Proceed to pay", "Uninstall")) assertTrue(s, Screen.isRisky(s))
        for (s in listOf("Subscriptions", "Bluetooth", "Search", "Library", "Next")) assertFalse(s, Screen.isRisky(s))
    }
}
