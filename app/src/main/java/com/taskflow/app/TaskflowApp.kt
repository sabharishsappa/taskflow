package com.taskflow.app

import android.app.Application
import com.taskflow.app.backup.AutoBackupWorker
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

/** Manual dependency container: no DI framework, nothing heavy at startup. */
class AppContainer(app: Application) {
    val database: AppDatabase = AppDatabase.build(app)
    val settings = SettingsRepository(app)
    val scheduler = ReminderScheduler(app, database)
    val repository = TaskRepository(database, scheduler)
    val backups = BackupManager(app, database, scheduler, settings)
    val excel = com.taskflow.app.excel.ExcelManager(app, database, repository)
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

class TaskflowApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createChannels(this)
        com.taskflow.app.voice.publishVoiceShortcut(this)
        container.appScope.launch {
            if (!container.settings.current().seeded) {
                container.repository.seedIfEmpty()
                container.settings.setSeeded()
            }
            container.scheduler.rescheduleAll()
            runCatching { AutoBackupWorker.schedule(this@TaskflowApp, container.settings.current().backupFrequency) }
            runCatching { com.taskflow.app.backup.AutoExcelWorker.schedule(this@TaskflowApp, container.settings.current().excelFrequency) }
        }
    }
}
