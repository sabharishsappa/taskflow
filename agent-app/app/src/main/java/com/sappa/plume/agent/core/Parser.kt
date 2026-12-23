package com.sappa.plume.agent.core

import com.sappa.plume.agent.core.Command.*

/**
 * Turns a sentence into a [Command] with fixed rules: English, Telugu script and Telugu typed in
 * Latin letters. No AI model and no network, so the same words always do the same thing.
 *
 * [nameLength] says how many of the given words are a contact's name ("text ravi kumar I am late"),
 * or 0 if they don't start with one.
 */
class Parser(private val nameLength: (List<String>) -> Int = { 1 }) {

    private class Word(val raw: String, val key: String)

    fun parse(sentence: String): Command {
        val words = sentence.trim().split(Regex("\\s+")).flatMap { split(it) }.filter { it.key.isNotEmpty() }
        val w = dropPolite(words)
        if (w.isEmpty()) return Unknown(sentence.trim())
        if (w.size <= 2 && w.joinToString(" ") { it.key } in CANCEL) return Cancel
        return telugu(w) ?: english(w) ?: Unknown(sentence.trim())
    }

    /** "Wi-Fi" stays one word, and so does "cricbuzz.com". */
    private fun split(raw: String): List<Word> {
        val dotted = Regex("^\\W*([\\w-]+(\\.[\\w-]+)+)\\W*$").find(raw)?.groupValues?.get(1)
        if (dotted != null && dotted.substringAfterLast('.').lowercase() in TLDS) return listOf(Word(dotted, dotted.lowercase()))
        return listOf(Word(raw, Text.norm(raw).replace(" ", "")))
    }

    private fun dropPolite(words: List<Word>): List<Word> {
        var w = words
        while (true) {
            val keys = w.map { it.key }
            val n = POLITE.filter { keys.size > it.size && keys.subList(0, it.size) == it }.maxOfOrNull { it.size } ?: break
            w = w.drop(n)
        }
        while (w.size > 1 && w.last().key in setOf("please", "now", "plz")) w = w.dropLast(1)
        return w
    }

    private fun List<Word>.keys() = joinToString(" ") { it.key }
    private fun List<Word>.said() = joinToString(" ") { it.raw }.trim().trim(',', '.', '?', '!', ';', ':', '।').trim()
    /** Message text: keeps the closing question or exclamation mark. */
    private fun List<Word>.body() = joinToString(" ") { it.raw }.trim().trimStart(',', '.', ':', ';').trimEnd(',').trim()

    // ---- English ----

    private fun english(w: List<Word>): Command? {
        val k = w.map { it.key }
        val first = k[0]
        val rest = w.drop(1)

        // The recogniser often hears "WhatsApp Ravi" as "What's up Ravi".
        if (k.size > 2 && k[0] == "whats" && k[1] in setOf("up", "app")) return message(w.drop(2), true)

        when (first) {
            "call", "dial", "phone", "ring", "calls" -> if (rest.isNotEmpty()) return Call(rest.dropWhile { it.key == "to" }.dropLastWhile { it.key == "phone" || it.key == "mobile" }.ifEmpty { rest }.said())
            "make" -> { val i = k.indexOf("call"); if (i in 1..3) w.drop(i + 1).dropWhile { it.key == "to" }.takeIf { it.isNotEmpty() }?.let { return Call(it.said()) } }
            "message", "text", "sms" -> if (rest.isNotEmpty()) return message(rest, false)
            "whatsapp" -> if (rest.isNotEmpty()) return message(rest, true)
            "send", "write" -> sendRule(rest)?.let { return it }
            "tell" -> if (rest.isNotEmpty()) return message(rest, false)
        }
        torch(k)?.let { return it }
        timer(k)?.let { return it }
        alarm(k)?.let { return it }

        if (first in setOf("navigate", "directions", "route")) {
            rest.dropWhile { it.key == "to" }.takeIf { it.isNotEmpty() }?.let { return Navigate(it.said()) }
        }
        if (k.size > 2 && first == "take" && k[1] == "me" ) {
            w.drop(2).dropWhile { it.key == "to" }.takeIf { it.isNotEmpty() }?.let { return Navigate(it.said()) }
        }
        // "Play" at the start of a sentence is sometimes heard as "place".
        if ((first == "play" || first == "place") && rest.isNotEmpty()) {
            if (rest.keys().let { it == "store" || it == "store app" }) return Open("Play Store")
            val (q, app) = tail(rest)
            return Play(q.said(), app)
        }
        if (first in setOf("search", "google", "find") && rest.isNotEmpty()) searchRule(first, rest)?.let { return it }

        val opener = when {
            first in setOf("open", "launch", "start", "show", "opened", "opens") -> 1
            k.size > 2 && first == "go" && k[1] == "to" -> 2
            first == "goto" -> 1
            k.size > 2 && first == "switch" && k[1] == "to" -> 2
            else -> 0
        }
        if (opener > 0 && w.size > opener) return openRule(w.drop(opener))
        // "wifi settings", "cricbuzz.com": clear enough without a verb.
        if (k.last() == "settings" && k.size <= 4) return Open(w.said())
        if (k.size == 1 && '.' in first) return Open(first, website = true)
        return null
    }

