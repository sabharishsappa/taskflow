package com.sappa.plume.agent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pairs are what the two recognisers really wrote for Indian-accented test sentences, the accent one first. */
class HearingTest {
    private val people = listOf("Ravi Kumar", "Lakshmi Narayana", "Srinivas", "Suresh", "Mahesh Babu", "Rajesh Electrician", "Harish")
    private val apps = listOf(App("PhonePe", "a"), App("Swiggy", "b"), App("Hotstar", "c"), App("Settings", "d"), App("YouTube", "e"))
    private fun person(who: String) = people.maxOf { Text.nameScore(who, it) }
    private val parser = Parser(isApp = { n -> apps.any { Text.norm(it.label) == n } }) { w -> Parser.nameLength(w, 0.74, ::person) }
    private val h = Hearing(parser::parse, ::person) { OpenResolver(apps) { emptyList() }.resolve(it) }

    @Test fun takesTheHearingThatNamesAContact() {
        assertEquals("Call Ravi", h.best(listOf("Gol Ravi", "Call R")))
        assertEquals("Call Lakshmi Nayna", h.best(listOf("Gall Laksminaila", "Call Lakshmi Nayna")))
        assertEquals("Call Mahesh Babu", h.best(listOf("Call Mesh Babble", "Call Mahesh Babu")))
    }

    @Test fun takesTheHearingThatNamesAnApp() {
        assertEquals("Open Swiggy", h.best(listOf("Open Swiggy", "Open")))
        val best = parser.parse(h.best(listOf("Open Heart Star", "Open Hotstart"))) as Command.Open
        assertEquals("Hotstar", (OpenResolver(apps) { emptyList() }.resolve(best) as Target.OpenApp).app.label)
    }

    @Test fun mixesNameAndMessage() {
        assertEquals("Send a message to Srinivas saying I will be ten minutes late",
            h.best(listOf("Send a message to Sinister saying I will be ten minutes late", "Send a message to Srinivas saying I will be")))
    }

    @Test fun otherwiseTheAccentOneWins() {
        assertEquals("Search YouTube for biryani recipe", h.best(listOf("Search YouTube for biryani recipe", "Search YouTube for Bryani")))
        assertEquals("the weather is nice", h.best(listOf("the weather is nice", "the feather is nice")))
        assertEquals("go to the door", h.best(listOf("go to the door", "")))
    }

    @Test fun plainCommandsNeedNoSecondHearing() {
        assertTrue(Hearing.plain("Scroll down")); assertTrue(Hearing.plain("go back")); assertTrue(Hearing.plain("Stop listening"))
        assertFalse(Hearing.plain("open settings")); assertFalse(Hearing.plain("")); assertFalse(Hearing.plain("call"))
    }
}
