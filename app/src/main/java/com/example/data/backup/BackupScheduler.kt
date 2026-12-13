package com.example.data.backup

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.UserPreferences
import com.example.data.model.BackupScheduleFrequency
import com.example.notifications.ReminderBroadcastReceiver
import java.util.Calendar

class BackupScheduler(private val context: Context) {

    companion object {
        const val ACTION_SCHEDULED_BACKUP = "com.example.cadence.ACTION_SCHEDULED_BACKUP"
        private const val SCHEDULED_BACKUP_REQUEST_CODE = 9501

        fun computeNextBackupMillis(
            prefs: UserPreferences,
            nowMillis: Long = System.currentTimeMillis()
        ): Long? {
            if (prefs.backupScheduleFrequency == BackupScheduleFrequency.OFF) return null

            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, prefs.backupScheduleHour.coerceIn(0, 23))
                set(Calendar.MINUTE, prefs.backupScheduleMinute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // If we have a recent backup, advance from lastBackupAtMillis by the configured interval;
            // otherwise schedule the next upcoming occurrence of hour:minute.
            if (prefs.lastBackupAtMillis > 0L) {
                val nextFromLast = Calendar.getInstance().apply {
                    timeInMillis = prefs.lastBackupAtMillis
                    set(Calendar.HOUR_OF_DAY, prefs.backupScheduleHour.coerceIn(0, 23))
                    set(Calendar.MINUTE, prefs.backupScheduleMinute.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    when (prefs.backupScheduleFrequency) {
                        BackupScheduleFrequency.DAILY -> add(Calendar.DAY_OF_YEAR, 1)
                        BackupScheduleFrequency.WEEKLY -> add(Calendar.DAY_OF_YEAR, 7)
                        BackupScheduleFrequency.MONTHLY -> add(Calendar.MONTH, 1)
                        BackupScheduleFrequency.OFF -> Unit
                    }
                }
                if (nextFromLast.timeInMillis > nowMillis + 60_000L) {
                    return nextFromLast.timeInMillis
                }
            }

            if (cal.timeInMillis <= nowMillis + 60_000L) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }

        fun isBackupOverdue(
            prefs: UserPreferences,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            if (prefs.backupScheduleFrequency == BackupScheduleFrequency.OFF) return false
            if (prefs.lastBackupAtMillis <= 0L) return false
            val intervalMillis = prefs.backupScheduleFrequency.intervalDays * 24L * 60L * 60L * 1000L
            return nowMillis - prefs.lastBackupAtMillis >= intervalMillis
        }
    }

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun syncSchedule(prefs: UserPreferences, nowMillis: Long = System.currentTimeMillis()) {
        val am = alarmManager ?: return
        val nextTrigger = computeNextBackupMillis(prefs, nowMillis)
        if (nextTrigger == null) {
            cancelScheduledBackup()
            return
        }

        val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            action = ACTION_SCHEDULED_BACKUP
        }
        val pi = PendingIntent.getBroadcast(
            context,
            SCHEDULED_BACKUP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger, pi)
                }
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger, pi)
        }
    }

    fun cancelScheduledBackup() {
        val am = alarmManager ?: return
        val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
            action = ACTION_SCHEDULED_BACKUP
        }
        val pi = PendingIntent.getBroadcast(
            context,
            SCHEDULED_BACKUP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }
}
