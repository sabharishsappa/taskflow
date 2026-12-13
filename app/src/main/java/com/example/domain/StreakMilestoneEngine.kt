package com.example.domain

import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.OccurrenceEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.FrequencyType

enum class StreakMilestone(
    val days: Int,
    val title: String,
    val shortTitle: String,
    val message: String
) {
    SPARK_3(
        days = 3,
        title = "3-Day Spark",
        shortTitle = "3d Spark",
        message = "Three consecutive days! Your daily momentum is officially underway."
    ),
    WEEK_7(
        days = 7,
        title = "1-Week Rhythm",
        shortTitle = "7d Rhythm",
        message = "A full week of showing up every single day. Fantastic consistency!"
    ),
    FORTNIGHT_14(
        days = 14,
        title = "2-Week Flow",
        shortTitle = "14d Flow",
        message = "Two unstoppable weeks in a row—this routine is firmly taking root."
    ),
    HABIT_21(
        days = 21,
        title = "21-Day Habit Lock",
        shortTitle = "21d Lock",
        message = "Three weeks strong! Showing up daily is becoming second nature."
    ),
    MONTH_30(
        days = 30,
        title = "30-Day Mastery",
        shortTitle = "30d Mastery",
        message = "An entire month of unbroken daily dedication. Truly inspiring!"
    ),
    TITAN_60(
        days = 60,
        title = "60-Day Titan",
        shortTitle = "60d Titan",
        message = "Two solid months without breaking your chain. Unstoppable focus!"
    ),
    CENTURY_100(
        days = 100,
        title = "Century Club",
        shortTitle = "100d Century",
        message = "100 consecutive days of daily discipline. Legendary achievement!"
    ),
    YEAR_365(
        days = 365,
        title = "Year-Round Legend",
        shortTitle = "365d Legend",
        message = "365 days in a row—an entire year of extraordinary consistency!"
    );

    companion object {
        fun exactForDays(days: Int): StreakMilestone? =
            entries.firstOrNull { it.days == days }

        fun nextAfter(currentStreak: Int): StreakMilestone? =
            entries.firstOrNull { it.days > currentStreak }

        fun achievedUpTo(bestStreak: Int): List<StreakMilestone> =
            entries.filter { it.days <= bestStreak }
    }
}

