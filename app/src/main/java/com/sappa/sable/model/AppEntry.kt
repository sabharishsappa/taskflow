package com.sappa.sable.model

import androidx.compose.runtime.Immutable
import com.sappa.sable.apps.SearchText

/** An installed app as the launcher shows it. */
@Immutable
data class AppEntry(
    val key: AppKey,
    /** The name shown: the user's own name for the app, or the app's. */
    val label: String,
    /** The name the app gives itself. */
    val originalLabel: String,
    val isSystem: Boolean,
    /** True for apps in a work profile or another profile of this user. */
    val isOtherProfile: Boolean,
    val installedAt: Long,
    /** Changes when the package is updated, so that a cached icon is replaced. */
    val revision: Int,
    val search: SearchText,
) {
    val isRenamed: Boolean get() = label != originalLabel
}

/** Everything the screens need to know about installed apps. */
@Immutable
data class Catalog(
    val visible: List<AppEntry> = emptyList(),
    val hidden: List<AppEntry> = emptyList(),
    val favourites: List<AppEntry> = emptyList(),
    /** The apps of the keypad phone, in the order of its number keys. */
    val phone: List<AppEntry> = emptyList(),
    val isLoaded: Boolean = false,
) {
    fun find(key: AppKey): AppEntry? = resolve(key, visible) ?: resolve(key, hidden)

    companion object {
        /**
         * Finds [key] in [apps]. Some apps change their launch activity in an update or when their icon
         * is switched, so a missing activity falls back to another one in the same package.
         */
        fun resolve(key: AppKey, apps: List<AppEntry>): AppEntry? {
            var fallback: AppEntry? = null
            for (app in apps) {
                if (app.key == key) return app
                if (fallback == null && app.key.packageName == key.packageName && app.key.user == key.user) {
                    fallback = app
                }
            }
            return fallback
        }
    }
}