    private fun sendRule(rest: List<Word>): Command? {
        val r = rest.dropWhile { it.key in setOf("a", "an", "the") }
        if (r.isEmpty()) return null
        val whatsapp = r.any { it.key == "whatsapp" }
        val kindAt = r.indexOfFirst { it.key in MESSAGE_WORDS }
        val toAt = r.indexOfFirst { it.key == "to" }
        return when {
            // "send (a) (whatsapp) message to ravi saying hi"
            kindAt in 0..1 -> {
                var after = r.drop(kindAt + 1)
                while (after.isNotEmpty() && after[0].key in MESSAGE_WORDS) after = after.drop(1)
                after = after.dropWhile { it.key == "to" }
                // "... to ravi on whatsapp saying hi"
                val on = after.indexOfFirst { it.key in setOf("on", "in", "via", "through", "using") }
                if (on >= 1 && after.getOrNull(on + 1)?.key == "whatsapp") after = after.take(on) + after.drop(on + 2)
                if (after.isEmpty()) null else message(after, whatsapp)
            }
            // "send ravi a message saying hi"
            kindAt > 1 && (toAt == -1 || toAt > kindAt) -> {
                val who = r.take(kindAt).filter { it.key !in setOf("a", "an", "whatsapp") }
                if (who.isEmpty()) null else Message(who.said(), textAfterJoiner(r.drop(kindAt + 1)), whatsapp)
            }
            // "send hi to ravi on whatsapp"
            toAt >= 1 -> {
                val lastTo = r.indexOfLast { it.key == "to" }
                var who = r.drop(lastTo + 1)
                val on = who.indexOfFirst { it.key in setOf("on", "in", "via") }
                if (on >= 1) who = who.take(on)
                if (who.isEmpty()) null else Message(who.said(), r.take(lastTo).body(), whatsapp)
            }
            else -> null
        }
    }

    private fun textAfterJoiner(w: List<Word>): String? = w.dropWhile { it.key in JOINERS }.takeIf { it.isNotEmpty() }?.body()

    /** "[to] ravi [saying] hi": who, then what. */
    private fun message(words: List<Word>, whatsapp: Boolean): Command {
        val w = words.dropWhile { it.key == "to" }.ifEmpty { words }
        val j = w.indexOfFirst { it.key in JOINERS }
        if (j in 1..4) return Message(w.take(j).said(), textAfterJoiner(w.drop(j)), whatsapp)
        val n = nameLength(w.map { it.key }).coerceIn(1, w.size)
        return Message(w.take(n).said(), w.drop(n).takeIf { it.isNotEmpty() }?.body(), whatsapp)
    }

    /** Splits "arijit singh songs on spotify" into the words and the app. */
    private fun tail(w: List<Word>): Pair<List<Word>, String?> {
        val i = w.indexOfLast { it.key in setOf("on", "in", "from", "using") }
        if (i >= 1 && i < w.size - 1 && w.size - i <= 4) {
            val app = w.drop(i + 1).dropLastWhile { it.key == "app" }
            if (app.keys() in SEARCHABLE_APPS || app.any { it.key == "music" }) return w.take(i) to app.said()
        }
        return w to null
    }

