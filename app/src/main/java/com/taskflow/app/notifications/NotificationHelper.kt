package com.taskflow.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.taskflow.app.MainActivity
import com.taskflow.app.R
import com.taskflow.app.data.db.TaskEntity
import com.taskflow.app.domain.DateUtils
import java.time.format.DateTimeFormatter

object NotificationHelper {
    const val CHANNEL_REMINDERS = "reminders"

    fun notificationId(taskId: Long): Int = (taskId % 900_000).toInt() + 1

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("digest")
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders for your tasks"
                enableVibration(true)
            }
        )
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun openTaskIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("taskflow://task/$taskId"))
            .putExtra(MainActivity.EXTRA_TASK_ID, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, notificationId(taskId), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun actionIntent(context: Context, action: String, taskId: Long): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse("taskflow://action/$action/$taskId"))
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun activityIntent(context: Context, mode: String, taskId: Long): PendingIntent {
        val intent = Intent(context, NotificationActionActivity::class.java)
            .setAction(mode)
            .setData(Uri.parse("taskflow://dialog/$mode/$taskId"))
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /**
     * Shows (or replaces) the single notification for a task. Actions: Complete, Snooze (choose a duration) and Delete
     * (asks to confirm). Tapping the notification opens the task.
     */
    fun showTask(context: Context, task: TaskEntity, kind: String, use24h: Boolean) {
        if (!canNotify(context)) return
        val timeFmt = DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a")
        val now = System.currentTimeMillis()
        val dueText = task.dueDate?.let { d ->
            val overdue = DateUtils.dueInstant(d, task.dueTime) < now
            val date = DateUtils.dateOf(d)
            val day = when (d - DateUtils.today()) {
                0L -> "today"; 1L -> "tomorrow"; -1L -> "yesterday"
                else -> "on " + date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
            }
            val time = task.dueTime?.let { " at " + DateUtils.timeOf(it).format(timeFmt) } ?: ""
            if (overdue) "Overdue, was due $day$time" else "Due $day$time"
        }
        val heading = if (kind == ReminderScheduler.KIND_SNOOZE) "Snoozed reminder" else "Reminder"
        val body = listOfNotNull(dueText, task.description.takeIf { it.isNotBlank() }).joinToString(" · ")
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF4F5BD5.toInt())
            .setContentTitle(task.title)
            .setSubText(heading)
            .setContentText(body.ifBlank { heading })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.ifBlank { heading }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setWhen(now)
            .setContentIntent(openTaskIntent(context, task.id))
            .addAction(0, "Complete", actionIntent(context, NotificationActionReceiver.ACTION_COMPLETE, task.id))
            .addAction(0, "Snooze", activityIntent(context, NotificationActionActivity.MODE_SNOOZE, task.id))
            .addAction(0, "Delete", activityIntent(context, NotificationActionActivity.MODE_DELETE, task.id))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId(task.id), notification)
        } catch (_: SecurityException) { }
    }
}
