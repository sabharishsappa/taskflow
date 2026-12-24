package com.sappa.plume.agent.core

import com.sappa.plume.agent.core.Planner.Act
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlannerTest {
    @Test fun readsAnswersInTheirManyForms() {
        for ((s, want) in listOf(
            "Think: The search button helps.\nAction: tap 3" to Act.Tap(3),
            "Action: open \"YouTube\"" to Act.Open("YouTube"),
            "Action: type 1 \"wireless mouse\"" to Act.Type(1, "wireless mouse"),
            "Action: type \"wireless mouse\" into 1" to Act.Type(1, "wireless mouse"),
            "Action: type \"iPhone 15\" into 2" to Act.Type(2, "iPhone 15"),
            "Action: type 2 \"iPhone 15 in 3\"" to Act.Type(2, "iPhone 15 in 3"),
            "Action: type \"Suresh\"" to Act.Type(null, "Suresh"),
            "Action: scroll down" to Act.Scroll(true),
            "Action: back" to Act.Back,
            "Action: done \"Battery is at 64%\"" to Act.Done("Battery is at 64%"),
            "tap 6" to Act.Tap(6),
        )) assertEquals(s, want, Planner.read(s))
        assertNull(Planner.read("I am not sure what to do"))
        assertNull(Planner.read("Action: tap"))
    }

    @Test fun describesTheScreen() {
        val nodes = listOf(
            UiNode(0, -1, clickable = true, r = 1080, b = 2400),
            UiNode(1, 0, text = "Display", t = 100, r = 500, b = 200),
            UiNode(2, 0, clickable = true, t = 300, r = 1080, b = 500),
            UiNode(3, 2, text = "Dark theme", t = 310, r = 500, b = 400),
            UiNode(4, 2, checked = false, t = 310, l = 900, r = 1000, b = 400),
            UiNode(5, 0, id = "app:id/search_button", clickable = true, t = 100, l = 900, r = 1000, b = 200),
            UiNode(6, 0, hint = "Search settings", editable = true, t = 600, r = 1080, b = 700),
            UiNode(7, 0, editable = true, password = true, t = 800, r = 1080, b = 900),
        )
        assertEquals(listOf("text \"Display\"", "switch \"Dark theme\" off", "button \"search button\"", "box \"Search settings\" empty"), Screen("x", nodes, 1080, 2400).describe().map { it.toString() })
    }
}
