package com.sappa.sable

import android.app.Application
import android.content.ComponentCallbacks2
import com.sappa.sable.apps.AppDiscoveryManager
import com.sappa.sable.apps.AppListCache
import com.sappa.sable.apps.AppRepository
import com.sappa.sable.apps.AppRoles
import com.sappa.sable.apps.DefaultFavourites
import com.sappa.sable.apps.IconLoader
import com.sappa.sable.data.BackupManager
import com.sappa.sable.data.DataStoreManager
import com.sappa.sable.system.Inbox
import com.sappa.sable.system.SystemActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class SableApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.apps.start()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) container.icons.clear()
    }
}

/** The app's few long-lived objects, made once. The graph is too small to need a library for it. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = DataStoreManager(app, CoroutineScope(SupervisorJob() + Dispatchers.IO))
    val roles = AppRoles(app)
    val apps = AppRepository(
        discovery = AppDiscoveryManager(app, scope, AppListCache(File(app.noBackupFilesDir, "apps"))),
        store = store,
        defaults = DefaultFavourites(roles),
        scope = scope,
    )
    val icons = IconLoader(app)
    val inbox = Inbox(app)
    val system = SystemActions(app)
    val backup = BackupManager(app.contentResolver, store)
}
