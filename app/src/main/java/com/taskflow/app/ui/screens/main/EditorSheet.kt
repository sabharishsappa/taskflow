package com.taskflow.app.ui.screens.main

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.taskflow.app.data.repo.ActivityDraft
import com.taskflow.app.domain.Activity
import com.taskflow.app.domain.ActivityLogic
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.ui.components.DatePickerModal
import com.taskflow.app.ui.components.DateTimePickerFlow
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.TimePickerModal
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.screens.categories.CategoryEditorDialog
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private enum class Picker { DATE, TIME, REMINDER, CUSTOM_REPEAT }

/**
 * Quick add and edit in one compact sheet: a title, an optional note, a row of property pills
 * (date, time, reminder, repeat) that open small menus, and category chips.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorSheet(existing: Activity?, categories: List<Category>, viewModel: MainViewModel, onDismiss: () -> Unit) {
    val formats = LocalFormats.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val key = existing?.id ?: 0L
    var title by rememberSaveable(key) { mutableStateOf(existing?.title ?: "") }
    var description by rememberSaveable(key) { mutableStateOf(existing?.description ?: "") }
    var dueDate by rememberSaveable(key) { mutableStateOf(existing?.dueDate ?: if (existing == null) DateUtils.today() else null) }
    var dueTime by rememberSaveable(key) { mutableStateOf(existing?.dueTime) }
    var reminderAt by rememberSaveable(key) { mutableStateOf(existing?.reminderAt) }
    var recurrence by rememberSaveable(key) { mutableStateOf(existing?.recurrence ?: Recurrence.NONE) }
    var interval by rememberSaveable(key) { mutableStateOf(existing?.interval?.takeIf { existing.recurrence == Recurrence.CUSTOM } ?: 2) }
    var unit by rememberSaveable(key) { mutableStateOf(existing?.unit ?: RecurrenceUnit.DAY) }
    var selected by rememberSaveable(key) { mutableStateOf(existing?.categories?.map { it.id }?.toSet() ?: emptySet()) }
    var completed by rememberSaveable(key) { mutableStateOf(existing?.completed ?: false) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    var menu by remember { mutableStateOf<Picker?>(null) }
    var newCategory by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val now = System.currentTimeMillis()

    fun close() { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    fun save() {
        if (title.isBlank()) return
        viewModel.save(
            existing,
            ActivityDraft(
                title = title, description = description, dueDate = dueDate, dueTime = if (dueDate == null) null else dueTime,
                reminderAt = reminderAt, recurrence = recurrence,
                interval = if (recurrence == Recurrence.CUSTOM) interval else 1, unit = unit,
                categoryIds = categories.filter { it.id in selected }.map { it.id }, completed = completed,
            ),
        )
        close()
    }

    LaunchedEffect(Unit) { if (existing == null) runCatching { focus.requestFocus() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline)) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (existing == null) "New activity" else "Edit activity",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (existing != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete activity", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                PlainField(
                    value = title, onValueChange = { title = it.take(200).replace("\n", " ") }, placeholder = "What do you need to do?",
                    modifier = Modifier.focusRequester(focus).testTag("title"), big = true, singleLine = false, imeAction = ImeAction.Done, onDone = { save() },
                )
                Spacer(Modifier.height(6.dp))
                PlainField(value = description, onValueChange = { description = it }, placeholder = "Add a note", singleLine = false)

                Spacer(Modifier.height(18.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Due date
                    Box {
                        PropertyPill(
                            Icons.Rounded.Event, dueDate?.let { formats.date(it) } ?: "Date",
                            active = dueDate != null, danger = dueDate != null && !completed && dueDate!! < DateUtils.today(),
                            onClear = if (dueDate != null) ({ dueDate = null; dueTime = null }) else null,
                        ) { menu = Picker.DATE }
                        DateMenu(menu == Picker.DATE, onDismiss = { menu = null }, onPick = { dueDate = it; menu = null }, onCustom = { menu = null; picker = Picker.DATE })
                    }
                    // Time (needs a date)
                    if (dueDate != null) {
                        PropertyPill(
                            Icons.Rounded.Schedule, dueTime?.let { formats.time(it) } ?: "Time", active = dueTime != null,
                            onClear = if (dueTime != null) ({ dueTime = null }) else null,
                        ) { picker = Picker.TIME }
                    }
                    // Reminder
                    Box {
                        val passed = reminderAt != null && reminderAt!! <= now
                        PropertyPill(
                            Icons.Rounded.NotificationsNone, reminderAt?.let { formats.dateTime(it) } ?: "Remind me",
                            active = reminderAt != null && !passed, muted = passed,
                            onClear = if (reminderAt != null) ({ reminderAt = null }) else null,
                        ) { menu = Picker.REMINDER }
                        ReminderMenu(
                            menu == Picker.REMINDER, dueDate, dueTime, now,
                            onDismiss = { menu = null }, onPick = { reminderAt = it; menu = null },
                            onCustom = { menu = null; picker = Picker.REMINDER },
                        )
                    }
                    // Repeat
                    Box {
                        PropertyPill(
                            Icons.Rounded.Repeat,
                            if (recurrence == Recurrence.NONE) "Repeat" else ActivityLogic.recurrenceLabel(recurrence, interval, unit),
                            active = recurrence != Recurrence.NONE,
                            onClear = if (recurrence != Recurrence.NONE) ({ recurrence = Recurrence.NONE }) else null,
                        ) { menu = Picker.CUSTOM_REPEAT }
                        DropdownMenu(menu == Picker.CUSTOM_REPEAT, { menu = null }, shape = RoundedCornerShape(14.dp)) {
                            Recurrence.entries.filter { it != Recurrence.CUSTOM }.forEach { r ->
                                MenuRow(if (r == Recurrence.NONE) "Does not repeat" else r.label, selected = recurrence == r) { recurrence = r; menu = null }
                            }
                            MenuRow("Custom…", selected = recurrence == Recurrence.CUSTOM) { menu = null; picker = Picker.CUSTOM_REPEAT }
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))
                Text("Categories", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { c ->
                        val on = c.id in selected
                        CategoryChip(c, on) { selected = if (on) selected - c.id else selected + c.id }
                    }
                    Row(
                        Modifier.height(34.dp).clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            .clickable { newCategory = true }.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Text("New", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (existing != null) {
                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().clickable { completed = !completed }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Completed", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (completed) "Marked as done" else "Pending",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = completed, onCheckedChange = { completed = it })
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { close() }) { Text("Cancel") }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { save() }, enabled = title.isNotBlank(), modifier = Modifier.height(46.dp).testTag("save"),
                    shape = RoundedCornerShape(14.dp),
                ) { Text(if (existing == null) "Add activity" else "Save", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    when (picker) {
        Picker.DATE -> DatePickerModal(dueDate, onDismiss = { picker = null }) { dueDate = it }
        Picker.TIME -> TimePickerModal(dueTime, formats.use24Hour, onDismiss = { picker = null }) { dueTime = it }
        Picker.REMINDER -> {
            val initial = reminderAt ?: dueDate?.let { DateUtils.millisOf(LocalDate.ofEpochDay(it), dueTime ?: 9 * 60) }
            DateTimePickerFlow(initial, formats.use24Hour, onDismiss = { picker = null }) { reminderAt = it; picker = null }
        }
        Picker.CUSTOM_REPEAT -> CustomRepeatDialog(interval, unit, onDismiss = { picker = null }) { n, u ->
            interval = n; unit = u; recurrence = Recurrence.CUSTOM; picker = null
        }
        null -> Unit
    }
    if (newCategory) {
        CategoryEditorDialog(initial = null, onDismiss = { newCategory = false }) { name, color ->
            viewModel.createCategory(name, color) { id -> selected = selected + id }
            newCategory = false
        }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete activity?") },
            text = { Text("\"${existing.title}\" will be removed. You can undo right after.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.delete(existing); close() }) {
                    Text("Delete", color = TaskflowColors.extended.danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DateMenu(expanded: Boolean, onDismiss: () -> Unit, onPick: (Long?) -> Unit, onCustom: () -> Unit) {
    val today = LocalDate.now()
    val formats = LocalFormats.current
    val nextWeek = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
    DropdownMenu(expanded, onDismiss, shape = RoundedCornerShape(14.dp)) {
        MenuRow("Today", trailing = formats.date(today)) { onPick(today.toEpochDay()) }
        MenuRow("Tomorrow", trailing = formats.date(today.plusDays(1))) { onPick(today.plusDays(1).toEpochDay()) }
        MenuRow("Next week", trailing = formats.date(nextWeek)) { onPick(nextWeek.toEpochDay()) }
        MenuRow("Pick a date…") { onCustom() }
        MenuRow("No date") { onPick(null) }
    }
}

@Composable
private fun ReminderMenu(
    expanded: Boolean, dueDate: Long?, dueTime: Int?, now: Long,
    onDismiss: () -> Unit, onPick: (Long) -> Unit, onCustom: () -> Unit,
) {
    val formats = LocalFormats.current
    val options = buildList {
        if (dueDate != null && dueTime != null) {
            val at = DateUtils.millisOf(LocalDate.ofEpochDay(dueDate), dueTime)
            add("At due time" to at)
            add("30 minutes before" to at - 30 * 60_000L)
            add("1 hour before" to at - 60 * 60_000L)
        }
        if (dueDate != null) add("Morning of due date" to DateUtils.millisOf(LocalDate.ofEpochDay(dueDate), 9 * 60))
        add("In 1 hour" to now + 60 * 60_000L)
        add("Tomorrow morning" to DateUtils.millisOf(LocalDate.now().plusDays(1), 9 * 60))
    }.filter { it.second > now }.distinctBy { it.second }
    DropdownMenu(expanded, onDismiss, shape = RoundedCornerShape(14.dp)) {
        options.forEach { (label, at) -> MenuRow(label, trailing = formats.dateTime(at)) { onPick(at) } }
        MenuRow("Pick date & time…") { onCustom() }
    }
}

@Composable
private fun MenuRow(text: String, selected: Boolean = false, trailing: String? = null, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        trailingIcon = when {
            selected -> ({ Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) })
            trailing != null -> ({ Text(trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) })
            else -> null
        },
        onClick = onClick,
    )
}

@Composable
private fun CustomRepeatDialog(interval: Int, unit: RecurrenceUnit, onDismiss: () -> Unit, onSave: (Int, RecurrenceUnit) -> Unit) {
    var n by remember { mutableStateOf(interval.coerceAtLeast(1)) }
    var u by remember { mutableStateOf(unit) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repeat every") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    OutlinedIconButton(onClick = { n = (n - 1).coerceAtLeast(1) }) { Icon(Icons.Rounded.Remove, "Fewer") }
                    Text(n.toString(), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.width(72.dp), textAlign = TextAlign.Center)
                    OutlinedIconButton(onClick = { n = (n + 1).coerceAtMost(365) }) { Icon(Icons.Rounded.Add, "More") }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RecurrenceUnit.entries.forEach { opt ->
                        val on = opt == u
                        Box(
                            Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { u = opt },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (n == 1) opt.singular else opt.plural, style = MaterialTheme.typography.labelLarge,
                                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    ActivityLogic.recurrenceLabel(Recurrence.CUSTOM, n, u), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(n, u) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PropertyPill(
    icon: ImageVector, label: String, active: Boolean, danger: Boolean = false, muted: Boolean = false,
    onClear: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val accent = when {
        danger -> TaskflowColors.extended.danger
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bg = when {
        danger -> TaskflowColors.extended.danger.copy(alpha = 0.10f)
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(11.dp)).background(bg).clickable(onClick = onClick)
            .padding(start = 10.dp, end = if (onClear != null) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label, style = MaterialTheme.typography.labelLarge, maxLines = 1,
            color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else if (active || danger) accent else MaterialTheme.colorScheme.onSurface,
        )
        if (onClear != null) {
            Icon(
                Icons.Rounded.Close, "Clear $label", tint = accent.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 2.dp).size(26.dp).clip(CircleShape).clickable(onClick = onClear).padding(5.dp),
            )
        }
    }
}

@Composable
private fun CategoryChip(c: Category, selected: Boolean, onClick: () -> Unit) {
    val col = c.color.asColor()
    Row(
        Modifier.height(34.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) col.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (selected) col.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 11.dp)
            .semantics { contentDescription = c.name + if (selected) ", selected" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = col, modifier = Modifier.size(15.dp))
        else Box(Modifier.size(8.dp).clip(CircleShape).background(col))
        Spacer(Modifier.width(6.dp))
        Text(
            c.name, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun PlainField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    big: Boolean = false, singleLine: Boolean = true, imeAction: ImeAction = ImeAction.Default, onDone: () -> Unit = {},
) {
    val style = if (big) MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
    else MaterialTheme.typography.bodyMedium
    BasicTextField(
        value = value, onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        singleLine = singleLine, maxLines = if (singleLine) 1 else if (big) 3 else 6,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                inner()
            }
        },
    )
}
