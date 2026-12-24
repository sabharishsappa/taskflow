package com.sappa.plume.agent.core

/**
 * Tells commands from talk while the microphone stays on. Other people, a video or a song are heard too,
 * so only what is clearly a command counts, and less counts while something is playing.
 */
object LiveFilter {
    /** Ends live listening. */
    val END = setOf("stop listening", "stop listening now", "that is all", "that's all", "thats all", "i am done", "i'm done", "im done", "bye plume", "goodbye plume", "turn off the mic", "turn off mic")
        .map { Text.norm(it) }.toSet()
    val YES = setOf("yes", "yeah", "yep", "ok", "okay", "confirm", "sure", "go ahead", "do it", "yes please", "avunu", "sare", "haan")

    fun accepts(c: Command, sentence: String, playing: Boolean, resolve: (Command.Open) -> Target): Boolean {
        val words = Text.norm(sentence).split(' ').size
        // Messages may be long. Nothing else a person asks for is.
        if (c !is Command.Message && words > 16) return false
        return when (c) {
            is Command.Unknown, is Command.Cancel -> false
            is Command.Open -> when (resolve(c)) {
                // Perhaps a button on the screen, but not a whole sentence that happens to start with "open".
                is Target.NotFound, is Target.Choose -> !playing && Text.norm(c.target).split(' ').size <= 4
                is Target.WebSearch -> c.website && !playing
                else -> true
            }
            is Command.Call, is Command.Message, is Command.TypeText -> !playing || words <= 8
            is Command.Tap -> Text.norm(c.label).split(' ').size <= if (playing) 3 else 6
            else -> true
        }
    }
}
