package com.sappa.plume.agent.core

/** What the user asked for, before it is matched to a contact, an app or a page on this phone. */
sealed interface Command {
    data class Call(val who: String) : Command
    /** [text] is null when no message was said, so the app asks for it. */
    data class Message(val who: String, val text: String?, val whatsapp: Boolean) : Command
    data class Play(val query: String, val app: String?) : Command
    /** [app] null means a web search. */
    data class Search(val query: String, val app: String?) : Command
    /** [website] is true when a website was asked for, or a browser was named. */
    data class Open(val target: String, val browser: String? = null, val website: Boolean = false) : Command
    data class Navigate(val place: String) : Command
    data class Timer(val seconds: Int) : Command
    data class Alarm(val hour: Int, val minute: Int) : Command
    data class Torch(val on: Boolean) : Command
    /** Things done inside the app on screen. */
    data class Tap(val label: String) : Command
    /** [n] counts from 1; -1 is the last one on screen. */
    data class TapNth(val n: Int) : Command
    data class TypeText(val text: String) : Command
    data class Scroll(val to: Direction) : Command
    data class Press(val key: Key) : Command
    data class Media(val key: MediaKey) : Command
    /** [by] is +1, -1, or 0 for mute. */
    data class Volume(val by: Int) : Command
    /** Several of the above, in order. */
    data class Steps(val steps: List<Command>) : Command
    data object Cancel : Command
    data class Unknown(val text: String) : Command
}

enum class Direction { DOWN, UP, LEFT, RIGHT, TOP, BOTTOM }
enum class Key { BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCREENSHOT, LOCK }
enum class MediaKey { PLAY, PAUSE, NEXT, PREVIOUS }
