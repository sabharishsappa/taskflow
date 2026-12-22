package com.taskflow.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.taskflow.app.BuildConfig
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Palette
import com.taskflow.app.domain.AccentColor
import com.taskflow.app.ui.components.SelectRow
import com.taskflow.app.ui.components.Choice
import com.taskflow.app.backup.RestoreMode
import com.taskflow.app.data.repo.AppSettings
import com.taskflow.app.data.repo.BackupFrequency
import com.taskflow.app.domain.ThemeMode
import com.taskflow.app.notifications.NotificationHelper
import com.taskflow.app.ui.components.ChoiceChip
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.screens.tasks.SimpleToggle
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.state.PendingRestore
import com.taskflow.app.ui.theme.TaskflowColors
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel, onOpenArchive: () -> Unit, onOpenImport: () -> Unit, bottomPadding: Dp) {
    val prefs = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val pendingRestore by viewModel.pendingRestore.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val formats = LocalFormats.current
    val stamp = { LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) }
    var chooseAuto by remember { mutableStateOf(false) }

    var canNotify by remember { mutableStateOf(NotificationHelper.canNotify(context)) }
    var exactAlarms by remember { mutableStateOf(viewModel.schedulerCanExact()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            canNotify = NotificationHelper.canNotify(context)
            val exact = viewModel.schedulerCanExact()
            if (exact && !exactAlarms) viewModel.rescheduleAll()
            exactAlarms = exact
        }
    }

    val backupFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(viewModel::backupTo) }
    val restoreFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::readBackup) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            viewModel.setBackupFolder(uri.toString())
        }
    }
    val pickExcelFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            viewModel.setExcelFolder(uri.toString())
        }
    }
    var soundName by remember { mutableStateOf(com.taskflow.app.notifications.NotificationHelper.soundName(context)) }
    var vibrate by remember { mutableStateOf(com.taskflow.app.notifications.NotificationHelper.reminderVibrate(context)) }
    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = r.data?.getParcelableExtra<android.net.Uri>(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val value = when {
                uri == null -> ""
                uri == android.provider.Settings.System.DEFAULT_NOTIFICATION_URI -> null
                else -> uri.toString()
            }
            com.taskflow.app.notifications.NotificationHelper.setReminderSound(context, value, vibrate)
            soundName = com.taskflow.app.notifications.NotificationHelper.soundName(context)
        }
    }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX)) { uri -> uri?.let(viewModel::exportExcel) }
    val templateFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX)) { uri -> uri?.let(viewModel::saveTemplate) }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.readExcel(it, onOpenImport) } }

    // Settings opens on a short list of sections; each section has its own page.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(page != null) { page = null }
    val webRunning by com.taskflow.app.web.WebAccessService.running.collectAsStateWithLifecycle()
    val pageTitle = when (page) {
        "general" -> "General"
        "notifications" -> "Notifications & reminders"
        "appearance" -> "Appearance"
        "web" -> "Web access"
        "backup" -> "Backup & restore"
        "excel" -> "Excel import & export"
        "voice" -> "Voice capture"
        "about" -> "About"
        else -> "Settings"
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (page == null) {
            Text(
                "Settings", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, lineHeight = 36.sp),
                modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 10.dp, bottom = 8.dp),
            )
        } else {
            Row(Modifier.statusBarsPadding().fillMaxWidth().padding(start = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { page = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text(pageTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding + 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (page == null) {
                item {
                    Group("") {
                        NavRow(Icons.Rounded.Tune, "General", "Task manager, habit tracker, completed tasks") { page = "general" }
                        Divider()
                        NavRow(
                            Icons.Rounded.NotificationsActive, "Notifications & reminders",
                            "Default reminder: " + com.taskflow.app.domain.ReminderLead.label(prefs.reminderLead).lowercase() + ", sound, snooze",
                        ) { page = "notifications" }
                        Divider()
                        NavRow(
                            Icons.Rounded.Palette, "Appearance",
                            "${prefs.themeMode.label} theme, ${prefs.accent.label}, " + if (prefs.compact) "compact view" else "comfortable view",
                        ) { page = "appearance" }
                    }
                }
                item {
                    Group("") {
                        NavRow(
                            Icons.Rounded.Backup, "Backup & restore",
                            prefs.lastBackupAt?.let { "Last backup ${formats.dateTime(it)}" } ?: "Back up, restore and automatic backups",
                        ) { page = "backup" }
                        if (prefs.tasksEnabled) {
                            Divider()
                            NavRow(Icons.Rounded.TableChart, "Excel import & export", "Export, import, template and automatic export") { page = "excel" }
                        }
                        Divider()
                        NavRow(Icons.Rounded.Language, "Web access", if (webRunning) "On. Open Taskflow in a browser" else "Off") { page = "web" }
                        if (prefs.tasksEnabled) {
                            Divider()
                            NavRow(Icons.Rounded.Mic, "Voice capture", "Voice tasks, power button and shortcuts") { page = "voice" }
                            Divider()
                            NavRow(Icons.Rounded.Archive, "Archived tasks", "Hidden from lists, kept for reference", onClick = onOpenArchive)
                        }
                    }
                }
                item {
                    Group("") {
                        NavRow(Icons.Rounded.Description, "About", "Taskflow ${BuildConfig.VERSION_NAME}, private by design") { page = "about" }
                    }
                }
            }
            if (page == "general") item {
                Group("") {
                    SwitchRow(Icons.Rounded.TaskAlt, "Task manager", "Tasks, calendar, categories and Excel", prefs.tasksEnabled) { viewModel.setModules(it, prefs.habitsEnabled) }
                    Divider()
                    SwitchRow(Icons.Rounded.SelfImprovement, "Habit tracker", "Daily routines, streaks and insights", prefs.habitsEnabled) { viewModel.setModules(prefs.tasksEnabled, it) }
                    Divider()
                    SwitchRow(
                        Icons.Rounded.DoneAll, "Show completed tasks",
                        "Keep finished tasks and habits in lists, the timeline, the calendar and the web. Off keeps lists clean.", prefs.showCompleted,
                    ) { viewModel.setShowCompleted(it) }
                }
            }
            if (page == "web") item {
                val webOn by com.taskflow.app.web.WebAccessService.running.collectAsStateWithLifecycle()
                val webError by com.taskflow.app.web.WebAccessService.error.collectAsStateWithLifecycle()
                var pin by remember { mutableStateOf(com.taskflow.app.web.WebAccessService.pin(context)) }
                Group("") {
                    SwitchRow(
                        Icons.Rounded.Language, "Use Taskflow in a browser",
                        "Manage tasks and habits from a computer on the same Wi-Fi. Data stays on this phone.", webOn,
                    ) { on -> if (on) com.taskflow.app.web.WebAccessService.start(context) else com.taskflow.app.web.WebAccessService.stop(context) }
                    if (webOn) {
                        Divider()
                        InfoRow(
                            Icons.Rounded.Link, com.taskflow.app.web.WebAccessService.address() ?: "Connect this phone to Wi-Fi",
                            "Open this address in a browser and enter PIN $pin. Turn web access off when you're done.",
                        )
                        TextButton(
                            onClick = {
                                pin = com.taskflow.app.web.WebAccessService.newPin(context)
                                com.taskflow.app.web.WebAccessService.stop(context); com.taskflow.app.web.WebAccessService.start(context)
                            },
                            modifier = Modifier.padding(start = 56.dp),
                        ) { Text("Make a new PIN") }
                    }
                    webError?.let { Divider(); InfoRow(Icons.Rounded.Link, "Couldn't start web access", it) }
                }
            }
            if (page == "appearance") item {
                Group("") {
                    SelectRow(Icons.Rounded.DarkMode, "Theme", ThemeMode.entries.map { Choice(it, it.label) }, prefs.themeMode, { viewModel.setTheme(it) })
                    Divider()
                    SelectRow(
                        Icons.Rounded.Palette, "Accent colour", AccentColor.entries.map { Choice(it, it.label, color = androidx.compose.ui.graphics.Color(if (TaskflowColors.extended.isDark) it.dark else it.light)) },
                        prefs.accent, { viewModel.setAccent(it) },
                    )
                    Divider()
                    SelectRow(
                        Icons.Rounded.ViewAgenda, "View", listOf(Choice(false, "Comfortable"), Choice(true, "Compact")), prefs.compact,
                        { viewModel.setCompact(it) }, subtitle = "Compact fits more tasks and habits on screen",
                    )
                    Divider()
                    SwitchRow(Icons.Rounded.AccessTime, "24-hour time", formats.time(17 * 60 + 30), prefs.use24Hour) { viewModel.setUse24Hour(it) }
                    Divider()
                    SelectRow(
                        Icons.Rounded.CalendarViewWeek, "Week starts on",
                        listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY).map { Choice(it, it.name.lowercase().replaceFirstChar(Char::uppercase)) },
                        prefs.weekStart, { viewModel.setWeekStart(it) },
                    )
                }
            }
            if (page == "notifications") item {
                Group("") {
                    if (!canNotify) {
                        WarningRow("Notifications are blocked", "Allow notifications so reminders can reach you.") {
                            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }
                        Divider()
                    }
                    if (!exactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        WarningRow("Precise reminders are off", "Allow alarms & reminders so notifications arrive on time.") {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                        }
                        Divider()
                    }
                    if (canNotify && exactAlarms) {
                        InfoRow(Icons.Rounded.CheckCircle, "Reminders are ready", "Notifications arrive on time with Complete, Snooze and Delete.", TaskflowColors.extended.success)
                        Divider()
                    }
                    SelectRow(
                        Icons.Rounded.NotificationsActive, "Default reminder",
                        (listOf(com.taskflow.app.domain.ReminderLead.NONE) + com.taskflow.app.domain.ReminderLead.CHOICES).map { Choice(it, com.taskflow.app.domain.ReminderLead.label(it)) },
                        prefs.reminderLead, { viewModel.setReminderLead(it) },
                        subtitle = "Set for a task when you give it a time. You can change it on each task.",
                    )
                    Divider()
                    SelectRow(
                        Icons.Rounded.Snooze, "Default snooze", AppSettings.SNOOZE_CHOICES.map { m -> Choice(m, if (m < 60) "$m minutes" else "${m / 60} hour") },
                        prefs.snoozeMinutes, { viewModel.setSnooze(it) }, subtitle = "Snooze also offers 30 min, 1 hour, tomorrow or a custom time",
                    )
                    Divider()
                    SwitchRow(
                        Icons.Rounded.ViewAgenda, "Today's agenda in notifications",
                        "A quiet notification with what's due today, 4 at a time", prefs.agendaEnabled,
                    ) { viewModel.setAgenda(it) }
                    Divider()
                    NavRow(Icons.Rounded.VolumeUp, "Reminder sound", soundName) {
                        pickSound.launch(
                            Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_NOTIFICATION or android.media.RingtoneManager.TYPE_ALARM)
                                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, "Reminder sound")
                                .putExtra(
                                    android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                    com.taskflow.app.notifications.NotificationHelper.reminderSound(context).let {
                                        when (it) { null -> android.provider.Settings.System.DEFAULT_NOTIFICATION_URI; "" -> null; else -> android.net.Uri.parse(it) }
                                    },
                                )
                        )
                    }
                    Divider()
                    SwitchRow(Icons.Rounded.Vibration, "Vibrate", "Vibrate when a reminder arrives", vibrate) { on ->
                        com.taskflow.app.notifications.NotificationHelper.setReminderSound(context, com.taskflow.app.notifications.NotificationHelper.reminderSound(context), on)
                        vibrate = on
                    }
                    Divider()
                    NavRow(Icons.Rounded.NotificationsActive, "Test reminder", "Play the sound and vibration now") {
                        com.taskflow.app.notifications.NotificationHelper.showTest(context)
                    }
                }
            }
            if (page == "backup") item {
                Group("") {
                    NavRow(Icons.Rounded.Backup, "Back up now", "Save a verified backup file anywhere you choose") { backupFile.launch("taskflow-backup-${stamp()}.json") }
                    Divider()
                    NavRow(Icons.Rounded.Restore, "Restore from file", "Pick a backup from this or another device") { restoreFile.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }
                    Divider()
                    SelectRow(
                        Icons.Rounded.Schedule, "Automatic backups", BackupFrequency.entries.map { Choice(it, it.label) }, prefs.backupFrequency,
                        { viewModel.setBackupFrequency(it, context) }, subtitle = "Keeps the 10 most recent",
                    )
                    Divider()
                    NavRow(
                        Icons.Rounded.Folder, "Backup location",
                        prefs.backupFolder?.let { folderName(it) } ?: "App storage on this device. Tap to choose a folder (e.g. SD card or Downloads).",
                    ) { pickFolder.launch(null) }
                    if (prefs.backupFolder != null) {
                        TextButton(onClick = { viewModel.setBackupFolder(null) }, modifier = Modifier.padding(start = 56.dp)) { Text("Use app storage instead") }
                    }
                    Divider()
                    NavRow(
                        Icons.Rounded.History, "Restore an automatic backup",
                        prefs.lastBackupAt?.let { "Last backup ${formats.dateTime(it)}: ${prefs.lastBackupMessage ?: ""}" } ?: "No automatic backup yet",
                    ) { chooseAuto = true }
                    if (prefs.backupFrequency != BackupFrequency.OFF) {
                        TextButton(onClick = viewModel::backupNow, modifier = Modifier.padding(start = 56.dp)) { Text("Run automatic backup now") }
                    }
                }
            }
            if (page == "excel") item {
                Group("") {
                    NavRow(Icons.Rounded.FileUpload, "Export to Excel", "All tasks including completed, with IDs, repeats and subtasks") { exportFile.launch("taskflow-tasks-${stamp()}.xlsx") }
                    Divider()
                    NavRow(Icons.Rounded.FileDownload, "Import from Excel", "Preview and check rows before anything is saved") { importFile.launch(arrayOf(XLSX, "application/octet-stream", "*/*")) }
                    Divider()
                    NavRow(Icons.Rounded.TableChart, "Download sample template", "Example rows plus a sheet explaining every column") { templateFile.launch("taskflow-template.xlsx") }
                    Divider()
                    SelectRow(
                        Icons.Rounded.Schedule, "Automatic Excel export", BackupFrequency.entries.map { Choice(it, it.label) }, prefs.excelFrequency,
                        { viewModel.setExcelFrequency(it, context) }, subtitle = "Saves a new .xlsx on a schedule, keeps 10",
                    )
                    Divider()
                    NavRow(
                        Icons.Rounded.Folder, "Export location",
                        prefs.excelFolder?.let { folderName(it) } ?: "Downloads/Taskflow. Tap to choose another folder.",
                    ) { pickExcelFolder.launch(null) }
                    if (prefs.excelFolder != null) {
                        TextButton(onClick = { viewModel.setExcelFolder(null) }, modifier = Modifier.padding(start = 56.dp)) { Text("Use Downloads/Taskflow instead") }
                    }
                    Divider()
                    NavRow(
                        Icons.Rounded.History, "Last automatic export",
                        prefs.lastExcelAt?.let { "${formats.dateTime(it)}: ${prefs.lastExcelMessage ?: ""}" } ?: "None yet",
                    ) { viewModel.excelExportNow() }
                    TextButton(onClick = viewModel::excelExportNow, modifier = Modifier.padding(start = 56.dp)) { Text("Run export now") }
                }
            }
            if (page == "voice") item {
                Group("") {
                    NavRow(Icons.Rounded.Mic, "Add task by voice", "Says it, saves it under Unscheduled") {
                        context.startActivity(com.taskflow.app.voice.voiceIntent(context))
                    }
                    Divider()
                    NavRow(
                        Icons.Rounded.PowerSettingsNew, "Use the power button",
                        "Set Taskflow as the Digital assistant app. Phones that open the assistant on a long press of the power button will then start voice capture.",
                    ) {
                        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                            .onFailure { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
                    }
                    Divider()
                    InfoRow(
                        Icons.Rounded.Widgets, "Other shortcuts",
                        "Add the \"Voice task\" widget to your home screen, add the \"Voice task\" tile to quick settings, or long-press the app icon.",
                    )
                }
            }
            if (page == "about") item {
                Group("") {
                    InfoRow(Icons.Rounded.Description, "Taskflow ${BuildConfig.VERSION_NAME}", "Premium offline task manager")
                    Divider()
                    InfoRow(Icons.Rounded.Lock, "Private by design", "No account, no internet, no ads, no tracking. Everything stays on this device.")
                }
            }
        }
    }

    pendingRestore?.let { RestoreDialog(it, viewModel) }
    if (chooseAuto) AutoBackupPicker(viewModel, onDismiss = { chooseAuto = false })
}

