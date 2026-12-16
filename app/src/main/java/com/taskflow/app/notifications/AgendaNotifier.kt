package com.taskflow.app.notifications

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.taskflow.app.R
import com.taskflow.app.TaskflowApp
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.HabitLogic
import kotlinx.coroutines.flow.first
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * A quiet, ongoing notification with what's due today: overdue and today's tasks, then habits still open.
 * Shows up to [PAGE] lines; the rest are summed up as "+N more" and the "Show next" button pages through them.
 */
object AgendaNotifier {
    const val PAGE = 4
    private const val PREFS = "agenda"

    data class Line(val text: String, val sortKey: Long)

    suspend fun lines(context: Context): Pair<List<Line>, String> {
        val c = (context.applicationContext as TaskflowApp).container
        val prefs = c.settings.current()
        val today = DateUtils.today()
        val now = System.currentTimeMillis()
        val fmt = DateTimeFormatter.ofPattern(if (prefs.use24Hour) "HH:mm" else "h:mm a")
        val out = mutableListOf<Line>()
        var tasks = 0; var habits = 0
        if (prefs.tasksEnabled) {
            c.repository.tasks.first().filter { !it.archived && !it.completed && it.dueDate != null && it.dueDate <= today }.forEach { t ->
                tasks++
                val overdue = DateUtils.isOverdue(t, now)
                val time = t.dueTime?.let { DateUtils.timeOf(it).format(fmt) }
                val text = when {
                    overdue && t.dueDate!! < today -> "⚠️  Overdue · ${t.title}"
                    overdue -> "⚠️  $time · ${t.title}"
                    time != null -> "🕑  $time · ${t.title}"
                    else -> "▫️  Today · ${t.title}"
                }
                out += Line(text, if (overdue) Long.MIN_VALUE + (t.dueDate ?: 0) else (t.dueTime ?: 24 * 60).toLong())
            }
        }
        if (prefs.habitsEnabled) {
            c.habits.current().filter { HabitLogic.isOpenToday(it, today) }.forEach { h ->
                habits++
                val progress = if (h.target > 1) " · ${h.countOn(today)}/${h.target}" else ""
                val time = h.reminderMinutes?.let { DateUtils.timeOf(it).format(fmt) + " · " } ?: ""
                out += Line("${h.icon}  $time${h.name}$progress", (h.reminderMinutes ?: 24 * 60 + 1).toLong())
            }
        }
        val title = listOfNotNull(
            if (prefs.tasksEnabled) "$tasks task" + (if (tasks == 1) "" else "s") else null,
            if (prefs.habitsEnabled) "$habits habit" + (if (habits == 1) "" else "s") else null,
        ).joinToString(" · ")
        return out.sortedBy { it.sortKey } to title
    }

    suspend fun update(context: Context) {
        val c = (context.applicationContext as TaskflowApp).container
        val nm = NotificationManagerCompat.from(context)
        if (!c.settings.current().agendaEnabled || !NotificationHelper.canNotify(context)) { nm.cancel(NotificationHelper.AGENDA_ID); return }
        val (lines, counts) = lines(context)
        if (lines.isEmpty()) { nm.cancel(NotificationHelper.AGENDA_ID); return }
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var page = sp.getInt("page", 0)
        if (page * PAGE >= lines.size) { page = 0; sp.edit().putInt("page", 0).apply() }
        val shown = lines.drop(page * PAGE).take(PAGE)
        val rest = lines.size - (page * PAGE + shown.size)
        val style = NotificationCompat.InboxStyle().setBigContentTitle("Today · $counts")
        shown.forEach { style.addLine(it.text) }
        style.setSummaryText(
            when {
                rest > 0 -> "+$rest more"
                page > 0 -> "${page * PAGE + 1}–${lines.size} of ${lines.size}"
                else -> null
            }
        )
        val b = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_AGENDA)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF4F5BD5.toInt())
            .setContentTitle("Today · $counts left")
            .setContentText(shown.first().text + if (lines.size > 1) "  (+${lines.size - 1} more)" else "")
            .setStyle(style)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(NotificationHelper.openAppIntent(context, null))
        if (lines.size > PAGE) {
            b.addAction(0, if (rest > 0) "+ Show next ${minOf(rest, PAGE)}" else "Back to first", NotificationHelper.broadcast(context, NotificationActionReceiver.ACTION_AGENDA_NEXT, 1))
        }
        b.addAction(0, "Open", NotificationHelper.openAppIntent(context, null))
        try { nm.notify(NotificationHelper.AGENDA_ID, b.build()) } catch (_: SecurityException) { }
    }

    suspend fun nextPage(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp.edit().putInt("page", sp.getInt("page", 0) + 1).commit()
        update(context)
    }

    fun schedule(context: Context) {
        val r = PeriodicWorkRequestBuilder<AgendaWorker>(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("agenda_refresh", ExistingPeriodicWorkPolicy.KEEP, r)
    }
}

/** Refreshes the agenda hourly so it rolls over at midnight and overdue items update. */
class AgendaWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result { AgendaNotifier.update(applicationContext); return Result.success() }
}
