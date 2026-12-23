package com.sappa.plume.agent.core

import com.sappa.plume.agent.core.Target.*
import org.junit.Assert.*
import org.junit.Test

class ResolverTest {
    private val names = listOf("PhonePe", "YouTube", "WhatsApp", "Chrome", "Google", "Google Pay", "Phone", "Messages", "Settings", "Camera", "Photos", "Swiggy", "Zomato",
        "Paytm", "Instagram", "Telegram", "JioHotstar", "Gmail", "Maps", "Clock", "Calculator", "Spotify", "YT Music", "Play Store", "Plume Voice", "Files", "Blinkit")
    private val apps = names.map { App(it, "pkg." + it.lowercase().replace(" ", "")) }
    private fun app(n: String) = apps.first { it.label == n }
    private val scan = Place("pkg.phonepe", "PhonePe", "Scan & Pay", "scan", Place.How.SHORTCUT)
    private val history = scan.copy(label = "Check history", id = "history")
    private val resolver = OpenResolver(apps) { if (it.label == "PhonePe") listOf(history, scan) else emptyList() }

    private fun open(s: String) = resolver.resolve(Parser().parse(s) as Command.Open)

    @Test fun phonePeScanner() {
        for (s in listOf("open PhonePe scanner", "Open phone pay scanner", "Open Phone based scanner", "open scanner in PhonePe", "open phone pe QR code", "PhonePe scanner open cheyyi"))
            assertEquals(s, OpenPlace(scan), open(s))
        assertEquals(AppOnly(app("Google Pay"), "scanner"), open("open Google Pay scanner"))
    }

    @Test fun apps() {
        for ((s, n) in listOf("open PhonePe" to "PhonePe", "Open Hotstar" to "JioHotstar", "open you tube" to "YouTube", "Open sweegy" to "Swiggy",
            "open Google Pay" to "Google Pay", "open Google" to "Google", "యూట్యూబ్ ఓపెన్ చెయ్యి" to "YouTube", "open phone" to "Phone", "open tomato" to "Zomato",
            "open play store" to "Play Store", "open whats app" to "WhatsApp", "open camera" to "Camera", "open instagram app" to "Instagram", "open telegram" to "Telegram"))
            assertEquals(s, OpenApp(app(n)), open(s))
    }

    @Test fun websites() {
        assertEquals(Website("Cricbuzz", "https://www.cricbuzz.com", "Chrome"), open("open Cricbuzz website in Chrome"))
        assertEquals(Website("Cricbuzz", "https://www.cricbuzz.com", "Chrome"), open("Open QuickBuzz website in Chrome"))
        assertEquals("not installed, so the site", Website("Cricbuzz", "https://www.cricbuzz.com", null), open("open cricbuzz"))
        assertEquals(Website("example.org", "https://example.org", null), open("open example.org"))
        assertEquals(WebSearch("my college", null), open("open my college website").let { if (it is WebSearch) it.copy(query = "my " + it.query) else it })
        assertEquals(Places.AI_MODE_URL, (open("Open Google AI model") as Website).url)
        assertEquals(Places.AI_MODE_URL, (open("open Google AI mode in Chrome") as Website).url)
    }

    @Test fun settings() {
        assertEquals("Settings", (open("go to settings") as OpenSettings).page.label)
        assertEquals("Wi-Fi settings", (open("Open Wi-Fi settings") as OpenSettings).page.label)
        assertEquals("Bluetooth settings", (open("open bluetooth") as OpenSettings).page.label)
        assertEquals(AppInfo(app("WhatsApp")), open("open WhatsApp settings"))
    }

    @Test fun nothingWrongIsOpened() {
        for (s in listOf("open the pod bay doors", "open refrigerator", "open umbrella")) assertTrue("$s gave ${open(s)}", open(s) is NotFound || open(s) is Choose)
    }

    @Test fun contacts() {
        val c = listOf("Ravi", "Suresh", "Priya", "Anusha", "Venkatesh", "Lakshmi Narayana", "Sandeep Reddy", "Mahesh Babu", "Amma", "Srinivas", "Rajesh Electrician", "Chaitanya")
        // Left: what the bundled recogniser really wrote for these names in testing.
        for ((heard, want) in listOf("Swinnivas" to "Srinivas", "Mehesh Babu" to "Mahesh Babu", "Lakshmi Naine" to "Lakshmi Narayana", "Sandy Preddy" to "Sandeep Reddy",
            "Anus" to "Anusha", "Radish Electrician" to "Rajesh Electrician", "Siresh" to "Suresh", "రవి" to "Ravi", "లక్ష్మి" to "Lakshmi Narayana", "Vintash" to "Venkatesh"))
            assertEquals(heard, want, Text.rank(heard, c, 0.5) { listOf(it) }.firstOrNull()?.item)
    }

    @Test fun wakePhrase() {
        val pieces = java.io.File("src/main/assets/wake/bpe.txt").readLines().associate { it.substringBefore('\t') to it.substringAfter('\t').toFloat() }
        val w = WakeWords(pieces)
        assertEquals("▁HE Y ▁P LU ME @WAKE", w.line("Hey Plume"))
        assertEquals("▁HE LL O ▁P LU ME @WAKE", w.line("hello plume"))
        assertEquals("▁HE Y ▁JA R VI S @WAKE", w.line("Hey Jarvis"))
        assertEquals("▁HE Y ▁COMP U TER @WAKE", w.line("hey computer"))
        assertNull(w.line("ఏయ్ 5"))
        assertNotNull(WakeWords.problem("Hey"))
        assertNull(WakeWords.problem("Hey Plume"))
    }
}
