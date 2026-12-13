package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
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
import com.example.ui.components.CadenceCard
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.ChoiceChip
import com.example.ui.components.Eyebrow
import com.example.ui.components.FullBackupAndScheduleContent
import com.example.ui.components.GroupDivider
import com.example.ui.components.ScreenTitle
import com.example.ui.components.SegmentedPills
import com.example.ui.components.SettingsGroup
import com.example.ui.components.SettingsRow
import com.example.ui.components.SettingsSwitchRow
import com.example.ui.components.SubPageHeader
import com.example.ui.components.contentOn
import com.example.ui.theme.LocalCadenceColors
import com.example.ui.theme.previewFontFamily
import com.example.ui.theme.themePreviewColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SettingsPage { HOME, APPEARANCE, TIMELINE, REMINDERS, CATEGORIES, BACKUP, ABOUT }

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
    onSetUpcomingCount: (Int) -> Unit,
    onSetRemindersEnabled: (Boolean) -> Unit,
    onSetAlwaysOnTimeline: (Boolean) -> Unit,
    onRefreshNotifications: () -> Unit,
    onSetDefaultReminderOffset: (Int) -> Unit,
    onSendTestNotification: () -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onOpenRoutines: () -> Unit,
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
    var page by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
    var permissionGranted by remember(hasNotificationPermission) { mutableStateOf(hasNotificationPermission) }
    val needsPermission = !permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    BackHandler(enabled = page != SettingsPage.HOME) { page = SettingsPage.HOME }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        if (granted) onRefreshNotifications()
        onNotify(if (granted) "Notification permission granted" else "Notification permission denied")
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val csv = onGenerateCsv()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                }
            }.onSuccess { onNotify("Activity history exported to CSV") }
                .onFailure { onNotify("CSV export failed: ${it.localizedMessage ?: "Error"}") }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                }
            }.onSuccess { onImportCsv(it) }.onFailure { onNotify("Could not read file") }
        }
    }

    var pendingExportSnapshot by remember { mutableStateOf<LocalBackupEntry?>(null) }
    var pendingRestoreFileContent by remember { mutableStateOf<String?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val snapshotToExport = pendingExportSnapshot
        pendingExportSnapshot = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = if (snapshotToExport != null) onReadLocalBackupJson(snapshotToExport) else onGenerateBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
            }.onSuccess { onNotify("Full backup file saved successfully") }
                .onFailure { onNotify("Backup failed: ${it.localizedMessage ?: "Error"}") }
        }
    }

    val restoreJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                }
            }.onSuccess { content ->
                if (content.isBlank()) onNotify("Backup file is empty") else pendingRestoreFileContent = content
            }.onFailure { onNotify("Could not open backup file") }
        }
    }

    val pickBackupFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val friendlyName = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Backup Folder" }
            onSetBackupFolder(treeUri.toString(), friendlyName)
        }.onFailure { onNotify("Could not grant access to selected folder") }
    }

    val todayIso = remember { DateTimeUtil.civilFromDays(DateTimeUtil.todayEpochDay()).isoString() }
    val exportCsv = { exportCsvLauncher.launch("cadence_history_$todayIso.csv") }
    val importCsv = { importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) }

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (targetState != SettingsPage.HOME) {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "settingsPages"
    ) { current ->
        PageScaffold {
            when (current) {
                SettingsPage.HOME -> homePage(
                    preferences = preferences,
                    categoriesCount = categories.size,
                    totalActivitiesCount = totalActivitiesCount,
                    onOpen = { page = it },
                    onOpenRoutines = onOpenRoutines,
                    onExportCsv = exportCsv,
                    onImportCsv = importCsv
                )
                SettingsPage.APPEARANCE -> appearancePage(
                    preferences, onSetThemeMode, onSetColorTheme, onSetDisplaySize, onSetFontStyle
                ) { page = SettingsPage.HOME }
                SettingsPage.TIMELINE -> timelinePage(
                    preferences, onSetTimelineViewMode, onSetUse24Hour, onSetShowCompleted, onSetShowSkipped, onSetUpcomingCount
                ) { page = SettingsPage.HOME }
                SettingsPage.REMINDERS -> remindersPage(
                    preferences = preferences,
                    needsPermission = needsPermission,
                    onRequestPermission = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    onSetAlwaysOn = { enabled ->
                        if (enabled && needsPermission) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        onSetAlwaysOnTimeline(enabled)
                    },
                    onSetReminders = { enabled ->
                        if (enabled && needsPermission) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        onSetRemindersEnabled(enabled)
                    },
                    onSetDefaultOffset = onSetDefaultReminderOffset,
                    onTest = {
                        if (needsPermission) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else onSendTestNotification()
                    }
                ) { page = SettingsPage.HOME }
                SettingsPage.CATEGORIES -> categoriesPage(
                    categories, onAddCategory, onEditCategory, onDeleteCategory
                ) { page = SettingsPage.HOME }
                SettingsPage.BACKUP -> backupPage(
                    preferences = preferences,
                    localBackups = localBackups,
                    onBackUpNow = onBackUpNow,
                    onExportBackupFile = {
                        pendingExportSnapshot = null
                        exportJsonLauncher.launch("cadence_full_backup_$todayIso.json")
                    },
                    onRestoreBackupFile = { restoreJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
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
                    onDeleteSnapshot = onDeleteLocalBackup,
                    onExportCsv = exportCsv,
                    onImportCsv = importCsv
                ) { page = SettingsPage.HOME }
                SettingsPage.ABOUT -> aboutPage { page = SettingsPage.HOME }
            }
        }
    }

    pendingRestoreFileContent?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingRestoreFileContent = null },
            title = { Text("Restore complete backup?") },
            text = {
                Text("Restoring this backup file will replace your current categories, events, history, theme, font, display size, notification choices, and all preferences.")
            },
            confirmButton = {
                Button(onClick = {
                    onRestoreBackupJson(json)
                    pendingRestoreFileContent = null
                }) { Text("Restore everything") }
            },
            dismissButton = { TextButton(onClick = { pendingRestoreFileContent = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PageScaffold(content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("settings_list"),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            content = content
        )
    }
}

// ---------------- Home ----------------

private fun LazyListScope.homePage(
    preferences: UserPreferences,
    categoriesCount: Int,
    totalActivitiesCount: Int,
    onOpen: (SettingsPage) -> Unit,
    onOpenRoutines: () -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit
) {
    item(key = "title") { ScreenTitle(eyebrow = "Make it yours", title = "Settings") }
    item(key = "profile") {
        val ext = LocalCadenceColors.current
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(ext.heroBrush)
        ) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_cadence_icon_art_1797134471514),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Cadence", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        "$totalActivitiesCount routines · $categoriesCount categories",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        if (preferences.lastBackupAtMillis > 0L)
                            "Last backup ${DateTimeUtil.formatShortDate(DateTimeUtil.todayEpochDay(preferences.lastBackupAtMillis))}"
                        else "No backup yet",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
    item(key = "g_personal") {
        val ext = LocalCadenceColors.current
        SettingsGroup(title = "Personalize") {
            SettingsRow(Icons.Rounded.Palette, ext.accent, "Appearance", "Theme, colours, size and font", value = preferences.colorTheme.label, onClick = { onOpen(SettingsPage.APPEARANCE) }, modifier = Modifier.testTag("settings_appearance"))
            GroupDivider()
            SettingsRow(Icons.Rounded.ViewTimeline, Color(0xFF3B82F6), "Timeline", "Default view, time format, visibility", value = viewModeLabel(preferences.timelineViewMode), onClick = { onOpen(SettingsPage.TIMELINE) }, modifier = Modifier.testTag("settings_timeline"))
        }
    }
    item(key = "g_track") {
        val ext = LocalCadenceColors.current
        SettingsGroup(title = "Stay on track") {
            SettingsRow(Icons.Rounded.NotificationsActive, ext.pending, "Reminders & notifications", "Alarms, always-on timeline, test alert", value = if (preferences.remindersGloballyEnabled) "On" else "Off", onClick = { onOpen(SettingsPage.REMINDERS) }, modifier = Modifier.testTag("settings_reminders"))
            GroupDivider()
            SettingsRow(Icons.Rounded.Tune, ext.completed, "Routines", "Pause, resume, discontinue or delete", value = "$totalActivitiesCount", onClick = onOpenRoutines)
            GroupDivider()
            SettingsRow(Icons.Rounded.Category, Color(0xFFEC4899), "Categories", "Names, icons and colours", value = "$categoriesCount", onClick = { onOpen(SettingsPage.CATEGORIES) }, modifier = Modifier.testTag("settings_categories"))
        }
    }
    item(key = "g_data") {
        SettingsGroup(title = "Your data") {
            SettingsRow(Icons.Rounded.Backup, Color(0xFF8B5CF6), "Backup & restore", "Full snapshots, schedule, external folder", value = preferences.backupScheduleFrequency.label, onClick = { onOpen(SettingsPage.BACKUP) }, modifier = Modifier.testTag("settings_backup"))
            GroupDivider()
            SettingsRow(Icons.Rounded.Download, Color(0xFF0EA5E9), "Export history (CSV)", "Spreadsheet with every record", onClick = onExportCsv, modifier = Modifier.testTag("export_csv_button"))
            GroupDivider()
            SettingsRow(Icons.Rounded.Upload, Color(0xFF14B8A6), "Import history (CSV)", "Merge an exported file without duplicates", onClick = onImportCsv, modifier = Modifier.testTag("import_csv_button"))
        }
    }
    item(key = "g_about") {
        SettingsGroup {
            SettingsRow(Icons.Rounded.Info, Color(0xFF64748B), "About Cadence", value = "2.0", onClick = { onOpen(SettingsPage.ABOUT) })
        }
    }
}

