package com.sappa.plume.agent.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveFilterTest {
    private val apps = listOf(App("YouTube", "yt"), App("Settings", "st"), App("PhonePe", "pp"))
    private fun ok(s: String, playing: Boolean = false): Boolean {
        val c = Parser(isApp = { n -> apps.any { Text.norm(it.label) == n } }) { w -> if (w.isEmpty()) 0 else 1 }.parse(s)
        return LiveFilter.accepts(c, s, playing) { OpenResolver(apps) { emptyList() }.resolve(it) }
    }

    @Test fun commandsCount() {
        for (s in listOf("open youtube", "scroll down", "go back", "pause", "play butta bomma on youtube", "search for cricket highlights", "tap subscribe", "volume up", "open settings and tap connected devices"))
            assertTrue(s, ok(s))
    }

    @Test fun talkDoesNot() {
        for (s in listOf("yeah I think we should go there tomorrow", "it was really nice", "what did they say", "open the door because someone has been waiting outside for a long time", "hmm"))
            assertFalse(s, ok(s))
    }

    @Test fun lessCountsWhileSomethingPlays() {
        assertTrue(ok("pause", playing = true))
        assertTrue(ok("open settings", playing = true))
        assertFalse(ok("open your heart", playing = true))
        assertFalse(ok("baby come on", playing = true))
    }
}
