package com.sappa.plume.agent.act

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.os.Process
import android.util.Log
import com.sappa.plume.agent.core.App
import com.sappa.plume.agent.core.Place
import com.sappa.plume.agent.core.Places
import org.xmlpull.v1.XmlPullParser

/** The apps on this phone and the direct ways into them. Nothing here looks at another app's screen. */
class Apps(private val context: Context) {
    private val pm = context.packageManager
    private val launcher = context.getSystemService(LauncherApps::class.java)
    private val me = Process.myUserHandle()

    val all: List<App> by lazy {
        launcher.getActivityList(null, me).map { App(it.label.toString(), it.applicationInfo.packageName) }
            .filter { it.pkg != context.packageName }.distinctBy { it.pkg to it.label }.sortedBy { it.label.lowercase() }
    }

    /** Android shows other apps' shortcuts only to the home screen and the default assistant. */
    val canReadShortcuts: Boolean get() = runCatching { launcher.hasShortcutHostPermission() }.getOrDefault(false)

    fun places(app: App): List<Place> {
        val found = shortcuts(app).ifEmpty { manifestShortcuts(app).map { it.first } }
        return found + scanScreens(app)
    }

    private fun shortcuts(app: App): List<Place> = try {
        if (!canReadShortcuts) emptyList() else launcher.getShortcuts(LauncherApps.ShortcutQuery().setPackage(app.pkg).setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC), me).orEmpty()
            .filter { it.isEnabled }
            .map { Place(app.pkg, app.label, (it.longLabel ?: it.shortLabel ?: it.id).toString(), it.id, Place.How.SHORTCUT) }
    } catch (e: Exception) { Log.w(TAG, "Shortcuts of ${app.pkg}", e); emptyList() }

    /** The fixed shortcuts an app declares, read from its package. Used when this app isn't the default assistant. */
    private fun manifestShortcuts(app: App): List<Pair<Place, Intent>> = try {
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.pkg)
        pm.queryIntentActivities(q, PackageManager.GET_META_DATA).flatMap { r ->
            val id = r.activityInfo.metaData?.getInt("android.app.shortcuts", 0) ?: 0
            if (id == 0) emptyList() else parse(app, pm.getResourcesForApplication(app.pkg), id)
        }.filter { (_, i) -> exported(i) }
    } catch (e: Exception) { emptyList() }

    private fun parse(app: App, res: Resources, id: Int): List<Pair<Place, Intent>> {
        val x = res.getXml(id)
        val out = mutableListOf<Pair<Place, Intent>>()
        fun attr(name: String): String? {
            val r = x.getAttributeResourceValue(NS, name, 0)
            return if (r != 0) runCatching { res.getString(r) }.getOrNull() else x.getAttributeValue(NS, name)
        }
        var sid: String? = null
        var label = ""
        var intent: Intent? = null
        while (x.next() != XmlPullParser.END_DOCUMENT) {
            if (x.eventType == XmlPullParser.START_TAG && x.name == "shortcut") {
                sid = attr("shortcutId").takeIf { x.getAttributeBooleanValue(NS, "enabled", true) }
                label = attr("shortcutLongLabel") ?: attr("shortcutShortLabel") ?: sid.orEmpty()
                intent = null
            } else if (x.eventType == XmlPullParser.START_TAG && x.name == "intent") {
                // The last intent is the page itself; earlier ones only sit behind it.
                intent = Intent(attr("action") ?: Intent.ACTION_VIEW).apply {
                    attr("data")?.let { data = Uri.parse(it) }
                    val cls = attr("targetClass")
                    if (cls != null) component = ComponentName(attr("targetPackage") ?: app.pkg, cls) else setPackage(app.pkg)
                }
            } else if (x.eventType == XmlPullParser.END_TAG && x.name == "shortcut") {
                val i = intent
                if (sid != null && i != null) out += Place(app.pkg, app.label, label, sid, Place.How.MANIFEST_SHORTCUT) to i
            }
        }
        return out
    }

    private fun exported(i: Intent) = pm.resolveActivity(i, 0)?.activityInfo?.let { it.exported && it.permission == null } == true

    /** Screens an app opens to every other app and that are plainly named as its QR scanner. */
    private fun scanScreens(app: App): List<Place> = try {
        pm.getPackageInfo(app.pkg, PackageManager.GET_ACTIVITIES).activities.orEmpty()
            .filter { it.exported && it.permission == null && it.enabled }
            .map { it.name to it.name.substringAfterLast('.').removeSuffix("Activity") }
            .filter { (_, s) -> Places.isScan(s.replace(Regex("([a-z])([A-Z])"), "$1 $2").replace('_', ' ')) }
            .map { (name, s) -> Place(app.pkg, app.label, s, name, Place.How.SCREEN) }
    } catch (e: Exception) { emptyList() }

    /** [fresh] starts at the app's first page instead of where it was left. */
    fun open(app: App, fresh: Boolean = false): Boolean {
        val i = pm.getLaunchIntentForPackage(app.pkg) ?: return false
        if (fresh) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return start(i)
    }

    fun open(place: Place): Boolean = when (place.how) {
        Place.How.SHORTCUT -> try { launcher.startShortcut(place.pkg, place.id, null, null, me); true } catch (e: Exception) { Log.w(TAG, "startShortcut", e); false }
        Place.How.MANIFEST_SHORTCUT -> manifestShortcuts(App(place.appLabel, place.pkg)).firstOrNull { it.first.id == place.id }?.let { start(it.second) } ?: false
        Place.How.SCREEN -> start(Intent(Intent.ACTION_MAIN).setComponent(ComponentName(place.pkg, place.id)))
    }

    fun start(i: Intent): Boolean = try {
        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { Log.w(TAG, "Not allowed: $i", e); false }

    fun installed(pkg: String) = pm.getLaunchIntentForPackage(pkg) != null

    companion object {
        private const val TAG = "PlumeAgent"
        private const val NS = "http://schemas.android.com/apk/res/android"
    }
}
