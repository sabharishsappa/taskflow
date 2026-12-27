package com.sappa.sable.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.net.toUri
import com.sappa.sable.model.AppKey

/** Picks the phone's own messaging, browser, calendar and similar apps for the first home screen. */
class DefaultFavourites(private val context: Context) {

    fun choose(installed: List<AppKey>): List<AppKey> {
        val packages = listOfNotNull(
            Telephony.Sms.getDefaultSmsPackage(context),
            handlerOf(Intent(Intent.ACTION_VIEW, "https://example.com".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)),
            handlerOf(Intent.CATEGORY_APP_CALENDAR),
            handlerOf(Intent.CATEGORY_APP_GALLERY),
            handlerOf(Intent.CATEGORY_APP_MAPS),
            handlerOf(Intent.CATEGORY_APP_MUSIC),
        )
        return packages.distinct()
            .mapNotNull { name -> installed.firstOrNull { it.packageName == name } }
            .take(COUNT)
    }

    private fun handlerOf(category: String): String? =
        handlerOf(Intent(Intent.ACTION_MAIN).addCategory(category))

    private fun handlerOf(intent: Intent): String? =
        context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName

    private companion object {
        const val COUNT = 5
    }
}
