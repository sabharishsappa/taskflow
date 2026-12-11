package com.sappa.plume.ime

enum class KeyType { CHAR, SHIFT, DELETE, ENTER, SPACE, TO_SYMBOLS, TO_ALPHA, TO_MORE, EMOJI, TEXT, LANG }

/**
 * One key. [text] is what gets typed (for CHAR/TEXT keys); [popup] holds long-press alternatives,
 * [hint] the small label in the corner (also the first long-press option).
 */
data class Key(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val width: Float = 1f,
    val popup: List<String> = emptyList(),
    val hint: String? = null,
    val text: String = label,
) {
    val isFunctional get() = type != KeyType.CHAR && type != KeyType.SPACE && type != KeyType.TEXT
}

class KeyRow(val keys: List<Key>, val sidePad: Float = 0f)

class Layout(val rows: List<KeyRow>, val kind: Kind) {
    enum class Kind { ALPHA, SYMBOLS, MORE_SYMBOLS, NUMPAD, PHONE }
}

/** Which bottom-row variant to show, decided from the text field's input type. */
enum class FieldKind { TEXT, EMAIL, URL }

object Layouts {
    private val accents = mapOf(
        "a" to listOf("à", "á", "â", "ä", "æ", "ã", "å", "ā"),
        "c" to listOf("ç", "ć", "č"),
        "e" to listOf("è", "é", "ê", "ë", "ē", "ė", "ę"),
        "i" to listOf("ì", "í", "î", "ï", "ī", "į"),
        "n" to listOf("ñ", "ń"),
        "o" to listOf("ò", "ó", "ô", "ö", "õ", "œ", "ø", "ō"),
        "s" to listOf("ß", "ś", "š"),
        "u" to listOf("ù", "ú", "û", "ü", "ū"),
        "y" to listOf("ÿ"),
        "z" to listOf("ž", "ź", "ż"),
        "l" to listOf("ł"),
        "d" to listOf("ð"),
        "g" to listOf("ğ"),
        "t" to listOf("þ"),
    )
    private val digitHints = "1234567890"
    private val row2Hints = listOf("@", "#", "$", "%", "&", "-", "+", "(", ")")
    private val row3Hints = listOf("*", "\"", "'", ":", ";", "!", "?")

    private fun letter(c: String, hint: String?): Key {
        val alts = accents[c].orEmpty()
        return Key(c, popup = alts, hint = hint)
    }

    fun alpha(numberRow: Boolean, symbolHints: Boolean, emojiKey: Boolean, field: FieldKind, langKey: Boolean = false): Layout {
        val rows = mutableListOf<KeyRow>()
        if (numberRow) {
            rows += KeyRow(digitHints.map { d ->
                val alts = when (d) {
                    '1' -> listOf("¹", "½", "⅓", "¼"); '2' -> listOf("²", "⅔"); '3' -> listOf("³", "¾")
                    '0' -> listOf("ⁿ", "∅"); else -> emptyList()
                }
                Key(d.toString(), popup = alts)
            })
        }
        rows += KeyRow("qwertyuiop".mapIndexed { i, c ->
            letter(c.toString(), if (numberRow) null else digitHints[i].toString())
        })
        rows += KeyRow("asdfghjkl".mapIndexed { i, c ->
            letter(c.toString(), if (symbolHints) row2Hints[i] else null)
        }, sidePad = 0.5f)
        rows += KeyRow(
            listOf(Key("shift", KeyType.SHIFT, 1.5f)) +
                "zxcvbnm".mapIndexed { i, c -> letter(c.toString(), if (symbolHints) row3Hints[i] else null) } +
                listOf(Key("del", KeyType.DELETE, 1.5f))
        )
        rows += bottomRow("?123", KeyType.TO_SYMBOLS, emojiKey, field, langKey)
        return Layout(rows, Layout.Kind.ALPHA)
    }

    private fun bottomRow(switchLabel: String, switchType: KeyType, emojiKey: Boolean, field: FieldKind, langKey: Boolean = false): KeyRow {
        val comma = when (field) {
            FieldKind.EMAIL -> Key("@", popup = listOf(",", "_", "-"))
            FieldKind.URL -> Key("/", popup = listOf(",", ":", "_", "-"))
            FieldKind.TEXT -> Key(",", popup = listOf(";", ":", "'", "\"", "-", "_"))
        }
        val period = when (field) {
            FieldKind.TEXT -> Key(".", popup = listOf("?", "!", ",", "…", "#", "%", "&", "-"))
            else -> Key(".", popup = listOf(".com", ".in", ".org", ".net", ".co", "?", "!"))
        }
        val keys = mutableListOf(Key(switchLabel, switchType, 1.5f), comma)
        // Language switch (only when more than one typing language is turned on).
        if (langKey) keys += Key("lang", KeyType.LANG)
        if (emojiKey) keys += Key("emoji", KeyType.EMOJI)
        keys += Key("space", KeyType.SPACE, 5f - (if (emojiKey) 1f else 0f) - (if (langKey) 1f else 0f), text = " ")
        keys += period
        keys += Key("enter", KeyType.ENTER, 1.5f)
        return KeyRow(keys)
    }

