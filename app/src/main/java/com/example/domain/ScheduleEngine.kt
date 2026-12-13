package com.example.domain

import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.OccurrenceEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.FrequencyType
import com.example.data.model.OccurrenceRecordStatus
import com.example.data.model.ScheduledOccurrence

/**
 * Pure, deterministic scheduling engine.
 * Combines recurring activity rules with materialized [OccurrenceEntity] overrides
 * to guarantee zero duplicate occurrences, exact rescheduling across dates, and fast
 * multi-year generation without database bloat.
 */
object ScheduleEngine {

    fun isScheduledOnOriginalDay(activity: ActivityEntity, epochDay: Long): Boolean {
        if (epochDay < activity.startDateEpochDay) return false
        val endLimit = activity.endDateEpochDay
        if (endLimit != null && epochDay > endLimit) return false

        val status = ActivityStatus.fromName(activity.status)
        val discontinuedDay = activity.discontinuedAtEpochDay
        if (status == ActivityStatus.DISCONTINUED && discontinuedDay != null && epochDay > discontinuedDay) {
            return false
        }

        val freq = FrequencyType.fromName(activity.frequencyType)
        val diffDays = epochDay - activity.startDateEpochDay
        return when (freq) {
            FrequencyType.DAILY -> true
            FrequencyType.SELECTED_WEEKDAYS -> {
                val dow = DateTimeUtil.dayOfWeekFromEpochDay(epochDay)
                (activity.weekdaysMask and (1 shl dow)) != 0
            }
            FrequencyType.ALTERNATE_DAYS -> diffDays % 2L == 0L
            FrequencyType.WEEKLY -> {
                val startDow = DateTimeUtil.dayOfWeekFromEpochDay(activity.startDateEpochDay)
                val targetDow = if (activity.weekdaysMask in 1..127) {
                    (0..6).firstOrNull { (activity.weekdaysMask and (1 shl it)) != 0 } ?: startDow
                } else {
                    startDow
                }
                DateTimeUtil.dayOfWeekFromEpochDay(epochDay) == targetDow
            }
            FrequencyType.MONTHLY -> {
                val civil = DateTimeUtil.civilFromDays(epochDay)
                val maxDayInMonth = DateTimeUtil.daysInMonth(civil.year, civil.month)
                val targetDay = activity.dayOfMonth.coerceIn(1, maxDayInMonth)
                civil.day == targetDay
            }
            FrequencyType.CUSTOM_INTERVAL -> {
                val interval = activity.intervalDays.coerceAtLeast(1).toLong()
                diffDays % interval == 0L
            }
        }
    }

    fun formatFrequencySummary(activity: ActivityEntity): String {
        return when (FrequencyType.fromName(activity.frequencyType)) {
            FrequencyType.DAILY -> "Daily"
            FrequencyType.SELECTED_WEEKDAYS -> DateTimeUtil.formatWeekdaysMask(activity.weekdaysMask)
            FrequencyType.ALTERNATE_DAYS -> "Every 2 days"
            FrequencyType.WEEKLY -> {
                val dow = (0..6).firstOrNull { (activity.weekdaysMask and (1 shl it)) != 0 }
                    ?: DateTimeUtil.dayOfWeekFromEpochDay(activity.startDateEpochDay)
                "Weekly · ${DateTimeUtil.weekdayShort(dow)}"
            }
            FrequencyType.MONTHLY -> "Monthly · Day ${activity.dayOfMonth.coerceIn(1, 31)}"
            FrequencyType.CUSTOM_INTERVAL -> {
                val n = activity.intervalDays.coerceAtLeast(1)
                if (n == 1) "Daily" else "Every $n days"
            }
        }
    }

