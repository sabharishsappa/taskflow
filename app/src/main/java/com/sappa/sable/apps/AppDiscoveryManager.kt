package com.sappa.sable.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.ContextCompat
import com.sappa.sable.model.AppKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** An app as Android reports it, before the user's own names and choices are applied. */
data class InstalledApp(
    val key: AppKey,
    val label: String,
    val isSystem: Boolean,
    val isOtherProfile: Boolean,
    val installedAt: Long,
    val revision: Int,
)

/**
 * Keeps the list of installed apps up to date.
 *
 * LauncherApps is used instead of package broadcasts. It reports installs, updates, removals and apps
 * that become unavailable, for every profile, without an exported receiver and without the
 * QUERY_ALL_PACKAGES permission. The full list is read once per process. After that, only the package
 * that changed is read again.
 */
class AppDiscoveryManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val cache: AppListCache,
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    private sealed interface Request {
        data object Everything : Request
        data class Package(val name: String, val user: UserHandle) : Request
    }

    private val requests = Channel<Request>(Channel.UNLIMITED)
    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)
    private val _removed = MutableSharedFlow<Pair<String, Long>>(extraBufferCapacity = 64)
    private var revision = 0

    /** Null until the first list, cached or fresh, is ready. */
    val apps: StateFlow<List<InstalledApp>?> = _apps.asStateFlow()

    private val _isFresh = MutableStateFlow(false)

    /** False while [apps] still comes from the cache of the last run. */
    val isFresh: StateFlow<Boolean> = _isFresh.asStateFlow()

    /** Packages that were really uninstalled, with the profile's serial number. Updates are not reported. */
    val removed: SharedFlow<Pair<String, Long>> = _removed.asSharedFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh(packageName, user)
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh(packageName, user)

        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            refresh(packageName, user)
            if (!isInstalled(packageName, user)) {
                _removed.tryEmit(packageName to userManager.getSerialNumberForUser(user))
            }
        }

        override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) =
            names.forEach { refresh(it, user) }

        override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) =
            names.forEach { refresh(it, user) }
    }

    /** App names depend on the language, and work apps come and go with their profile. */
    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            requests.trySend(Request.Everything)
        }
    }

    fun start() {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
        }
        ContextCompat.registerReceiver(context, systemReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        scope.launch(Dispatchers.IO) {
            _apps.value = cache.read()
            requests.trySend(Request.Everything)
            for (first in requests) {
                // An install sends several events. Waiting a moment turns them into one update.
                if (_isFresh.value) delay(SETTLE_MS)
                val batch = mutableSetOf(first)
                while (true) batch += requests.tryReceive().getOrNull() ?: break
                handle(batch)
            }
        }
    }

    private fun refresh(packageName: String, user: UserHandle) {
        requests.trySend(Request.Package(packageName, user))
    }

    private fun handle(batch: Set<Request>) {
        val current = _apps.value
        val updated = if (current == null || Request.Everything in batch) {
            loadEverything()
        } else {
            batch.filterIsInstance<Request.Package>().fold(current) { apps, request ->
                val serial = userManager.getSerialNumberForUser(request.user)
                revision++
                apps.filterNot { it.key.packageName == request.name && it.key.user == serial } +
                    load(request.name, request.user)
            }
        }
        _apps.value = updated
        _isFresh.value = true
        cache.write(updated)
    }

    private fun loadEverything(): List<InstalledApp> {
        revision++
        return launcherApps.profiles.flatMap { load(null, it) }
    }

    private fun load(packageName: String?, user: UserHandle): List<InstalledApp> = try {
        val serial = userManager.getSerialNumberForUser(user)
        launcherApps.getActivityList(packageName, user).map { it.toInstalledApp(serial) }
    } catch (_: SecurityException) {
        // The profile was locked or removed while it was being read.
        emptyList()
    }

    private fun LauncherActivityInfo.toInstalledApp(serial: Long) = InstalledApp(
        key = AppKey(componentName.packageName, componentName.className, serial),
        label = label?.toString()?.trim().orEmpty().ifEmpty { componentName.packageName },
        isSystem = applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
        isOtherProfile = user != Process.myUserHandle(),
        installedAt = firstInstallTime,
        revision = revision,
    )

    private fun isInstalled(packageName: String, user: UserHandle): Boolean = try {
        launcherApps.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES, user)
            ?.let { it.flags and ApplicationInfo.FLAG_INSTALLED != 0 } ?: false
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: SecurityException) {
        true
    }

    private companion object {
        const val SETTLE_MS = 120L
    }
}
