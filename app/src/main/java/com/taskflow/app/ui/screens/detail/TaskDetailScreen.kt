package com.taskflow.app.ui.screens.detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.data.repo.SubtaskDraft
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.data.repo.toDraft
import com.taskflow.app.domain.ReminderLead
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.EditScope
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.RecurrenceEngine
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.ui.components.CategoryChip
import com.taskflow.app.ui.components.ChoiceChip
import com.taskflow.app.ui.components.CompletionCheck
import com.taskflow.app.ui.components.DateMenu
import com.taskflow.app.ui.components.DatePickerModal
import com.taskflow.app.ui.components.DateTimePickerFlow
import com.taskflow.app.ui.components.DeleteTaskDialog
import com.taskflow.app.ui.components.ImportantColor
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.MenuRow
import com.taskflow.app.ui.components.PlainField
import com.taskflow.app.ui.components.ReminderMenu
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.components.TimePickerModal
import com.taskflow.app.ui.components.color
import com.taskflow.app.ui.screens.categories.CategoryEditorDialog
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors
import java.time.DayOfWeek
import com.taskflow.app.ui.components.Choice
import com.taskflow.app.ui.components.SelectRow
import com.taskflow.app.ui.components.MultiSelectRow
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.automirrored.rounded.Label
import com.taskflow.app.ui.components.asColor
import java.time.LocalDate

private class SubEdit(val key: Long, val id: Long?, title: String, done: Boolean) {
    var title by mutableStateOf(title)
    var done by mutableStateOf(done)
}

private enum class Picker { DATE, TIME, REMINDER, REPEAT }
private enum class Menu { DATE, REMINDER }

