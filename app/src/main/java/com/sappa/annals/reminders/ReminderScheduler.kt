package com.sappa.annals.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sappa.annals.AnnalsApp
import com.sappa.annals.MainActivity
import com.sappa.annals.R
import com.sappa.annals.core.time.Recurrence
import com.sappa.annals.data.db.ReminderEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Local, offline reminders on AlarmManager. Survive reboot, app update and time-zone change. */
class ReminderScheduler(private val context: Context) {
    private val alarm = context.getSystemService(AlarmManager::class.java)

    fun dueAt(r: ReminderEntity): Long = r.snoozedUntil ?: r.triggerAt

    fun schedule(r: ReminderEntity) {
        cancel(r.id)
        if (r.status != STATUS_ACTIVE) return
        // A one-time reminder that already fired stays "due" in the app but doesn't ring again.
        if (r.recurrence == "NONE" && r.snoozedUntil == null && r.lastFiredAt != null && r.lastFiredAt >= r.triggerAt) return
        val at = dueAt(r)
        val pi = firePendingIntent(r.id)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()
        if (exact) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.coerceAtLeast(System.currentTimeMillis() + 1000), pi)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.coerceAtLeast(System.currentTimeMillis() + 1000), pi)
        }
    }

    fun cancel(id: String) {
        alarm.cancel(firePendingIntent(id))
    }

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()

    private fun firePendingIntent(id: String): PendingIntent = PendingIntent.getBroadcast(
        context, id.hashCode(),
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun ensureChannel() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders for renewals, follow-ups, servicing and appointments"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_BACKUP, "Backups", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Results of scheduled encrypted backups"
            },
        )
    }

    fun show(r: ReminderEntity, entryTitle: String?) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel()
        val open = PendingIntent.getActivity(
            context, r.id.hashCode(),
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_REMINDER, r.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(act: String, req: Int) = PendingIntent.getBroadcast(
            context, r.id.hashCode() + req,
            Intent(context, ReminderReceiver::class.java).setAction(act).putExtra(EXTRA_ID, r.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (r.note.startsWith("annals-note:")) "Note" else listOfNotNull(r.note.takeIf { it.isNotBlank() }, entryTitle?.let { "Linked to: $it" }).joinToString("\n")
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_annals)
            .setContentTitle(r.title)
            .setContentText(text.ifBlank { "Tap to open in Annals" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.ifBlank { "Tap to open in Annals" }))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Done", action(ACTION_DONE, 1))
            .addAction(0, "Snooze", action(ACTION_SNOOZE, 2))
            .addAction(0, "Dismiss", action(ACTION_DISMISS, 3))
            .build()
        NotificationManagerCompat.from(context).notify(r.id.hashCode(), n)
    }

    fun clearNotification(id: String) = NotificationManagerCompat.from(context).cancel(id.hashCode())

    companion object {
        const val CHANNEL = "reminders"
        const val CHANNEL_BACKUP = "backups"
        const val ACTION_FIRE = "com.sappa.annals.REMINDER_FIRE"
        const val ACTION_DONE = "com.sappa.annals.REMINDER_DONE"
        const val ACTION_SNOOZE = "com.sappa.annals.REMINDER_SNOOZE"
        const val ACTION_DISMISS = "com.sappa.annals.REMINDER_DISMISS"
        const val EXTRA_ID = "reminder_id"
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_DONE = "DONE"
        const val STATUS_DISMISSED = "DISMISSED"
    }
}

/** Reminder state changes shared by notifications and the in-app Reminders screen. */
object ReminderActions {
    suspend fun fire(app: AnnalsApp, id: String) {
        val c = app.container
        val r = c.repo.reminders.get(id) ?: return
        if (r.status != ReminderScheduler.STATUS_ACTIVE) return
        val entryTitle = r.entryId?.let { c.repo.entries.get(it)?.title }
        c.reminders.show(r, entryTitle)
        val now = System.currentTimeMillis()
        val next = Recurrence.of(r.recurrence).nextAfter(r.triggerAt, now)
        val updated = if (next != null) r.copy(triggerAt = next, snoozedUntil = null, lastFiredAt = now)
        else r.copy(snoozedUntil = null, lastFiredAt = now)
        c.repo.saveReminder(updated)
        if (next != null) c.reminders.schedule(updated)
    }

