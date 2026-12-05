package com.taskflow.app.ui.screens.main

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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
import java.time.LocalDate

private enum class Picker { DATE, TIME, REMINDER }

/** Quick add and full edit in one sheet. Title is the only required field. */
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
    var interval by rememberSaveable(key) { mutableStateOf(existing?.interval ?: 2) }
    var unit by rememberSaveable(key) { mutableStateOf(existing?.unit ?: RecurrenceUnit.DAY) }
    var selected by rememberSaveable(key) { mutableStateOf(existing?.categories?.map { it.id }?.toSet() ?: emptySet()) }
    var completed by rememberSaveable(key) { mutableStateOf(existing?.completed ?: false) }
    var showDescription by rememberSaveable(key) { mutableStateOf(!existing?.description.isNullOrBlank()) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    var newCategory by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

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
        onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(36.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outlineVariant)) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (existing == null) "New activity" else "Edit activity", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (existing != null) IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.DeleteOutline, "Delete activity", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                PlainField(
                    value = title, onValueChange = { title = it.take(200) }, placeholder = "What needs doing?",
                    modifier = Modifier.focusRequester(focus).testTag("title"),
                    big = true, imeAction = ImeAction.Done, onDone = { save() },
                )
                if (showDescription) {
                    PlainField(value = description, onValueChange = { description = it }, placeholder = "Description (optional)", singleLine = false)
                } else {
                    Text(
                        "+ Add description", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(CircleShape).clickable { showDescription = true }.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }

                Section(Icons.Rounded.Event, "Due date")
                val today = DateUtils.today()
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = dueDate == today, onClick = { dueDate = if (dueDate == today) null else today }, label = { Text("Today") })
                    FilterChip(selected = dueDate == today + 1, onClick = { dueDate = if (dueDate == today + 1) null else today + 1 }, label = { Text("Tomorrow") })
                    val custom = dueDate != null && dueDate != today && dueDate != today + 1
                    FilterChip(
                        selected = custom, onClick = { picker = Picker.DATE },
                        label = { Text(if (custom) formats.date(dueDate!!) else "Pick date") },
                        leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp)) },
                    )
                    FilterChip(selected = dueDate == null, onClick = { dueDate = null; dueTime = null }, label = { Text("No date") })
                }
                if (dueDate != null) {
                    Spacer(Modifier.height(6.dp))
                    OptionalValueChip(
                        icon = Icons.Rounded.Schedule, empty = "Add time", value = dueTime?.let { formats.time(it) },
                        onClick = { picker = Picker.TIME }, onClear = { dueTime = null },
                    )
                }

                Section(Icons.Rounded.NotificationsNone, "Reminder")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    val past = reminderAt != null && reminderAt!! <= System.currentTimeMillis()
                    OptionalValueChip(
                        icon = Icons.Rounded.NotificationsNone, empty = "Add reminder",
                        value = reminderAt?.let { formats.dateTime(it) + if (past && !completed) " (passed)" else "" },
                        onClick = { picker = Picker.REMINDER }, onClear = { reminderAt = null },
                    )
                    if (reminderAt == null && dueDate != null && dueTime != null) {
                        val atDue = DateUtils.millisOf(LocalDate.ofEpochDay(dueDate!!), dueTime!!)
                        if (atDue > System.currentTimeMillis()) {
                            AssistChip(onClick = { reminderAt = atDue }, label = { Text("At due time") })
                            if (atDue - 30 * 60_000L > System.currentTimeMillis()) AssistChip(onClick = { reminderAt = atDue - 30 * 60_000L }, label = { Text("30 min before") })
                        }
                    }
                }

                Section(Icons.Rounded.Repeat, "Repeat")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Recurrence.entries.forEach { r ->
                        FilterChip(selected = recurrence == r, onClick = { recurrence = r }, label = { Text(if (r == Recurrence.NONE) "None" else r.label) })
                    }
                }
                if (recurrence == Recurrence.CUSTOM) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Every", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(8.dp))
                        OutlinedIconButton(onClick = { interval = (interval - 1).coerceAtLeast(1) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Remove, "Fewer", Modifier.size(16.dp)) }
                        Text(interval.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        OutlinedIconButton(onClick = { interval = (interval + 1).coerceAtMost(365) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, "More", Modifier.size(16.dp)) }
                        Spacer(Modifier.width(8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RecurrenceUnit.entries.forEach { u ->
                                FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(if (interval == 1) u.singular else u.plural) })
                            }
                        }
                    }
                    Text(
                        ActivityLogic.recurrenceLabel(recurrence, interval, unit), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                    )
                }

                Section(null, "Categories")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    categories.forEach { c ->
                        val on = c.id in selected
                        val col = c.color.asColor()
                        FilterChip(
                            selected = on,
                            onClick = { selected = if (on) selected - c.id else selected + c.id },
                            label = { Text(c.name) },
                            leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(col)) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = col.copy(alpha = 0.18f)),
                        )
                    }
                    AssistChip(onClick = { newCategory = true }, label = { Text("New") }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
                }

                if (existing != null) {
                    Section(null, "Status")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(selected = !completed, onClick = { completed = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Pending") }
                        SegmentedButton(selected = completed, onClick = { completed = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Completed") }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { close() }) { Text("Cancel") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { save() }, enabled = title.isNotBlank(), modifier = Modifier.testTag("save")) {
                    Text(if (existing == null) "Add activity" else "Save")
                }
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
private fun Section(icon: ImageVector?, title: String) {
    Row(Modifier.padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionalValueChip(icon: ImageVector, empty: String, value: String?, onClick: () -> Unit, onClear: () -> Unit) {
    if (value == null) {
        AssistChip(onClick = onClick, label = { Text(empty) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) })
    } else {
        InputChip(
            selected = true, onClick = onClick, label = { Text(value) },
            leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
            trailingIcon = { Icon(Icons.Rounded.Close, "Clear", Modifier.size(18.dp).clip(CircleShape).clickable(onClick = onClear)) },
        )
    }
}

@Composable
private fun PlainField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    big: Boolean = false, singleLine: Boolean = true, imeAction: ImeAction = ImeAction.Default, onDone: () -> Unit = {},
) {
    TextField(
        value = value, onValueChange = onValueChange, modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        textStyle = if (big) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium) else MaterialTheme.typography.bodyMedium,
        singleLine = singleLine, maxLines = if (singleLine) 1 else 5,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}
