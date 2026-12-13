package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.CadenceApplication
import com.example.data.backup.BackupScheduler
import com.example.data.model.ActivityStatus
import com.example.data.model.DateTimeUtil
import com.example.data.model.OccurrenceRecordStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

class ReminderBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? CadenceApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        val action = intent.action
        val activityId = intent.getLongExtra(ReminderScheduler.EXTRA_ACTIVITY_ID, -1L)
        val originalDay = intent.getLongExtra(ReminderScheduler.EXTRA_ORIGINAL_DAY, -1L)
        val notifId = intent.getIntExtra(ReminderScheduler.EXTRA_NOTIFICATION_ID, -1)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ReminderScheduler.ACTION_REMINDER_FIRE -> {
                        if (activityId <= 0 || originalDay < 0) return@launch
                        val activity = app.database.activityDao().getById(activityId) ?: return@launch
                        if (ActivityStatus.fromName(activity.status) != ActivityStatus.ACTIVE || !activity.reminderEnabled) {
                            return@launch
                        }
                        val record = app.database.occurrenceDao().getOccurrence(activityId, originalDay)
                        if (record != null) {
                            val status = OccurrenceRecordStatus.fromName(record.status)
                            if (status == OccurrenceRecordStatus.COMPLETED || status == OccurrenceRecordStatus.SKIPPED) {
                                return@launch
                            }
                        }
                        val offsetMin = intent.getIntExtra(ReminderScheduler.EXTRA_OFFSET_MINUTES, 0)
                        val activityName = intent.getStringExtra(ReminderScheduler.EXTRA_ACTIVITY_NAME) ?: activity.name
                        val categoryName = intent.getStringExtra(ReminderScheduler.EXTRA_CATEGORY_NAME) ?: "Activity"
                        val timeLabel = intent.getStringExtra(ReminderScheduler.EXTRA_SCHEDULED_TIME_LABEL)
                            ?: DateTimeUtil.formatTime(activity.scheduledHour, activity.scheduledMinute)

                        app.reminderScheduler.showReminderNotification(
                            activityId = activityId,
                            originalDateEpochDay = originalDay,
                            activityName = activityName,
                            categoryName = categoryName,
                            timeLabel = timeLabel,
                            offsetMinutes = offsetMin
                        )
                        app.repository.syncReminders()
                    }

                    ReminderScheduler.ACTION_REFRESH_TIMELINE -> {
                        app.repository.syncReminders()
                    }

                    BackupScheduler.ACTION_SCHEDULED_BACKUP -> {
                        app.repository.runScheduledBackupNow()
                    }

                    ReminderScheduler.ACTION_MARK_COMPLETE -> {
                        if (activityId > 0 && originalDay >= 0) {
                            app.repository.markOccurrenceComplete(activityId, originalDay)
                        }
                        if (notifId > 0 && notifId != ReminderScheduler.ONGOING_TIMELINE_NOTIFICATION_ID) {
                            NotificationManagerCompat.from(context).cancel(notifId)
                        }
                    }

                    ReminderScheduler.ACTION_SNOOZE_15M -> {
                        if (activityId > 0 && originalDay >= 0) {
                            val cal = Calendar.getInstance().apply {
                                add(Calendar.MINUTE, 15)
                            }
                            val newDay = DateTimeUtil.daysFromCivil(
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH) + 1,
                                cal.get(Calendar.DAY_OF_MONTH)
                            )
                            app.repository.rescheduleOccurrence(
                                activityId = activityId,
                                originalDateEpochDay = originalDay,
                                newDateEpochDay = newDay,
                                newHour = cal.get(Calendar.HOUR_OF_DAY),
                                newMinute = cal.get(Calendar.MINUTE)
                            )
                        }
                        if (notifId > 0 && notifId != ReminderScheduler.ONGOING_TIMELINE_NOTIFICATION_ID) {
                            NotificationManagerCompat.from(context).cancel(notifId)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? CadenceApplication
        if (app == null) {
            pendingResult.finish()
            return
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.repository.syncReminders()
                app.repository.syncBackupScheduleAndCatchUp()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
