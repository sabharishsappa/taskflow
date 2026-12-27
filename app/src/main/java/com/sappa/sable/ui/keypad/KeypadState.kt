package com.sappa.sable.ui.keypad

import androidx.compose.runtime.Immutable
import com.sappa.sable.apps.SearchText

/** The keys of the keypad phone, and the three words at the bottom of its screen. */
sealed interface Key {
    data class Digit(val char: Char) : Key
    data class HoldDigit(val char: Char) : Key
    data object Up : Key
    data object Down : Key
    data object Left : Key
    data object Right : Key
    data object Ok : Key
    data object Call : Key
    data object End : Key
    data object SoftLeft : Key
    data object SoftMiddle : Key
    data object SoftRight : Key
}

/** What a key press asks for outside the phone's own screen. */
sealed interface Effect {
    data class OpenApp(val index: Int) : Effect
    data class OpenNotice(val index: Int) : Effect
    data class ClearNotice(val index: Int) : Effect
    data class RunMenu(val index: Int) : Effect
    data class Dial(val number: String) : Effect
    data object OpenPhone : Effect
    data object AllowInbox : Effect
    data object Rest : Effect
}

/** How long the lists are, and which app the typed keys spell. */
@Immutable
data class Contents(
    val apps: Int,
    val notices: Int,
    val menu: Int,
    val inboxAllowed: Boolean,
    /** The position of the app that the typed keys spell, or -1. */
    val match: Int = -1,
)

/** What the keypad phone shows. Every key press turns one state into the next, with no other side effects. */
@Immutable
data class KeypadState(val page: Page = Page.HOME, val typed: String = "", val selected: Int = 0) {

    enum class Page { HOME, INBOX, MENU }

    data class Result(val state: KeypadState, val effect: Effect? = null)

    val isTyping: Boolean get() = page == Page.HOME && typed.isNotEmpty()

    /** The highlighted row. A list can get shorter by itself, so the position is checked on every use. */
    fun row(contents: Contents): Int = selected.coerceIn(0, (contents.rows() - 1).coerceAtLeast(0))

    fun press(key: Key, contents: Contents): Result = when (key) {
        is Key.Digit -> digit(key.char, contents)
        is Key.HoldDigit -> hold(key.char, contents)
        Key.Up -> move(-1, contents)
        Key.Down -> move(1, contents)
        Key.Left -> if (isTyping) deleteLast() else show(if (page == Page.HOME) Page.INBOX else Page.HOME)
        Key.Right -> if (page == Page.HOME && !isTyping) show(Page.MENU) else Result(this)
        Key.Ok -> choose(contents)
        Key.Call -> Result(this, if (isTyping) Effect.Dial(typed) else Effect.OpenPhone)
        Key.End -> if (this.isAtRest) Result(this, Effect.Rest) else Result(KeypadState())
        Key.SoftLeft -> if (isTyping) Result(this, Effect.Dial(typed)) else choose(contents)
        Key.SoftMiddle -> middle(contents)
        Key.SoftRight -> if (page == Page.HOME && !isTyping) show(Page.MENU) else Result(KeypadState())
    }

    /** True on the first screen with nothing typed, where there is nothing to go back from. */
    val isAtRest: Boolean get() = page == Page.HOME && typed.isEmpty()

    private fun Contents.rows() = when (page) {
        Page.HOME -> apps
        Page.INBOX -> notices
        Page.MENU -> menu
    }

    private fun show(page: Page) = Result(KeypadState(page))

    private fun digit(char: Char, contents: Contents): Result = when (page) {
        Page.HOME -> Result(copy(typed = (typed + char).take(MAX_TYPED)))
        // On an old phone, a number in the menu opened that line.
        Page.MENU -> {
            val index = char - '1'
            if (index in 0 until contents.menu) Result(copy(selected = index), Effect.RunMenu(index)) else Result(this)
        }
        Page.INBOX -> Result(this)
    }

    private fun hold(char: Char, contents: Contents): Result {
        if (page != Page.HOME) return digit(char, contents)
        val index = char - '1'
        return when {
            char == '0' -> digit('+', contents)
            typed.isEmpty() && index in 0 until contents.apps -> Result(this, Effect.OpenApp(index))
            else -> digit(char, contents)
        }
    }

    private fun move(by: Int, contents: Contents): Result {
        val rows = contents.rows()
        if (rows == 0 || isTyping) return Result(this)
        return Result(copy(selected = (row(contents) + by).mod(rows)))
    }

    private fun choose(contents: Contents): Result {
        val row = row(contents)
        val effect = when {
            isTyping -> if (contents.match >= 0) Effect.OpenApp(contents.match) else Effect.Dial(typed)
            page == Page.INBOX && !contents.inboxAllowed -> Effect.AllowInbox
            contents.rows() == 0 -> null
            page == Page.HOME -> Effect.OpenApp(row)
            page == Page.INBOX -> Effect.OpenNotice(row)
            else -> Effect.RunMenu(row)
        }
        return Result(this, effect)
    }

    private fun middle(contents: Contents): Result = when {
        isTyping -> deleteLast()
        page == Page.HOME -> show(Page.INBOX)
        page == Page.INBOX && contents.notices > 0 -> Result(this, Effect.ClearNotice(row(contents)))
        else -> Result(this)
    }

    private fun deleteLast() = Result(copy(typed = typed.dropLast(1)))

    companion object {
        private const val MAX_TYPED = 24
    }
}

/** Spelling with number keys: 2 6 6 finds "Camera", because c is on 2, a is on 2 and m is on 6. */
object Spelling {
    private val LETTERS = mapOf(
        '2' to "abc", '3' to "def", '4' to "ghi", '5' to "jkl", '6' to "mno", '7' to "pqrs", '8' to "tuv", '9' to "wxyz",
    )
    private val KEYS: Map<Char, Char> = LETTERS.flatMap { (key, letters) -> letters.map { it to key } }.toMap()

    fun lettersOn(key: Char): String = LETTERS[key].orEmpty().uppercase()

    /** The first name with a word that starts with the [typed] keys, or -1. */
    fun match(names: List<String>, typed: String): Int {
        if (typed.isEmpty()) return -1
        return names.indexOfFirst { name ->
            val words = SearchText.normalise(name).split(' ')
            words.indices.any { from ->
                words.drop(from).joinToString("").map { KEYS[it] ?: it }.joinToString("").startsWith(typed)
            }
        }
    }
}
