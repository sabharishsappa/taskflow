package com.sappa.ramlens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restores the RAM notification after a restart or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                if (Prefs(context).notificationEnabled) MonitorService.sync(context)
        }
    }
}