private fun folderName(uri: String): String = runCatching {
    DocumentsContract.getTreeDocumentId(Uri.parse(uri)).substringAfter(':').ifEmpty { "Selected folder" }.let { "Folder: $it" }
}.getOrDefault("Selected folder")

@Composable
private fun RestoreDialog(p: PendingRestore, viewModel: MainViewModel) {
    val formats = LocalFormats.current
    var confirmReplace by remember { mutableStateOf(false) }
    val c = p.preview.counts
    if (!confirmReplace) {
        AlertDialog(
            onDismissRequest = viewModel::cancelRestore,
            title = { Text("Restore backup") },
            text = {
                Column {
                    Text("Backup verified", color = TaskflowColors.extended.success, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("Made ${formats.dateTime(p.preview.createdAt)} with Taskflow ${p.preview.appVersion}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${c["tasks"] ?: 0} tasks · ${c["categories"] ?: 0} categories · ${c["subtasks"] ?: 0} subtasks · ${c["series"] ?: 0} repeating series",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Merge keeps everything you have now and adds what's missing. Replace makes this device match the backup exactly.", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { viewModel.restore(RestoreMode.MERGE) }) { Text("Merge with current data") }
                    TextButton(onClick = { confirmReplace = true }) { Text("Replace all data", color = TaskflowColors.extended.danger) }
                    TextButton(onClick = viewModel::cancelRestore) { Text("Cancel") }
                }
            },
        )
    } else {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            icon = { Icon(Icons.Rounded.WarningAmber, null, tint = TaskflowColors.extended.danger) },
            title = { Text("Replace all data?") },
            text = { Text("All current tasks, categories and history on this device will be deleted and replaced by the backup. This can't be undone. Back up first if you might need them.") },
            confirmButton = { TextButton(onClick = { viewModel.restore(RestoreMode.REPLACE) }) { Text("Replace", color = TaskflowColors.extended.danger) } },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("Back") } },
        )
    }
}

@Composable
private fun AutoBackupPicker(viewModel: MainViewModel, onDismiss: () -> Unit) {
    val files = remember { viewModel.internalBackups() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Automatic backups") },
        text = {
            if (files.isEmpty()) Text("No automatic backups in app storage yet. Backups saved to a folder you chose can be restored with Restore from file.")
            else Column(Modifier.verticalScroll(rememberScrollState())) {
                files.forEach { f ->
                    Text(
                        f.name.removePrefix("taskflow-backup-").removeSuffix(".json"), style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { onDismiss(); viewModel.readBackupFile(f) }.padding(vertical = 12.dp),
                    )
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column {
        if (title.isNotEmpty()) Text(
            title.uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        TfCard(contentPadding = 0.dp) { Column { content() } }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun RowIcon(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
    }
    Spacer(Modifier.width(14.dp))
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp).semantics { contentDescription = title },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, message: String, tint: Color = MaterialTheme.colorScheme.primary) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        RowIcon(icon, tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WarningRow(title: String, message: String, onClick: () -> Unit) {
    val warn = TaskflowColors.extended.warning
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(Icons.Rounded.WarningAmber, warn)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = warn, fontWeight = FontWeight.Medium)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("Fix", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
