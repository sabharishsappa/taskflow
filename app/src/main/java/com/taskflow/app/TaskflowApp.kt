package com.taskflow.app

import android.app.Application
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.SettingsRepository
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.notifications.NotificationHelper
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container: no DI framework, nothing heavy at startup. */
class AppContainer(app: Application) {
    val database: AppDatabase = AppDatabase.build(app)
    val settings = SettingsRepository(app)
    val scheduler = ReminderScheduler(app, database)
    val repository = TaskRepository(database, scheduler)
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

class TaskflowApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createChannels(this)
        container.appScope.launch {
            removeLegacyBackgroundWork()
            if (!container.settings.current().seeded) {
                container.repository.seedIfEmpty()
                container.settings.setSeeded()
            }
            container.scheduler.rescheduleAll()
        }
    }

    /** Version 1 ran a daily summary through WorkManager. Clear its jobs and database after upgrading. */
    private fun removeLegacyBackgroundWork() {
        runCatching { getSystemService(android.app.job.JobScheduler::class.java)?.cancelAll() }
        if (getDatabasePath("androidx.work.workdb").exists()) runCatching { deleteDatabase("androidx.work.workdb") }
    }
}
