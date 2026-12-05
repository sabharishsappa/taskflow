package com.taskflow.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.taskflow.app.TaskflowApp
import com.taskflow.app.domain.DateUtils
import kotlinx.coroutines.flow.first

/** Daily summary: overdue tasks, today's tasks and tomorrow's deadlines. */
class DigestWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as TaskflowApp).container
        val prefs = container.settings.current()
        if (!prefs.notificationsEnabled || !prefs.digestEnabled) return Result.success()
        val today = DateUtils.today()
        val active = container.repository.tasks.first().filter { !it.archived && !it.status.isClosed }
        val overdue = active.filter { DateUtils.isOverdue(it) }
        val dueToday = active.filter { it.dueDate == today && !DateUtils.isOverdue(it) }
        val tomorrow = active.filter { it.dueDate == today + 1 }
        if (overdue.isEmpty() && dueToday.isEmpty() && tomorrow.isEmpty()) return Result.success()
        val title = buildList {
            if (dueToday.isNotEmpty()) add("${dueToday.size} due today")
            if (overdue.isNotEmpty()) add("${overdue.size} overdue")
            if (tomorrow.isNotEmpty()) add("${tomorrow.size} due tomorrow")
        }.joinToString(" · ")
        val lines = overdue.map { "Overdue: ${it.title}" } + dueToday.map { "Today: ${it.title}" } + tomorrow.map { "Tomorrow: ${it.title}" }
        NotificationHelper.showDigest(applicationContext, title.replaceFirstChar { it.uppercase() }, lines)
        return Result.success()
    }

    companion object { const val NAME = "daily_digest" }
}