    suspend fun done(app: AnnalsApp, id: String) {
        val c = app.container
        val r = c.repo.reminders.get(id) ?: return
        c.reminders.clearNotification(id)
        if (Recurrence.of(r.recurrence) != Recurrence.NONE) {
            // Recurring: this occurrence is done; the next one is already scheduled.
            val now = System.currentTimeMillis()
            val upd = if (r.triggerAt <= now) r.copy(triggerAt = Recurrence.of(r.recurrence).nextAfter(r.triggerAt, now)!!, snoozedUntil = null) else r.copy(snoozedUntil = null)
            c.repo.saveReminder(upd); c.reminders.schedule(upd)
        } else {
            c.reminders.cancel(id)
            c.repo.saveReminder(r.copy(status = ReminderScheduler.STATUS_DONE, completedAt = System.currentTimeMillis(), snoozedUntil = null))
        }
    }

    suspend fun complete(app: AnnalsApp, id: String) {
        val c = app.container
        val r = c.repo.reminders.get(id) ?: return
        c.reminders.cancel(id); c.reminders.clearNotification(id)
        c.repo.saveReminder(r.copy(status = ReminderScheduler.STATUS_DONE, completedAt = System.currentTimeMillis(), snoozedUntil = null))
    }

    suspend fun snooze(app: AnnalsApp, id: String, minutes: Int? = null) {
        val c = app.container
        val r = c.repo.reminders.get(id) ?: return
        val mins = minutes ?: c.settings.current().snoozeMinutes
        val upd = r.copy(snoozedUntil = System.currentTimeMillis() + mins * 60_000L, status = ReminderScheduler.STATUS_ACTIVE)
        c.repo.saveReminder(upd)
        c.reminders.clearNotification(id)
        c.reminders.schedule(upd)
    }

    suspend fun dismiss(app: AnnalsApp, id: String) {
        val c = app.container
        val r = c.repo.reminders.get(id) ?: return
        c.reminders.clearNotification(id)
        if (Recurrence.of(r.recurrence) != Recurrence.NONE) {
            done(app, id)
        } else {
            c.reminders.cancel(id)
            c.repo.saveReminder(r.copy(status = ReminderScheduler.STATUS_DISMISSED, completedAt = System.currentTimeMillis(), snoozedUntil = null))
        }
    }

    suspend fun rescheduleAll(app: AnnalsApp) {
        val c = app.container
        val now = System.currentTimeMillis()
        c.repo.reminders.active().forEach { r ->
            var cur = r
            // Recurring reminders missed while the phone was off move to their next occurrence.
            val rec = Recurrence.of(r.recurrence)
            if (rec != Recurrence.NONE && r.snoozedUntil == null && r.triggerAt < now - 60_000 && r.lastFiredAt != null) {
                cur = r.copy(triggerAt = rec.nextAfter(r.triggerAt, now)!!)
                c.repo.saveReminder(cur)
            }
            c.reminders.schedule(cur)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as AnnalsApp
        val id = intent.getStringExtra(ReminderScheduler.EXTRA_ID) ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ReminderScheduler.ACTION_FIRE -> ReminderActions.fire(app, id)
                    ReminderScheduler.ACTION_DONE -> ReminderActions.done(app, id)
                    ReminderScheduler.ACTION_SNOOZE -> ReminderActions.snooze(app, id)
                    ReminderScheduler.ACTION_DISMISS -> ReminderActions.dismiss(app, id)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as AnnalsApp
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ReminderActions.rescheduleAll(app)
                app.container.backupScheduler.apply()
            } finally {
                pending.finish()
            }
        }
    }
}