private fun viewModeLabel(mode: TimelineViewMode) = when (mode) {
    TimelineViewMode.DAY -> "Day"
    TimelineViewMode.DATE_WISE_LIST -> "Agenda"
    TimelineViewMode.COMPACT_LIST -> "Checklist"
}

// ---------------- Appearance ----------------

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.appearancePage(
    preferences: UserPreferences,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetColorTheme: (AppColorTheme) -> Unit,
    onSetDisplaySize: (AppDisplaySize) -> Unit,
    onSetFontStyle: (AppFontStyle) -> Unit,
    onBack: () -> Unit
) {
    item(key = "hdr") { SubPageHeader("Appearance", "Make Cadence look the way you like", onBack) }
    item(key = "mode") {
        CadenceCard {
            Eyebrow("Mode")
            Spacer(Modifier.height(10.dp))
            SegmentedPills(
                options = ThemeMode.entries.toList(),
                selected = preferences.themeMode,
                label = { it.label },
                onSelect = onSetThemeMode,
                tagPrefix = "theme_mode",
                tag = { it.name.lowercase() },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    item(key = "colors") {
        val ext = LocalCadenceColors.current
        CadenceCard {
            Eyebrow("Colour theme")
            Spacer(Modifier.height(12.dp))
            val rows = AppColorTheme.entries.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { theme ->
                            val (a, b) = themePreviewColors(theme, ext.isDark)
                            val sel = preferences.colorTheme == theme
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (sel) ext.accentSoft else MaterialTheme.colorScheme.surfaceContainerLow)
                                    .then(if (sel) Modifier.border(2.dp, ext.accent, RoundedCornerShape(20.dp)) else Modifier)
                                    .clickable { onSetColorTheme(theme) }
                                    .padding(vertical = 14.dp)
                                    .testTag("color_theme_${theme.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(a, b))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (sel) Icon(Icons.Rounded.Check, null, tint = contentOn(a), modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    theme.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    item(key = "size") {
        CadenceCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FormatSize, null, tint = LocalCadenceColors.current.accent)
                Spacer(Modifier.width(8.dp))
                Eyebrow("Display size")
            }
            Spacer(Modifier.height(10.dp))
            SegmentedPills(
                options = AppDisplaySize.entries.toList(),
                selected = preferences.displaySize,
                label = { if (it == AppDisplaySize.EXTRA_LARGE) "XL" else it.label },
                onSelect = onSetDisplaySize,
                tagPrefix = "display_size",
                tag = { it.name.lowercase() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text("Scales text and spacing across the app.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    item(key = "font") {
        val ext = LocalCadenceColors.current
        CadenceCard(contentPadding = PaddingValues(vertical = 10.dp)) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TextFields, null, tint = ext.accent)
                Spacer(Modifier.width(8.dp))
                Eyebrow("Typeface")
            }
            AppFontStyle.entries.forEach { f ->
                val sel = preferences.fontStyle == f
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSetFontStyle(f) }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                        .testTag("font_${f.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            f.label,
                            fontFamily = previewFontFamily(f),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = previewFontFamily(f))
                        )
                        Text(
                            "The quick rhythm of daily habits",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = previewFontFamily(f)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (sel) ext.accent else Color.Transparent)
                            .border(2.dp, if (sel) ext.accent else MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (sel) Icon(Icons.Rounded.Check, null, tint = contentOn(ext.accent), modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

// ---------------- Timeline ----------------

private fun LazyListScope.timelinePage(
    preferences: UserPreferences,
    onSetViewMode: (TimelineViewMode) -> Unit,
    onSetUse24: (Boolean) -> Unit,
    onSetShowCompleted: (Boolean) -> Unit,
    onSetShowSkipped: (Boolean) -> Unit,
    onSetUpcomingCount: (Int) -> Unit,
    onBack: () -> Unit
) {
    item(key = "hdr") { SubPageHeader("Timeline", "How your day is laid out", onBack) }
    item(key = "views") {
        val ext = LocalCadenceColors.current
        CadenceCard(contentPadding = PaddingValues(vertical = 8.dp)) {
            Eyebrow("Default view", modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
            TimelineViewMode.entries.forEach { m ->
                val sel = preferences.timelineViewMode == m
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSetViewMode(m) }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                        .testTag("settings_view_${m.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(viewModeLabel(m), style = MaterialTheme.typography.titleMedium)
                        Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (sel) Icon(Icons.Rounded.Check, null, tint = ext.accent)
                }
            }
        }
    }
    item(key = "toggles") {
        val ext = LocalCadenceColors.current
        SettingsGroup {
            SettingsSwitchRow(Icons.Rounded.Schedule, Color(0xFF3B82F6), "24-hour time", "Show 18:30 instead of 6:30 PM", preferences.use24HourFormat, onSetUse24, testTag = "toggle_24h")
            GroupDivider()
            SettingsSwitchRow(Icons.Rounded.DoneAll, ext.completed, "Show completed", "Keep finished activities in the timeline", preferences.showCompletedInTimeline, onSetShowCompleted, testTag = "toggle_show_completed")
            GroupDivider()
            SettingsSwitchRow(Icons.Rounded.SkipNext, ext.skipped, "Show skipped", "Keep skipped activities visible for quick undo", preferences.showSkippedInTimeline, onSetShowSkipped, testTag = "toggle_show_skipped")
        }
    }
    item(key = "upcoming") {
        val ext = LocalCadenceColors.current
        CadenceCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Queue, null, tint = ext.accent)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Up next queue", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "How many upcoming events show on Today and in the always-on notification",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 7, 10).forEach { n ->
                    ChoiceChip("$n", preferences.upcomingEventsCount == n, { onSetUpcomingCount(n) }, Modifier.weight(1f))
                }
            }
        }
    }
}

// ---------------- Reminders ----------------

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.remindersPage(
    preferences: UserPreferences,
    needsPermission: Boolean,
    onRequestPermission: () -> Unit,
    onSetAlwaysOn: (Boolean) -> Unit,
    onSetReminders: (Boolean) -> Unit,
    onSetDefaultOffset: (Int) -> Unit,
    onTest: () -> Unit,
    onBack: () -> Unit
) {
    item(key = "hdr") { SubPageHeader("Reminders", "Offline alarms that work without internet", onBack) }
    if (needsPermission) {
        item(key = "perm") {
            val ext = LocalCadenceColors.current
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onRequestPermission)
                    .testTag("grant_notification_permission_btn"),
                shape = RoundedCornerShape(24.dp),
                color = ext.pendingBg
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, null, tint = ext.pending)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Allow notifications", style = MaterialTheme.typography.titleMedium)
                        Text("Cadence needs permission to remind you.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Allow", style = MaterialTheme.typography.labelLarge, color = ext.pending)
                }
            }
        }
    }
    item(key = "toggles") {
        val ext = LocalCadenceColors.current
        SettingsGroup {
            SettingsSwitchRow(Icons.Rounded.PushPin, ext.accent, "Always-on timeline", "Pin upcoming events in the notification shade and lock screen", preferences.alwaysOnTimelineEnabled, onSetAlwaysOn, testTag = "toggle_always_on_timeline")
            GroupDivider()
            SettingsSwitchRow(Icons.Rounded.NotificationsActive, ext.pending, "Activity reminders", "Alarms with Complete, Snooze and Reschedule actions", preferences.remindersGloballyEnabled, onSetReminders, testTag = "toggle_reminders")
        }
    }
    item(key = "offset") {
        CadenceCard {
            Text("Default timing for new routines", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "At time", 10 to "10 min before", 15 to "15 min before", 30 to "30 min before").forEach { (m, l) ->
                    ChoiceChip(l, preferences.defaultReminderOffsetMinutes == m, { onSetDefaultOffset(m) })
                }
            }
        }
    }
    item(key = "test") {
        val ext = LocalCadenceColors.current
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable(onClick = onTest)
                .testTag("test_notification_button"),
            shape = CircleShape,
            color = ext.accent
        ) {
            Text(
                "Send a test notification",
                style = MaterialTheme.typography.titleSmall,
                color = contentOn(ext.accent),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
    }
}