    fun symbols(emojiKey: Boolean, field: FieldKind): Layout = Layout(listOf(
        KeyRow("1234567890".map { d ->
            val alts = when (d) {
                '1' -> listOf("¹", "½", "⅓", "¼", "⅛"); '2' -> listOf("²", "⅔"); '3' -> listOf("³", "¾", "⅜")
                '4' -> listOf("⁴"); '5' -> listOf("⅝"); '7' -> listOf("⅞"); '0' -> listOf("ⁿ", "∅")
                else -> emptyList()
            }
            Key(d.toString(), popup = alts)
        }),
        KeyRow(listOf(
            Key("@"), Key("#", popup = listOf("№")), Key("₹", popup = listOf("$", "€", "£", "¥", "¢", "₩")),
            Key("_"), Key("&"), Key("-", popup = listOf("–", "—", "·")), Key("+", popup = listOf("±")),
            Key("(", popup = listOf("<", "{", "[")), Key(")", popup = listOf(">", "}", "]")), Key("/"),
        )),
        KeyRow(listOf(
            Key("=\\<", KeyType.TO_MORE, 1.5f),
            Key("*", popup = listOf("†", "‡", "★")), Key("\"", popup = listOf("“", "”", "„", "«", "»")),
            Key("'", popup = listOf("‘", "’", "‚", "‹", "›")), Key(":"), Key(";"),
            Key("!", popup = listOf("¡")), Key("?", popup = listOf("¿", "‽")),
            Key("del", KeyType.DELETE, 1.5f),
        )),
        bottomRow("ABC", KeyType.TO_ALPHA, emojiKey, field),
    ), Layout.Kind.SYMBOLS)

    fun moreSymbols(emojiKey: Boolean, field: FieldKind): Layout = Layout(listOf(
        KeyRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆").map { Key(it) }),
        KeyRow(listOf(
            Key("£"), Key("€"), Key("$", popup = listOf("¢")), Key("¥"), Key("^", popup = listOf("↑", "↓", "←", "→")),
            Key("°", popup = listOf("′", "″")), Key("=", popup = listOf("≠", "≈", "∞")), Key("{"), Key("}"), Key("\\"),
        )),
        KeyRow(listOf(
            Key("?123", KeyType.TO_SYMBOLS, 1.5f),
            Key("%", popup = listOf("‰")), Key("©"), Key("®", popup = listOf("™")), Key("✓"),
            Key("["), Key("]"), Key("<", popup = listOf("≤", "«")),
            Key("del", KeyType.DELETE, 1.5f),
        )),
        bottomRow("ABC", KeyType.TO_ALPHA, emojiKey, field),
    ), Layout.Kind.MORE_SYMBOLS)

    fun numpad(phone: Boolean): Layout {
        val w = 2.5f
        val fourth = if (phone) Key("+", width = w, popup = listOf("*", "#", "(", ")", "/", "N", ";"))
        else Key("-", width = w, popup = listOf("+", "/", "*", "%"))
        return Layout(listOf(
            KeyRow(listOf(Key("1", width = w), Key("2", width = w), Key("3", width = w), fourth)),
            KeyRow(listOf(Key("4", width = w), Key("5", width = w), Key("6", width = w),
                Key("space", KeyType.SPACE, w, text = " "))),
            KeyRow(listOf(Key("7", width = w), Key("8", width = w), Key("9", width = w),
                Key("del", KeyType.DELETE, w))),
            KeyRow(listOf(
                if (phone) Key("*#", KeyType.TEXT, w, popup = listOf("*", "#", "(", ")", "-"), text = "*")
                else Key(",", width = w),
                Key("0", width = w, popup = if (phone) listOf("+") else emptyList()),
                Key(".", width = w),
                Key("enter", KeyType.ENTER, w),
            )),
        ), if (phone) Layout.Kind.PHONE else Layout.Kind.NUMPAD)
    }
}
