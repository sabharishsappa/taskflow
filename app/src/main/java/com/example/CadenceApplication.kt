package com.example

import android.app.Application
import com.example.data.backup.BackupExportManager
import com.example.data.backup.BackupScheduler
import com.example.data.local.CadenceDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.CadenceRepository
import com.example.notifications.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CadenceApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: CadenceDatabase by lazy { CadenceDatabase.getInstance(this) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(this) }
    val reminderScheduler: ReminderScheduler by lazy { ReminderScheduler(this) }
    val backupScheduler: BackupScheduler by lazy { BackupScheduler(this) }
    val backupExportManager: BackupExportManager by lazy {
        BackupExportManager(this, database, preferencesRepository)
    }
    val repository: CadenceRepository by lazy {
        CadenceRepository(
            database = database,
            preferencesRepository = preferencesRepository,
            reminderScheduler = reminderScheduler,
            backupExportManager = backupExportManager,
            backupScheduler = backupScheduler
        )
    }

    override fun onCreate() {
        super.onCreate()
        reminderScheduler.ensureNotificationChannel()
        applicationScope.launch {
            repository.ensureDefaultCategories()
            repository.ensureInitialDummyEvents()
            repository.syncReminders()
            repository.syncBackupScheduleAndCatchUp()
        }
    }
}