// ---------------- Categories ----------------

private fun LazyListScope.categoriesPage(
    categories: List<CategoryEntity>,
    onAdd: () -> Unit,
    onEdit: (CategoryEntity) -> Unit,
    onDelete: (CategoryEntity) -> Unit,
    onBack: () -> Unit
) {
    item(key = "hdr") { SubPageHeader("Categories", "${categories.size} groups for your routines", onBack) }
    item(key = "list") {
        CadenceCard(contentPadding = PaddingValues(vertical = 6.dp)) {
            categories.sortedBy { it.sortOrder }.forEachIndexed { i, cat ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onEdit(cat) }
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryIconBadge(cat.iconKey, cat.colorArgb, size = 40.dp, iconSize = 20.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(cat.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onEdit(cat) }) {
                        Icon(Icons.Rounded.Edit, "Edit ${cat.name}", modifier = Modifier.size(18.dp))
                    }
                    if (categories.size > 1) {
                        IconButton(onClick = { onDelete(cat) }) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete ${cat.name}", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (i != categories.lastIndex) GroupDivider()
            }
        }
    }
    item(key = "add") {
        val ext = LocalCadenceColors.current
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable(onClick = onAdd)
                .testTag("add_category_button"),
            shape = CircleShape,
            color = ext.accent
        ) {
            Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add, null, tint = contentOn(ext.accent))
                Spacer(Modifier.width(6.dp))
                Text("Add category", style = MaterialTheme.typography.titleSmall, color = contentOn(ext.accent))
            }
        }
    }
    item(key = "note") {
        Text(
            "A category can only be deleted when no routine uses it. Keep at least one category.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}

// ---------------- Backup ----------------

private fun LazyListScope.backupPage(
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
    onDeleteSnapshot: (LocalBackupEntry) -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onBack: () -> Unit
) {
    item(key = "hdr") { SubPageHeader("Backup & restore", "Everything, including your settings", onBack) }
    item(key = "content") {
        CadenceCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FullBackupAndScheduleContent(
                    preferences = preferences,
                    localBackups = localBackups,
                    onBackUpNow = onBackUpNow,
                    onExportBackupFile = onExportBackupFile,
                    onRestoreBackupFile = onRestoreBackupFile,
                    onSetScheduleFrequency = onSetScheduleFrequency,
                    onSetScheduleTime = onSetScheduleTime,
                    onSetRetentionCount = onSetRetentionCount,
                    onPickBackupFolder = onPickBackupFolder,
                    onClearBackupFolder = onClearBackupFolder,
                    onRestoreSnapshot = onRestoreSnapshot,
                    onExportSnapshot = onExportSnapshot,
                    onDeleteSnapshot = onDeleteSnapshot
                )
            }
        }
    }
    item(key = "csv") {
        SettingsGroup(title = "Spreadsheet history") {
            SettingsRow(Icons.Rounded.TableChart, Color(0xFF0EA5E9), "Export history (CSV / Excel)", "UTF-8 file with statuses and reschedules", onClick = onExportCsv)
            GroupDivider()
            SettingsRow(Icons.Rounded.Upload, Color(0xFF14B8A6), "Import history (CSV)", "Merge exported records without duplicates", onClick = onImportCsv)
        }
    }
}

// ---------------- About ----------------

private fun LazyListScope.aboutPage(onBack: () -> Unit) {
    item(key = "hdr") { SubPageHeader("About", null, onBack) }
    item(key = "body") {
        CadenceCard {
            Image(
                painter = painterResource(R.drawable.ic_cadence_icon_art_1797134471514),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(26.dp))
            )
            Spacer(Modifier.height(14.dp))
            Text("Cadence 2.0", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "An offline-first habit and daily activity tracker. Everything stays on your device: routines, history, reminders and backups.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            listOf(
                "Swipe a card right to complete, left to skip",
                "Tap a card for snooze, reschedule and edit",
                "Tap any chart, bar or heatmap day to see its records",
                "Daily habits earn streak milestones from 3 to 365 days"
            ).forEach {
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(LocalCadenceColors.current.accent))
                    Spacer(Modifier.width(10.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
