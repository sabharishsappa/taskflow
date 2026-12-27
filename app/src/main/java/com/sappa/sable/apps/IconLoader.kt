package com.sappa.sable.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.UserManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.sappa.sable.model.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads app icons when they are first shown, at the size they are drawn. Nothing is loaded while the
 * lists show text only.
 */
class IconLoader(context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val limited = Dispatchers.IO.limitedParallelism(2)

    private data class Id(val entry: String, val revision: Int, val size: Int)

    private val cache = object : LruCache<Id, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: Id, value: ImageBitmap) = value.width * value.height * 4
    }

    fun cached(app: AppEntry, size: Int): ImageBitmap? = cache.get(app.id(size))

    suspend fun load(app: AppEntry, size: Int): ImageBitmap? = cached(app, size) ?: withContext(limited) {
        try {
            val user = userManager.getUserForSerialNumber(app.key.user) ?: return@withContext null
            val component = ComponentName(app.key.packageName, app.key.className)
            launcherApps.resolveActivity(Intent().setComponent(component), user)
                ?.getBadgedIcon(0)
                ?.toBitmap(size, size)
                ?.asImageBitmap()
                ?.also { cache.put(app.id(size), it) }
        } catch (_: SecurityException) {
            null
        }
    }

    fun clear() = cache.evictAll()

    private fun AppEntry.id(size: Int) = Id(key.toString(), revision, size)

    private companion object {
        const val CACHE_BYTES = 12 * 1024 * 1024
    }
}
