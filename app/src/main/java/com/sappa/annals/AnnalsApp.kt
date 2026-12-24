package com.sappa.annals

import android.app.Application
import com.sappa.annals.backup.BackupManager
import com.sappa.annals.backup.BackupScheduler
import com.sappa.annals.core.security.AppLock
import com.sappa.annals.core.security.DeviceKeys
import com.sappa.annals.data.db.AnnalsDatabase
import com.sappa.annals.data.files.AttachmentStore
import com.sappa.annals.data.prefs.SettingsRepository
import com.sappa.annals.data.repo.JournalRepository
import com.sappa.annals.export.Exporter
import com.sappa.annals.reminders.ReminderActions
import com.sappa.annals.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AnnalsApp : Application() {
    lateinit var container: AppContainer
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            val c = container
            c.repo.seedDefaults()
            c.reminders.ensureChannel()
            c.repo.store.clearTemp(olderThanMs = 0)
            c.repo.purgeExpiredTrash(c.settings.current().trashDays)
            runCatching { c.vault.convertLegacyNotes() }
            if (!c.repo.searchIndexHealthy()) c.repo.reindexAll()
            ReminderActions.rescheduleAll(this@AnnalsApp)
            c.backupScheduler.apply()
            com.sappa.annals.reminders.Memories.apply(this@AnnalsApp)
        }
    }
}

/** Manual dependency container. Everything is local; the only network code is the opt-in local Wi-Fi web access (web/). */
class AppContainer(app: AnnalsApp) {
    val keys = DeviceKeys(app)
    val settings = SettingsRepository(app)
    val db: AnnalsDatabase = AnnalsDatabase.open(app, keys.databaseKey())
    val store = AttachmentStore(app, keys.fileKey())
    val repo = JournalRepository(db, store)
    val reminders = ReminderScheduler(app)
    val vault = com.sappa.annals.data.repo.VaultRepository(db, com.sappa.annals.core.vault.VaultCipher(keys.vaultKey()), store)
    val backup = BackupManager(repo, settings, vault)
    val backupScheduler = BackupScheduler(app)
    val exporter = Exporter(app, repo)
    val lock = AppLock(app)
    val vaultSession = com.sappa.annals.core.security.VaultSession()
}
