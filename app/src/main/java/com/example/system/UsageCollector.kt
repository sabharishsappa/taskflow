package com.example.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.model.AppUsageItem
import com.example.model.DailyUsageBar
import com.example.model.ScreenTimeSnapshot
import com.example.model.UsageDateFilter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class UsageCollector(private val context: Context) {

    fun collect(
        filter: UsageDateFilter,
        customStartMillis: Long? = null,
        customEndMillis: Long? = null
    ): ScreenTimeSnapshot {
        val hasPerm = PermissionHelper.hasUsageStatsPermission(context)
        if (!hasPerm) {
            return ScreenTimeSnapshot(
                hasPermission = false,
                filter = filter,
                customStartMillis = customStartMillis,
                customEndMillis = customEndMillis
            )
        }

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return ScreenTimeSnapshot(hasPermission = true, filter = filter)

        val (startMillis, endMillis) = resolveRange(filter, customStartMillis, customEndMillis)
        val pm = context.packageManager

        val foregroundMap = mutableMapOf<String, Long>()
        val launchCountMap = mutableMapOf<String, Int>()
        val lastUsedMap = mutableMapOf<String, Long>()
        var unlockCount = 0
        var hasUnlockEvents = false

        // Parse UsageEvents for accurate foreground sessions, launch counts, and screen unlocks
        try {
            val events = usm.queryEvents(startMillis, endMillis)
            val event = UsageEvents.Event()
            val activeStartByPkg = mutableMapOf<String, Long>()
            val resumedType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            val pausedType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                UsageEvents.Event.ACTIVITY_PAUSED
            } else {
                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_BACKGROUND
            }

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName
                when (event.eventType) {
                    resumedType -> {
                        if (!pkg.isNullOrBlank()) {
                            activeStartByPkg[pkg] = event.timeStamp
                            launchCountMap[pkg] = (launchCountMap[pkg] ?: 0) + 1
                            lastUsedMap[pkg] = maxOf(lastUsedMap[pkg] ?: 0L, event.timeStamp)
                        }
                    }
                    pausedType -> {
                        if (!pkg.isNullOrBlank()) {
                            val started = activeStartByPkg.remove(pkg)
                            if (started != null && event.timeStamp > started) {
                                val delta = (event.timeStamp - started).coerceAtMost(6 * 3600_000L)
                                foregroundMap[pkg] = (foregroundMap[pkg] ?: 0L) + delta
                            }
                            lastUsedMap[pkg] = maxOf(lastUsedMap[pkg] ?: 0L, event.timeStamp)
                        }
                    }
                    UsageEvents.Event.KEYGUARD_HIDDEN -> {
                        hasUnlockEvents = true
                        unlockCount++
                    }
                }
            }
            // Close any currently open foreground session up to endMillis
            val nowCap = minOf(endMillis, System.currentTimeMillis())
            activeStartByPkg.forEach { (pkg, started) ->
                if (nowCap > started) {
                    val delta = (nowCap - started).coerceAtMost(3 * 3600_000L)
                    foregroundMap[pkg] = (foregroundMap[pkg] ?: 0L) + delta
                }
            }
        } catch (_: Exception) {
            // Fallback to queryUsageStats below
        }

        // For multi-day windows or if event history was pruned by Android, supplement with queryUsageStats
        if (foregroundMap.isEmpty() || filter == UsageDateFilter.LAST_7_DAYS ||
            filter == UsageDateFilter.LAST_30_DAYS || filter == UsageDateFilter.CUSTOM
        ) {
            try {
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMillis, endMillis)
                val aggregated = mutableMapOf<String, Long>()
                stats.orEmpty().forEach { stat ->
                    if (stat.totalTimeInForeground > 0L) {
                        aggregated[stat.packageName] =
                            (aggregated[stat.packageName] ?: 0L) + stat.totalTimeInForeground
                        lastUsedMap[stat.packageName] =
                            maxOf(lastUsedMap[stat.packageName] ?: 0L, stat.lastTimeUsed)
                    }
                }
                if (aggregated.values.sum() > foregroundMap.values.sum()) {
                    foregroundMap.clear()
                    foregroundMap.putAll(aggregated)
                }
            } catch (_: Exception) {
            }
        }

        val items = foregroundMap.entries
            .filter { it.value >= 5_000L } // Ignore sub-5-second system flickers
            .sortedByDescending { it.value }
            .take(30)
            .map { (pkg, timeMs) ->
                AppUsageItem(
                    appName = resolveAppName(pm, pkg),
                    packageName = pkg,
                    foregroundTimeMillis = timeMs,
                    launchCount = launchCountMap[pkg] ?: 0,
                    lastTimeUsedMillis = lastUsedMap[pkg] ?: 0L
                )
            }

        val totalScreenTime = items.sumOf { it.foregroundTimeMillis }
        val totalLaunches = launchCountMap.values.sum()
        val dailyTrend = buildDailyTrend(usm)

        return ScreenTimeSnapshot(
            hasPermission = true,
            filter = filter,
            customStartMillis = startMillis,
            customEndMillis = endMillis,
            totalScreenTimeMillis = totalScreenTime,
            totalLaunches = totalLaunches,
            screenUnlockCount = if (hasUnlockEvents || filter == UsageDateFilter.TODAY) unlockCount else null,
            topApps = items,
            dailyTrend = dailyTrend
        )
    }

    private fun buildDailyTrend(usm: UsageStatsManager): List<DailyUsageBar> {
        val bars = mutableListOf<DailyUsageBar>()
        val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        for (daysAgo in 6 downTo 0) {
            val dayStart = cal.timeInMillis - daysAgo * 86_400_000L
            val dayEnd = if (daysAgo == 0) System.currentTimeMillis() else dayStart + 86_400_000L - 1L
            var total = 0L
            try {
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, dayStart, dayEnd)
                total = stats.orEmpty()
                    .filter { it.firstTimeStamp >= dayStart - 3600_000L }
                    .sumOf { it.totalTimeInForeground }
            } catch (_: Exception) {
            }
            bars.add(
                DailyUsageBar(
                    label = if (daysAgo == 0) "Today" else dayFmt.format(Date(dayStart)),
                    totalMillis = total
                )
            )
        }
        return bars
    }

    private fun resolveRange(
        filter: UsageDateFilter,
        customStart: Long?,
        customEnd: Long?
    ): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        return when (filter) {
            UsageDateFilter.TODAY -> startOfToday to now
            UsageDateFilter.YESTERDAY -> (startOfToday - 86_400_000L) to (startOfToday - 1L)
            UsageDateFilter.LAST_7_DAYS -> (startOfToday - 6 * 86_400_000L) to now
            UsageDateFilter.LAST_30_DAYS -> (startOfToday - 29 * 86_400_000L) to now
            UsageDateFilter.CUSTOM -> {
                val s = customStart ?: (startOfToday - 6 * 86_400_000L)
                val e = (customEnd ?: now).coerceAtLeast(s + 1000L)
                s to e
            }
        }
    }

    private fun resolveAppName(pm: PackageManager, pkg: String): String {
        return try {
            val ai = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
