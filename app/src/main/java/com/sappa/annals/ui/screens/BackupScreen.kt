package com.sappa.annals.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.sappa.annals.backup.BackupManager
import com.sappa.annals.backup.BackupWorker
import com.sappa.annals.core.crypto.IntegrityException
import com.sappa.annals.core.crypto.NotABackupException
import com.sappa.annals.core.crypto.WrongPasswordException
import com.sappa.annals.data.prefs.BackupFrequency
import com.sappa.annals.export.formatSize
import com.sappa.annals.reminders.ReminderActions
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.LocalSnackbar
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.InfoBanner
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

fun backupErrorMessage(e: Throwable): String = when (e) {
    is WrongPasswordException -> "The password is incorrect for this backup."
    is NotABackupException -> "This file is not an Annals backup."
    is IntegrityException -> "The backup is damaged or has been modified: ${e.message}"
    is java.io.EOFException -> "The backup file is incomplete (it may have been cut off while copying)."
    else -> e.message ?: e.javaClass.simpleName
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(vm: MainViewModel) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val activity = LocalActivity.current
    val app = activity.application as com.sappa.annals.AnnalsApp
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var hasPassword by remember { mutableStateOf(c.keys.hasBackupPassword()) }
    var passwordDialog by remember { mutableStateOf(false) }
    var workId by remember { mutableStateOf<UUID?>(null) }
    val work by remember(workId) { workId?.let { WorkManager.getInstance(activity).getWorkInfoByIdFlow(it) } ?: flowOf(null) }.collectAsState(null)

    // Restore state
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restoreBusy by remember { mutableStateOf(false) }
    var restoreProgress by remember { mutableFloatStateOf(0f) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var verified by remember { mutableStateOf<BackupManager.Summary?>(null) }
    var mode by remember { mutableStateOf(BackupManager.Mode.MERGE) }
    var confirmReplace by remember { mutableStateOf(false) }
    var restoreResult by remember { mutableStateOf<String?>(null) }

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) workId = c.backupScheduler.runNow(uri)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching { activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            vm.launch {
                c.settings.setBackupTree(uri.toString())
                if (c.settings.current().backupFrequency == BackupFrequency.OFF) c.settings.setBackupFrequency(BackupFrequency.WEEKLY)
                c.backupScheduler.apply()
            }
        }
    }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) { restoreUri = uri; restorePassword = ""; restoreError = null; verified = null; restoreResult = null }
    }

    val folderName = settings.backupTreeUri?.let { runCatching { DocumentFile.fromTreeUri(activity, Uri.parse(it))?.name }.getOrNull() ?: "Selected folder" }
    val running = work?.state == WorkInfo.State.RUNNING || work?.state == WorkInfo.State.ENQUEUED
    val progress = work?.progress?.getFloat(BackupWorker.KEY_PROGRESS, 0f) ?: 0f

    fun runRestore() {
        val uri = restoreUri ?: return
        restoreBusy = true; restoreProgress = 0f; restoreError = null
        val pw = restorePassword
        scope.launch {
            runCatching {
                c.backup.restore({ activity.contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot read the file") }, pw.toCharArray(), mode) { restoreProgress = it }
            }.onSuccess { r ->
                restoreResult = if (mode == BackupManager.Mode.REPLACE) "Restored ${r.summary.entries} entries and ${r.files} files."
                else "Merged: ${r.added} added, ${r.updated} updated, ${r.skipped} already up to date."
                if (!c.keys.hasBackupPassword()) { c.keys.saveBackupPassword(pw.toCharArray()); hasPassword = true }
                ReminderActions.rescheduleAll(app)
                c.backupScheduler.apply()
                snackbar.showSnackbar("Restore complete")
            }.onFailure { restoreError = backupErrorMessage(it) }
            restoreBusy = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup & restore") },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(10.dp))
                        Text("End-to-end encrypted backups", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Each backup contains every entry, tag, category, reminder, setting and attachment. The whole file, including names and metadata, is encrypted with AES-256-GCM using a key derived from your backup password with Argon2id and a fresh random salt. Annals never uploads anything: you choose where the file goes.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Section("Backup password")
            if (hasPassword) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Set. Stored only in this phone's secure hardware keystore so scheduled backups can run.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                }
                TextButton(onClick = { passwordDialog = true }) { Icon(Icons.Outlined.Key, null); Spacer(Modifier.width(6.dp)); Text("Change backup password") }
            } else {
                InfoBanner(Icons.Outlined.Key, "Set a backup password to start making backups. If you forget it, the backups cannot be opened by anyone, including you.")
                Spacer(Modifier.height(8.dp))
                Button(onClick = { passwordDialog = true }) { Text("Set backup password") }
            }

            Section("Back up now")
            Text("Save an encrypted .annals file anywhere: phone storage, SD card, USB drive (where supported) or a folder synced by another app.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(enabled = hasPassword && !running, onClick = {
                    createFile.launch("Annals-backup-" + SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date()) + ".annals")
                }) { Icon(Icons.Outlined.Backup, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Create backup") }
                if (settings.backupTreeUri != null) OutlinedButton(enabled = hasPassword && !running, onClick = { workId = c.backupScheduler.runNow(null) }) { Text("To backup folder") }
            }
            if (running) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("Encrypting… ${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            work?.let { w ->
                if (w.state == WorkInfo.State.SUCCEEDED) StatusLine(true, w.outputData.getString(BackupWorker.KEY_MESSAGE) ?: "Backup complete")
                if (w.state == WorkInfo.State.FAILED) StatusLine(false, w.outputData.getString(BackupWorker.KEY_MESSAGE) ?: "Backup failed")
            }
            settings.lastBackupAt?.let {
                Spacer(Modifier.height(8.dp))
                Text("Last successful backup: " + SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(it)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            settings.lastBackupStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = LocalAnnalsColors.current.subtle) }

            Section("Automatic backups")
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Destination", style = MaterialTheme.typography.titleSmall)
                            Text(folderName ?: "No folder chosen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { pickFolder.launch(null) }) { Text(if (folderName == null) "Choose" else "Change") }
                    }
                    Spacer(Modifier.height(10.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val opts = BackupFrequency.entries
                        opts.forEachIndexed { i, f ->
                            SegmentedButton(settings.backupFrequency == f, {
                                vm.launch { c.settings.setBackupFrequency(f); c.backupScheduler.apply() }
                            }, SegmentedButtonDefaults.itemShape(i, opts.size), enabled = settings.backupTreeUri != null || f == BackupFrequency.OFF) { Text(f.label) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Runs in the background when the battery isn't low. Keeps the newest ${settings.backupKeepCount} automatic backups in the folder and deletes older ones. An interrupted backup never replaces a good one.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Keep", style = MaterialTheme.typography.labelLarge)
                        listOf(5, 10, 30).forEach { n ->
                            RadioButton(settings.backupKeepCount == n, { vm.launch { c.settings.setBackupKeep(n) } })
                            Text("$n", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Section("Restore")
            Text("Restore from any Annals backup, including on a new phone. The file is fully verified before anything changes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { pickBackup.launch(arrayOf("*/*")) }, enabled = !restoreBusy) { Icon(Icons.Outlined.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Choose backup file") }
            restoreUri?.let { uri ->
                Spacer(Modifier.height(12.dp))
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(DocumentFile.fromSingleUri(activity, uri)?.name ?: "Backup file", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        val v = verified
                        if (v == null) {
                            OutlinedTextField(
                                restorePassword, { restorePassword = it; restoreError = null }, label = { Text("Backup password") }, singleLine = true,
                                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(), isError = restoreError != null,
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(enabled = restorePassword.isNotEmpty() && !restoreBusy, onClick = {
                                restoreBusy = true; restoreError = null; restoreProgress = 0f
                                scope.launch {
                                    runCatching {
                                        c.backup.verify({ activity.contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot read the file") }, restorePassword.toCharArray()) { restoreProgress = it }
                                    }.onSuccess { verified = it }.onFailure { restoreError = backupErrorMessage(it) }
                                    restoreBusy = false
                                }
                            }) { Icon(Icons.Outlined.VerifiedUser, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Verify backup") }
                        } else {
                            StatusLine(true, "Backup verified: password correct, all ${v.files} files intact")
                            Text(
                                "Made ${SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(v.createdAt))} · ${v.entries} entries · ${v.tags} tags · ${v.attachments} attachments (${formatSize(v.fileBytes)}) · ${v.reminders} reminders",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(mode == BackupManager.Mode.MERGE, { mode = BackupManager.Mode.MERGE })
                                Column { Text("Merge (recommended)", style = MaterialTheme.typography.titleSmall); Text("Adds missing entries; keeps the newer version when both exist. Nothing is deleted.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(mode == BackupManager.Mode.REPLACE, { mode = BackupManager.Mode.REPLACE })
                                Column { Text("Replace everything", style = MaterialTheme.typography.titleSmall); Text("Erases this phone's journal and restores the backup exactly.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(enabled = !restoreBusy, onClick = { if (mode == BackupManager.Mode.REPLACE) { confirmReplace = true } else { runRestore() } }) { Text("Restore") }
                        }
                        if (restoreBusy) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { restoreProgress }, modifier = Modifier.fillMaxWidth())
                            Text(if (verified == null) "Deriving key and verifying…" else "Restoring… ${(restoreProgress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                        }
                        restoreError?.let { StatusLine(false, it) }
                        restoreResult?.let { StatusLine(true, it) }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 24.dp), color = LocalAnnalsColors.current.cardBorder)
            Text(
                "Backup password vs. app lock: the backup password encrypts backup files and works on any phone. The app lock PIN only protects this phone's screen and is never stored in backups.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }


    if (confirmReplace) {
        var ack by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("Replace all data?") },
            text = {
                Column {
                    Text("Every entry, tag and attachment currently on this phone will be replaced by the backup. Entries that exist only on this phone will be lost.")
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                        Checkbox(ack, { ack = it }); Text("I understand", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = { TextButton(enabled = ack, onClick = { confirmReplace = false; runRestore() }) { Text("Replace", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("Cancel") } },
        )
    }

    if (passwordDialog) BackupPasswordDialog(hasPassword, verifyCurrent = { cur -> c.keys.backupPassword()?.let { String(it) == cur } ?: true }, onSave = { pw ->
        c.keys.saveBackupPassword(pw.toCharArray()); hasPassword = true; passwordDialog = false
        scope.launch { snackbar.showSnackbar("Backup password saved. Older backups still use their original password.") }
    }, onDismiss = { passwordDialog = false })
}

@Composable
private fun BackupPasswordDialog(changing: Boolean, verifyCurrent: (String) -> Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    val strength = when {
        pw.length >= 14 && pw.any { it.isDigit() } && pw.any { !it.isLetterOrDigit() } -> "Strong"
        pw.length >= 10 -> "Good"
        pw.length >= 8 -> "Fair"
        else -> "Too short"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (changing) "Change backup password" else "Set backup password") },
        text = {
            Column {
                if (changing) {
                    OutlinedTextField(current, { current = it; err = null }, label = { Text("Current password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(pw, { pw = it; err = null }, label = { Text("New password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Strength: $strength · at least 8 characters; a passphrase of 4+ words is best") })
                OutlinedTextField(confirm, { confirm = it; err = null }, label = { Text("Repeat new password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                    Spacer(Modifier.width(6.dp))
                    Text("There is no recovery. Write the password down and keep it somewhere safe.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                err = when {
                    changing && !verifyCurrent(current) -> "Current password is incorrect"
                    pw.length < 8 -> "Use at least 8 characters"
                    pw != confirm -> "Passwords don't match"
                    else -> null
                }
                if (err == null) onSave(pw)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Section(title: String) {
    Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
}

@Composable
private fun StatusLine(ok: Boolean, text: String) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, Modifier.size(18.dp), tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
    }
}

