package com.taskflow.app.ui.screens.detail

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.taskflow.app.AppContainer
import com.taskflow.app.data.repo.ActivityType
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.ui.components.CategoryBadge
import com.taskflow.app.ui.components.CompletionCheck
import com.taskflow.app.ui.components.DateTimePickerFlow
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.PriorityPill
import com.taskflow.app.ui.components.ProgressRing
import com.taskflow.app.ui.components.RescheduleSheet
import com.taskflow.app.ui.components.ReorderableColumn
import com.taskflow.app.ui.components.SubtaskRow
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.components.ThinProgress
import com.taskflow.app.ui.screens.editor.PlainField
import com.taskflow.app.ui.screens.settings.offsetLabel
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    taskId: Long,
    container: AppContainer,
    mainViewModel: MainViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onAddSubtaskDetailed: () -> Unit,
) {
    val vm: TaskDetailViewModel = viewModel(key = "detail-$taskId", factory = TaskDetailViewModel.Factory(container, taskId))
    val load by vm.task.collectAsStateWithLifecycle()
    val subtasks by vm.subtasks.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    val activity by vm.activity.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val formats = LocalFormats.current
    var menu by remember { mutableStateOf(false) }
    var reschedule by remember { mutableStateOf(false) }
    var addReminder by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showAllActivity by remember { mutableStateOf(false) }

    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.addAttachment(context, it) { msg -> mainViewModel.message(msg) } }
    }

    val task = (load as? DetailLoad.Ready)?.task

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = {},
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            actions = {
                if (task != null) {
                    IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, "Edit task") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More options") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Reschedule") }, leadingIcon = { Icon(Icons.Rounded.EditCalendar, null) }, onClick = { menu = false; reschedule = true })
                            DropdownMenuItem(text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { menu = false; mainViewModel.duplicate(task) })
                            if (task.archived) {
                                DropdownMenuItem(text = { Text("Restore from archive") }, leadingIcon = { Icon(Icons.Rounded.Unarchive, null) }, onClick = { menu = false; mainViewModel.setArchived(task, false) })
                            } else {
                                DropdownMenuItem(text = { Text("Archive") }, leadingIcon = { Icon(Icons.Rounded.Archive, null) }, onClick = { menu = false; mainViewModel.setArchived(task, true); onBack() })
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )

        when (load) {
            DetailLoad.Loading -> return@Column
            DetailLoad.Missing -> { EmptyState(Icons.Rounded.SearchOff, "Task not found", "It may have been deleted."); return@Column }
            is DetailLoad.Ready -> Unit
        }
        task ?: return@Column
        val done = task.status == TaskStatus.COMPLETED
        val overdue = DateUtils.isOverdue(task)

        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            if (task.parentId != null && task.parentTitle != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenTask(task.parentId) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.SubdirectoryArrowRight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Subtask of ${task.parentTitle}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(6.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                task.category?.let {
                    CategoryBadge(it, size = 26.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(it.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                }
                PriorityPill(task.priority)
                if (task.archived) { Spacer(Modifier.width(6.dp)); com.taskflow.app.ui.components.Pill("Archived", MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                CompletionCheck(done, { mainViewModel.toggleComplete(task) }, color = if (done) TaskflowColors.extended.success else TaskflowColors.priority(task.priority), size = 26.dp,
                    modifier = Modifier.padding(end = 4.dp))
                Text(
                    task.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).padding(top = 6.dp),
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (task.description.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(task.description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Status selector
            Spacer(Modifier.height(18.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TaskStatus.entries.forEach { s ->
                    val c = TaskflowColors.status(s)
                    val sel = task.status == s
                    Row(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(if (sel) c.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { vm.setStatus(s) }.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c))
                        Spacer(Modifier.width(6.dp))
                        Text(s.label, style = MaterialTheme.typography.labelLarge, color = if (sel) c else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Schedule card
            Spacer(Modifier.height(16.dp))
            TfCard(onClick = { reschedule = true }, contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.EditCalendar, null, tint = if (overdue) TaskflowColors.extended.danger else MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (overdue) "Overdue" else "Due", style = MaterialTheme.typography.labelMedium, color = if (overdue) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formats.due(task.dueDate, task.dueTime) ?: "No due date", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Reschedule", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }

            // Progress + subtasks
            Spacer(Modifier.height(12.dp))
            TfCard(contentPadding = 14.dp) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(task.progress, size = 48.dp, stroke = 5.dp, color = if (task.progress >= 1f) TaskflowColors.extended.success else MaterialTheme.colorScheme.primary) {
                            Text("${(task.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Subtasks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (task.hasSubtasks) "${task.subtaskDone}/${task.subtaskTotal} completed" else "Break this task into smaller steps",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onAddSubtaskDetailed) { Icon(Icons.Rounded.OpenInFull, "Add a detailed subtask", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) }
                    }
                    if (task.hasSubtasks) {
                        Spacer(Modifier.height(10.dp))
                        ThinProgress(task.progress, color = if (task.progress >= 1f) TaskflowColors.extended.success else MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    ReorderableColumn(items = subtasks, keyOf = { it.id }, onMove = { vm.reorder(it) }) { sub, handle ->
                        Row(Modifier.background(MaterialTheme.colorScheme.surface), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                SubtaskRow(sub, onToggle = { mainViewModel.toggleComplete(sub) }, onClick = { onOpenTask(sub.id) })
                            }
                            handle()
                        }
                    }
                    var newSub by remember { mutableStateOf("") }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 10.dp, top = 4.dp)) {
                        Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(14.dp))
                        PlainField(
                            newSub, { newSub = it }, "Add a subtask", MaterialTheme.typography.bodyMedium, Modifier.weight(1f).padding(vertical = 10.dp),
                            imeAction = ImeAction.Done, onImeAction = { vm.addSubtask(newSub); newSub = "" },
                        )
                        if (newSub.isNotBlank()) TextButton(onClick = { vm.addSubtask(newSub); newSub = "" }) { Text("Add") }
                    }
                }
            }

            // Reminders
            Spacer(Modifier.height(12.dp))
            TfCard(contentPadding = 14.dp) {
                Column {
                    CardHeader(Icons.Rounded.NotificationsNone, "Reminders", if (reminders.isEmpty()) "None set" else "${reminders.size} set") {
                        IconButton(onClick = { addReminder = true }) { Icon(Icons.Rounded.AlarmAdd, "Add reminder", tint = MaterialTheme.colorScheme.primary) }
                    }
                    reminders.forEach { r ->
                        val past = r.triggerAt < System.currentTimeMillis()
                        Row(Modifier.fillMaxWidth().padding(start = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                formats.dateTime(r.triggerAt), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                                color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (past) TextDecoration.LineThrough else null,
                            )
                            IconButton(onClick = { vm.deleteReminder(r) }) { Icon(Icons.Rounded.Close, "Remove reminder", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }

            // Attachments
            Spacer(Modifier.height(12.dp))
            TfCard(contentPadding = 14.dp) {
                Column {
                    CardHeader(Icons.Rounded.AttachFile, "Attachments", if (attachments.isEmpty()) "Files, photos and documents" else "${attachments.size} files") {
                        IconButton(onClick = { attachLauncher.launch(arrayOf("*/*")) }) { Icon(Icons.Rounded.Add, "Attach file", tint = MaterialTheme.colorScheme.primary) }
                    }
                    attachments.forEach { a ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(a.uri), a.mimeType ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { mainViewModel.message("No app can open this file") } catch (_: SecurityException) { mainViewModel.message("Access to this file was revoked") }
                            }.padding(start = 36.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.InsertDriveFile, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (a.size > 0) Text(humanSize(a.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { vm.deleteAttachment(a) }) { Icon(Icons.Rounded.Close, "Remove attachment", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }

            // Activity
            Spacer(Modifier.height(20.dp))
            Text("Activity", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            val shown = if (showAllActivity) activity else activity.take(6)
            shown.forEachIndexed { i, a ->
                Row(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(16.dp)) {
                        Box(Modifier.padding(top = 5.dp).size(8.dp).clip(CircleShape).background(activityColor(a.type)))
                        if (i < shown.lastIndex) Box(Modifier.width(1.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).padding(bottom = 10.dp)) {
                        Text(a.message, style = MaterialTheme.typography.bodyMedium)
                        Text(formats.dateTime(a.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (activity.size > 6) {
                TextButton(onClick = { showAllActivity = !showAllActivity }) { Text(if (showAllActivity) "Show less" else "Show all ${activity.size} entries") }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Created ${formats.dateTime(task.createdAt)} · Last modified ${formats.dateTime(task.updatedAt)}" +
                    (task.completedAt?.let { " · Completed ${formats.dateTime(it)}" } ?: ""),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))
        }
    }

    if (reschedule && task != null) {
        RescheduleSheet(task.dueDate, onDismiss = { reschedule = false }) { mainViewModel.reschedule(task, it, task.dueTime) }
    }
    if (addReminder && task != null) {
        val due = task.dueDate?.let { DateUtils.dueNotifyInstant(it, task.dueTime, 9 * 60) }
        ReminderPresetDialog(due, onDismiss = { addReminder = false }, onPick = { vm.addReminder(it); addReminder = false }, is24 = formats.use24Hour)
    }
    if (confirmDelete && task != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete task?") },
            text = { Text(if (task.hasSubtasks) "This task and its ${task.subtaskTotal} subtasks will be deleted." else "This task will be deleted.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; mainViewModel.delete(task); onBack() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ReminderPresetDialog(due: Long?, is24: Boolean, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    if (custom) {
        DateTimePickerFlow(due, is24, onDismiss = onDismiss, onPick = onPick)
        return
    }
    val now = System.currentTimeMillis()
    val presets = buildList {
        if (due != null) listOf(0, 10, 60, 1440).forEach { off -> (due - off * 60_000L).takeIf { it > now }?.let { add(offsetLabel(off) to it) } }
        add("In 1 hour" to now + 3_600_000L)
        add("In 3 hours" to now + 3 * 3_600_000L)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add reminder") },
        text = {
            Column {
                presets.forEach { (label, at) ->
                    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(at) }.padding(vertical = 12.dp, horizontal = 4.dp))
                }
                Text("Custom date & time…", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { custom = true }.padding(vertical = 12.dp, horizontal = 4.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CardHeader(icon: ImageVector, title: String, subtitle: String, action: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action()
    }
}

@Composable
private fun activityColor(type: String) = when (type) {
    ActivityType.COMPLETED -> TaskflowColors.extended.success
    ActivityType.CREATED -> MaterialTheme.colorScheme.primary
    ActivityType.RESCHEDULED -> TaskflowColors.extended.warning
    ActivityType.ARCHIVED -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.outline
}

private fun humanSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

