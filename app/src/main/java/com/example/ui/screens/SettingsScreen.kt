package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.backup.LocalBackupEntry
import com.example.data.local.CategoryEntity
import com.example.data.local.UserPreferences
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplaySize
import com.example.data.model.AppFontStyle
import com.example.data.model.BackupScheduleFrequency
import com.example.data.model.DateTimeUtil
import com.example.data.model.ThemeMode
import com.example.data.model.TimelineViewMode
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.FullBackupAndScheduleContent
import com.example.ui.theme.LocalCadenceColors
import com.example.ui.theme.previewFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    categories: List<CategoryEntity>,
    localBackups: List<LocalBackupEntry>,
    totalActivitiesCount: Int,
    hasNotificationPermission: Boolean,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetColorTheme: (AppColorTheme) -> Unit,
    onSetDisplaySize: (AppDisplaySize) -> Unit,
    onSetFontStyle: (AppFontStyle) -> Unit,
    onSetUse24Hour: (Boolean) -> Unit,
    onSetShowCompleted: (Boolean) -> Unit,
    onSetShowSkipped: (Boolean) -> Unit,
    onSetTimelineViewMode: (TimelineViewMode) -> Unit,
    onSetRemindersEnabled: (Boolean) -> Unit,
    onSetAlwaysOnTimeline: (Boolean) -> Unit,
    onRefreshNotifications: () -> Unit,
    onSetDefaultReminderOffset: (Int) -> Unit,
    onSendTestNotification: () -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onManageActivities: () -> Unit,
    onBackUpNow: () -> Unit,
    onSetBackupScheduleFrequency: (BackupScheduleFrequency) -> Unit,
    onSetBackupScheduleTime: (Int, Int) -> Unit,
    onSetBackupRetentionCount: (Int) -> Unit,
    onSetBackupFolder: (String?, String?) -> Unit,
    onRestoreLocalBackup: (LocalBackupEntry) -> Unit,
    onReadLocalBackupJson: suspend (LocalBackupEntry) -> String,
    onDeleteLocalBackup: (LocalBackupEntry) -> Unit,
    onGenerateCsv: suspend () -> String,
    onImportCsv: (String) -> Unit,
    onGenerateBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var permissionGranted by remember(hasNotificationPermission) { mutableStateOf(hasNotificationPermission) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) {
            onRefreshNotifications()
        }
        onNotify(if (granted) "Notification permission granted" else "Notification permission denied")
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val csv = onGenerateCsv()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onSuccess {
                onNotify("Activity history exported to CSV")
            }.onFailure {
                onNotify("CSV export failed: ${it.localizedMessage ?: "Error"}")
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: ""
                }
            }.onSuccess { content ->
                onImportCsv(content)
            }.onFailure {
                onNotify("Could not read file")
            }
        }
    }

    var pendingExportSnapshot by remember { mutableStateOf<LocalBackupEntry?>(null) }
    var pendingRestoreFileContent by remember { mutableStateOf<String?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val snapshotToExport = pendingExportSnapshot
        pendingExportSnapshot = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = if (snapshotToExport != null) {
                    onReadLocalBackupJson(snapshotToExport)
                } else {
                    onGenerateBackupJson()
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onSuccess {
                onNotify("Full backup file saved successfully")
            }.onFailure {
                onNotify("Backup failed: ${it.localizedMessage ?: "Error"}")
            }
        }
    }

    val restoreJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: ""
                }
            }.onSuccess { content ->
                if (content.isBlank()) {
                    onNotify("Backup file is empty")
                } else {
                    pendingRestoreFileContent = content
                }
            }.onFailure {
                onNotify("Could not open backup file")
            }
        }
    }

    val pickBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val friendlyName = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Backup Folder" }
            onSetBackupFolder(treeUri.toString(), friendlyName)
        }.onFailure {
            onNotify("Could not grant access to selected folder")
        }
    }

    val todayIso = remember { DateTimeUtil.civilFromDays(DateTimeUtil.todayEpochDay()).isoString() }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "settings_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "PREFERENCES & DATA",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Appearance & Theme
            item(key = "section_appearance") {
                val isDark = LocalCadenceColors.current.isDark
                SettingsSectionCard(title = "Appearance", icon = Icons.Rounded.Palette) {
                    Text(
                        text = "Theme mode",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_${mode.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    var showColorMenu by remember { mutableStateOf(false) }
                    val activeSwatch = Color(
                        if (isDark) preferences.colorTheme.previewDarkArgb
                        else preferences.colorTheme.previewLightArgb
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Theme colour",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = preferences.colorTheme.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showColorMenu = true }
                                    .testTag("theme_color_dropdown_button"),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(activeSwatch)
                                            .border(
                                                width = 1.dp,
                                                color = if (activeSwatch.luminance() > 0.7f) {
                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                                } else {
                                                    Color.White.copy(alpha = 0.5f)
                                                },
                                                shape = CircleShape
                                            )
                                    )
                                    Text(
                                        text = preferences.colorTheme.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Select theme colour",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showColorMenu,
                                onDismissRequest = { showColorMenu = false }
                            ) {
                                AppColorTheme.entries.forEach { palette ->
                                    val selected = preferences.colorTheme == palette
                                    val swatchColor = Color(
                                        if (isDark) palette.previewDarkArgb else palette.previewLightArgb
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = palette.label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor)
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (swatchColor.luminance() > 0.7f) {
                                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                                        } else {
                                                            Color.White.copy(alpha = 0.45f)
                                                        },
                                                        shape = CircleShape
                                                    )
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
                                            onSetColorTheme(palette)
                                            showColorMenu = false
                                        },
                                        modifier = Modifier.testTag("color_theme_${palette.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Display size compact dropdown
                    var showDisplaySizeMenu by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Display size",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Scale text and UI spacing",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showDisplaySizeMenu = true }
                                    .testTag("display_size_dropdown_button"),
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
                                        text = preferences.displaySize.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Select display size",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showDisplaySizeMenu,
                                onDismissRequest = { showDisplaySizeMenu = false }
                            ) {
                                AppDisplaySize.entries.forEach { sizeOption ->
                                    val selected = preferences.displaySize == sizeOption
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = sizeOption.label,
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
                                            onSetDisplaySize(sizeOption)
                                            showDisplaySizeMenu = false
                                        },
                                        modifier = Modifier.testTag("display_size_${sizeOption.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Text font compact dropdown (each font previewed in its own typeface)
                    var showFontMenu by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Text font",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Choose app typeface",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showFontMenu = true }
                                    .testTag("text_font_dropdown_button"),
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
                                        text = preferences.fontStyle.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = previewFontFamily(preferences.fontStyle),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Select text font",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showFontMenu,
                                onDismissRequest = { showFontMenu = false }
                            ) {
                                AppFontStyle.entries.forEach { fontOption ->
                                    val selected = preferences.fontStyle == fontOption
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = fontOption.label,
                                                fontFamily = previewFontFamily(fontOption),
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
                                            onSetFontStyle(fontOption)
                                            showFontMenu = false
                                        },
                                        modifier = Modifier.testTag("text_font_${fontOption.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Timeline Preferences
            item(key = "section_timeline") {
                SettingsSectionCard(title = "Timeline Preferences", icon = Icons.Rounded.Schedule) {
                    var showTimelineViewMenu by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Timeline view",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = preferences.timelineViewMode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showTimelineViewMenu = true }
                                    .testTag("settings_timeline_view_dropdown"),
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
                                        text = preferences.timelineViewMode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Select timeline view",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showTimelineViewMenu,
                                onDismissRequest = { showTimelineViewMenu = false }
                            ) {
                                TimelineViewMode.entries.forEach { mode ->
                                    val selected = preferences.timelineViewMode == mode
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = mode.label,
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
                                            onSetTimelineViewMode(mode)
                                            showTimelineViewMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsToggleRow(
                        title = "24-hour time format",
                        subtitle = "Display times as 18:30 instead of 6:30 PM",
                        checked = preferences.use24HourFormat,
                        onCheckedChange = onSetUse24Hour
                    )
                    SettingsToggleRow(
                        title = "Show completed in timeline",
                        subtitle = "Keep finished activities visible in Timeline view",
                        checked = preferences.showCompletedInTimeline,
                        onCheckedChange = onSetShowCompleted
                    )
                    SettingsToggleRow(
                        title = "Show skipped in timeline",
                        subtitle = "Keep skipped activities visible for quick undo",
                        checked = preferences.showSkippedInTimeline,
                        onCheckedChange = onSetShowSkipped
                    )
                }
            }

            // Smart Reminders & Notifications
            item(key = "section_notifications") {
                SettingsSectionCard(title = "Reminders & Notifications", icon = Icons.Rounded.NotificationsActive) {
                    SettingsToggleRow(
                        title = "Always-on timeline notification",
                        subtitle = "Keep upcoming events pinned in the notification shade & lock screen",
                        checked = preferences.alwaysOnTimelineEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            onSetAlwaysOnTimeline(enabled)
                        },
                        switchTestTag = "toggle_always_on_timeline"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsToggleRow(
                        title = "Local activity reminders",
                        subtitle = "Schedule offline alarms with Complete, Snooze & Reschedule actions",
                        checked = preferences.remindersGloballyEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            onSetRemindersEnabled(enabled)
                        }
                    )

                    if (!permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        FilledTonalButton(
                            onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_notification_permission_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Grant Notification Permission")
                        }
                    }

                    Text(
                        text = "Default reminder timing for new activities",
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "At time", 10 to "10m before", 15 to "15m before", 30 to "30m before").forEach { (min, label) ->
                            FilterChip(
                                selected = preferences.defaultReminderOffsetMinutes == min,
                                onClick = { onSetDefaultReminderOffset(min) },
                                label = { Text(label) }
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            if (!permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSendTestNotification()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_notification_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Send Test Notification")
                    }
                }
            }

            // Categories & Routine Management
            item(key = "section_categories") {
                SettingsSectionCard(title = "Categories & Routines", icon = Icons.Rounded.Tune) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onManageActivities)
                            .testTag("settings_manage_activities_row"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Manage All Activities",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "$totalActivitiesCount configured · Pause, resume, or discontinue",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            Text(
                                text = "Open",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Categories (${categories.size})", style = MaterialTheme.typography.titleSmall)
                        TextButton(
                            onClick = onAddCategory,
                            modifier = Modifier.testTag("settings_add_category_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Category")
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.forEach { cat ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryIconBadge(
                                        iconKey = cat.iconKey,
                                        colorArgb = cat.colorArgb,
                                        size = 36.dp,
                                        iconSize = 18.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onEditCategory(cat) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit ${cat.name}",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (categories.size > 1) {
                                        IconButton(onClick = { onDeleteCategory(cat) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete ${cat.name}",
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
            }

            // Full Backup, Restore, Scheduled Auto-Backup & CSV Export
            item(key = "section_data") {
                SettingsSectionCard(title = "Backup, Restore & Schedule", icon = Icons.Rounded.Backup) {
                    FullBackupAndScheduleContent(
                        preferences = preferences,
                        localBackups = localBackups,
                        onBackUpNow = onBackUpNow,
                        onExportBackupFile = {
                            pendingExportSnapshot = null
                            exportJsonLauncher.launch("cadence_full_backup_$todayIso.json")
                        },
                        onRestoreBackupFile = {
                            restoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        onSetScheduleFrequency = onSetBackupScheduleFrequency,
                        onSetScheduleTime = onSetBackupScheduleTime,
                        onSetRetentionCount = onSetBackupRetentionCount,
                        onPickBackupFolder = { pickBackupFolderLauncher.launch(null) },
                        onClearBackupFolder = { onSetBackupFolder(null, null) },
                        onRestoreSnapshot = onRestoreLocalBackup,
                        onExportSnapshot = { entry ->
                            pendingExportSnapshot = entry
                            exportJsonLauncher.launch(entry.fileName)
                        },
                        onDeleteSnapshot = onDeleteLocalBackup
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Spreadsheet History (CSV)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.FileDownload,
                        title = "Export Activity History (CSV / Excel)",
                        subtitle = "UTF-8 spreadsheet with full history, statuses, and reschedules",
                        onClick = { exportCsvLauncher.launch("cadence_history_$todayIso.csv") },
                        testTag = "export_csv_button"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.FileUpload,
                        title = "Import Activity History (CSV)",
                        subtitle = "Merge previously exported CSV records without duplicates",
                        onClick = { importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                        testTag = "import_csv_button"
                    )
                }
            }
        }
    }

    pendingRestoreFileContent?.let { jsonContent ->
        AlertDialog(
            onDismissRequest = { pendingRestoreFileContent = null },
            title = { Text("Restore Complete Backup?") },
            text = {
                Text(
                    "Restoring this backup file will replace your current categories, events, history, theme, font, display size, notification choices, and all preferences."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreBackupJson(jsonContent)
                        pendingRestoreFileContent = null
                    }
                ) {
                    Text("Restore Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreFileContent = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
