package com.taskflow.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.taskflow.app.BuildConfig
import com.taskflow.app.data.repo.AppSettings
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.TaskViewMode
import com.taskflow.app.domain.ThemeMode
import com.taskflow.app.notifications.NotificationHelper
import com.taskflow.app.notifications.ReminderScheduler
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.Spacing
import com.taskflow.app.ui.theme.TaskflowColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private data class Choice<T>(val value: T, val label: String)
private class PickerRequest<T>(val title: String, val options: List<Choice<T>>, val selected: T, val onPick: (T) -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel, scheduler: ReminderScheduler, onOpenArchive: () -> Unit) {
    val prefs = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val archived by viewModel.archivedTasks.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val formats = LocalFormats.current
    var picker by remember { mutableStateOf<PickerRequest<*>?>(null) }
    var confirmRestore by remember { mutableStateOf<Uri?>(null) }
    var showDigestTime by remember { mutableStateOf(false) }
    var confirmSample by remember { mutableStateOf(false) }

    // Re-check system permission state whenever the screen resumes.
    var canNotify by remember { mutableStateOf(NotificationHelper.canNotify(context)) }
    var exactAlarms by remember { mutableStateOf(scheduler.canScheduleExact()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            canNotify = NotificationHelper.canNotify(context)
            val exact = scheduler.canScheduleExact()
            if (exact && !exactAlarms) viewModel.refreshAlarms()
            exactAlarms = exact
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.exportBackup(it) }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> confirmRestore = uri }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.exportCsv(it) }
    }
    val stamp = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text("Settings", style = MaterialTheme.typography.headlineMedium) }

        item {
            Group("Appearance") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RowIcon(Icons.Rounded.DarkMode)
                        Text("Theme", style = MaterialTheme.typography.bodyLarge)
                    }
                    Spacer(Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { i, m ->
                            SegmentedButton(
                                selected = prefs.themeMode == m, onClick = { viewModel.setTheme(m) },
                                shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                            ) { Text(if (m == ThemeMode.SYSTEM) "System" else m.label) }
                        }
                    }
                }
            }
        }

        item {
            Group("Tasks") {
                NavRow(Icons.AutoMirrored.Rounded.ViewList, "Default task view", prefs.defaultView.label) {
                    picker = PickerRequest("Default task view", TaskViewMode.entries.map { Choice(it, it.label) }, prefs.defaultView) { viewModel.setDefaultView(it) }
                }
                Divider()
                NavRow(Icons.AutoMirrored.Rounded.Sort, "Default sorting", "${prefs.defaultSort.field.label}, ${if (prefs.defaultSort.ascending) "ascending" else "descending"}") {
                    picker = PickerRequest(
                        "Default sorting",
                        SortField.entries.flatMap { f -> listOf(Choice(f to true, "${f.label} ↑"), Choice(f to false, "${f.label} ↓")) },
                        prefs.defaultSort.field to prefs.defaultSort.ascending,
                    ) { (f, asc) -> viewModel.setDefaultSort(com.taskflow.app.domain.SortOption(f, asc)) }
                }
                Divider()
                SwitchRow(Icons.Rounded.TaskAlt, "Show completed tasks", "Keep finished tasks visible in lists", prefs.showCompleted) { viewModel.setShowCompleted(it) }
            }
        }

        item {
            Group("Date & time") {
                NavRow(Icons.Rounded.CalendarToday, "Week starts on", prefs.weekStart.getDisplayName(TextStyle.FULL, Locale.getDefault())) {
                    picker = PickerRequest(
                        "Week starts on",
                        listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY).map { Choice(it, it.getDisplayName(TextStyle.FULL, Locale.getDefault())) },
                        prefs.weekStart,
                    ) { viewModel.setWeekStart(it) }
                }
                Divider()
                NavRow(Icons.Rounded.DateRange, "Date format", LocalDate.now().format(DateTimeFormatter.ofPattern(prefs.datePattern))) {
                    picker = PickerRequest(
                        "Date format",
                        AppSettings.DATE_PATTERNS.map { Choice(it, LocalDate.now().plusDays(10).format(DateTimeFormatter.ofPattern(it))) },
                        prefs.datePattern,
                    ) { viewModel.setDatePattern(it) }
                }
                Divider()
                SwitchRow(Icons.Rounded.AccessTime, "24-hour time", formats.time(17 * 60 + 30), prefs.use24Hour) { viewModel.setUse24Hour(it) }
            }
        }

        item {
            Group("Reminders & notifications") {
                if (!canNotify) {
                    WarningRow("Notifications are blocked", "Allow notifications so reminders can reach you.") {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        context.startActivity(intent)
                    }
                    Divider()
                }
                if (!exactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    WarningRow("Precise reminders are off", "Allow alarms & reminders so notifications arrive on time.") {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                    }
                    Divider()
                }
                SwitchRow(Icons.Rounded.Notifications, "Notifications", "Reminders, due alerts and summaries", prefs.notificationsEnabled) { viewModel.setNotifications(it) }
                Divider()
                SwitchRow(Icons.Rounded.NotificationsActive, "Due-time alerts", "Notify when a task becomes due", prefs.dueNotifications, enabled = prefs.notificationsEnabled) { viewModel.setDueNotifications(it) }
                Divider()
                SwitchRow(Icons.Rounded.WbSunny, "Daily summary", "Overdue, today and tomorrow at ${formats.time(prefs.digestMinutes)}", prefs.digestEnabled, enabled = prefs.notificationsEnabled) { viewModel.setDigest(it) }
                Divider()
                NavRow(Icons.Rounded.AccessTime, "Summary time", formats.time(prefs.digestMinutes), enabled = prefs.notificationsEnabled && prefs.digestEnabled) { showDigestTime = true }
                Divider()
                NavRow(Icons.Rounded.Alarm, "Default reminder", offsetLabel(prefs.defaultReminderOffset)) {
                    picker = PickerRequest("Default reminder for new tasks", AppSettings.REMINDER_OFFSETS.map { Choice(it, offsetLabel(it)) }, prefs.defaultReminderOffset) { viewModel.setReminderOffset(it) }
                }
                Divider()
                NavRow(Icons.Rounded.Snooze, "Snooze duration", "${prefs.snoozeMinutes} minutes") {
                    picker = PickerRequest("Snooze duration", AppSettings.SNOOZE_OPTIONS.map { Choice(it, "$it minutes") }, prefs.snoozeMinutes) { viewModel.setSnooze(it) }
                }
            }
        }

        item {
            Group("Data") {
                NavRow(Icons.Rounded.CloudUpload, "Back up data", "Save everything to a JSON file") { backupLauncher.launch("taskflow-backup-$stamp.json") }
                Divider()
                NavRow(Icons.Rounded.CloudDownload, "Restore from backup", "Replace local data with a backup file") { restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
                Divider()
                NavRow(Icons.Rounded.TableChart, "Export to CSV", "Opens in Excel, Sheets and Numbers") { csvLauncher.launch("taskflow-tasks-$stamp.csv") }
                Divider()
                NavRow(Icons.Rounded.Archive, "Archived tasks", if (archived.isEmpty()) "None" else "${archived.size} archived") { onOpenArchive() }
                Divider()
                NavRow(Icons.Rounded.Science, "Add sample tasks", "Load demonstration data") { confirmSample = true }
            }
        }

        item {
            Group("About") {
                NavRow(Icons.Rounded.Info, "Taskflow", "Version ${BuildConfig.VERSION_NAME} · All data stays on this device", showChevron = false) {}
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    (picker as PickerRequest<Any?>?)?.let { req ->
        AlertDialog(
            onDismissRequest = { picker = null },
            title = { Text(req.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    req.options.forEach { opt ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .selectable(opt.value == req.selected, role = Role.RadioButton) { req.onPick(opt.value); picker = null }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = opt.value == req.selected, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(opt.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picker = null }) { Text("Close") } },
        )
    }

    if (showDigestTime) {
        val state = rememberTimePickerState(prefs.digestMinutes / 60, prefs.digestMinutes % 60, prefs.use24Hour)
        AlertDialog(
            onDismissRequest = { showDigestTime = false },
            title = { Text("Daily summary time") },
            text = { TimePicker(state) },
            confirmButton = { TextButton(onClick = { viewModel.setDigestMinutes(state.hour * 60 + state.minute); showDigestTime = false }) { Text("Set") } },
            dismissButton = { TextButton(onClick = { showDigestTime = false }) { Text("Cancel") } },
        )
    }

    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            icon = { Icon(Icons.Rounded.WarningAmber, null) },
            title = { Text("Restore backup?") },
            text = { Text("All current tasks, categories and settings for views will be replaced by the backup's contents. This can't be undone.") },
            confirmButton = { TextButton(onClick = { viewModel.importBackup(uri); confirmRestore = null }) { Text("Restore", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Cancel") } },
        )
    }

    if (confirmSample) {
        AlertDialog(
            onDismissRequest = { confirmSample = false },
            title = { Text("Add sample tasks?") },
            text = { Text("About 20 example tasks will be added alongside your own. You can delete them at any time.") },
            confirmButton = { TextButton(onClick = { viewModel.loadSampleData(); confirmSample = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { confirmSample = false }) { Text("Cancel") } },
        )
    }
}

fun offsetLabel(minutes: Int): String = when {
    minutes < 0 -> "None"
    minutes == 0 -> "At due time"
    minutes < 60 -> "$minutes minutes before"
    minutes == 60 -> "1 hour before"
    minutes < 1440 -> "${minutes / 60} hours before"
    minutes == 1440 -> "1 day before"
    else -> "${minutes / 1440} days before"
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title.uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        TfCard(contentPadding = 0.dp) { Column { content() } }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun RowIcon(icon: ImageVector, tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Box(Modifier.width(40.dp), contentAlignment = Alignment.CenterStart) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, value: String?, enabled: Boolean = true, showChevron: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (value != null) Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showChevron) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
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