    private fun searchRule(first: String, rest: List<Word>): Command? {
        // "search youtube for cooking videos"
        val f = rest.indexOfFirst { it.key == "for" }
        if (f in 1..3 && rest.size > f + 1 && rest.take(f).keys() in SEARCHABLE_APPS) {
            return Search(rest.drop(f + 1).said(), rest.take(f).said().takeUnless { it.equals("google", true) || it.equals("web", true) })
        }
        // "search in youtube for x", "search on amazon x"
        if (rest[0].key in setOf("in", "on") && rest.size > 2) {
            for (n in 2 downTo 1) if (rest.size > n + 1 && rest.drop(1).take(n).keys() in SEARCHABLE_APPS) {
                val q = rest.drop(1 + n).dropWhile { it.key == "for" }
                if (q.isNotEmpty()) return Search(q.said(), rest.drop(1).take(n).said())
            }
        }
        val body = rest.dropWhile { it.key == "for" }
        if (body.isEmpty()) return null
        if (first == "google" && body.size <= 2 && body[0].key in setOf("ai", "maps", "pay", "photos", "drive", "lens", "chrome", "meet", "news")) return Open("Google " + body.said())
        val (q, app) = tail(body)
        return Search(q.said(), app.takeUnless { it.equals("google", true) || it.equals("web", true) })
    }

    private fun openRule(words: List<Word>): Command {
        var w = words.dropWhile { it.key in setOf("the", "my", "up") }.ifEmpty { words }
        // "open youtube and search for x"
        val and = w.indexOfFirst { it.key == "and" }
        if (and in 1..3 && w.size > and + 2 && w[and + 1].key in setOf("search", "play", "find")) {
            val q = w.drop(and + 2).dropWhile { it.key == "for" }
            if (q.isNotEmpty()) {
                val app = w.take(and).said()
                return if (w[and + 1].key == "play") Play(q.said(), app) else Search(q.said(), app)
            }
        }
        var browser: String? = null
        var website = false
        val i = w.indexOfLast { it.key in setOf("in", "on", "with", "using") }
        if (i >= 1 && i < w.size - 1) {
            val after = w.drop(i + 1).dropLastWhile { it.key in setOf("app", "browser") }.ifEmpty { w.drop(i + 1) }
            val name = after.keys()
            if (name in BROWSERS || name == "browser") {
                browser = after.said().takeUnless { name == "browser" }
                website = true
                w = w.take(i)
            } else if (w.size - i <= 4) {
                // "open scanner in phonepe" is "phonepe scanner"
                w = after + w.take(i)
            }
        }
        w = joinDots(w)
        if (w.size > 1 && w.last().key in setOf("website", "site", "webpage", "page") && w.none { it.key == "settings" }) {
            website = true
            w = w.dropLast(1)
        } else if (w.size > 1 && w.last().key in setOf("app", "application")) w = w.dropLast(1)
        if (w.size == 1 && '.' in w[0].key) website = true
        return Open(w.said(), browser, website)
    }

    /** "cricbuzz dot com" to "cricbuzz.com". */
    private fun joinDots(w: List<Word>): List<Word> {
        val d = w.indexOfFirst { it.key == "dot" }
        if (d < 1 || d >= w.size - 1) return w
        val host = StringBuilder(w.take(d).joinToString("") { it.key })
        var i = d
        while (i < w.size - 1 && w[i].key == "dot") { host.append('.').append(w[i + 1].key); i += 2 }
        return listOf(Word(host.toString(), host.toString())) + w.drop(i)
    }

    private fun torch(k: List<String>): Command? {
        val s = k.joinToString(" ")
        if (TORCH.none { it in s } || k.size > 6) return null
        return when {
            "off" in k || "apu" in k -> Torch(false)
            "on" in k || k.size <= 3 -> Torch(true)
            else -> null
        }
    }

    private fun timer(k: List<String>): Command? {
        if ("timer" !in k) return null
        var total = 0
        for (i in k.indices) {
            val unit = when (k[i]) { "second", "seconds", "sec" -> 1; "minute", "minutes", "min", "mins" -> 60; "hour", "hours" -> 3600; else -> continue }
            val n = if (i >= 2 && k[i - 1] in setOf("a", "an") && k[i - 2] == "half") -1 else numberBefore(k, i)
            total += if (n == -1) unit / 2 else (n ?: 0) * unit
        }
        return if (total > 0) Timer(total) else null
    }

