package com.sappa.sable.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.core.net.toUri

/** The usual jobs an app can have on a phone. */
enum class AppRole { PHONE, MESSAGES, CAMERA, BROWSER, MAIL, CALENDAR, GALLERY, MAPS, MUSIC, CONTACTS, CLOCK, CALCULATOR, SETTINGS }

/** Finds out which app does which job, by asking Android what it would open for each. */
class AppRoles(private val context: Context) {

    /** The package that makes calls, or null on a tablet without one. */
    val dialler: String?
        get() = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
            ?: packageFor(Intent(Intent.ACTION_DIAL))

    fun of(packageName: String): AppRole? = AppRole.entries.firstOrNull { packageOf(it) == packageName }

    fun packageOf(role: AppRole): String? = when (role) {
        AppRole.PHONE -> dialler
        AppRole.MESSAGES -> Telephony.Sms.getDefaultSmsPackage(context)
        AppRole.CAMERA -> packageFor(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        AppRole.BROWSER ->
            packageFor(Intent(Intent.ACTION_VIEW, "https://example.com".toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
        AppRole.MAIL -> packageFor(Intent.CATEGORY_APP_EMAIL)
        AppRole.CALENDAR -> packageFor(Intent.CATEGORY_APP_CALENDAR)
        AppRole.GALLERY -> packageFor(Intent.CATEGORY_APP_GALLERY)
        AppRole.MAPS -> packageFor(Intent.CATEGORY_APP_MAPS)
        AppRole.MUSIC -> packageFor(Intent.CATEGORY_APP_MUSIC)
        AppRole.CONTACTS -> packageFor(Intent.CATEGORY_APP_CONTACTS)
        AppRole.CLOCK -> packageFor(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        AppRole.CALCULATOR -> packageFor(Intent.CATEGORY_APP_CALCULATOR)
        AppRole.SETTINGS -> packageFor(Intent(Settings.ACTION_SETTINGS))
    }

    private fun packageFor(category: String): String? =
        packageFor(Intent(Intent.ACTION_MAIN).addCategory(category))

    private fun packageFor(intent: Intent): String? =
        context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
}