    fun parseReminderOffsets(csv: String): List<Int> {
        if (csv.isBlank()) return listOf(0)
        return csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it >= 0 }
            .distinct()
            .sorted()
            .ifEmpty { listOf(0) }
    }

    /**
     * Builds the chronological Daily Timeline for [targetEpochDay].
     * - Includes activities scheduled for [targetEpochDay] (unless rescheduled to a different day).
     * - Includes occurrences rescheduled *onto* [targetEpochDay] from another day.
     * - Preserves historical completed/skipped/missed records for discontinued activities.
     * - Excludes paused activities for future days unless a materialized record exists.
     */
    fun buildTimelineForDate(
        targetEpochDay: Long,
        activities: List<ActivityEntity>,
        categories: Map<Long, CategoryEntity>,
        occurrences: List<OccurrenceEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScheduledOccurrence> {
        val todayDay = DateTimeUtil.todayEpochDay(nowMillis)
        val activityById = activities.associateBy { it.id }
        val occurrenceByKey = occurrences.associateBy { it.activityId to it.originalDateEpochDay }
        val resultMap = LinkedHashMap<Pair<Long, Long>, ScheduledOccurrence>()

        // 1. All materialized occurrences whose effectiveDateEpochDay == targetEpochDay
        for (occ in occurrences) {
            if (occ.effectiveDateEpochDay != targetEpochDay) continue
            val activity = activityById[occ.activityId] ?: continue
            val resolved = resolveOccurrence(
                activity = activity,
                category = categories[activity.categoryId],
                originalDateEpochDay = occ.originalDateEpochDay,
                record = occ,
                todayEpochDay = todayDay,
                nowMillis = nowMillis
            )
            resultMap[activity.id to occ.originalDateEpochDay] = resolved
        }

        // 2. Virtual scheduled occurrences for targetEpochDay that weren't moved to another day
        for (activity in activities) {
            val status = ActivityStatus.fromName(activity.status)
            val existingRecord = occurrenceByKey[activity.id to targetEpochDay]

            // If this occurrence was moved to a DIFFERENT day, do not duplicate it here
            if (existingRecord != null && existingRecord.effectiveDateEpochDay != targetEpochDay) {
                continue
            }

            if (!isScheduledOnOriginalDay(activity, targetEpochDay)) continue

            // Paused activities don't generate unrecorded occurrences for today/future
            if (status == ActivityStatus.PAUSED && existingRecord == null && targetEpochDay >= todayDay) {
                continue
            }
            // Discontinued activities without record don't generate after discontinuedAtEpochDay
            if (status == ActivityStatus.DISCONTINUED && existingRecord == null) {
                val cutoff = activity.discontinuedAtEpochDay ?: (todayDay - 1)
                if (targetEpochDay > cutoff) continue
            }

            val key = activity.id to targetEpochDay
            if (!resultMap.containsKey(key)) {
                resultMap[key] = resolveOccurrence(
                    activity = activity,
                    category = categories[activity.categoryId],
                    originalDateEpochDay = targetEpochDay,
                    record = existingRecord,
                    todayEpochDay = todayDay,
                    nowMillis = nowMillis
                )
            }
        }

        return resultMap.values.sortedWith(
            compareBy<ScheduledOccurrence>(
                { it.isFlexibleTime && it.effectiveHour == null },
                { it.effectiveTimestampMillis },
                { it.activityName.lowercase() }
            )
        )
    }

    /**
     * Continuously updating rolling queue of the next [limit] scheduled, uncompleted, non-skipped
     * events across all ACTIVE activities in chronological order.
     * Includes today's overdue/pending occurrences plus upcoming occurrences over [maxHorizonDays].
     */
    fun buildUpcomingQueue(
        limit: Int,
        activities: List<ActivityEntity>,
        categories: Map<Long, CategoryEntity>,
        occurrences: List<OccurrenceEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        maxHorizonDays: Int = 180,
        startEpochDay: Long? = null
    ): List<ScheduledOccurrence> {
        val safeLimit = limit.coerceIn(1, 50)
        val todayDay = DateTimeUtil.todayEpochDay(nowMillis)
        val effectiveStartDay = maxOf(todayDay, startEpochDay ?: todayDay)
        val activeActivities = activities.filter {
            ActivityStatus.fromName(it.status) == ActivityStatus.ACTIVE
        }
        if (activeActivities.isEmpty()) return emptyList()

        val activeById = activeActivities.associateBy { it.id }
        val occurrenceByKey = occurrences.associateBy { it.activityId to it.originalDateEpochDay }
        val candidates = LinkedHashMap<Pair<Long, Long>, ScheduledOccurrence>()

        // 1. Add materialized PENDING / RESCHEDULED occurrences on effectiveStartDay or future
        for (occ in occurrences) {
            val activity = activeById[occ.activityId] ?: continue
            val recStatus = OccurrenceRecordStatus.fromName(occ.status)
            if (recStatus == OccurrenceRecordStatus.COMPLETED || recStatus == OccurrenceRecordStatus.SKIPPED) {
                continue
            }
            if (occ.effectiveDateEpochDay < effectiveStartDay) continue
            val resolved = resolveOccurrence(
                activity = activity,
                category = categories[activity.categoryId],
                originalDateEpochDay = occ.originalDateEpochDay,
                record = occ,
                todayEpochDay = todayDay,
                nowMillis = nowMillis
            )
            candidates[activity.id to occ.originalDateEpochDay] = resolved
        }

        // 2. Scan forward day by day until we have plenty of candidates to guarantee chronological top-N
        val endHorizon = effectiveStartDay + maxHorizonDays
        var day = effectiveStartDay
        while (day <= endHorizon) {
            for (activity in activeActivities) {
                if (!isScheduledOnOriginalDay(activity, day)) continue
                val key = activity.id to day
                val existing = occurrenceByKey[key]
                if (existing != null) {
                    val recStatus = OccurrenceRecordStatus.fromName(existing.status)
                    if (recStatus == OccurrenceRecordStatus.COMPLETED || recStatus == OccurrenceRecordStatus.SKIPPED) {
                        continue
                    }
                    // Already added above if effectiveDate >= effectiveStartDay
                    continue
                }
                val resolved = resolveOccurrence(
                    activity = activity,
                    category = categories[activity.categoryId],
                    originalDateEpochDay = day,
                    record = null,
                    todayEpochDay = todayDay,
                    nowMillis = nowMillis
                )
                candidates[key] = resolved
            }

            // Early exit optimization: once we have >= safeLimit items strictly on or before `day`,
            // no future day (day + 1..) can sort earlier than items on `day` (except materialized reschedules already added!)
            val itemsUpToThisDay = candidates.values.count { it.effectiveDateEpochDay <= day }
            if (itemsUpToThisDay >= safeLimit && day > effectiveStartDay) {
                break
            }
            day++
        }

        return candidates.values
            .sortedWith(
                compareBy<ScheduledOccurrence>(
                    { it.effectiveDateEpochDay },
                    { it.isFlexibleTime && it.effectiveHour == null },
                    { it.effectiveTimestampMillis },
                    { it.activityName.lowercase() }
                )
            )
            .take(safeLimit)
    }

    /**
     * Generates all occurrences whose effective date falls within [fromEpochDay, toEpochDay] inclusive.
     * Used by [AnalyticsEngine] so every scheduled occurrence is counted accurately and at most once.
     */
    fun buildOccurrencesForRange(
        fromEpochDay: Long,
        toEpochDay: Long,
        activities: List<ActivityEntity>,
        categories: Map<Long, CategoryEntity>,
        occurrences: List<OccurrenceEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScheduledOccurrence> {
        if (fromEpochDay > toEpochDay) return emptyList()
        val todayDay = DateTimeUtil.todayEpochDay(nowMillis)
        val activityById = activities.associateBy { it.id }
        val occurrenceByKey = occurrences.associateBy { it.activityId to it.originalDateEpochDay }
        val resultMap = LinkedHashMap<Pair<Long, Long>, ScheduledOccurrence>()

        // Materialized occurrences landing in range
        for (occ in occurrences) {
            if (occ.effectiveDateEpochDay !in fromEpochDay..toEpochDay) continue
            val activity = activityById[occ.activityId] ?: continue
            resultMap[activity.id to occ.originalDateEpochDay] = resolveOccurrence(
                activity = activity,
                category = categories[activity.categoryId],
                originalDateEpochDay = occ.originalDateEpochDay,
                record = occ,
                todayEpochDay = todayDay,
                nowMillis = nowMillis
            )
        }

        // Virtual scheduled occurrences in range
        for (activity in activities) {
            val status = ActivityStatus.fromName(activity.status)
            val start = maxOf(fromEpochDay, activity.startDateEpochDay)
            var end = toEpochDay
            activity.endDateEpochDay?.let { end = minOf(end, it) }
            if (status == ActivityStatus.DISCONTINUED) {
                val cutoff = activity.discontinuedAtEpochDay ?: (todayDay - 1)
                end = minOf(end, cutoff)
            }
            if (status == ActivityStatus.PAUSED) {
                end = minOf(end, todayDay - 1)
            }
            if (start > end) continue

            var day = start
            while (day <= end) {
                if (isScheduledOnOriginalDay(activity, day)) {
                    val key = activity.id to day
                    val existing = occurrenceByKey[key]
                    if (existing == null) {
                        resultMap[key] = resolveOccurrence(
                            activity = activity,
                            category = categories[activity.categoryId],
                            originalDateEpochDay = day,
                            record = null,
                            todayEpochDay = todayDay,
                            nowMillis = nowMillis
                        )
                    } else if (existing.effectiveDateEpochDay in fromEpochDay..toEpochDay && !resultMap.containsKey(key)) {
                        resultMap[key] = resolveOccurrence(
                            activity = activity,
                            category = categories[activity.categoryId],
                            originalDateEpochDay = day,
                            record = existing,
                            todayEpochDay = todayDay,
                            nowMillis = nowMillis
                        )
                    }
                }
                day++
            }
        }

        return resultMap.values.sortedBy { it.effectiveTimestampMillis }
    }

    fun resolveOccurrence(
        activity: ActivityEntity,
        category: CategoryEntity?,
        originalDateEpochDay: Long,
        record: OccurrenceEntity?,
        todayEpochDay: Long,
        nowMillis: Long
    ): ScheduledOccurrence {
        val effDate = record?.effectiveDateEpochDay ?: originalDateEpochDay
        val effHour = record?.effectiveHour ?: activity.scheduledHour
        val effMinute = record?.effectiveMinute ?: activity.scheduledMinute
        val isFlex = activity.isFlexibleTime && record?.effectiveHour == null
        val effMillis = if (isFlex || effHour == null || effMinute == null) {
            DateTimeUtil.endOfDayMillis(effDate)
        } else {
            DateTimeUtil.epochMillisFor(effDate, effHour, effMinute)
        }

        val recStatus = record?.let { OccurrenceRecordStatus.fromName(it.status) }
            ?: OccurrenceRecordStatus.PENDING
        val wasRescheduled = record?.wasRescheduled == true ||
            (record != null && (record.effectiveDateEpochDay != originalDateEpochDay ||
                record.effectiveHour != activity.scheduledHour ||
                record.effectiveMinute != activity.scheduledMinute))

        val displayStatus = when (recStatus) {
            OccurrenceRecordStatus.COMPLETED -> DisplayOccurrenceStatus.COMPLETED
            OccurrenceRecordStatus.SKIPPED -> DisplayOccurrenceStatus.SKIPPED
            OccurrenceRecordStatus.RESCHEDULED -> {
                when {
                    effDate < todayEpochDay -> DisplayOccurrenceStatus.MISSED
                    effDate == todayEpochDay && !isFlex && effMillis < nowMillis -> DisplayOccurrenceStatus.OVERDUE
                    else -> DisplayOccurrenceStatus.RESCHEDULED
                }
            }
            OccurrenceRecordStatus.PENDING -> {
                when {
                    effDate < todayEpochDay -> DisplayOccurrenceStatus.MISSED
                    effDate == todayEpochDay && !isFlex && effMillis < nowMillis -> DisplayOccurrenceStatus.OVERDUE
                    else -> DisplayOccurrenceStatus.PENDING
                }
            }
        }

        return ScheduledOccurrence(
            activityId = activity.id,
            activityName = activity.name,
            activityNotes = activity.notes,
            categoryId = activity.categoryId,
            categoryName = category?.name ?: "General",
            iconKey = activity.iconKey,
            colorArgb = activity.colorArgb,
            originalDateEpochDay = originalDateEpochDay,
            effectiveDateEpochDay = effDate,
            scheduledHour = activity.scheduledHour,
            scheduledMinute = activity.scheduledMinute,
            effectiveHour = effHour,
            effectiveMinute = effMinute,
            isFlexibleTime = isFlex,
            displayStatus = displayStatus,
            recordStatus = recStatus,
            wasRescheduled = wasRescheduled,
            completedAtMillis = record?.completedAtMillis,
            effectiveTimestampMillis = effMillis,
            activityStatus = ActivityStatus.fromName(activity.status),
            frequencySummary = formatFrequencySummary(activity)
        )
    }
}
