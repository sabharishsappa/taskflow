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
    /** v2: reminders play the phone's notification sound and vibrate. Channel settings can't change after creation. */
    const val CHANNEL_REMINDERS = "reminders_sound"
    const val CHANNEL_AGENDA = "agenda"
    const val AGENDA_ID = 2_000_000

    fun notificationId(taskId: Long): Int = (taskId % 900_000).toInt() + 1
    fun habitNotificationId(habitId: Long): Int = 1_000_000 + (habitId % 900_000).toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("digest")
        nm.deleteNotificationChannel("reminders")
        if (nm.getNotificationChannel(reminderChannelId(context)) == null) createReminderChannel(context)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_AGENDA, "Today's agenda", NotificationManager.IMPORTANCE_LOW).apply {
                description = "A quiet notification listing what's due today"
                setShowBadge(false)
                setSound(null, null)
            }
        )
    }

    // ---------------------------------------------------------------- reminder sound & vibration

    private fun soundPrefs(context: Context) = context.getSharedPreferences("reminder_sound", Context.MODE_PRIVATE)

    /** Android fixes a channel's sound once created, so each change of sound or vibration makes a new channel. */
    fun reminderChannelId(context: Context): String = soundPrefs(context).getString("channel", CHANNEL_REMINDERS) ?: CHANNEL_REMINDERS

    /** null = the phone's default notification sound; "" = silent. */
    fun reminderSound(context: Context): String? = soundPrefs(context).getString("sound", null)
    fun reminderVibrate(context: Context): Boolean = soundPrefs(context).getBoolean("vibrate", true)

    fun setReminderSound(context: Context, sound: String?, vibrate: Boolean) {
        val sp = soundPrefs(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel(reminderChannelId(context))
        val version = sp.getInt("version", 0) + 1
        sp.edit().putInt("version", version).putString("channel", "reminders_v$version").putBoolean("vibrate", vibrate)
            .apply { if (sound == null) remove("sound") else putString("sound", sound) }.commit()
        createReminderChannel(context)
    }

    private fun createReminderChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val sound = reminderSound(context)
        val vibrate = reminderVibrate(context)
        nm.createNotificationChannel(
            NotificationChannel(reminderChannelId(context), "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Task and habit reminders"
                enableVibration(vibrate)
                if (vibrate) vibrationPattern = longArrayOf(0, 250, 150, 250) else vibrationPattern = longArrayOf(0)
                enableLights(true)
                val attrs = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                when {
                    sound == "" -> setSound(null, null)
                    sound != null -> setSound(Uri.parse(sound), attrs)
                    else -> setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION), attrs)
                }
            }
        )
    }

    fun soundName(context: Context): String {
        val s = reminderSound(context) ?: return "Default notification sound"
        if (s.isEmpty()) return "Silent"
        return runCatching { android.media.RingtoneManager.getRingtone(context, Uri.parse(s))?.getTitle(context) }.getOrNull() ?: "Custom sound"
    }

    /** A sample reminder so the user can hear the sound and feel the vibration. */
    fun showTest(context: Context) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, reminderChannelId(context))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF4F5BD5.toInt())
            .setContentTitle("Test reminder")
            .setContentText("This is how your reminders will sound.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(1_999_999, n) } catch (_: SecurityException) { }
    }

    fun openAppIntent(context: Context, tab: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, if (tab == "habits") 7 else 8, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun broadcast(context: Context, action: String, id: Long): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse("taskflow://action/$action/$id"))
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, id)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun showHabit(context: Context, h: com.taskflow.app.domain.Habit, today: Long) {
        if (!canNotify(context)) return
        val progress = if (h.target > 1) "${h.countOn(today)} of ${h.target} today" else h.schedule.label()
        val n = NotificationCompat.Builder(context, reminderChannelId(context))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(h.color.toInt())
            .setContentTitle("${h.icon}  ${h.name}")
            .setContentText("Habit reminder · $progress")
            .setSubText("Habit")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context, "habits"))
            .addAction(0, "Done", broadcast(context, NotificationActionReceiver.ACTION_HABIT_DONE, h.id))
            .build()
        try { NotificationManagerCompat.from(context).notify(habitNotificationId(h.id), n) } catch (_: SecurityException) { }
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
        val notification = NotificationCompat.Builder(context, reminderChannelId(context))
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
