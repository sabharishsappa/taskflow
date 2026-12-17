package com.sappa.annals.backup

import android.content.Context
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sappa.annals.AnnalsApp
import com.sappa.annals.R
import com.sappa.annals.data.prefs.BackupFrequency
import com.sappa.annals.reminders.ReminderScheduler
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Runs encrypted backups in the background (manual "back up now" and the scheduled ones).
 * A backup is first written as "<name>.part" and only renamed once complete, so an interrupted
 * backup (app killed, phone off, storage removed) never replaces or corrupts a good one.
 */
class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as AnnalsApp
        val c = app.container
        val target = inputData.getString(KEY_TARGET)
        val password = c.keys.backupPassword()
        if (password == null) {
            c.settings.recordBackupFailure("Backup skipped: set a backup password first")
            notifyResult("Backup skipped", "Set a backup password in Annals to enable backups.")
            return Result.failure()
        }
        return try {
            val summary = if (target != null) {
                val uri = Uri.parse(target)
                applicationContext.contentResolver.openOutputStream(uri, "wt").use { out ->
                    requireNotNull(out) { "Cannot open the backup file" }
                    c.backup.write(out, password) { setProgressAsync(workDataOf(KEY_PROGRESS to it)) }
                }
            } else {
                writeToFolder(app, password)
            }
            val status = "Backed up ${summary.entries} entries and ${summary.files} files"
            c.settings.recordBackup(System.currentTimeMillis(), status)
            if (target == null) notifyResult("Backup complete", status)
            Result.success(workDataOf(KEY_MESSAGE to status))
        } catch (e: Exception) {
            val msg = "Backup failed: ${e.message ?: e.javaClass.simpleName}"
            c.settings.recordBackupFailure(msg)
            notifyResult("Backup failed", e.message ?: "Unknown error")
            if (runAttemptCount < 2 && target == null) Result.retry() else Result.failure(workDataOf(KEY_MESSAGE to msg))
        } finally {
            password.fill('\u0000')
        }
    }

    private suspend fun writeToFolder(app: AnnalsApp, password: CharArray): BackupManager.Summary {
        val c = app.container
        val s = c.settings.current()
        val treeUri = s.backupTreeUri ?: throw IllegalStateException("No backup folder selected")
        val tree = DocumentFile.fromTreeUri(applicationContext, Uri.parse(treeUri))
            ?: throw IllegalStateException("The backup folder is no longer available")
        if (!tree.canWrite()) throw IllegalStateException("Annals can no longer write to the backup folder. Choose it again in Settings.")
        // Remove leftovers from interrupted runs.
        tree.listFiles().filter { it.name?.endsWith(".part") == true }.forEach { it.delete() }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        val finalName = "$AUTO_PREFIX$stamp.annals"
        val part = tree.createFile("application/octet-stream", "$finalName.part")
            ?: throw IllegalStateException("Could not create a file in the backup folder")
        val summary = applicationContext.contentResolver.openOutputStream(part.uri, "wt").use { out ->
            requireNotNull(out) { "Cannot write to the backup folder" }
            c.backup.write(out, password) { setProgressAsync(workDataOf(KEY_PROGRESS to it)) }
        }
        if (!runCatching { part.renameTo(finalName) }.getOrDefault(false)) {
            // Some storage providers can't rename: copy the completed file to its final name instead.
            val final = tree.createFile("application/octet-stream", finalName)
                ?: throw IllegalStateException("Could not finish the backup file")
            val resolver = applicationContext.contentResolver
            resolver.openInputStream(part.uri).use { input ->
                resolver.openOutputStream(final.uri, "wt").use { out -> requireNotNull(input).copyTo(requireNotNull(out), 64 * 1024) }
            }
            part.delete()
        }
        // Retention: keep the newest N automatic backups.
        val autos = tree.listFiles().filter { val n = it.name ?: ""; n.startsWith(AUTO_PREFIX) && n.endsWith(".annals") }
            .sortedByDescending { it.name }
        autos.drop(s.backupKeepCount.coerceAtLeast(1)).forEach { it.delete() }
        return summary
    }

    private fun notifyResult(title: String, text: String) {
        runCatching {
            val app = applicationContext as AnnalsApp
            app.container.reminders.ensureChannel()
            val n = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_BACKUP)
                .setSmallIcon(R.drawable.ic_stat_annals)
                .setContentTitle(title).setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true).build()
            NotificationManagerCompat.from(applicationContext).notify(7001, n)
        }
    }

    companion object {
        const val KEY_TARGET = "target"
        const val KEY_PROGRESS = "progress"
        const val KEY_MESSAGE = "message"
        const val AUTO_PREFIX = "Annals-auto-"
        const val MANUAL_WORK = "manual-backup"
        const val PERIODIC_WORK = "auto-backup"
    }
}

class BackupScheduler(private val context: Context) {
    private val wm get() = WorkManager.getInstance(context)

    /** Applies the user's backup frequency. Battery- and storage-friendly constraints. */
    suspend fun apply() {
        val app = context.applicationContext as AnnalsApp
        val s = app.container.settings.current()
        if (s.backupFrequency == BackupFrequency.OFF || s.backupTreeUri == null) {
            wm.cancelUniqueWork(BackupWorker.PERIODIC_WORK)
            return
        }
        val req = PeriodicWorkRequestBuilder<BackupWorker>(s.backupFrequency.days, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build())
            .setInitialDelay(15, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(BackupWorker.PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /** Backs up now to the chosen file (or the backup folder when [target] is null). */
    fun runNow(target: Uri?): java.util.UUID {
        val req = OneTimeWorkRequestBuilder<BackupWorker>()
            .setInputData(if (target != null) workDataOf(BackupWorker.KEY_TARGET to target.toString()) else workDataOf())
            .build()
        wm.enqueueUniqueWork(BackupWorker.MANUAL_WORK, ExistingWorkPolicy.KEEP, req)
        return req.id
    }
}
