package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupScheduler
import com.example.data.backup.LocalBackupEntry
import com.example.data.local.UserPreferences
import com.example.data.model.BackupScheduleFrequency
import com.example.data.model.DateTimeUtil
import com.example.ui.theme.LocalCadenceColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullBackupAndScheduleContent(
    preferences: UserPreferences,
    localBackups: List<LocalBackupEntry>,
    onBackUpNow: () -> Unit,
    onExportBackupFile: () -> Unit,
    onRestoreBackupFile: () -> Unit,
    onSetScheduleFrequency: (BackupScheduleFrequency) -> Unit,
    onSetScheduleTime: (Int, Int) -> Unit,
    onSetRetentionCount: (Int) -> Unit,
    onPickBackupFolder: () -> Unit,
    onClearBackupFolder: () -> Unit,
    onRestoreSnapshot: (LocalBackupEntry) -> Unit,
    onExportSnapshot: (LocalBackupEntry) -> Unit,
    onDeleteSnapshot: (LocalBackupEntry) -> Unit
) {
    val ext = LocalCadenceColors.current
    var showScheduleMenu by remember { mutableStateOf(false) }
    var showRetentionMenu by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingRestoreSnapshot by remember { mutableStateOf<LocalBackupEntry?>(null) }

    val nextScheduledMillis = remember(
        preferences.backupScheduleFrequency,
        preferences.backupScheduleHour,
        preferences.backupScheduleMinute,
        preferences.lastBackupAtMillis
    ) {
        BackupScheduler.computeNextBackupMillis(preferences)
    }

    // Coverage banner explaining full-state backup
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Complete App Backup",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = "Includes all categories, events, history, theme & colours, display size, text font, notifications, and all preferences.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )
            val lastLabel = if (preferences.lastBackupAtMillis > 0L) {
                "Last backup: ${formatTimestamp(preferences.lastBackupAtMillis, preferences.use24HourFormat)}"
            } else {
                "No backup created yet"
            }
            Text(
                text = buildString {
                    append(lastLabel)
                    if (nextScheduledMillis != null) {
                        append("\nNext auto-backup: ${formatTimestamp(nextScheduledMillis, preferences.use24HourFormat)}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    // Primary instant backup & file export/restore actions
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onBackUpNow,
            modifier = Modifier
                .weight(1f)
                .testTag("backup_now_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Back Up Now", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        FilledTonalButton(
            onClick = onRestoreBackupFile,
            modifier = Modifier
                .weight(1f)
                .testTag("restore_backup_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Restore File", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    OutlinedButton(
        onClick = onExportBackupFile,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_backup_button"),
        shape = RoundedCornerShape(12.dp)
    ) {
        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Export Full Backup File (.json)")
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    // Scheduled Auto-Backup Section
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.ScheduleSend,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "Scheduled Auto-Backup",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }

    // Schedule Frequency Compact Dropdown
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Auto-backup schedule", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Automatically save full snapshots",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box {
            CompactDropdownButton(
                label = preferences.backupScheduleFrequency.label,
                contentDescription = "Select backup schedule",
                onClick = { showScheduleMenu = true },
                testTag = "backup_schedule_dropdown_button"
            )
            DropdownMenu(
                expanded = showScheduleMenu,
                onDismissRequest = { showScheduleMenu = false }
            ) {
                BackupScheduleFrequency.entries.forEach { freq ->
                    val selected = preferences.backupScheduleFrequency == freq
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = freq.label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            onSetScheduleFrequency(freq)
                            showScheduleMenu = false
                        },
                        modifier = Modifier.testTag("backup_freq_${freq.name.lowercase()}")
                    )
                }
            }
        }
    }

    if (preferences.backupScheduleFrequency != BackupScheduleFrequency.OFF) {
        // Backup Time Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Backup time", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Preferred time of day to run",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showTimePicker = true }
                    .testTag("backup_time_picker_button"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = DateTimeUtil.formatTime(
                            preferences.backupScheduleHour,
                            preferences.backupScheduleMinute,
                            preferences.use24HourFormat
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Retention Count Compact Dropdown
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Keep snapshots", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Older backups are cleaned up automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                CompactDropdownButton(
                    label = "Last ${preferences.backupRetentionCount}",
                    contentDescription = "Select backup retention count",
                    onClick = { showRetentionMenu = true },
                    testTag = "backup_retention_dropdown_button"
                )
                DropdownMenu(
                    expanded = showRetentionMenu,
                    onDismissRequest = { showRetentionMenu = false }
                ) {
                    listOf(3, 5, 10, 20).forEach { count ->
                        val selected = preferences.backupRetentionCount == count
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Last $count snapshots",
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                onSetRetentionCount(count)
                                showRetentionMenu = false
                            },
                            modifier = Modifier.testTag("backup_retention_$count")
                        )
                    }
                }
            }
        }
    }

    // Optional Auto-Save External Folder via Android SAF (zero permissions)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onPickBackupFolder)
            .testTag("backup_folder_picker_row"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (preferences.backupFolderLabel != null) {
                        "Auto-save folder: ${preferences.backupFolderLabel}"
                    } else {
                        "Choose Auto-Save Folder (Optional)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (preferences.backupFolderLabel != null) {
                        "Backups also copy to this folder · Tap to change"
                    } else {
                        "Save scheduled backups to Downloads or Drive folder"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (preferences.backupFolderUri != null) {
                IconButton(
                    onClick = onClearBackupFolder,
                    modifier = Modifier.testTag("clear_backup_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear backup folder",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    // Saved Snapshots Quick Restore List
    if (localBackups.isNotEmpty()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Saved Snapshots (${localBackups.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "One-tap full restore",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            localBackups.forEach { entry ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snapshot_row_${entry.fileName}"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = formatTimestamp(entry.createdAtMillis, preferences.use24HourFormat),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = if (entry.isScheduled) ext.completed.copy(alpha = 0.15f)
                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (entry.isScheduled) "Auto" else "Manual",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (entry.isScheduled) ext.completed
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${entry.categoriesCount} cats · ${entry.activitiesCount} events · ${entry.occurrencesCount} logs · ${formatSize(entry.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = { pendingRestoreSnapshot = entry },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Restore", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { onExportSnapshot(entry) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save Copy", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(onClick = { onDeleteSnapshot(entry) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete backup snapshot",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Time Picker Dialog for Scheduled Backup Time
    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = preferences.backupScheduleHour,
            initialMinute = preferences.backupScheduleMinute,
            is24Hour = preferences.use24HourFormat
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Scheduled Backup Time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetScheduleTime(timeState.hour, timeState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Confirmation Dialog before restoring a local snapshot
    pendingRestoreSnapshot?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { pendingRestoreSnapshot = null },
            title = { Text("Restore Full Backup?") },
            text = {
                Text(
                    "This will restore everything from ${formatTimestamp(snapshot.createdAtMillis, preferences.use24HourFormat)}, including all categories, events, history, theme, font, display size, and preferences."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreSnapshot(snapshot)
                        pendingRestoreSnapshot = null
                    }
                ) {
                    Text("Restore Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreSnapshot = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CompactDropdownButton(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatTimestamp(millis: Long, use24Hour: Boolean): String {
    val pattern = if (use24Hour) "MMM d, yyyy · HH:mm" else "MMM d, yyyy · h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

private fun formatSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "${bytes} B"
        bytes < 1024 * 1024 -> "${(bytes / 1024.0).let { String.format(Locale.US, "%.1f", it) }} KB"
        else -> "${(bytes / (1024.0 * 1024.0)).let { String.format(Locale.US, "%.1f", it) }} MB"
    }
}
