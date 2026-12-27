package com.sappa.sable.system

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import com.sappa.sable.R
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.AppKey
import com.sappa.sable.model.LauncherAction
import com.sappa.sable.model.LauncherAction.System

/** One of an app's own shortcuts, such as "New message". */
class AppShortcut internal constructor(val label: String, internal val info: ShortcutInfo)

/** Every call the launcher makes to other apps or to Android itself. Failures show a short message. */
class SystemActions(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    fun open(key: AppKey, animate: Boolean = true): Boolean = attempt {
        val user = userOf(key) ?: return@attempt false
        val component = ComponentName(key.packageName, key.className)
        launcherApps.startMainActivity(component, user, Rect(), options(animate))
        true
    }

    /** Shows [number] in the phone app. The call itself is started there, so no permission is needed. */
    fun dial(number: String, animate: Boolean) =
        start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), animate)

    /** Runs an action that needs nothing from the launcher's own screens. */
    fun run(action: System, animate: Boolean): Boolean = when (action) {
        System.PHONE -> start(Intent(Intent.ACTION_DIAL), animate)
        System.CAMERA -> start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), animate)
        System.CLOCK -> openClock(animate)
        System.CALENDAR ->
            start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), animate)
        System.PHONE_SETTINGS -> start(Intent(Settings.ACTION_SETTINGS), animate)
        System.NOTIFICATIONS -> expandStatusBar("expandNotificationsPanel")
        System.QUICK_SETTINGS -> expandStatusBar("expandSettingsPanel")
        System.TORCH -> toggleTorch()
        System.NONE, System.DRAWER, System.SEARCH, System.REST, System.LAUNCHER_SETTINGS -> false
    }

    fun showAppInfo(app: AppEntry) = attempt {
        val user = userOf(app.key) ?: return@attempt false
        val component = ComponentName(app.key.packageName, app.key.className)
        launcherApps.startAppDetailsActivity(component, user, Rect(), null)
        true
    }

    /** Opens Android's own uninstall dialog, which always asks the user first. */
    fun uninstall(app: AppEntry) = attempt {
        val user = userOf(app.key) ?: return@attempt false
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.key.packageName, null))
            .putExtra(Intent.EXTRA_USER, user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }

    fun searchWeb(query: String, animate: Boolean) =
        start(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query), animate)

    /** Android only shares shortcuts with the default home app, so this is empty until Sable is that. */
    fun shortcuts(app: AppEntry): List<AppShortcut> {
        val user = userOf(app.key) ?: return emptyList()
        return try {
            if (!launcherApps.hasShortcutHostPermission()) return emptyList()
            val query = LauncherApps.ShortcutQuery()
                .setPackage(app.key.packageName)
                .setActivity(ComponentName(app.key.packageName, app.key.className))
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC,
                )
            launcherApps.getShortcuts(query, user).orEmpty()
                .filter { it.isEnabled }
                .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
                .mapNotNull { info -> (info.shortLabel ?: info.longLabel)?.let { AppShortcut(it.toString(), info) } }
                .take(MAX_SHORTCUTS)
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: IllegalStateException) {
            // The phone hasn't been unlocked since it started.
            emptyList()
        }
    }

    fun open(shortcut: AppShortcut, animate: Boolean) = attempt {
        launcherApps.startShortcut(shortcut.info, Rect(), options(animate))
        true
    }

    /**
     * The clock app is opened from its own icon. The "show alarms" screen would need the alarm
     * permission, so it is only used to find out which app is the clock.
     */
    private fun openClock(animate: Boolean): Boolean {
        val clock = context.packageManager.resolveActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS), 0)
        val launch = clock?.activityInfo?.packageName?.let(context.packageManager::getLaunchIntentForPackage)
        return if (launch != null) start(launch, animate) else unavailable()
    }

    /**
     * Android has no public call for this, so a phone maker may have removed it. The method has kept
     * the same name since Android 4.2.
     */
    @SuppressLint("WrongConstant", "PrivateApi")
    private fun expandStatusBar(method: String): Boolean = try {
        val service = context.getSystemService("statusbar")
        Class.forName("android.app.StatusBarManager").getMethod(method).invoke(service)
        true
    } catch (_: ReflectiveOperationException) {
        unavailable()
    }

    private fun toggleTorch(): Boolean {
        val camera = context.getSystemService(CameraManager::class.java) ?: return unavailable()
        return try {
            val id = camera.cameraIdList.firstOrNull {
                camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return unavailable()
            // Android reports the current state as soon as a callback is registered.
            camera.registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId != id) return
                        camera.unregisterTorchCallback(this)
                        try {
                            camera.setTorchMode(id, !enabled)
                        } catch (_: CameraAccessException) {
                            unavailable()
                        }
                    }

                    override fun onTorchModeUnavailable(cameraId: String) {
                        if (cameraId != id) return
                        camera.unregisterTorchCallback(this)
                        unavailable()
                    }
                },
                Handler(Looper.getMainLooper()),
            )
            true
        } catch (_: CameraAccessException) {
            unavailable()
        }
    }

    private fun start(intent: Intent, animate: Boolean) = attempt {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options(animate))
        true
    }

    private fun options(animate: Boolean): Bundle? =
        if (animate) null else ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()

    private fun userOf(key: AppKey): UserHandle? = userManager.getUserForSerialNumber(key.user)

    private inline fun attempt(block: () -> Boolean): Boolean = try {
        block() || unavailable()
    } catch (_: ActivityNotFoundException) {
        unavailable()
    } catch (_: SecurityException) {
        unavailable()
    } catch (_: IllegalStateException) {
        unavailable()
    } catch (_: NullPointerException) {
        // LauncherApps throws this inside Android when an app disappears between the tap and the start.
        unavailable()
    }

    private fun unavailable(): Boolean {
        Toast.makeText(context, R.string.not_available, Toast.LENGTH_SHORT).show()
        return false
    }

    private companion object {
        const val MAX_SHORTCUTS = 4
    }
}
