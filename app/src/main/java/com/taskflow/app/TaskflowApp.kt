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
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/** Manual dependency container: no DI framework, nothing heavy at startup. */
class AppContainer(app: Application) {
    val database: AppDatabase = AppDatabase.build(app)
    val settings = SettingsRepository(app)
    val scheduler = ReminderScheduler(app, database)
    val repository = TaskRepository(database, scheduler)
    val habits = com.taskflow.app.data.repo.HabitRepository(database, scheduler)
    val backups = BackupManager(app, database, scheduler, settings)
    val excel = com.taskflow.app.excel.ExcelManager(app, database, repository)
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

@OptIn(kotlinx.coroutines.FlowPreview::class)
class TaskflowApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createChannels(this)
        com.taskflow.app.voice.publishVoiceShortcut(this)
        // Keep the agenda notification in step with tasks, habits and settings while the app process lives.
        container.appScope.launch {
            kotlinx.coroutines.flow.combine(container.repository.tasks, container.habits.habits, container.settings.settings) { _, _, _ -> Unit }
                .debounce(700)
                .collect { runCatching { com.taskflow.app.notifications.AgendaNotifier.update(this@TaskflowApp) } }
        }
        container.appScope.launch {
            val freshInstall = !container.settings.current().seeded
            // Example tasks and habits are for the test build only: the real app starts clean, with just the default lists.
            val examples = com.taskflow.app.BuildConfig.DEBUG
            if (freshInstall) {
                if (examples) container.repository.seedIfEmpty() else container.repository.seedCategoriesIfEmpty()
                container.settings.setSeeded()
            }
            if (!container.settings.current().habitsSeeded) {
                if (freshInstall && examples) container.habits.seedIfEmpty()
                container.settings.setHabitsSeeded()
            }
            // Earlier versions added examples to every install. Take them out once, after a safety backup.
            if (!examples && !container.settings.current().samplesCleaned) {
                if (!freshInstall) runCatching {
                    if (container.backups.runAutomaticBackup().isSuccess) {
                        container.repository.removeSampleTasks()
                        container.habits.removeSampleHabits()
                    }
                }
                container.settings.setSamplesCleaned()
            }
            container.scheduler.rescheduleAll()
            runCatching { AutoBackupWorker.schedule(this@TaskflowApp, container.settings.current().backupFrequency) }
            runCatching { com.taskflow.app.notifications.AgendaNotifier.schedule(this@TaskflowApp) }
            runCatching { com.taskflow.app.backup.AutoExcelWorker.schedule(this@TaskflowApp, container.settings.current().excelFrequency) }
        }
    }
}
