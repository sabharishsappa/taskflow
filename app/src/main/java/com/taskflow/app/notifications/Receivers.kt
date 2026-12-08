package com.taskflow.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.taskflow.app.TaskflowApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try { block() } finally { pending.finish() }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1)
        val kind = intent.getStringExtra(EXTRA_KIND) ?: ReminderScheduler.KIND_REMINDER
        if (taskId < 0) return
        val container = (context.applicationContext as TaskflowApp).container
        runAsync {
            val task = container.database.taskDao().get(taskId) ?: return@runAsync
            val prefs = container.settings.current()
            if (task.status.isDone || task.archived) return@runAsync
            // Stale alarms (reminder removed or moved since) must not notify.
            if (kind == ReminderScheduler.KIND_REMINDER) {
                val rid = intent.data?.lastPathSegment?.toLongOrNull()
                if (rid != null && container.database.reminderDao().getFor(taskId).none { it.id == rid }) return@runAsync
            }
            NotificationHelper.showTask(context, task, kind, prefs.use24Hour)
        }
    }

    companion object {
        const val ACTION_FIRE = "com.taskflow.app.action.FIRE_REMINDER"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_KIND = "kind"
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(ReminderReceiver.EXTRA_TASK_ID, -1)
        if (taskId < 0) return
        val container = (context.applicationContext as TaskflowApp).container
        container.scheduler.cancelNotification(taskId)
        runAsync {
            when (intent.action) {
                ACTION_COMPLETE -> container.repository.complete(taskId)
                ACTION_SNOOZE -> {
                    val minutes = container.settings.current().snoozeMinutes
                    container.repository.snooze(taskId, System.currentTimeMillis() + minutes * 60_000L)
                }
            }
        }
    }

    companion object {
        const val ACTION_COMPLETE = "com.taskflow.app.action.COMPLETE"
        const val ACTION_SNOOZE = "com.taskflow.app.action.SNOOZE"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as TaskflowApp).container
        runAsync { container.scheduler.rescheduleAll() }
    }
}
