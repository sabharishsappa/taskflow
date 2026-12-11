package com.taskflow.app.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.taskflow.app.TaskflowApp
import com.taskflow.app.data.repo.BackupFrequency
import java.util.concurrent.TimeUnit

/** Writes a scheduled backup. Runs only when the battery isn't low; WorkManager batches it with other work. */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as TaskflowApp).container
        return if (container.backups.runAutomaticBackup().isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "auto_backup"
        private const val LEGACY_DIGEST = "daily_digest"

        fun schedule(context: Context, frequency: BackupFrequency) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(LEGACY_DIGEST)
            if (frequency == BackupFrequency.OFF) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(frequency.hours.toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .addTag("freq-${frequency.name}")
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}

/** Writes a scheduled Excel export of all tasks to the chosen folder, or Downloads/Taskflow. */
class AutoExcelWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as TaskflowApp).container
        return if (container.excel.runAutomaticExport(container.settings).isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "auto_excel_export"

        fun schedule(context: Context, frequency: BackupFrequency) {
            val wm = WorkManager.getInstance(context)
            if (frequency == BackupFrequency.OFF) { wm.cancelUniqueWork(NAME); return }
            val request = PeriodicWorkRequestBuilder<AutoExcelWorker>(frequency.hours.toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .addTag("freq-${frequency.name}")
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
