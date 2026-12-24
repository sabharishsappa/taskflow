package com.sappa.plume.agent.core

/**
 * Chooses between what two recognisers made of the same sentence. The one that is better with accents comes
 * first and wins when both make sense; the other one knows the names on this phone.
 */
class Hearing(
    private val parse: (String) -> Command,
    /** 0 to 1: how well a spoken name fits a contact. */
    private val person: (String) -> Double,
    private val resolve: (Command.Open) -> Target,
) {
    fun best(texts: List<String>): String {
        val all = texts.filter { it.isNotBlank() }.distinct()
        if (all.isEmpty()) return ""
        // A mended sentence counts only when it names somebody or something this phone knows.
        val scored = all.map { it to score(it) } + all.flatMap { mended(it) }.map { it to score(it) - 0.1 }.filter { it.second > 1.0 }
        val (text, top) = scored.maxByOrNull { it.second }!!
        if (top <= 0.0) return all.first()
        // The words of a message from the better recogniser, the name from whichever got it right.
        val name = (parse(text) as? Command.Message)?.who
        val main = parse(all.first()) as? Command.Message
        if (name != null && main?.text != null && main.who != name && all.first().contains(main.who)) return all.first().replaceFirst(main.who, name)
        return text
    }

    private fun score(s: String): Double = one(parse(s))

    private fun one(c: Command): Double = when (c) {
        is Command.Unknown -> 0.0
        is Command.Call -> named(c.who)
        is Command.Message -> named(c.who)
        is Command.Open -> when (resolve(c)) {
            is Target.NotFound, is Target.WebSearch -> 0.4
            is Target.Choose -> 0.6
            is Target.AppOnly -> 1.4
            else -> 1.7
        }
        is Command.Search, is Command.Play, is Command.TypeText, is Command.Tap, is Command.Navigate -> 1.0
        is Command.Steps -> c.steps.minOf { one(it) }
        else -> 1.7
    }

    private fun named(who: String): Double {
        if (who.none { it.isLetter() } && who.count { it.isDigit() } >= 3) return 1.7
        val p = person(who)
        // Someone else's name isn't a reason to drop the sentence, only to prefer the other hearing of it.
        return if (p >= 0.74) 0.8 + p else 0.3 + p / 2
    }

    /** The usual slips with the first word: "Gaul Ravi", "place Butta Bomma", "what's up Suresh". */
    private fun mended(s: String): List<String> {
        val words = s.trim().split(Regex("\\s+"))
        if (words.size < 2) return emptyList()
        val first = Text.norm(words[0])
        val rest = words.drop(1).joinToString(" ")
        return buildList {
            if (first in CALL) add("Call $rest")
            if (first in OPEN) add("Open $rest")
            if (words.size > 2 && Text.norm(words[0] + " " + words[1]) == "whats up") add("WhatsApp " + words.drop(2).joinToString(" "))
        }
    }

    companion object {
        private val CALL = setOf("gall", "gaul", "gol", "goal", "col", "cole", "coal", "carl", "kal", "cal", "called", "calls", "caller", "cold", "con", "corn", "go")
        private val OPEN = setOf("opened", "upon", "often", "hopen", "opens", "oban", "opening")
        /** Short commands that both recognisers get right, so the slower one needn't be asked. */
        fun plain(s: String): Boolean = when (Parser().parse(s)) {
            is Command.Scroll, is Command.Press, is Command.Media, is Command.Volume, is Command.Cancel -> true
            else -> Text.norm(s) in LiveFilter.END
        }
    }
}
