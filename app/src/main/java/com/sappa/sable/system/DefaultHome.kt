package com.sappa.sable.system

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.ActivityResult

/** Checks for, and asks for, the default home app setting. Only the user can grant it. */
object DefaultHome {

    fun isDefault(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val current = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return current?.activityInfo?.packageName == context.packageName
    }

    fun request(context: Context, launcher: ManagedActivityResultLauncher<Intent, ActivityResult>) {
        val settings = Intent(Settings.ACTION_HOME_SETTINGS)
        val prompt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)
                ?.takeIf { it.isRoleAvailable(RoleManager.ROLE_HOME) && !it.isRoleHeld(RoleManager.ROLE_HOME) }
                ?.createRequestRoleIntent(RoleManager.ROLE_HOME)
        } else {
            null
        }
        for (intent in listOfNotNull(prompt, settings, Intent(Settings.ACTION_SETTINGS))) {
            try {
                launcher.launch(intent)
                return
            } catch (_: ActivityNotFoundException) {
                continue
            }
        }
    }
}
