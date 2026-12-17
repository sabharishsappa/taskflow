package com.sappa.annals.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sappa.annals.AnnalsApp
import com.sappa.annals.MainActivity
import com.sappa.annals.R
import com.sappa.annals.core.query.EntryQuery
import com.sappa.annals.data.db.EntrySummary
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** "On this day": entries from the same date in earlier years, plus a gentle daily notification. */
object Memories {
    const val CHANNEL = "memories"
    private const val WORK = "memories-daily"
    private const val NOTIFICATION_ID = 7400

    suspend fun forDay(app: AnnalsApp, day: LocalDate = LocalDate.now()): List<EntrySummary> {
        val q = EntryQuery.onThisDay(day)
        return app.container.repo.entries.summaries(SimpleSQLiteQuery(q.sql, q.args.toTypedArray()))
    }

    fun yearsAgo(e: EntrySummary, today: LocalDate = LocalDate.now()): Int = today.year - LocalDate.ofEpochDay(e.eventDate).year

    fun label(years: Int) = if (years == 1) "1 year ago" else "$years years ago"

    /** Schedules (or cancels) the daily check at the user's chosen time. */
    suspend fun apply(app: AnnalsApp) {
        val s = app.container.settings.current()
        val wm = WorkManager.getInstance(app)
        if (!s.memoriesEnabled) { wm.cancelUniqueWork(WORK); return }
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atStartOfDay().plusMinutes(s.memoriesTime.toLong())
        if (!next.isAfter(now)) next = next.plusDays(1)
        val req = PeriodicWorkRequestBuilder<MemoriesWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun ensureChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "On this day", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A daily note when you recorded something on the same date in an earlier year"
            },
        )
    }

    suspend fun notifyIfAny(app: AnnalsApp) {
        val prefs = app.getSharedPreferences("memories", Context.MODE_PRIVATE)
        val today = LocalDate.now()
        if (prefs.getLong("last_day", -1) == today.toEpochDay()) return
        val items = forDay(app, today)
        prefs.edit().putLong("last_day", today.toEpochDay()).apply()
        if (items.isEmpty()) return
        ensureChannel(app)
        val sensitiveHidden = items.map { if (it.isSensitive) "A private entry" else it.title.ifBlank { "Untitled entry" } }
        val lines = items.take(5).mapIndexed { i, e -> "${label(yearsAgo(e, today))}: ${sensitiveHidden[i]}" }
        val open = PendingIntent.getActivity(
            app, 43, Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "memories").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = if (items.size == 1) "On this day, ${label(yearsAgo(items[0], today))}" else "On this day: ${items.size} memories"
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_annals)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(NotificationCompat.InboxStyle().also { st -> lines.forEach { st.addLine(it) } })
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_stat_annals).setContentTitle("On this day").setContentText("You have memories from earlier years").build())
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, n) }
    }
}

class MemoriesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as AnnalsApp
        if (!app.container.settings.current().memoriesEnabled) return Result.success()
        Memories.notifyIfAny(app)
        return Result.success()
    }
}