/** The full task editor, used for new tasks ("More details") and for opening an existing task. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(viewModel: MainViewModel, taskId: Long, initialDate: Long?, initialCategory: Long?, onClose: () -> Unit, onOpenTask: (Long) -> Unit) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val prefs = viewModel.settings.collectAsStateWithLifecycle().value
    val existing = if (taskId == 0L) null else tasks.firstOrNull { it.id == taskId }
    if (taskId != 0L && existing == null) {
        // Not loaded yet, or deleted elsewhere (e.g. from a notification).
        LaunchedEffect(tasks) { if (tasks.isNotEmpty()) onClose() }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    val start: TaskDraft = remember(taskId) {
        existing?.toDraft() ?: viewModel.handoff?.also { viewModel.handoff = null }
        ?: TaskDraft(title = "", dueDate = initialDate, categoryIds = listOfNotNull(initialCategory))
    }
    Editor(viewModel, existing, start, categories, prefs?.weekStart ?: DayOfWeek.MONDAY, onClose, onOpenTask)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Editor(
    viewModel: MainViewModel, existing: TaskItem?, start: TaskDraft, categories: List<com.taskflow.app.domain.Category>,
    weekStart: DayOfWeek, onClose: () -> Unit, onOpenTask: (Long) -> Unit,
) {
    val formats = LocalFormats.current
    val key = existing?.id ?: 0L
    var title by rememberSaveable(key) { mutableStateOf(start.title) }
    var description by rememberSaveable(key) { mutableStateOf(start.description) }
    var dueDate by rememberSaveable(key) { mutableStateOf(start.dueDate) }
    var dueTime by rememberSaveable(key) { mutableStateOf(start.dueTime) }
    var reminderAt by rememberSaveable(key) { mutableStateOf(start.reminderAt) }
    // "N minutes before" reminders follow the due time when it changes.
    var lead by rememberSaveable(key) { mutableStateOf(ReminderLead.of(start.reminderAt, start.dueDate, start.dueTime)) }
    var reminderCleared by rememberSaveable(key) { mutableStateOf(false) }
    val timed = dueDate != null && dueTime != null
    val effectiveReminder = if (lead != null && timed) ReminderLead.at(dueDate!!, dueTime!!, lead!!) else if (lead != null) null else reminderAt
    var priority by rememberSaveable(key) { mutableStateOf(start.priority) }
    var status by rememberSaveable(key) { mutableStateOf(start.status) }
    var important by rememberSaveable(key) { mutableStateOf(start.important) }
    var selected by rememberSaveable(key) { mutableStateOf(start.categoryIds.toSet()) }
    var rule by remember(key) { mutableStateOf(start.rule) }
    var nextKey by remember(key) { mutableStateOf(1000L) }
    val subs = remember(key) { mutableStateListOf<SubEdit>().apply { start.subtasks.forEachIndexed { i, s -> add(SubEdit(i.toLong(), s.id, s.title, s.done)) } } }
    var newSub by rememberSaveable(key) { mutableStateOf("") }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    var overflow by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var askScope by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var newCategory by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()

    fun draft(): TaskDraft {
        val pending = newSub.trim()
        val list = subs.map { SubtaskDraft(it.id, it.title.trim(), it.done) }.filter { it.title.isNotEmpty() } +
            (if (pending.isNotEmpty()) listOf(SubtaskDraft(title = pending)) else emptyList())
        return TaskDraft(
            title = title.trim(), description = description.trim(), dueDate = dueDate, dueTime = if (dueDate == null) null else dueTime,
            reminderAt = effectiveReminder, priority = priority, status = status, important = important, archived = existing?.archived ?: false,
            categoryIds = categories.filter { it.id in selected }.map { it.id }, subtasks = list, rule = rule,
        )
    }
    val dirty = draft() != start
    fun commit(scope: EditScope) {
        val d = draft()
        if (existing == null) viewModel.create(d) else viewModel.save(existing, d, scope)
        onClose()
    }
    fun save() {
        if (title.isBlank()) return
        if (existing == null || !dirty) { if (existing == null) commit(EditScope.SERIES) else onClose(); return }
        val d = draft()
        val templateChanged = d.copy(status = start.status, dueDate = start.dueDate) != start
        when {
            !existing.repeats || existing.completed -> commit(EditScope.THIS)
            d.rule != start.rule -> commit(EditScope.SERIES)
            templateChanged -> askScope = true
            else -> commit(EditScope.THIS)
        }
    }
    fun back() { if (dirty && title.isNotBlank()) confirmDiscard = true else onClose() }
    BackHandler { back() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New task" else "Task", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { important = !important }) {
                        Icon(
                            if (important) Icons.Rounded.Star else Icons.Rounded.StarOutline, if (important) "Important, on" else "Mark important",
                            tint = if (important) ImportantColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (existing != null) Box {
                        IconButton(onClick = { overflow = true }) { Icon(Icons.Rounded.MoreVert, "More actions") }
                        DropdownMenu(overflow, { overflow = false }, shape = RoundedCornerShape(14.dp)) {
                            MenuRow("Duplicate", leading = Icons.Rounded.ContentCopy) { overflow = false; viewModel.duplicate(existing) { onOpenTask(it) } }
                            if (existing.repeats && !existing.completed) MenuRow("Skip this occurrence", leading = Icons.Rounded.SkipNext) {
                                overflow = false; viewModel.skip(existing); onClose()
                            }
                            MenuRow(if (existing.archived) "Unarchive" else "Archive", leading = if (existing.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive) {
                                overflow = false; viewModel.setArchived(existing, !existing.archived); onClose()
                            }
                            MenuRow("Delete", leading = Icons.Rounded.DeleteOutline, color = TaskflowColors.extended.danger) { overflow = false; confirmDelete = true }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Button(
                    onClick = ::save, enabled = title.isNotBlank(), shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save"),
                ) { Text(if (existing == null) "Add task" else "Save", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TfCard(Modifier.fillMaxWidth()) {
                Column {
                    PlainField(
                        value = title, onValueChange = { title = it.take(200).replace("\n", " ") }, placeholder = "Task title",
                        modifier = Modifier.testTag("title"), big = true, singleLine = false, imeAction = ImeAction.Next,
                    )
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                    PlainField(value = description, onValueChange = { description = it.take(5000) }, placeholder = "Notes", singleLine = false)
                }
            }

            Section("Schedule") {
                Box {
                    PropRow(Icons.Rounded.Event, "Due date", dueDate?.let { formats.date(it, relative = false) },
                        danger = dueDate != null && status != TaskStatus.COMPLETED && DateUtils.isOverdueDate(dueDate!!, dueTime),
                        onClear = if (dueDate != null) ({ dueDate = null; dueTime = null }) else null) { menu = Menu.DATE }
                    DateMenu(menu == Menu.DATE, onDismiss = { menu = null }, onPick = { dueDate = it; if (it == null) dueTime = null; menu = null },
                        onCustom = { menu = null; picker = Picker.DATE })
                }
                Div()
                PropRow(Icons.Rounded.Schedule, "Time", dueTime?.let { formats.time(it) }, enabled = dueDate != null,
                    hint = if (dueDate == null) "Set a date first" else "Any time",
                    onClear = if (dueTime != null) ({ dueTime = null }) else null) { if (dueDate != null) picker = Picker.TIME }
                Div()
                Box {
                    val passed = effectiveReminder != null && effectiveReminder <= now
                    PropRow(Icons.Rounded.NotificationsNone, "Reminder",
                        effectiveReminder?.let { (if (lead != null) ReminderLead.label(lead!!) else formats.dateTime(it)) + if (passed) " (passed)" else "" },
                        onClear = if (effectiveReminder != null) ({ reminderAt = null; lead = null; reminderCleared = true }) else null) { menu = Menu.REMINDER }
                    ReminderMenu(menu == Menu.REMINDER, dueDate, dueTime, now, onDismiss = { menu = null },
                        onPick = { reminderAt = it; lead = null; menu = null }, onCustom = { menu = null; picker = Picker.REMINDER },
                        lead = lead, onPickLead = { lead = it; reminderAt = null; menu = null })
                }
                Div()
                PropRow(Icons.Rounded.Repeat, "Repeat", if (rule.repeats) RecurrenceEngine.describe(rule) else null, hint = "Does not repeat",
                    onClear = if (rule.repeats) ({ rule = RecurrenceRule.NONE }) else null) { picker = Picker.REPEAT }
            }

            Section("Details") {
                SelectRow(
                    Icons.Rounded.TaskAlt, "Status",
                    TaskStatus.editable.map { Choice(it, it.label) }, if (status == TaskStatus.CANCELLED) TaskStatus.COMPLETED else status, { status = it },
                    subtitle = if (status == TaskStatus.CANCELLED) "This occurrence was skipped" else null,
                )
                Div()
                SelectRow(Icons.Rounded.Flag, "Priority", Priority.entries.reversed().map { Choice(it, it.label, color = it.color()) }, priority, { priority = it })
                Div()
                MultiSelectRow(
                    Icons.AutoMirrored.Rounded.Label, "Categories", categories.map { Choice(it.id, it.name, color = it.color.asColor()) }, selected,
                    onToggle = { id -> selected = if (id in selected) selected - id else selected + id },
                    onClear = { selected = emptySet() },
                    extra = { close -> MenuRow("New category…", leading = Icons.Rounded.Add) { close(); newCategory = true } },
                )
            }

            Section(if (subs.isEmpty()) "Subtasks" else "Subtasks · ${subs.count { it.done }}/${subs.size}") {
                subs.forEachIndexed { i, s ->
                    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CompletionCheck(s.done, onToggle = { s.done = !s.done }, size = 20.dp)
                        Box(Modifier.weight(1f)) {
                            PlainField(value = s.title, onValueChange = { s.title = it.take(200).replace("\n", " ") }, placeholder = "Subtask")
                        }
                        IconButton(onClick = { subs.remove(s) }) { Icon(Icons.Rounded.Close, "Remove subtask ${s.title}", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (i < subs.lastIndex) Div(start = 48.dp)
                }
                if (subs.isNotEmpty()) Div(start = 48.dp)
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                        PlainField(
                            value = newSub, onValueChange = { newSub = it.take(200).replace("\n", " ") }, placeholder = "Add subtask",
                            modifier = Modifier.testTag("new_subtask"), imeAction = ImeAction.Done,
                            onDone = { if (newSub.isNotBlank()) { subs.add(SubEdit(nextKey++, null, newSub.trim(), false)); newSub = "" } },
                        )
                    }
                    if (newSub.isNotBlank()) TextButton(onClick = { subs.add(SubEdit(nextKey++, null, newSub.trim(), false)); newSub = "" }) { Text("Add") }
                }
            }

            if (existing != null) {
                Column(Modifier.padding(horizontal = 6.dp)) {
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant
                    existing.series?.let { s ->
                        Text("Part of a repeating series · ${RecurrenceEngine.describe(s.rule)}", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    Text("Created ${formats.dateTime(existing.createdAt)}", style = MaterialTheme.typography.bodySmall, color = muted)
                    Text("Modified ${formats.dateTime(existing.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = muted)
                    existing.completedAt?.let {
                        Text("${if (existing.status == TaskStatus.CANCELLED) "Skipped" else "Completed"} ${formats.dateTime(it)}", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    if (existing.archived) Text("Archived", style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    when (picker) {
        Picker.DATE -> DatePickerModal(dueDate, onDismiss = { picker = null }) { dueDate = it }
        Picker.TIME -> TimePickerModal(dueTime, formats.use24Hour, onDismiss = { picker = null }) {
            dueTime = it
            if (lead == null && reminderAt == null && !reminderCleared && formats.reminderLead >= 0) lead = formats.reminderLead
        }
        Picker.REMINDER -> {
            val initial = reminderAt ?: dueDate?.let { DateUtils.millisOf(LocalDate.ofEpochDay(it), dueTime ?: 9 * 60) }
            DateTimePickerFlow(initial, formats.use24Hour, onDismiss = { picker = null }) { reminderAt = it; lead = null; picker = null }
        }
        Picker.REPEAT -> RecurrenceDialog(rule, dueDate, weekStart, onDismiss = { picker = null }) { rule = it; picker = null }
        null -> Unit
    }
    if (newCategory) {
        CategoryEditorDialog(initial = null, onDismiss = { newCategory = false }) { name, color, icon ->
            viewModel.createCategory(name, color, icon) { id -> selected = selected + id }
            newCategory = false
        }
    }
    if (confirmDelete && existing != null) {
        DeleteTaskDialog(existing, onDismiss = { confirmDelete = false }) { scope -> confirmDelete = false; viewModel.delete(existing, scope); onClose() }
    }
    if (askScope) {
        AlertDialog(
            onDismissRequest = { askScope = false },
            title = { Text("Save repeating task") },
            text = { Text("Apply your changes to this occurrence only, or to this and all future occurrences?") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { askScope = false; commit(EditScope.THIS) }) { Text("This occurrence") }
                    TextButton(onClick = { askScope = false; commit(EditScope.SERIES) }) { Text("All future occurrences") }
                    TextButton(onClick = { askScope = false }) { Text("Cancel") }
                }
            },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your changes to this task haven't been saved.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onClose() }) { Text("Discard", color = TaskflowColors.extended.danger) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false; save() }) { Text("Save") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
        )
        TfCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) { Column { content() } }
    }
}

@Composable
private fun Div(start: androidx.compose.ui.unit.Dp = 64.dp) =
    HorizontalDivider(Modifier.padding(start = start), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun PropRow(
    icon: ImageVector, label: String, value: String?, hint: String = "None", danger: Boolean = false, enabled: Boolean = true,
    onClear: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(start = 16.dp, end = 6.dp)
            .height(56.dp).semantics { contentDescription = "$label: ${value ?: hint}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (danger) TaskflowColors.extended.danger else MaterialTheme.colorScheme.primary
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else muted)
        Text(
            value ?: hint, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
            color = when { danger -> TaskflowColors.extended.danger; value != null -> MaterialTheme.colorScheme.primary; else -> muted },
            fontWeight = if (value != null) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.padding(start = 12.dp).weight(1f),
        )
        if (onClear != null) IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "Clear $label", Modifier.size(18.dp), tint = muted) }
        else Spacer(Modifier.width(14.dp))
    }
}

@Composable
private fun SegmentButton(label: String, selected: Boolean, accent: Color? = null, onClick: () -> Unit) {
    val a = accent ?: MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) a.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, if (selected) a.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).semantics { contentDescription = label + if (selected) ", selected" else "" },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = if (selected) a else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}
