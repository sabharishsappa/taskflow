package com.sappa.ramlens

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import java.util.Calendar

class AppUsage(
    val pkg: String,
    val label: String,
    val foregroundMs: Long,
    val launches: Int,
    val hourly: LongArray,
) {
    val peakHour: Int get() = hourly.indices.maxByOrNull { hourly[it] } ?: 0
}

class UsageReport(
    val startMs: Long,
    val endMs: Long,
    val days: Int,
    val totalMs: Long,
    val hourly: LongArray,
    val apps: List<AppUsage>,
) {
    val peakHour: Int get() = hourly.indices.maxByOrNull { hourly[it] } ?: 0
}

/**
 * Screen-time insights computed on demand from Android's own usage events. Nothing is copied or stored:
 * each time the screen opens, it is recomputed and then discarded.
 */
object UsageInsights {
    private const val RESUMED = 1        // UsageEvents.Event.ACTIVITY_RESUMED / MOVE_TO_FOREGROUND
    private const val PAUSED = 2         // ACTIVITY_PAUSED / MOVE_TO_BACKGROUND
    private const val STOPPED = 23       // ACTIVITY_STOPPED
    private const val SCREEN_OFF = 16    // SCREEN_NON_INTERACTIVE
    private const val SHUTDOWN = 26      // DEVICE_SHUTDOWN

    fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun compute(context: Context, days: Int): UsageReport {
        val end = System.currentTimeMillis()
        val start = startOfToday() - (days - 1).coerceAtLeast(0) * 24L * 3600_000L
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val events = usm.queryEvents(start, end)
        val ev = UsageEvents.Event()

        val ignore = hiddenPackages(context)
        val openSince = HashMap<String, Long>()
        val openClasses = HashMap<String, MutableSet<String>>()
        val total = HashMap<String, Long>()
        val hourly = HashMap<String, LongArray>()
        val launches = HashMap<String, Int>()
        var lastForegroundPkg: String? = null

        fun close(pkg: String, at: Long) {
            val s = openSince.remove(pkg) ?: return
            openClasses.remove(pkg)
            if (at <= s) return
            total[pkg] = (total[pkg] ?: 0L) + (at - s)
            splitIntoHours(s, at, hourly.getOrPut(pkg) { LongArray(24) })
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val pkg = ev.packageName ?: continue
            val t = ev.timeStamp
            when (ev.eventType) {
                RESUMED -> {
                    val set = openClasses.getOrPut(pkg) { HashSet() }
                    if (set.isEmpty()) openSince[pkg] = t
                    set.add(ev.className ?: "")
                    if (pkg != lastForegroundPkg) {
                        launches[pkg] = (launches[pkg] ?: 0) + 1
                        lastForegroundPkg = pkg
                    }
                }
                PAUSED, STOPPED -> {
                    val set = openClasses[pkg] ?: continue
                    set.remove(ev.className ?: "")
                    if (set.isEmpty()) close(pkg, t)
                }
                SCREEN_OFF, SHUTDOWN -> {
                    for (p in openSince.keys.toList()) close(p, t)
                    lastForegroundPkg = null
                }
            }
        }
        for (p in openSince.keys.toList()) close(p, end)

        val apps = total.entries
            .filter { it.key !in ignore && it.value >= 1000 }
            .map { (pkg, ms) ->
                AppUsage(pkg, AppCatalog.identify(context, pkg).label, ms, launches[pkg] ?: 0, hourly[pkg] ?: LongArray(24))
            }
            .sortedByDescending { it.foregroundMs }
        val hours = LongArray(24)
        for (a in apps) for (h in 0 until 24) hours[h] += a.hourly[h]
        return UsageReport(start, end, days, apps.sumOf { it.foregroundMs }, hours, apps)
    }

    /** Launchers and the system UI are "on screen" all day but are not apps people use; leave them out. */
    private fun hiddenPackages(context: Context): Set<String> {
        val out = HashSet<String>()
        out.add("com.android.systemui")
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        for (ri in context.packageManager.queryIntentActivities(home, 0)) out.add(ri.activityInfo.packageName)
        return out
    }

    /** Adds the interval [start, end) to 24 local-time hour buckets. */
    fun splitIntoHours(start: Long, end: Long, buckets: LongArray, cal: Calendar = Calendar.getInstance()) {
        var cur = start
        while (cur < end) {
            cal.timeInMillis = cur
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.HOUR_OF_DAY, 1)
            val boundary = cal.timeInMillis
            val stop = minOf(end, boundary)
            buckets[hour] += stop - cur
            cur = stop
        }
    }
}
