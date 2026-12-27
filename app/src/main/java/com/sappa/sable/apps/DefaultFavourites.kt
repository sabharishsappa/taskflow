package com.sappa.sable.apps

import com.sappa.sable.model.AppKey

/** Picks the phone's own messaging, browser, calendar and similar apps for the first home screen. */
class DefaultFavourites(private val roles: AppRoles) {

    fun choose(installed: List<AppKey>): List<AppKey> =
        USUAL.mapNotNull(roles::packageOf).distinct()
            .mapNotNull { name -> installed.firstOrNull { it.packageName == name } }
            .take(COUNT)

    private companion object {
        const val COUNT = 5
        val USUAL = listOf(
            AppRole.MESSAGES,
            AppRole.BROWSER,
            AppRole.CALENDAR,
            AppRole.GALLERY,
            AppRole.MAPS,
            AppRole.MUSIC,
        )
    }
}
