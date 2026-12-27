package com.sappa.sable.ui.common

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sappa.sable.R
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherAction
import com.sappa.sable.model.LauncherAction.System

@get:StringRes
val System.title: Int
    get() = when (this) {
        System.NONE -> R.string.action_none
        System.DRAWER -> R.string.action_drawer
        System.SEARCH -> R.string.action_search
        System.NOTIFICATIONS -> R.string.action_notifications
        System.QUICK_SETTINGS -> R.string.action_quick_settings
        System.REST -> R.string.action_rest
        System.PHONE -> R.string.action_phone
        System.CAMERA -> R.string.action_camera
        System.CLOCK -> R.string.action_clock
        System.CALENDAR -> R.string.action_calendar
        System.TORCH -> R.string.action_torch
        System.PHONE_SETTINGS -> R.string.action_phone_settings
        System.LAUNCHER_SETTINGS -> R.string.action_launcher_settings
    }

@get:DrawableRes
val System.glyph: Int?
    get() = when (this) {
        System.NONE -> null
        System.DRAWER -> R.drawable.ic_apps
        System.SEARCH -> R.drawable.ic_search
        System.NOTIFICATIONS -> R.drawable.ic_bell
        System.QUICK_SETTINGS, System.PHONE_SETTINGS, System.LAUNCHER_SETTINGS -> R.drawable.ic_tune
        System.REST -> R.drawable.ic_moon
        System.PHONE -> R.drawable.ic_phone
        System.CAMERA -> R.drawable.ic_camera
        System.CLOCK -> R.drawable.ic_clock
        System.CALENDAR -> R.drawable.ic_calendar
        System.TORCH -> R.drawable.ic_torch
    }

/** What the user sees for an action, such as "App drawer" or an app's name. */
@Composable
fun LauncherAction.displayName(catalog: Catalog): String = when (this) {
    is System -> stringResource(title)
    is LauncherAction.OpenApp -> catalog.find(key)?.label ?: stringResource(R.string.action_missing_app)
}
