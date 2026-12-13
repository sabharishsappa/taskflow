package com.example.domain

import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.OccurrenceEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.AnalyticsTimeframe
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.ScheduledOccurrence

data class DailyTrendPoint(
    val epochDay: Long,
    val label: String,
    val totalScheduled: Int,
    val completed: Int,
    val skipped: Int,
    val missed: Int,
    val completionRate: Float, // 0f..1f
    val records: List<ScheduledOccurrence>
)

data class HeatmapDayCell(
    val epochDay: Long,
    val totalScheduled: Int,
    val completed: Int,
    val missed: Int,
    val skipped: Int,
    val intensity: Float, // -1f = no schedule, 0f..1f = completion ratio
    val records: List<ScheduledOccurrence>
)

data class ActivityAnalyticsItem(
    val activityId: Long,
    val categoryId: Long,
    val name: String,
    val categoryName: String,
    val frequencySummary: String,
    val iconKey: String,
    val colorArgb: Long,
    val status: ActivityStatus,
    val totalScheduled: Int,
    val completed: Int,
    val skipped: Int,
    val missed: Int,
    val completionRate: Float,
    val consistencyScore: Int,
    val consistencyTier: String,
    val weeklyScore: Int,
    val monthlyScore: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val records: List<ScheduledOccurrence>
)

data class CategoryAnalyticsItem(
    val categoryId: Long,
    val name: String,
    val iconKey: String,
    val colorArgb: Long,
    val eventCount: Int,
    val totalScheduled: Int,
    val completed: Int,
    val skipped: Int,
    val missed: Int,
    val completionRate: Float,
    val consistencyScore: Int,
    val consistencyTier: String,
    val weeklyRate: Float,
    val monthlyRate: Float,
    val records: List<ScheduledOccurrence>
)

data class AnalyticsSnapshot(
    val timeframe: AnalyticsTimeframe,
    val dailyCompletionPct: Int,
    val weeklyCompletionPct: Int,
    val monthlyCompletionPct: Int,
    val overallConsistencyPct: Int,
    val totalScheduled: Int,
    val totalCompleted: Int,
    val totalSkipped: Int,
    val totalMissed: Int,
    val totalPending: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val trendPoints: List<DailyTrendPoint>,
    val heatmapCells: List<HeatmapDayCell>,
    val activityStats: List<ActivityAnalyticsItem>,
    val mostConsistentActivity: ActivityAnalyticsItem?,
    val leastConsistentActivity: ActivityAnalyticsItem?,
    val categoryStats: List<CategoryAnalyticsItem>,
    val allRecordsInTimeframe: List<ScheduledOccurrence>
)

object AnalyticsEngine {

    fun consistencyTierLabel(score: Int, hasData: Boolean): String {
        if (!hasData) return "No data"
        return when {
            score >= 90 -> "Excellent"
            score >= 75 -> "Strong"
            score >= 55 -> "Steady"
            score >= 30 -> "Building"
            else -> "Needs focus"
        }
    }

