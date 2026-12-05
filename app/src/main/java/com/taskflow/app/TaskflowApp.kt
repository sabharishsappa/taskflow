package com.taskflow.app

import android.app.Application
import com.taskflow.app.backup.BackupManager
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.SettingsRepository
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.notifications.NotificationHelper
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Simple manual dependency container. Swap implementations here (e.g. a sync-backed repository) later. */
class AppContainer(app: Application) {
    val database: AppDatabase = AppDatabase.build(app)
    val settings = SettingsRepository(app)
    val scheduler = ReminderScheduler(app, database, settings)
    val repository = TaskRepository(database, scheduler)
    val backup = BackupManager(app, database, scheduler)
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
            val prefs = container.settings.current()
            if (!prefs.seeded) {
                container.repository.seedSampleData()
                container.settings.setSeeded()
            }
            container.scheduler.rescheduleAll()
        }
    }
}
