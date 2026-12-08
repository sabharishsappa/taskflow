package com.taskflow.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.taskflow.app.data.db.AppDatabase

/**
 * Schedules one exact alarm per future reminder. No background work runs otherwise: alarms
 * survive Doze via setExactAndAllowWhileIdle and are re-created after reboot, app update and clock changes.
 */
class ReminderScheduler(
    private val context: Context,
    private val db: AppDatabase,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun pending(kind: String, id: Long, taskId: Long, create: Boolean = true): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .setData(Uri.parse("taskflow://$kind/$id"))
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            .putExtra(ReminderReceiver.EXTRA_KIND, kind)
        val flags = PendingIntent.FLAG_IMMUTABLE or if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    private fun setAlarm(at: Long, pi: PendingIntent) {
        try {
            if (canScheduleExact()) alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancel(kind: String, id: Long) {
        pending(kind, id, 0, create = false)?.let { alarmManager.cancel(it); it.cancel() }
    }

    fun cancelReminder(reminderId: Long) = cancel(KIND_REMINDER, reminderId)

    suspend fun cancelTaskAlarms(taskId: Long) {
        cancel(KIND_DUE, taskId) // legacy v1 due alerts
        cancel(KIND_SNOOZE, taskId)
        db.reminderDao().getFor(taskId).forEach { cancel(KIND_REMINDER, it.id) }
    }

    fun cancelNotification(taskId: Long) {
        NotificationManagerCompat.from(context).cancel(NotificationHelper.notificationId(taskId))
    }

    suspend fun rescheduleTask(taskId: Long) {
        cancelTaskAlarms(taskId)
        val task = db.taskDao().get(taskId) ?: return
        if (task.status.isDone || task.archived) return
        val now = System.currentTimeMillis()
        db.reminderDao().getFor(taskId).filter { it.triggerAt > now }.forEach { r ->
            pending(KIND_REMINDER, r.id, taskId)?.let { setAlarm(r.triggerAt, it) }
        }
        task.snoozeAt?.takeIf { it > now }?.let { at -> pending(KIND_SNOOZE, taskId, taskId)?.let { setAlarm(at, it) } }
    }

    suspend fun rescheduleAll() {
        db.taskDao().getAll().forEach { rescheduleTask(it.id) }
    }

    fun scheduleSnooze(taskId: Long, at: Long) {
        pending(KIND_SNOOZE, taskId, taskId)?.let { setAlarm(at, it) }
    }

    companion object {
        const val KIND_REMINDER = "reminder"
        const val KIND_DUE = "due"
        const val KIND_SNOOZE = "snooze"
    }
}
