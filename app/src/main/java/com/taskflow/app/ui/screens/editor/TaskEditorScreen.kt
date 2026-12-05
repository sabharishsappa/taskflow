package com.taskflow.app.ui.screens.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.taskflow.app.AppContainer
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.ui.components.CategoryIcons
import com.taskflow.app.ui.components.CompletionCheck
import com.taskflow.app.ui.components.DatePickerModal
import com.taskflow.app.ui.components.DateTimePickerFlow
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.ReorderableColumn
import com.taskflow.app.ui.components.TimePickerModal
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.screens.settings.offsetLabel
import com.taskflow.app.ui.screens.tasks.SmallChip
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    container: AppContainer,
    mainViewModel: MainViewModel,
    taskId: Long?,
    parentId: Long?,
    initialDate: Long?,
    initialCategoryId: Long?,
    onClose: () -> Unit,
) {
    val vm: TaskEditorViewModel = viewModel(
        key = "editor-$taskId-$parentId-$initialDate",
        factory = TaskEditorViewModel.Factory(container, taskId, parentId, initialDate, initialCategoryId),
    )
    val s by vm.state.collectAsStateWithLifecycle()
    val categories by mainViewModel.categories.collectAsStateWithLifecycle()
    val formats = LocalFormats.current
    var confirmDiscard by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var reminderMenu by remember { mutableStateOf(false) }
    var customReminder by remember { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }

    val close = { if (s.dirty) confirmDiscard = true else onClose() }
    BackHandler(onBack = close)

    LaunchedEffect(s.loaded) {
        if (s.loaded && !s.isEdit) runCatching { titleFocus.requestFocus() }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text(when { s.isEdit -> "Edit task"; parentId != null -> "New subtask"; else -> "New task" }, style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { IconButton(onClick = close) { Icon(Icons.Rounded.Close, "Close") } },
            actions = {
                Button(
                    onClick = { vm.save(onError = { mainViewModel.message(it) }) { onClose() } },
                    enabled = s.loaded && !s.saving,
                    modifier = Modifier.padding(end = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text(if (s.isEdit) "Save" else "Create") }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        if (!s.loaded) return@Column

        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
        ) {
            if (s.parentTitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                    Icon(Icons.Rounded.SubdirectoryArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Subtask of ${s.parentTitle}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            PlainField(
                value = s.title, onChange = vm::setTitle, placeholder = "What needs to be done?",
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.focusRequester(titleFocus),
                imeAction = ImeAction.Next,
            )
            if (s.titleError) {
                Text("A title is required", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(12.dp))
            PlainField(
                value = s.description, onChange = vm::setDescription, placeholder = "Add notes",
                style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurfaceVariant), singleLine = false,
            )
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Section("Category")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallChip("None", s.categoryId == null) { vm.setCategory(null) }
                categories.forEach { c ->
                    SmallChip(c.name, s.categoryId == c.id, icon = CategoryIcons.get(c.icon), color = c.color.asColor()) { vm.setCategory(c.id) }
                }
            }

            Section("Priority")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Priority.entries.forEach { p ->
                    val c = TaskflowColors.priority(p)
                    val sel = s.priority == p
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) c.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { vm.setPriority(p) }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(p.label, style = MaterialTheme.typography.labelLarge, color = if (sel) c else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }

            Section("Status")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TaskStatus.entries.forEach { st -> SmallChip(st.label, s.status == st, color = TaskflowColors.status(st)) { vm.setStatus(st) } }
            }

            Section("Schedule")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val today = DateUtils.today()
                SmallChip("Today", s.dueDate == today) { vm.setDueDate(today) }
                SmallChip("Tomorrow", s.dueDate == today + 1) { vm.setDueDate(today + 1) }
                SmallChip("Next week", s.dueDate == today + 7) { vm.setDueDate(today + 7) }
                SmallChip("No date", s.dueDate == null) { vm.setDueDate(null) }
            }
            Spacer(Modifier.height(6.dp))
            ValueRow(Icons.Rounded.Event, "Due date", s.dueDate?.let { formats.date(it) }, onClick = { pickDate = true }, onClear = if (s.dueDate != null) ({ vm.setDueDate(null) }) else null)
            if (s.dueDate != null) {
                ValueRow(Icons.Rounded.Schedule, "Time", s.dueTime?.let { formats.time(it) } ?: "All day", onClick = { pickTime = true }, onClear = if (s.dueTime != null) ({ vm.setDueTime(null) }) else null)
            }

            Section("Reminders")
            s.reminders.forEach { at ->
                val past = at < System.currentTimeMillis()
                ValueRow(Icons.Rounded.NotificationsNone, formats.dateTime(at) + if (past) " (passed)" else "", null, onClick = {}, onClear = { vm.removeReminder(at) })
            }
            if (s.reminders.isEmpty() && !s.isEdit && s.dueDate != null && s.defaultReminderOffset >= 0) {
                Text(
                    "Default reminder: ${offsetLabel(s.defaultReminderOffset).lowercase()}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            Box {
                TextButton(onClick = { reminderMenu = true }) {
                    Icon(Icons.Rounded.AlarmAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Add reminder")
                }
                DropdownMenu(reminderMenu, { reminderMenu = false }) {
                    val due = vm.dueMoment(s)
                    if (due != null) {
                        listOf(0, 10, 60, 1440).forEach { off ->
                            val at = due - off * 60_000L
                            if (at > System.currentTimeMillis()) {
                                DropdownMenuItem(text = { Text(offsetLabel(off)) }, onClick = { vm.addReminder(at); reminderMenu = false })
                            }
                        }
                    }
                    DropdownMenuItem(text = { Text("Custom date & time…") }, onClick = { reminderMenu = false; customReminder = true })
                }
            }

            Section("Subtasks" + if (s.subtasks.isNotEmpty()) "  ${s.subtasks.count { it.done }}/${s.subtasks.size}" else "")
            ReorderableColumn(items = s.subtasks, keyOf = { it.key }, onMove = vm::reorderSubtasks) { sub, handle ->
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background), verticalAlignment = Alignment.CenterVertically) {
                    handle()
                    CompletionCheck(sub.done, { vm.toggleSubtask(sub.key) }, size = 18.dp,
                        color = if (sub.done) TaskflowColors.extended.success else MaterialTheme.colorScheme.onSurfaceVariant)
                    PlainField(
                        sub.title, { vm.updateSubtask(sub.key, it) }, "Subtask",
                        MaterialTheme.typography.bodyLarge.copy(textDecoration = if (sub.done) TextDecoration.LineThrough else null),
                        Modifier.weight(1f),
                    )
                    IconButton(onClick = { vm.removeSubtask(sub.key) }) { Icon(Icons.Rounded.Close, "Remove subtask", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) }
                }
            }
            var newSub by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
                Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                PlainField(
                    newSub, { newSub = it }, "Add a subtask", MaterialTheme.typography.bodyLarge, Modifier.weight(1f).padding(vertical = 12.dp),
                    imeAction = ImeAction.Done, onImeAction = { vm.addSubtask(newSub); newSub = "" },
                )
                if (newSub.isNotBlank()) TextButton(onClick = { vm.addSubtask(newSub); newSub = "" }) { Text("Add") }
            }
            Spacer(Modifier.height(48.dp))
        }
    }

    if (pickDate) DatePickerModal(s.dueDate, onDismiss = { pickDate = false }) { vm.setDueDate(it) }
    if (pickTime) TimePickerModal(s.dueTime, formats.use24Hour, onDismiss = { pickTime = false }) { vm.setDueTime(it) }
    if (customReminder) DateTimePickerFlow(vm.dueMoment(s), formats.use24Hour, onDismiss = { customReminder = false }) { vm.addReminder(it); customReminder = false }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your unsaved changes will be lost.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onClose() }) { Text("Discard", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
    )
}

@Composable
fun PlainField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null,
) {
    val placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    BasicTextField(
        value = value, onValueChange = onChange,
        textStyle = style.copy(color = if (style.color.isSpecified()) style.color else MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        singleLine = singleLine || onImeAction != null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onImeAction?.invoke() }, onNext = { onImeAction?.invoke() }),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = style, color = placeholderColor)
                inner()
            }
        },
    )
}

private fun androidx.compose.ui.graphics.Color.isSpecified() = this != androidx.compose.ui.graphics.Color.Unspecified

@Composable
private fun ValueRow(icon: ImageVector, label: String, value: String?, onClick: () -> Unit, onClear: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (value != null) Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
        else if (onClear == null) Text("Add", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onClear != null) {
            IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Close, "Clear $label", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) }
        } else Spacer(Modifier.width(8.dp))
    }
}