    private fun alarm(k: List<String>): Command? {
        if ("alarm" !in k) return null
        val words = k.filter { it !in setOf("oclock", "set", "an", "a", "alarm", "for", "at", "me", "up", "wake", "the", "in", "morning", "evening", "night", "tomorrow") }
        val pm = k.any { it in setOf("pm", "evening", "night", "afternoon") }
        val am = k.any { it in setOf("am", "morning") }
        val digits = words.filter { it !in setOf("am", "pm", "afternoon") }
        var hour: Int; var minute = 0
        val compact = digits.firstOrNull()?.let { Regex("^(\\d{1,2})(\\d{2})?(am|pm)?$").find(it) }
        if (compact != null) {
            hour = compact.groupValues[1].toInt()
            minute = compact.groupValues[2].toIntOrNull() ?: digits.getOrNull(1)?.toIntOrNull() ?: 0
            if (compact.groupValues[3] == "pm") return time(hour, minute, true, false)
            if (compact.groupValues[3] == "am") return time(hour, minute, false, true)
        } else {
            hour = digits.firstOrNull()?.let { NUMBERS[it] } ?: return null
            minute = number(digits.drop(1)) ?: 0
        }
        return time(hour, minute, pm, am)
    }

    private fun time(hour: Int, minute: Int, pm: Boolean, am: Boolean): Command? {
        val h = when { pm && hour < 12 -> hour + 12; am && hour == 12 -> 0; else -> hour }
        return if (h in 0..23 && minute in 0..59) Alarm(h, minute) else null
    }

    private fun numberBefore(k: List<String>, i: Int): Int? {
        if (i >= 1 && k[i - 1] in setOf("a", "an")) return 1
        if (i >= 2) number(k.subList(i - 2, i))?.takeIf { it > 20 }?.let { return it }
        return if (i >= 1) number(k.subList(i - 1, i)) else null
    }

    private fun number(words: List<String>): Int? {
        if (words.isEmpty()) return null
        var sum = 0
        for (x in words) sum += x.toIntOrNull() ?: NUMBERS[x] ?: return null
        return sum
    }

    // ---- Telugu: the verb comes last ("ravi ki call cheyyi") ----

    private fun telugu(w: List<Word>): Command? {
        val verb = w.last().key
        if (verb !in TE_VERBS) return null
        // "call cheyyi", "open cheyyandi", "message pampu": the doing word sits just before the verb.
        val doing = if (w.size >= 2) kind(w[w.size - 2].key) else null
        val head = if (doing != null) w.dropLast(2) else w.dropLast(1)
        val open = verb in TE_OPEN
        val search = verb in TE_SEARCH
        val sendVerb = verb in TE_SEND
        val ki = head.indexOfFirst { it.key in setOf("ki", "ku") }
        val suffixed = head.indexOfFirst { it.key.length > 3 && (it.key.endsWith("ki") || it.key.endsWith("ku")) }

        fun whoAndRest(): Pair<List<Word>, List<Word>>? = when {
            ki >= 1 -> head.take(ki) to head.drop(ki + 1)
            suffixed >= 0 -> {
                val s = head[suffixed]
                // "Raviki": drop the case ending, in either script.
                val bare = if (s.raw.endsWith("కి") || s.raw.endsWith("కు")) s.raw.dropLast(2) else s.raw.trimEnd('.', ',').dropLast(2)
                (head.take(suffixed) + Word(bare, Text.norm(bare))) to head.drop(suffixed + 1)
            }
            else -> null
        }

        if (doing == "call") return (whoAndRest()?.first ?: head).takeIf { it.isNotEmpty() }?.let { Call(it.said()) }
        if (doing == "message" || doing == "whatsapp" || (sendVerb && whoAndRest() != null)) {
            val (who, rest) = whoAndRest() ?: return null
            val whatsapp = doing == "whatsapp" || rest.any { kind(it.key) == "whatsapp" }
            // "ravi ki [whatsapp lo] vastunna ani message pampu"
            val said = rest.filterNot { kind(it.key) in setOf("whatsapp", "message") || it.key == "lo" }
            val text = said.dropLastWhile { it.key == "ani" }
            return if (who.isEmpty()) null else Message(who.said(), text.takeIf { it.isNotEmpty() }?.body(), whatsapp)
        }
        val torchWord = TORCH.any { it in head.keys() }
        if (torchWord) return Torch(!(w.keys().contains(" off ") || verb in setOf("apu", "aapu", "apeyyi")))

        val lo = head.indexOfFirst { it.key in setOf("lo", "loo") }
        if (search || doing == "search" || doing == "play" || (sendVerb && lo >= 1)) {
            val app = if (lo >= 1) head.take(lo).said() else null
            val q = (if (lo >= 1) head.drop(lo + 1) else head).filter { it.key != "gurinchi" }
            if (q.isEmpty()) return null
            return if (doing == "play" || (sendVerb && doing == null)) Play(q.said(), app) else Search(q.said(), app)
        }
        if (open || doing == "open") {
            if (head.isEmpty()) return null
            // "chrome lo cricbuzz open cheyyi"
            if (lo >= 1 && head.size > lo + 1) return openRule(head.drop(lo + 1) + Word("in", "in") + head.take(lo))
            return openRule(head)
        }
        return null
    }