data class HabitStreakInfo(
    val activityId: Long,
    val activityName: String,
    val categoryName: String,
    val iconKey: String,
    val colorArgb: Long,
    val isDailyRecurring: Boolean,
    val currentStreak: Int,
    val longestStreak: Int,
    val completedToday: Boolean,
    val nextMilestone: StreakMilestone?,
    val achievedMilestones: List<StreakMilestone>
) {
    val progressToNextMilestone: Float
        get() {
            val next = nextMilestone ?: return 1f
            val prevDays = StreakMilestone.entries
                .lastOrNull { it.days <= currentStreak }
                ?.days ?: 0
            val span = (next.days - prevDays).coerceAtLeast(1)
            return ((currentStreak - prevDays).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }

    val daysRemainingToNext: Int
        get() = ((nextMilestone?.days ?: currentStreak) - currentStreak).coerceAtLeast(0)
}

data class MilestoneCelebrationEvent(
    val activityId: Long,
    val activityName: String,
    val categoryName: String,
    val iconKey: String,
    val colorArgb: Long,
    val streakDays: Int,
    val longestStreak: Int,
    val milestone: StreakMilestone,
    val isNewPersonalBest: Boolean
)

object StreakMilestoneEngine {

    /**
     * Returns true when an activity recurs every single calendar day.
     */
    fun isDailyRecurring(activity: ActivityEntity): Boolean {
        return when (FrequencyType.fromName(activity.frequencyType)) {
            FrequencyType.DAILY -> true
            FrequencyType.CUSTOM_INTERVAL -> activity.intervalDays.coerceAtLeast(1) == 1
            FrequencyType.SELECTED_WEEKDAYS -> (activity.weekdaysMask and 0b1111111) == 0b1111111
            else -> false
        }
    }

    /**
     * Computes live streak counters and milestone progress for every daily recurring habit.
     */
    fun computeDailyHabitStreaks(
        activities: List<ActivityEntity>,
        categories: Map<Long, CategoryEntity>,
        occurrences: List<OccurrenceEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<Long, HabitStreakInfo> {
        val dailyActivities = activities.filter {
            ActivityStatus.fromName(it.status) != ActivityStatus.DISCONTINUED && isDailyRecurring(it)
        }
        if (dailyActivities.isEmpty()) return emptyMap()

        val todayDay = DateTimeUtil.todayEpochDay(nowMillis)
        val earliestStart = dailyActivities.minOf { it.startDateEpochDay }
        val fromDay = maxOf(earliestStart, todayDay - 400L)

        val history = ScheduleEngine.buildOccurrencesForRange(
            fromEpochDay = fromDay,
            toEpochDay = todayDay,
            activities = dailyActivities,
            categories = categories,
            occurrences = occurrences,
            nowMillis = nowMillis
        )
        val byActivity = history.groupBy { it.activityId }

        return dailyActivities.associate { act ->
            val records = byActivity[act.id].orEmpty().sortedBy { it.effectiveDateEpochDay }
            val (current, longest, doneToday) = calculateStreaks(records, todayDay)
            val best = maxOf(current, longest)
            act.id to HabitStreakInfo(
                activityId = act.id,
                activityName = act.name,
                categoryName = categories[act.categoryId]?.name ?: "General",
                iconKey = act.iconKey,
                colorArgb = act.colorArgb,
                isDailyRecurring = true,
                currentStreak = current,
                longestStreak = best,
                completedToday = doneToday,
                nextMilestone = StreakMilestone.nextAfter(current),
                achievedMilestones = StreakMilestone.achievedUpTo(best)
            )
        }
    }

    fun computeSingleHabitStreak(
        activity: ActivityEntity,
        category: CategoryEntity?,
        occurrences: List<OccurrenceEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): HabitStreakInfo? {
        if (!isDailyRecurring(activity)) return null
        val map = if (category != null) mapOf(category.id to category) else emptyMap()
        return computeDailyHabitStreaks(
            activities = listOf(activity),
            categories = map,
            occurrences = occurrences.filter { it.activityId == activity.id },
            nowMillis = nowMillis
        )[activity.id]
    }

    private data class StreakTriplet(
        val current: Int,
        val longest: Int,
        val completedToday: Boolean
    )

    private fun calculateStreaks(
        sortedRecords: List<com.example.data.model.ScheduledOccurrence>,
        todayDay: Long
    ): StreakTriplet {
        if (sortedRecords.isEmpty()) return StreakTriplet(0, 0, false)

        // Group by day in case a rescheduled occurrence landed on the same day
        val byDay = sortedRecords.groupBy { it.effectiveDateEpochDay }
        val days = byDay.keys.sorted()

        var longest = 0
        var running = 0
        for (day in days) {
            val dayRecs = byDay[day].orEmpty()
            val anyCompleted = dayRecs.any { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
            val allSkipped = dayRecs.isNotEmpty() && dayRecs.all { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
            when {
                anyCompleted -> {
                    running++
                    if (running > longest) longest = running
                }
                allSkipped -> {
                    // Explicitly skipped day does not break streak
                }
                day < todayDay -> {
                    running = 0
                }
            }
        }

        var current = 0
        for (day in days.reversed()) {
            val dayRecs = byDay[day].orEmpty()
            val anyCompleted = dayRecs.any { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
            val allSkipped = dayRecs.isNotEmpty() && dayRecs.all { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
            when {
                anyCompleted -> current++
                allSkipped -> continue
                day == todayDay -> continue // Today still in progress; preserve yesterday's active streak
                else -> break
            }
        }

        val completedToday = byDay[todayDay].orEmpty()
            .any { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }

        return StreakTriplet(current, maxOf(longest, current), completedToday)
    }
}
