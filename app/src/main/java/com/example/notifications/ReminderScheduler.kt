package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.OccurrenceEntity
import com.example.data.model.DateTimeUtil
import com.example.domain.ScheduleEngine

class ReminderScheduler(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "cadence_reminders"
        const val TIMELINE_CHANNEL_ID = "cadence_always_on_timeline"
        const val ONGOING_TIMELINE_NOTIFICATION_ID = 9001
        private const val TIMELINE_REFRESH_REQUEST_CODE = 9002

        const val ACTION_REMINDER_FIRE = "com.example.cadence.ACTION_REMINDER_FIRE"
        const val ACTION_MARK_COMPLETE = "com.example.cadence.ACTION_MARK_COMPLETE"
        const val ACTION_SNOOZE_15M = "com.example.cadence.ACTION_SNOOZE_15M"
        const val ACTION_REFRESH_TIMELINE = "com.example.cadence.ACTION_REFRESH_TIMELINE"

        const val EXTRA_ACTIVITY_ID = "extra_activity_id"
        const val EXTRA_ORIGINAL_DAY = "extra_original_day"
        const val EXTRA_OFFSET_MINUTES = "extra_offset_minutes"
        const val EXTRA_ACTIVITY_NAME = "extra_activity_name"
        const val EXTRA_CATEGORY_NAME = "extra_category_name"
        const val EXTRA_SCHEDULED_TIME_LABEL = "extra_scheduled_time_label"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_OPEN_RESCHEDULE = "extra_open_reschedule"

        private const val PREFS_NAME = "cadence_alarm_registry"
        private const val KEY_ACTIVE_CODES = "active_request_codes"
        private const val MAX_SCHEDULED_ALARMS = 32

        fun computeRequestCode(activityId: Long, originalDateEpochDay: Long, offsetMinutes: Int): Int {
            var hash = 17
            hash = 31 * hash + activityId.hashCode()
            hash = 31 * hash + originalDateEpochDay.hashCode()
            hash = 31 * hash + offsetMinutes
            return (hash and 0x7FFFFFFF).coerceAtLeast(100)
        }

        fun computeNotificationId(activityId: Long, originalDateEpochDay: Long): Int {
            var hash = 23
            hash = 31 * hash + activityId.hashCode()
            hash = 31 * hash + originalDateEpochDay.hashCode()
            return (hash and 0x7FFFFFFF).coerceAtLeast(1000)
        }
    }

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private val registryPrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_desc)
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
            if (manager.getNotificationChannel(TIMELINE_CHANNEL_ID) == null) {
                val timelineChannel = NotificationChannel(
                    TIMELINE_CHANNEL_ID,
                    context.getString(R.string.timeline_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.timeline_notification_channel_desc)
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(timelineChannel)
            }
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun cancelNotification(activityId: Long, originalDateEpochDay: Long) {
        val notifId = computeNotificationId(activityId, originalDateEpochDay)
        NotificationManagerCompat.from(context).cancel(notifId)
    }

    fun cancelAllScheduledAlarms() {
        val am = alarmManager ?: return
        val previousCodes = registryPrefs.getStringSet(KEY_ACTIVE_CODES, emptySet()).orEmpty()
        for (codeStr in previousCodes) {
            val code = codeStr.toIntOrNull() ?: continue
            val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
                action = ACTION_REMINDER_FIRE
            }
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
        registryPrefs.edit().putStringSet(KEY_ACTIVE_CODES, emptySet()).apply()
    }

    /**
     * Reconciles all pending alarms for upcoming active occurrences.
     * Guarantees no duplicates and automatically cancels alarms for completed, skipped,
     * paused, discontinued, or rescheduled occurrences.
     */
    fun syncUpcomingAlarms(
        activities: List<ActivityEntity>,
        categories: List<CategoryEntity>,
        occurrences: List<OccurrenceEntity>,
        globallyEnabled: Boolean,
        use24HourFormat: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        ensureNotificationChannel()
        cancelAllScheduledAlarms()
        if (!globallyEnabled) return
        val am = alarmManager ?: return

        val categoryMap = categories.associateBy { it.id }
        val activityMap = activities.associateBy { it.id }
        val upcoming = ScheduleEngine.buildUpcomingQueue(
            limit = 25,
            activities = activities,
            categories = categoryMap,
            occurrences = occurrences,
            nowMillis = nowMillis,
            maxHorizonDays = 30
        )

        val scheduledCodes = mutableSetOf<String>()
        for (occ in upcoming) {
            if (scheduledCodes.size >= MAX_SCHEDULED_ALARMS) break
            val activity = activityMap[occ.activityId] ?: continue
            if (!activity.reminderEnabled) continue
            if (occ.isFlexibleTime && occ.effectiveHour == null) continue

            val offsets = ScheduleEngine.parseReminderOffsets(activity.reminderOffsetsCsv)
            val timeLabel = DateTimeUtil.formatTime(occ.effectiveHour, occ.effectiveMinute, use24HourFormat)

            for (offsetMin in offsets) {
                if (scheduledCodes.size >= MAX_SCHEDULED_ALARMS) break
                val triggerMillis = occ.effectiveTimestampMillis - offsetMin * 60_000L
                if (triggerMillis <= nowMillis + 2_000L) continue

                val requestCode = computeRequestCode(occ.activityId, occ.originalDateEpochDay, offsetMin)
                if (!scheduledCodes.add(requestCode.toString())) continue

                val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
                    action = ACTION_REMINDER_FIRE
                    putExtra(EXTRA_ACTIVITY_ID, occ.activityId)
                    putExtra(EXTRA_ORIGINAL_DAY, occ.originalDateEpochDay)
                    putExtra(EXTRA_OFFSET_MINUTES, offsetMin)
                    putExtra(EXTRA_ACTIVITY_NAME, occ.activityName)
                    putExtra(EXTRA_CATEGORY_NAME, occ.categoryName)
                    putExtra(EXTRA_SCHEDULED_TIME_LABEL, timeLabel)
                }

                val pi = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                scheduleAlarmSafely(am, triggerMillis, pi)
            }
        }

        registryPrefs.edit().putStringSet(KEY_ACTIVE_CODES, scheduledCodes).apply()
    }

    private fun scheduleAlarmSafely(am: AlarmManager, triggerMillis: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
                }
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
    }

    fun showReminderNotification(
        activityId: Long,
        originalDateEpochDay: Long,
        activityName: String,
        categoryName: String,
        timeLabel: String,
        offsetMinutes: Int
    ) {
        ensureNotificationChannel()
        if (!hasNotificationPermission()) return

        val notificationId = computeNotificationId(activityId, originalDateEpochDay)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completeIntent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            action = ACTION_MARK_COMPLETE
            putExtra(EXTRA_ACTIVITY_ID, activityId)
            putExtra(EXTRA_ORIGINAL_DAY, originalDateEpochDay)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val completePi = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            action = ACTION_SNOOZE_15M
            putExtra(EXTRA_ACTIVITY_ID, activityId)
            putExtra(EXTRA_ORIGINAL_DAY, originalDateEpochDay)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            notificationId + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rescheduleIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_RESCHEDULE, true)
            putExtra(EXTRA_ACTIVITY_ID, activityId)
            putExtra(EXTRA_ORIGINAL_DAY, originalDateEpochDay)
        }
        val reschedulePi = PendingIntent.getActivity(
            context,
            notificationId + 3,
            rescheduleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitle = if (offsetMinutes > 0) {
            "$categoryName · Starting in $offsetMinutes min ($timeLabel)"
        } else {
            "$categoryName · Scheduled for $timeLabel"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(activityName)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "Complete", completePi)
            .addAction(0, "Snooze 15m", snoozePi)
            .addAction(0, "Reschedule", reschedulePi)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    fun sendTestNotification(): Boolean {
        ensureNotificationChannel()
        if (!hasNotificationPermission()) return false
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            9990,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Cadence Reminders Active")
            .setContentText("Your local habit reminders are configured and ready.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(9990, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelAlwaysOnTimelineNotification() {
        NotificationManagerCompat.from(context).cancel(ONGOING_TIMELINE_NOTIFICATION_ID)
        val am = alarmManager ?: return
        val refreshIntent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            action = ACTION_REFRESH_TIMELINE
        }
        val pi = PendingIntent.getBroadcast(
            context,
            TIMELINE_REFRESH_REQUEST_CODE,
            refreshIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    /**
     * Posts or updates the persistent silent "Always-On Timeline" notification in the Android
     * notification shade and lock screen so the user always sees their upcoming events at a glance.
     */
    fun updateAlwaysOnTimelineNotification(
        activities: List<ActivityEntity>,
        categories: List<CategoryEntity>,
        occurrences: List<OccurrenceEntity>,
        enabled: Boolean,
        use24HourFormat: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        ensureNotificationChannel()
        if (!enabled) {
            cancelAlwaysOnTimelineNotification()
            return
        }
        if (!hasNotificationPermission()) return

        val categoryMap = categories.associateBy { it.id }
        val today = DateTimeUtil.todayEpochDay(nowMillis)
        val upcoming = ScheduleEngine.buildUpcomingQueue(
            limit = 5,
            activities = activities,
            categories = categoryMap,
            occurrences = occurrences,
            nowMillis = nowMillis,
            maxHorizonDays = 30
        )
        val todayItems = ScheduleEngine.buildTimelineForDate(
            targetEpochDay = today,
            activities = activities,
            categories = categoryMap,
            occurrences = occurrences,
            nowMillis = nowMillis
        )
        val completedToday = todayItems.count {
            it.displayStatus == com.example.data.model.DisplayOccurrenceStatus.COMPLETED
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            ONGOING_TIMELINE_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val next = upcoming.firstOrNull()
        val contentTitle: String
        val contentText: String
        if (next != null) {
            val nextTimeLabel = DateTimeUtil.formatTime(
                next.effectiveHour,
                next.effectiveMinute,
                use24HourFormat
            )
            val nextDayPrefix = when (next.effectiveDateEpochDay - today) {
                0L -> ""
                1L -> "Tomorrow · "
                else -> "${DateTimeUtil.formatShortDate(next.effectiveDateEpochDay)} · "
            }
            val overdueTag = if (next.displayStatus == com.example.data.model.DisplayOccurrenceStatus.OVERDUE) {
                "Overdue · "
            } else ""
            contentTitle = "Next: ${next.activityName}"
            contentText = buildString {
                append(overdueTag)
                append(nextDayPrefix)
                append(nextTimeLabel)
                append(" · ")
                append(next.categoryName)
                if (upcoming.size > 1) {
                    append("  (+${upcoming.size - 1} more)")
                }
            }
        } else {
            contentTitle = "Cadence Timeline"
            contentText = if (activities.isEmpty()) {
                "Tap to add your daily activities"
            } else {
                "All caught up for now · $completedToday/${todayItems.size} done today"
            }
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("Upcoming Timeline")
            .setSummaryText(
                if (todayItems.isNotEmpty()) "$completedToday of ${todayItems.size} completed today"
                else "Cadence"
            )

        if (upcoming.isEmpty()) {
            inboxStyle.addLine(contentText)
        } else {
            upcoming.forEach { occ ->
                val timeLabel = DateTimeUtil.formatTime(
                    occ.effectiveHour,
                    occ.effectiveMinute,
                    use24HourFormat
                )
                val dayTag = when (occ.effectiveDateEpochDay - today) {
                    0L -> ""
                    1L -> "Tmrw "
                    else -> "${DateTimeUtil.formatShortDate(occ.effectiveDateEpochDay)} "
                }
                val marker = if (occ.displayStatus == com.example.data.model.DisplayOccurrenceStatus.OVERDUE) {
                    "!"
                } else "•"
                inboxStyle.addLine("$marker $dayTag$timeLabel — ${occ.activityName} (${occ.categoryName})")
            }
        }

        val builder = NotificationCompat.Builder(context, TIMELINE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(contentPi)

        // Quick actions on the #1 upcoming event right from the notification shade
        if (next != null) {
            val completeIntent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
                action = ACTION_MARK_COMPLETE
                putExtra(EXTRA_ACTIVITY_ID, next.activityId)
                putExtra(EXTRA_ORIGINAL_DAY, next.originalDateEpochDay)
                putExtra(EXTRA_NOTIFICATION_ID, ONGOING_TIMELINE_NOTIFICATION_ID)
            }
            val completePi = PendingIntent.getBroadcast(
                context,
                ONGOING_TIMELINE_NOTIFICATION_ID + 10,
                completeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val snoozeIntent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
                action = ACTION_SNOOZE_15M
                putExtra(EXTRA_ACTIVITY_ID, next.activityId)
                putExtra(EXTRA_ORIGINAL_DAY, next.originalDateEpochDay)
                putExtra(EXTRA_NOTIFICATION_ID, ONGOING_TIMELINE_NOTIFICATION_ID)
            }
            val snoozePi = PendingIntent.getBroadcast(
                context,
                ONGOING_TIMELINE_NOTIFICATION_ID + 11,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val rescheduleIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_RESCHEDULE, true)
                putExtra(EXTRA_ACTIVITY_ID, next.activityId)
                putExtra(EXTRA_ORIGINAL_DAY, next.originalDateEpochDay)
            }
            val reschedulePi = PendingIntent.getActivity(
                context,
                ONGOING_TIMELINE_NOTIFICATION_ID + 12,
                rescheduleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder
                .addAction(0, "Complete", completePi)
                .addAction(0, "Snooze 15m", snoozePi)
                .addAction(0, "Reschedule", reschedulePi)
        }

        try {
            NotificationManagerCompat.from(context).notify(
                ONGOING_TIMELINE_NOTIFICATION_ID,
                builder.build()
            )
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }

        // Schedule a background refresh when the next future event time passes or at next midnight
        val am = alarmManager ?: return
        val nextFutureEventMillis = upcoming
            .firstOrNull { it.effectiveTimestampMillis > nowMillis + 5_000L }
            ?.effectiveTimestampMillis
        val nextMidnightMillis = DateTimeUtil.epochMillisFor(today + 1L, 0, 1)
        val nextRefreshMillis = if (nextFutureEventMillis != null) {
            minOf(nextFutureEventMillis + 60_000L, nextMidnightMillis)
        } else {
            nextMidnightMillis
        }

        val refreshIntent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            action = ACTION_REFRESH_TIMELINE
        }
        val refreshPi = PendingIntent.getBroadcast(
            context,
            TIMELINE_REFRESH_REQUEST_CODE,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafely(am, nextRefreshMillis, refreshPi)
    }
}