    private fun kind(key: String): String? = when (key) {
        "call", "kal", "kol", "phone", "fon", "phon", "ring" -> "call"
        "message", "mesej", "mesage", "msg", "sms", "text", "messej" -> "message"
        "whatsapp", "vatsap", "vatsapp", "watsap", "watsapp" -> "whatsapp"
        "open", "opan", "opun", "start", "launch" -> "open"
        "search", "serch", "sarch" -> "search"
        "play", "ple" -> "play"
        "on", "an", "off", "af" -> "switch"
        else -> null
    }

    companion object {
        /**
         * How many of the first words are a name, going by [score] (0 to 1). When "Ravi" and
         * "Ravi Kumar" fit equally well, the longer one is meant.
         */
        fun nameLength(words: List<String>, sure: Double, score: (String) -> Double): Int =
            (1..minOf(3, words.size)).map { n -> n to score(words.take(n).joinToString(" ")) }
                .maxWithOrNull(compareBy<Pair<Int, Double>> { it.second }.thenBy { it.first })?.takeIf { it.second >= sure }?.first ?: 0

        val CANCEL = setOf("cancel", "stop", "never mind", "nevermind", "exit", "close", "no", "vaddu", "vadhu", "odhu", "leave it", "cancel it")
        private val POLITE = listOf("please", "hey plume", "ok plume", "okay plume", "hello plume", "can you", "could you", "can you please", "could you please",
            "will you", "i want to", "i want you to", "i need to", "just", "so", "um", "uh", "hey", "ok", "okay", "and", "kindly", "konchem", "koncham")
            .map { it.split(' ') }
        private val MESSAGE_WORDS = setOf("message", "text", "sms", "whatsapp", "msg", "messages")
        private val JOINERS = setOf("saying", "that", "says", "telling", "say", "stating")
        val BROWSERS = setOf("chrome", "google chrome", "firefox", "brave", "edge", "microsoft edge", "opera", "samsung internet", "duckduckgo", "krome", "krom")
        val SEARCHABLE_APPS = setOf("youtube", "you tube", "yt", "google", "web", "the web", "internet", "spotify", "youtube music", "yt music", "amazon music", "jiosaavn",
            "jio saavn", "saavn", "gaana", "wynk", "apple music", "amazon", "flipkart", "play store", "google play", "playstore", "maps", "google maps", "chrome", "netflix", "hotstar")
        private val TLDS = setOf("com", "in", "org", "net", "co", "io", "ai", "gov", "tv", "app", "dev", "info", "edu", "me")
        private val TORCH = listOf("torch", "flashlight", "flash light", "tarch")
        private val TE_OPEN = setOf("teruvu", "teravandi", "teru", "terichi", "tiyyi", "teyi", "teyyi", "chupinchu", "chupinchandi", "chupi")
        private val TE_SEARCH = setOf("vetuku", "vethuku", "vetukandi", "vetiki")
        private val TE_SEND = setOf("pampu", "pampinchu", "pampandi", "pampinchandi", "pettu", "pettandi", "pampi")
        private val TE_VERBS = setOf("chey", "cheyi", "cheyyi", "cheyyandi", "cheyandi", "cheyyara", "cheyara", "cheyyava", "chei", "cheyavaa", "cheyyu", "cheyu",
            "cheyyali", "apu", "aapu", "apeyyi") + TE_OPEN + TE_SEARCH + TE_SEND
        private val NUMBERS: Map<String, Int> = buildMap {
            listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen",
                "fifteen", "sixteen", "seventeen", "eighteen", "nineteen").forEachIndexed { i, s -> put(s, i) }
            listOf("twenty", "thirty", "forty", "fifty", "sixty").forEachIndexed { i, s -> put(s, 20 + i * 10) }
        }
    }
}