    fun compute(
        timeframe: AnalyticsTimeframe,
        activities: List<ActivityEntity>,
        categories: List<CategoryEntity>,
        occurrences: List<OccurrenceEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): AnalyticsSnapshot {
        val todayDay = DateTimeUtil.todayEpochDay(nowMillis)
        val categoryMap = categories.associateBy { it.id }

        val earliestStart = activities.minOfOrNull { it.startDateEpochDay } ?: todayDay
        val fromDay = when (val days = timeframe.days) {
            null -> earliestStart.coerceAtMost(todayDay)
            else -> maxOf(earliestStart, todayDay - (days - 1))
        }

        // Compute full history up to today (capped at 365 days for All-Time heatmap/streaks, or earliestStart if within 3 years)
        val historyFrom = maxOf(earliestStart, todayDay - 1095L)
        val allHistory = ScheduleEngine.buildOccurrencesForRange(
            fromEpochDay = historyFrom,
            toEpochDay = todayDay,
            activities = activities,
            categories = categoryMap,
            occurrences = occurrences,
            nowMillis = nowMillis
        )

        val timeframeRecords = allHistory.filter { it.effectiveDateEpochDay in fromDay..todayDay }

        // Evaluate daily, weekly, monthly rates from actual records
        val todayRecords = allHistory.filter { it.effectiveDateEpochDay == todayDay }
        val weekRecords = allHistory.filter { it.effectiveDateEpochDay in (todayDay - 6)..todayDay }
        val monthRecords = allHistory.filter { it.effectiveDateEpochDay in (todayDay - 29)..todayDay }

        val dailyPct = completionPercent(todayRecords)
        val weeklyPct = completionPercent(weekRecords)
        val monthlyPct = completionPercent(monthRecords)
        val overallPct = completionPercent(timeframeRecords)

        val totalCompleted = timeframeRecords.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
        val totalSkipped = timeframeRecords.count { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
        val totalMissed = timeframeRecords.count {
            it.displayStatus == DisplayOccurrenceStatus.MISSED || it.displayStatus == DisplayOccurrenceStatus.OVERDUE
        }
        val totalPending = timeframeRecords.count {
            it.displayStatus == DisplayOccurrenceStatus.PENDING || it.displayStatus == DisplayOccurrenceStatus.RESCHEDULED
        }
        val totalScheduled = timeframeRecords.size

        val (currentStreak, longestStreak) = computeOverallStreaks(allHistory, todayDay)

        // Build Trend Points
        val trendPoints = buildTrendPoints(timeframe, fromDay, todayDay, timeframeRecords)

        // Build 12-week (84-day) Calendar Heatmap ending on Sunday of current week or today
        val heatmapCells = buildHeatmapCells(todayDay, allHistory)

        // Activity-wise (Event-wise) stats
        val recordsByActivity = timeframeRecords.groupBy { it.activityId }
        val weekByActivity = weekRecords.groupBy { it.activityId }
        val monthByActivity = monthRecords.groupBy { it.activityId }
        val historyByActivity = allHistory.groupBy { it.activityId }
        val activityStats = activities.mapNotNull { activity ->
            val recs = recordsByActivity[activity.id].orEmpty()
            if (recs.isEmpty() && ActivityStatus.fromName(activity.status) == ActivityStatus.DISCONTINUED) {
                return@mapNotNull null
            }
            val comp = recs.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
            val skip = recs.count { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
            val miss = recs.count {
                it.displayStatus == DisplayOccurrenceStatus.MISSED || it.displayStatus == DisplayOccurrenceStatus.OVERDUE
            }
            val rate = completionRate(recs)
            val score = (rate * 100f).toInt().coerceIn(0, 100)
            val (curStr, longStr) = computeActivityStreaks(historyByActivity[activity.id].orEmpty(), todayDay)
            ActivityAnalyticsItem(
                activityId = activity.id,
                categoryId = activity.categoryId,
                name = activity.name,
                categoryName = categoryMap[activity.categoryId]?.name ?: "General",
                frequencySummary = ScheduleEngine.formatFrequencySummary(activity),
                iconKey = activity.iconKey,
                colorArgb = activity.colorArgb,
                status = ActivityStatus.fromName(activity.status),
                totalScheduled = recs.size,
                completed = comp,
                skipped = skip,
                missed = miss,
                completionRate = rate,
                consistencyScore = score,
                consistencyTier = consistencyTierLabel(score, recs.isNotEmpty()),
                weeklyScore = completionPercent(weekByActivity[activity.id].orEmpty()),
                monthlyScore = completionPercent(monthByActivity[activity.id].orEmpty()),
                currentStreak = curStr,
                longestStreak = longStr,
                records = recs.sortedByDescending { it.effectiveTimestampMillis }
            )
        }.sortedWith(
            compareByDescending<ActivityAnalyticsItem> { it.totalScheduled > 0 }
                .thenByDescending { it.consistencyScore }
                .thenByDescending { it.completed }
        )

        val eligibleForComparison = activityStats.filter { it.totalScheduled > 0 }
        val mostConsistent = eligibleForComparison.maxByOrNull { it.completionRate * 1000 + it.completed }
        val leastConsistent = if (eligibleForComparison.size >= 2) {
            eligibleForComparison.minByOrNull { it.completionRate * 1000 - it.missed }
        } else {
            eligibleForComparison.firstOrNull()
        }

        // Category-wise stats
        val recordsByCat = timeframeRecords.groupBy { it.categoryId }
        val weekByCat = weekRecords.groupBy { it.categoryId }
        val monthByCat = monthRecords.groupBy { it.categoryId }
        val activeActivitiesByCat = activities
            .filter { ActivityStatus.fromName(it.status) != ActivityStatus.DISCONTINUED }
            .groupBy { it.categoryId }
        val categoryStats = categories.map { cat ->
            val recs = recordsByCat[cat.id].orEmpty()
            val comp = recs.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
            val skip = recs.count { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
            val miss = recs.count {
                it.displayStatus == DisplayOccurrenceStatus.MISSED || it.displayStatus == DisplayOccurrenceStatus.OVERDUE
            }
            val rate = completionRate(recs)
            val score = (rate * 100f).toInt().coerceIn(0, 100)
            CategoryAnalyticsItem(
                categoryId = cat.id,
                name = cat.name,
                iconKey = cat.iconKey,
                colorArgb = cat.colorArgb,
                eventCount = activeActivitiesByCat[cat.id].orEmpty().size,
                totalScheduled = recs.size,
                completed = comp,
                skipped = skip,
                missed = miss,
                completionRate = rate,
                consistencyScore = score,
                consistencyTier = consistencyTierLabel(score, recs.isNotEmpty()),
                weeklyRate = completionRate(weekByCat[cat.id].orEmpty()),
                monthlyRate = completionRate(monthByCat[cat.id].orEmpty()),
                records = recs.sortedByDescending { it.effectiveTimestampMillis }
            )
        }.filter { it.totalScheduled > 0 || it.eventCount > 0 || categories.size <= 6 }
            .sortedWith(
                compareByDescending<CategoryAnalyticsItem> { it.totalScheduled > 0 }
                    .thenByDescending { it.consistencyScore }
                    .thenByDescending { it.completed }
            )

        return AnalyticsSnapshot(
            timeframe = timeframe,
            dailyCompletionPct = dailyPct,
            weeklyCompletionPct = weeklyPct,
            monthlyCompletionPct = monthlyPct,
            overallConsistencyPct = overallPct,
            totalScheduled = totalScheduled,
            totalCompleted = totalCompleted,
            totalSkipped = totalSkipped,
            totalMissed = totalMissed,
            totalPending = totalPending,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            trendPoints = trendPoints,
            heatmapCells = heatmapCells,
            activityStats = activityStats,
            mostConsistentActivity = mostConsistent,
            leastConsistentActivity = leastConsistent,
            categoryStats = categoryStats,
            allRecordsInTimeframe = timeframeRecords.sortedByDescending { it.effectiveTimestampMillis }
        )
    }

    /**
     * Denominator excludes explicitly SKIPPED and still-PENDING future items for today so consistency
     * reflects genuine completion accuracy without penalizing future-of-today or skipped items unfairly,
     * while missed/overdue count in denominator. If all items are skipped, rate is 0%.
     */
    fun completionRate(records: List<ScheduledOccurrence>): Float {
        if (records.isEmpty()) return 0f
        val completed = records.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
        val evaluated = records.count {
            it.displayStatus == DisplayOccurrenceStatus.COMPLETED ||
                it.displayStatus == DisplayOccurrenceStatus.MISSED ||
                it.displayStatus == DisplayOccurrenceStatus.OVERDUE
        }
        val denom = if (evaluated > 0) evaluated else records.size
        return if (denom == 0) 0f else (completed.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
    }

    fun completionPercent(records: List<ScheduledOccurrence>): Int =
        (completionRate(records) * 100f).toInt()

    private fun buildTrendPoints(
        timeframe: AnalyticsTimeframe,
        fromDay: Long,
        todayDay: Long,
        records: List<ScheduledOccurrence>
    ): List<DailyTrendPoint> {
        val byDay = records.groupBy { it.effectiveDateEpochDay }
        val spanDays = (todayDay - fromDay + 1).toInt().coerceAtLeast(1)

        return if (spanDays <= 14) {
            // Daily bars
            (fromDay..todayDay).map { day ->
                val dayRecs = byDay[day].orEmpty()
                val dow = DateTimeUtil.weekdayShort(DateTimeUtil.dayOfWeekFromEpochDay(day))
                DailyTrendPoint(
                    epochDay = day,
                    label = if (spanDays <= 7) dow else DateTimeUtil.civilFromDays(day).day.toString(),
                    totalScheduled = dayRecs.size,
                    completed = dayRecs.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED },
                    skipped = dayRecs.count { it.displayStatus == DisplayOccurrenceStatus.SKIPPED },
                    missed = dayRecs.count {
                        it.displayStatus == DisplayOccurrenceStatus.MISSED || it.displayStatus == DisplayOccurrenceStatus.OVERDUE
                    },
                    completionRate = completionRate(dayRecs),
                    records = dayRecs
                )
            }
        } else {
            // Bucket into ~10-12 clean bars for 30d / 90d / All-Time readability
            val bucketCount = if (timeframe == AnalyticsTimeframe.MONTH) 10 else 12
            val bucketSize = ((spanDays + bucketCount - 1) / bucketCount).coerceAtLeast(1)
            val points = mutableListOf<DailyTrendPoint>()
            var cursor = fromDay
            while (cursor <= todayDay) {
                val endBucket = minOf(todayDay, cursor + bucketSize - 1)
                val bucketRecs = (cursor..endBucket).flatMap { byDay[it].orEmpty() }
                points.add(
                    DailyTrendPoint(
                        epochDay = cursor,
                        label = DateTimeUtil.formatShortDate(cursor),
                        totalScheduled = bucketRecs.size,
                        completed = bucketRecs.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED },
                        skipped = bucketRecs.count { it.displayStatus == DisplayOccurrenceStatus.SKIPPED },
                        missed = bucketRecs.count {
                            it.displayStatus == DisplayOccurrenceStatus.MISSED || it.displayStatus == DisplayOccurrenceStatus.OVERDUE
                        },
                        completionRate = completionRate(bucketRecs),
                        records = bucketRecs
                    )
                )
                cursor = endBucket + 1
            }
            points
        }
    }

    private fun buildHeatmapCells(
        todayDay: Long,
        allHistory: List<ScheduledOccurrence>
    ): List<HeatmapDayCell> {
        val byDay = allHistory.groupBy { it.effectiveDateEpochDay }
        // 12 weeks (84 days) aligned cleanly to Monday..Sunday rows
        val todayDow = DateTimeUtil.dayOfWeekFromEpochDay(todayDay) // 0=Mon..6=Sun
        val startDay = todayDay - todayDow - (11 * 7)
        val endDay = startDay + (12 * 7) - 1
        return (startDay..endDay).map { day ->
            if (day > todayDay) {
                HeatmapDayCell(day, 0, 0, 0, 0, -1f, emptyList())
            } else {
                val recs = byDay[day].orEmpty()
                val comp = recs.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
                val skip = recs.count { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
                val miss = recs.count {
                    it.displayStatus == DisplayOccurrenceStatus.MISSED || it.displayStatus == DisplayOccurrenceStatus.OVERDUE
                }
                val intensity = if (recs.isEmpty()) -1f else completionRate(recs)
                HeatmapDayCell(
                    epochDay = day,
                    totalScheduled = recs.size,
                    completed = comp,
                    missed = miss,
                    skipped = skip,
                    intensity = intensity,
                    records = recs
                )
            }
        }
    }

    /**
     * Overall streak: consecutive scheduled days where at least 80% (or all completed if >=1)
     * of scheduled activities were completed without missing everything.
     * Today counts if already completed, and doesn't break yesterday's active streak if still pending.
     */
    private fun computeOverallStreaks(
        allHistory: List<ScheduledOccurrence>,
        todayDay: Long
    ): Pair<Int, Int> {
        val byDay = allHistory.groupBy { it.effectiveDateEpochDay }
        val scheduledDays = byDay.keys.sorted()
        if (scheduledDays.isEmpty()) return 0 to 0

        var longest = 0
        var running = 0
        for (day in scheduledDays) {
            val recs = byDay[day].orEmpty()
            val comp = recs.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
            val nonSkipped = recs.count { it.displayStatus != DisplayOccurrenceStatus.SKIPPED }
            if (nonSkipped == 0) continue // all skipped day doesn't break streak

            val isSuccess = comp > 0 && comp * 100 / nonSkipped >= 50
            if (isSuccess) {
                running++
                if (running > longest) longest = running
            } else if (day < todayDay) {
                running = 0
            }
        }

        // Compute current streak walking backwards from today
        var current = 0
        for (day in scheduledDays.reversed()) {
            val recs = byDay[day].orEmpty()
            val comp = recs.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
            val nonSkipped = recs.count { it.displayStatus != DisplayOccurrenceStatus.SKIPPED }
            if (nonSkipped == 0) continue

            val isSuccess = comp > 0 && comp * 100 / nonSkipped >= 50
            if (isSuccess) {
                current++
            } else if (day == todayDay) {
                // Today is still in progress; check yesterday
                continue
            } else {
                break
            }
        }
        return current to longest
    }

    private fun computeActivityStreaks(
        records: List<ScheduledOccurrence>,
        todayDay: Long
    ): Pair<Int, Int> {
        if (records.isEmpty()) return 0 to 0
        val sorted = records.sortedBy { it.effectiveDateEpochDay }
        var longest = 0
        var running = 0
        for (rec in sorted) {
            when (rec.displayStatus) {
                DisplayOccurrenceStatus.COMPLETED -> {
                    running++
                    if (running > longest) longest = running
                }
                DisplayOccurrenceStatus.SKIPPED -> { /* neutral */ }
                DisplayOccurrenceStatus.PENDING, DisplayOccurrenceStatus.RESCHEDULED -> {
                    if (rec.effectiveDateEpochDay < todayDay) running = 0
                }
                DisplayOccurrenceStatus.MISSED, DisplayOccurrenceStatus.OVERDUE -> {
                    if (rec.effectiveDateEpochDay < todayDay) running = 0
                }
            }
        }

        var current = 0
        for (rec in sorted.reversed()) {
            when (rec.displayStatus) {
                DisplayOccurrenceStatus.COMPLETED -> current++
                DisplayOccurrenceStatus.SKIPPED -> continue
                DisplayOccurrenceStatus.PENDING, DisplayOccurrenceStatus.RESCHEDULED -> {
                    if (rec.effectiveDateEpochDay == todayDay) continue else break
                }
                DisplayOccurrenceStatus.MISSED, DisplayOccurrenceStatus.OVERDUE -> {
                    if (rec.effectiveDateEpochDay == todayDay) continue else break
                }
            }
        }
        return current to longest
    }
}
