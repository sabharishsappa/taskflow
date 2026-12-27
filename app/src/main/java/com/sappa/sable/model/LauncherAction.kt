package com.sappa.sable.model

/** Something a gesture, a button or a home screen shortcut can do. */
sealed interface LauncherAction {
    val id: String

    enum class System(override val id: String) : LauncherAction {
        NONE("none"),
        DRAWER("drawer"),
        SEARCH("search"),
        NOTIFICATIONS("notifications"),
        QUICK_SETTINGS("quick_settings"),
        REST("rest"),
        PHONE("phone"),
        CAMERA("camera"),
        CLOCK("clock"),
        CALENDAR("calendar"),
        TORCH("torch"),
        PHONE_SETTINGS("phone_settings"),
        LAUNCHER_SETTINGS("launcher_settings"),
    }

    data class OpenApp(val key: AppKey) : LauncherAction {
        override val id: String get() = PREFIX + key
    }

    companion object {
        private const val PREFIX = "app:"

        fun parse(id: String): LauncherAction? =
            if (id.startsWith(PREFIX)) {
                AppKey.parse(id.removePrefix(PREFIX))?.let(::OpenApp)
            } else {
                System.entries.firstOrNull { it.id == id }
            }
    }
}
