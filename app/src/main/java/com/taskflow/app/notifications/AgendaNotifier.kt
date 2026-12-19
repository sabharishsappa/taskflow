package com.taskflow.app.notifications

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.taskflow.app.R
import com.taskflow.app.TaskflowApp
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.HabitLogic
import kotlinx.coroutines.flow.first
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * Today's agenda in the notification shade, as a bundle: the collapsed summary says how many items are due;
 * expanding it shows every task and habit as its own row with Complete and Snooze. Swiping a row away snoozes it.
 */
object AgendaNotifier {
    private const val PREFS = "agenda"
    private const val GROUP = "com.taskflow.app.AGENDA"
    const val MAX_ITEMS = 20

    data class Item(val key: String, val id: Long, val isHabit: Boolean, val title: String, val text: String, val sortKey: Long, val color: Int)

    private fun notifId(i: Item) = (if (i.isHabit) 4_000_000 else 3_000_000) + (i.id % 900_000).toInt()

    private fun hidden(context: Context): MutableMap<String, Long> {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        return sp.all.filterKeys { it.startsWith("hide:") }.mapNotNull { (k, v) -> (v as? Long)?.takeIf { it > now }?.let { k.removePrefix("hide:") to it } }
            .toMap().toMutableMap()
    }

    /** Hides an item from the agenda for [minutes] and refreshes when it is due back. */
    fun hideFor(context: Context, key: String, minutes: Int) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val e = sp.edit()
        sp.all.keys.filter { it.startsWith("hide:") && ((sp.all[it] as? Long) ?: 0L) < System.currentTimeMillis() }.forEach { e.remove(it) }
        e.putLong("hide:$key", System.currentTimeMillis() + minutes * 60_000L).apply()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "agenda_unhide_$key", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AgendaWorker>().setInitialDelay(minutes.toLong(), TimeUnit.MINUTES).build(),
        )
    }

    suspend fun items(context: Context): List<Item> {
        val c = (context.applicationContext as TaskflowApp).container
        val prefs = c.settings.current()
        val today = DateUtils.today()
        val now = System.currentTimeMillis()
        val fmt = DateTimeFormatter.ofPattern(if (prefs.use24Hour) "HH:mm" else "h:mm a")
        val hide = hidden(context)
        val out = mutableListOf<Item>()
        if (prefs.tasksEnabled) {
            c.repository.tasks.first().filter { !it.archived && !it.completed && it.dueDate != null && it.dueDate <= today }.forEach { t ->
                val overdue = DateUtils.isOverdue(t, now)
                val time = t.dueTime?.let { DateUtils.timeOf(it).format(fmt) }
                val text = listOfNotNull(
                    when { overdue && t.dueDate!! < today -> "Overdue"; overdue -> "Overdue · $time"; time != null -> time; else -> "Today" },
                    t.categories.firstOrNull()?.name,
                ).joinToString(" · ")
                val color = (if (overdue) 0xFFD9576B else t.categories.firstOrNull()?.color ?: 0xFF4F5BD5).toInt()
                out += Item("t${t.id}", t.id, false, t.title, text, if (overdue) Long.MIN_VALUE + (t.dueDate ?: 0) else (t.dueTime ?: 24 * 60).toLong(), color)
            }
        }
        if (prefs.habitsEnabled) {
            c.habits.current().filter { HabitLogic.isOpenToday(it, today) }.forEach { h ->
                val text = listOfNotNull(
                    "Habit", h.reminderMinutes?.let { DateUtils.timeOf(it).format(fmt) }, if (h.target > 1) "${h.countOn(today)}/${h.target}" else null,
                ).joinToString(" · ")
                out += Item("h${h.id}", h.id, true, "${h.icon}  ${h.name}", text, (h.reminderMinutes ?: 24 * 60 + 1).toLong(), h.color.toInt())
            }
        }
        return out.filter { it.key !in hide }.sortedBy { it.sortKey }
    }

    suspend fun update(context: Context) {
        val c = (context.applicationContext as TaskflowApp).container
        val nm = NotificationManagerCompat.from(context)
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previous = sp.getStringSet("shown", emptySet()).orEmpty()
        fun clearAll() {
            previous.forEach { it.toIntOrNull()?.let(nm::cancel) }
            nm.cancel(NotificationHelper.AGENDA_ID)
            sp.edit().putStringSet("shown", emptySet()).apply()
        }
        if (!c.settings.current().agendaEnabled || !NotificationHelper.canNotify(context)) { clearAll(); return }
        val items = items(context).take(MAX_ITEMS)
        if (items.isEmpty()) { clearAll(); return }
        val tasks = items.count { !it.isHabit }
        val habits = items.size - tasks
        val title = when {
            tasks > 0 && habits > 0 -> "$tasks task${if (tasks == 1) "" else "s"} and $habits habit${if (habits == 1) "" else "s"} due today"
            tasks > 0 -> "$tasks task${if (tasks == 1) "" else "s"} due today"
            else -> "$habits habit${if (habits == 1) "" else "s"} left today"
        }
        val inbox = NotificationCompat.InboxStyle().setBigContentTitle(title)
        items.take(4).forEach { inbox.addLine("${it.title}  ·  ${it.text}") }
        if (items.size > 4) inbox.setSummaryText("+${items.size - 4} more")

        try {
            val shown = mutableSetOf<String>()
            items.forEachIndexed { index, i ->
                val id = notifId(i)
                shown += id.toString()
                val b = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_AGENDA)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setColor(i.color)
                    .setContentTitle(i.title)
                    .setContentText(i.text)
                    .setGroup(GROUP)
                    .setSortKey(String.format("%03d", index))
                    .setSilent(true)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(false)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setContentIntent(if (i.isHabit) NotificationHelper.openAppIntent(context, "habits") else NotificationHelper.openTaskIntent(context, i.id))
                    .setDeleteIntent(NotificationHelper.broadcast(context, if (i.isHabit) NotificationActionReceiver.ACTION_AGENDA_SNOOZE_HABIT else NotificationActionReceiver.ACTION_AGENDA_SNOOZE_TASK, i.id))
                    .addAction(0, if (i.isHabit) "Done" else "Complete", NotificationHelper.broadcast(context, if (i.isHabit) NotificationActionReceiver.ACTION_HABIT_DONE else NotificationActionReceiver.ACTION_COMPLETE, i.id))
                    .addAction(0, "Snooze", NotificationHelper.broadcast(context, if (i.isHabit) NotificationActionReceiver.ACTION_AGENDA_SNOOZE_HABIT else NotificationActionReceiver.ACTION_AGENDA_SNOOZE_TASK, i.id))
                nm.notify(id, b.build())
            }
            val summary = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_AGENDA)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF4F5BD5.toInt())
                .setContentTitle(title)
                .setContentText(items.first().title + if (items.size > 1) " and ${items.size - 1} more" else "")
                .setStyle(inbox)
                .setGroup(GROUP)
                .setGroupSummary(true)
                .setNumber(items.size)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(NotificationHelper.openAppIntent(context, null))
                .build()
            nm.notify(NotificationHelper.AGENDA_ID, summary)
            (previous - shown).forEach { it.toIntOrNull()?.let(nm::cancel) }
            sp.edit().putStringSet("shown", shown).apply()
        } catch (_: SecurityException) { }
    }

    fun schedule(context: Context) {
        val r = PeriodicWorkRequestBuilder<AgendaWorker>(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("agenda_refresh", ExistingPeriodicWorkPolicy.KEEP, r)
    }
}

/** Refreshes the agenda hourly so it rolls over at midnight, and when a snoozed item is due back. */
class AgendaWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result { AgendaNotifier.update(applicationContext); return Result.success() }
}
