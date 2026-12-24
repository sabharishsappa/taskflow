package com.sappa.plume.agent.core

import com.sappa.plume.agent.core.Command.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ParserTest {
    private val contacts = listOf("Ravi", "Ravi Kumar", "Lakshmi Narayana", "Suresh")
    private val parser = Parser(isApp = { it == "contacts" }) { words -> Parser.nameLength(words, 0.74) { name -> contacts.maxOf { Text.similarity(name, it) } } }

    private fun check(vararg cases: Pair<String, Command>) = cases.forEach { (s, c) -> assertEquals(s, c, parser.parse(s)) }

    @Test fun calls() = check(
        "Call Ravi" to Call("Ravi"),
        "call Lakshmi Narayana." to Call("Lakshmi Narayana"),
        "Hey, please call to Amma now" to Call("Amma"),
        "make a phone call to Suresh" to Call("Suresh"),
        "Can you call Ravi Kumar please?" to Call("Ravi Kumar"),
        "call 98765 43210" to Call("98765 43210"),
    )

    @Test fun messages() = check(
        "Send a message to Srinivas, saying, I will be late." to Message("Srinivas", "I will be late.", false),
        "send message to Ravi" to Message("Ravi", null, false),
        "text Ravi Kumar I am on the way" to Message("Ravi Kumar", "I am on the way", false),
        "WhatsApp Suresh are you coming today?" to Message("Suresh", "are you coming today?", true),
        "What's up Suresh are you coming" to Message("Suresh", "are you coming", true),
        "send a WhatsApp message to Lakshmi Narayana saying happy birthday" to Message("Lakshmi Narayana", "happy birthday", true),
        "send Ravi a message that dinner is ready" to Message("Ravi", "dinner is ready", false),
        "send a message to Ravi on WhatsApp saying call me" to Message("Ravi", "call me", true),
        "send good morning to Ravi on WhatsApp" to Message("Ravi", "good morning", true),
        "tell Suresh that I reached home" to Message("Suresh", "I reached home", false),
    )

    @Test fun open() = check(
        "open phonepe scanner" to Open("phonepe scanner"),
        "Open scanner in PhonePe" to Open("PhonePe scanner"),
        "open Google AI model" to Open("Google AI model"),
        "Open Cricbuzz website in Chrome." to Open("Cricbuzz", "Chrome", true),
        "open cricbuzz dot com" to Open("cricbuzz.com", null, true),
        "open cricbuzz.com in Firefox" to Open("cricbuzz.com", "Firefox", true),
        "go to settings" to Open("settings"),
        "Open Wi-Fi settings" to Open("Wi-Fi settings"),
        "bluetooth settings" to Open("bluetooth settings"),
        "open the camera app" to Open("camera"),
        "launch Swiggy" to Open("Swiggy"),
        "play store" to Open("Play Store"),
    )

    @Test fun mediaAndSearch() = check(
        "Play Arijit Singh songs on YouTube" to Play("Arijit Singh songs", "YouTube"),
        "Place Samajavaragamana on YouTube" to Play("Samajavaragamana", "YouTube"),
        "play Butta Bomma" to Play("Butta Bomma", null),
        "search YouTube for biryani recipe" to Search("biryani recipe", "YouTube"),
        "search for running shoes on Amazon" to Search("running shoes", "Amazon"),
        "open YouTube and search for cricket highlights" to Search("cricket highlights", "YouTube"),
        "google weather in Hyderabad" to Search("weather in Hyderabad", null),
        "search in YouTube telugu news" to Search("telugu news", "YouTube"),
    )

    @Test fun smallThings() = check(
        "set a timer for ten minutes" to Timer(600),
        "set a timer for 1 hour 30 minutes" to Timer(5400),
        "set timer for twenty five minutes" to Timer(1500),
        "timer for half an hour" to Timer(1800),
        "set an alarm for 6:30 a.m." to Alarm(6, 30),
        "set alarm for six thirty pm" to Alarm(18, 30),
        "wake me up at 7 alarm" to Alarm(7, 0),
        "set an alarm for 5 p.m." to Alarm(17, 0),
        "turn on the flashlight" to Torch(true),
        "torch off" to Torch(false),
        "navigate to Hyderabad airport" to Navigate("Hyderabad airport"),
        "cancel" to Cancel,
        "what is the meaning of life" to Unknown("what is the meaning of life"),
    )

    @Test fun youtubeInManyWords() {
        val want = Search("cricket highlights", "YouTube")
        for (s in listOf("open YouTube and search for cricket highlights", "open YouTube search for cricket highlights", "Open YouTube, search cricket highlights",
            "Open YouTube. Search for cricket highlights.", "go to YouTube and search for cricket highlights", "open YouTube and look for cricket highlights", "open YouTube and find cricket highlights",
            "YouTube search cricket highlights", "in YouTube search cricket highlights", "search on YouTube for cricket highlights", "search a video on YouTube about cricket highlights",
            "open YouTube and type cricket highlights", "show me cricket highlights", "YouTube cricket highlights", "YouTube open chesi cricket highlights search cheyyi")) assertEquals(s, want, parser.parse(s))
        val play = Play("Butta Bomma", "YouTube")
        for (s in listOf("open YouTube and play Butta Bomma", "open YouTube play Butta Bomma", "on YouTube play Butta Bomma", "watch Butta Bomma on YouTube", "open Butta Bomma in YouTube",
            "play the video of Butta Bomma from YouTube", "YouTube open chesi Butta Bomma play cheyyi")) assertEquals(s, play, parser.parse(s))
    }

    @Test fun insideApps() = check(
        "tap on subscribe" to Tap("subscribe"),
        "click the send button" to Tap("send"),
        "play the second video" to TapNth(2),
        "open the last one" to TapNth(-1),
        "type hello and see you" to TypeText("hello and see you"),
        "scroll down" to Scroll(Direction.DOWN),
        "scroll to the top" to Scroll(Direction.TOP),
        "go back" to Press(Key.BACK),
        "take a screenshot" to Press(Key.SCREENSHOT),
        "pause the video" to Media(MediaKey.PAUSE),
        "play" to Media(MediaKey.PLAY),
        "increase the volume" to Volume(1),
        "search biryani in Swiggy" to Search("biryani", "Swiggy"),
        "open YouTube, search for Butta Bomma and play the first video" to Steps(listOf(Search("Butta Bomma", "YouTube"), TapNth(1))),
        "open settings and tap bluetooth" to Steps(listOf(Open("settings"), Tap("bluetooth"))),
    )

    @Test fun sentencesThatOnlyLookLikeSteps() = check(
        "send a message to Ravi saying open the door and call me" to Message("Ravi", "open the door and call me", false),
        "play rock and roll songs" to Play("rock and roll songs", null),
        "search for salt and pepper recipe" to Search("salt and pepper recipe", null),
        "open camera" to Open("camera"),
        "search for new songs in telugu" to Search("new songs in telugu", null),
        "search for ravi in contacts" to Search("ravi", "contacts"),
    )

    @Test fun telugu() = check(
        "Ravi ki call cheyyi" to Call("Ravi"),
        "రవి కి కాల్ చెయ్యి" to Call("రవి"),
        "రవికి ఫోన్ చేయి" to Call("రవి"),
        "YouTube open cheyyi" to Open("YouTube"),
        "యూట్యూబ్ ఓపెన్ చెయ్యి" to Open("యూట్యూబ్"),
        "phonepe scanner open cheyyandi" to Open("phonepe scanner"),
        "Chrome lo cricbuzz open cheyyi" to Open("cricbuzz", "Chrome", true),
        "Ravi ki vastunna ani message pampu" to Message("Ravi", "vastunna", false),
        "రవి కి వస్తున్నా అని మెసేజ్ పంపు" to Message("రవి", "వస్తున్నా", false),
        "Ravi ki WhatsApp lo good morning ani pettu" to Message("Ravi", "good morning", true),
        "YouTube lo Butta Bomma play cheyyi" to Play("Butta Bomma", "YouTube"),
        "YouTube lo biryani vetuku" to Search("biryani", "YouTube"),
        "torch on cheyyi" to Torch(true),
        "torch off cheyyi" to Torch(false),
        "settings open cheyyi" to Open("settings"),
    )
}
