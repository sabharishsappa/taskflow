package com.sappa.plume.voice

/** Turns raw recognizer output into text ready to insert (spoken punctuation, spacing, capitals). */
object VoiceText {
    private val commands = listOf(
        "new paragraph" to "\n\n", "next paragraph" to "\n\n", "new line" to "\n", "next line" to "\n",
        "full stop" to ".", "period" to ".", "comma" to ",", "question mark" to "?",
        "exclamation mark" to "!", "exclamation point" to "!", "semicolon" to ";", "colon" to ":",
        "open bracket" to "(", "close bracket" to ")", "open parenthesis" to "(", "close parenthesis" to ")",
        "hyphen" to "-", "dash" to " – ", "ellipsis" to "…", "smiley face" to "🙂", "sad face" to "🙁",
        "heart emoji" to "❤️", "thumbs up emoji" to "👍",
    )

    fun process(raw: String, before: CharSequence?, spokenPunctuation: Boolean, autoFormat: Boolean, autoPunctuation: Boolean = true): String {
        var t = raw.trim()
        // Auto punctuation off: drop the marks the speech model adds itself (spoken commands still work).
        if (!autoPunctuation) t = t.replace(Regex("[.,?!;:]+(?=\\s|$)"), "").trim()
        if (t.isEmpty()) return ""
        if (spokenPunctuation) {
            for ((spoken, mark) in commands) {
                t = t.replace(Regex("(?i)\\s*\\b" + Regex.escape(spoken) + "\\b"), mark)
            }
            // Tidy spaces around inserted punctuation.
            t = t.replace(Regex(" +([.,?!;:)])"), "$1")
                .replace(Regex("([.,?!;:])(?=[A-Za-z])"), "$1 ")
                .replace(Regex("\\( +"), "(")
                .replace(Regex(" *\n *"), "\n")
        }
        if (!autoFormat) return t
        // Capitalise after sentence ends inside the dictated text.
        t = Regex("([.?!]\\s+|\n)([a-z])").replace(t) { it.groupValues[1] + it.groupValues[2].uppercase() }
        val prev = before?.toString().orEmpty()
        val trimmedPrev = prev.trimEnd(' ')
        val startOfSentence = trimmedPrev.isEmpty() || trimmedPrev.last() in ".?!\n"
        if (startOfSentence) t = t.replaceFirstChar { it.uppercase() }
        val needsSpace = prev.isNotEmpty() && !prev.last().isWhitespace() && t.first() !in ".,?!;:)\n"
        return (if (needsSpace) " " else "") + t
    }

    /**
     * Fits a finished phrase (already formatted as if it started a sentence) after the text [before]
     * the cursor: adds a space when needed and, in the middle of a sentence, undoes a capital letter
     * that only came from auto-formatting ([wasLower] = the speech model gave a small letter).
     */
    fun fit(text: String, before: CharSequence?, wasLower: Boolean, autoFormat: Boolean): String {
        var t = text.trim()
        if (t.isEmpty()) return ""
        val prev = before?.toString().orEmpty()
        val trimmedPrev = prev.trimEnd(' ')
        val startOfSentence = trimmedPrev.isEmpty() || trimmedPrev.last() in ".?!\n"
        if (autoFormat && !startOfSentence && wasLower && t.length > 1 && t[0].isUpperCase() && !t[1].isUpperCase() &&
            !t.startsWith("I ") && !t.startsWith("I'")) {
            t = t.replaceFirstChar { it.lowercase() }
        }
        val needsSpace = prev.isNotEmpty() && !prev.last().isWhitespace() && t.first() !in ".,?!;:)\n"
        return (if (needsSpace) " " else "") + t
    }
}
