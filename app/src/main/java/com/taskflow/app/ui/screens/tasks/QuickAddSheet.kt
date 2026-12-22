package com.taskflow.app.ui.screens.tasks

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.domain.ReminderLead
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceEngine
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.ui.components.CategoryChip
import com.taskflow.app.ui.components.DateMenu
import com.taskflow.app.ui.components.DatePickerModal
import com.taskflow.app.ui.components.DateTimePickerFlow
import com.taskflow.app.ui.components.ImportantColor
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.MenuRow
import com.taskflow.app.ui.components.PlainField
import com.taskflow.app.ui.components.PropertyPill
import com.taskflow.app.ui.components.ReminderMenu
import com.taskflow.app.ui.components.TimePickerModal
import com.taskflow.app.ui.components.color
import com.taskflow.app.ui.screens.detail.RecurrenceDialog
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import com.taskflow.app.ui.components.Choice
import com.taskflow.app.ui.components.ChoiceMenu
import androidx.compose.material.icons.automirrored.rounded.Label
import com.taskflow.app.ui.components.asColor
import java.time.LocalDate

private enum class Menu { DATE, REMINDER, REPEAT, PRIORITY, CATEGORY }
private enum class Picker { DATE, TIME, REMINDER, REPEAT }

/**
 * Fast capture: type a title and press enter. Optional pills set date, time, reminder, repeat and priority; "More
 * details" continues in the full editor with everything entered so far.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddSheet(
    categories: List<Category>,
    initialDate: Long?,
    initialCategory: Long?,
    weekStart: DayOfWeek,
    onAdd: (TaskDraft) -> Unit,
    onMoreDetails: (TaskDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val formats = LocalFormats.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var dueDate by rememberSaveable { mutableStateOf(initialDate) }
    var dueTime by rememberSaveable { mutableStateOf<Int?>(null) }
    var reminderAt by rememberSaveable { mutableStateOf<Long?>(null) }
    // A reminder chosen as "N minutes before" follows the due time; it starts from the default in Settings.
    var lead by rememberSaveable { mutableStateOf<Int?>(null) }
    var reminderCleared by rememberSaveable { mutableStateOf(false) }
    val timed = dueDate != null && dueTime != null
    val effectiveReminder = if (lead != null && timed) ReminderLead.at(dueDate!!, dueTime!!, lead!!) else reminderAt
    var rule by remember { mutableStateOf(RecurrenceRule.NONE) }
    var priority by rememberSaveable { mutableStateOf(Priority.MEDIUM) }
    var important by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(setOfNotNull(initialCategory)) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    val focus = remember { FocusRequester() }
    val now = System.currentTimeMillis()

    fun draft() = TaskDraft(
        title = title.trim(), description = note.trim(), dueDate = dueDate, dueTime = if (dueDate == null) null else dueTime,
        reminderAt = effectiveReminder, priority = priority, important = important,
        categoryIds = categories.filter { it.id in selected }.map { it.id }, rule = rule,
    )
    fun close(then: () -> Unit = {}) { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() } }
    fun add() {
        if (title.isBlank()) return
        onAdd(draft())
        // Stay open for the next task: rapid entry of several tasks is common.
        title = ""; note = ""; reminderAt = null
    }

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline)) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("New task", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    IconButton(onClick = { important = !important }) {
                        Icon(
                            if (important) Icons.Rounded.Star else Icons.Rounded.StarOutline, if (important) "Important, on" else "Mark important",
                            tint = if (important) ImportantColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                PlainField(
                    value = title, onValueChange = { title = it.take(200).replace("\n", " ") }, placeholder = "What do you need to do?",
                    modifier = Modifier.focusRequester(focus).testTag("title"), big = true, singleLine = false, imeAction = ImeAction.Done, onDone = { add() },
                )
                PlainField(value = note, onValueChange = { note = it }, placeholder = "Add a note", singleLine = false)

                Spacer(Modifier.height(16.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        PropertyPill(
                            Icons.Rounded.Event, dueDate?.let { formats.date(it) } ?: "Date", active = dueDate != null,
                            danger = dueDate != null && dueDate!! < DateUtils.today(),
                            onClear = if (dueDate != null) ({ dueDate = null; dueTime = null }) else null,
                        ) { menu = Menu.DATE }
                        DateMenu(menu == Menu.DATE, onDismiss = { menu = null }, onPick = { dueDate = it; menu = null }, onCustom = { menu = null; picker = Picker.DATE })
                    }
                    if (dueDate != null) {
                        PropertyPill(Icons.Rounded.Schedule, dueTime?.let { formats.time(it) } ?: "Time", active = dueTime != null,
                            onClear = if (dueTime != null) ({ dueTime = null }) else null) { picker = Picker.TIME }
                    }
                    Box {
                        PropertyPill(
                            Icons.Rounded.NotificationsNone,
                            effectiveReminder?.let { if (lead != null && timed) ReminderLead.label(lead!!) else formats.dateTime(it) } ?: "Remind me",
                            active = effectiveReminder != null,
                            onClear = if (effectiveReminder != null) ({ reminderAt = null; lead = null; reminderCleared = true }) else null,
                        ) { menu = Menu.REMINDER }
                        ReminderMenu(menu == Menu.REMINDER, dueDate, dueTime, now, onDismiss = { menu = null },
                            onPick = { reminderAt = it; lead = null; menu = null }, onCustom = { menu = null; picker = Picker.REMINDER },
                            lead = if (timed) lead else null, onPickLead = { lead = it; reminderAt = null; menu = null })
                    }
                    Box {
                        PropertyPill(
                            Icons.Rounded.Repeat, if (rule.repeats) RecurrenceEngine.describe(rule) else "Repeat", active = rule.repeats,
                            onClear = if (rule.repeats) ({ rule = RecurrenceRule.NONE }) else null,
                        ) { menu = Menu.REPEAT }
                        DropdownMenu(menu == Menu.REPEAT, { menu = null }, shape = RoundedCornerShape(14.dp)) {
                            MenuRow("Does not repeat", selected = !rule.repeats) { rule = RecurrenceRule.NONE; menu = null }
                            listOf(Recurrence.DAILY, Recurrence.WEEKLY, Recurrence.MONTHLY, Recurrence.YEARLY).forEach { r ->
                                MenuRow(r.label, selected = rule == RecurrenceRule(r)) { rule = RecurrenceRule(r); menu = null }
                            }
                            val monFri = setOf(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.TUESDAY, java.time.DayOfWeek.WEDNESDAY, java.time.DayOfWeek.THURSDAY, java.time.DayOfWeek.FRIDAY)
                            MenuRow("Weekdays (Mon–Fri)", selected = rule == RecurrenceRule(Recurrence.WEEKLY, weekdays = monFri)) {
                                rule = RecurrenceRule(Recurrence.WEEKLY, weekdays = monFri); menu = null
                            }
                            MenuRow("On chosen days…") { menu = null; picker = Picker.REPEAT }
                            MenuRow("Custom…") { menu = null; picker = Picker.REPEAT }
                        }
                    }
                    if (categories.isNotEmpty()) Box {
                        val picked = categories.filter { it.id in selected }
                        PropertyPill(
                            Icons.AutoMirrored.Rounded.Label,
                            when (picked.size) { 0 -> "Category"; 1 -> picked[0].name; else -> "${picked[0].name} +${picked.size - 1}" },
                            active = picked.isNotEmpty(), tint = picked.singleOrNull()?.color?.asColor(),
                            onClear = if (picked.isNotEmpty()) ({ selected = emptySet() }) else null,
                        ) { menu = Menu.CATEGORY }
                        ChoiceMenu(
                            menu == Menu.CATEGORY, { menu = null }, categories.map { Choice(it.id, it.name, color = it.color.asColor()) }, selected, multi = true,
                        ) { id -> selected = if (id in selected) selected - id else selected + id }
                    }
                    Box {
                        PropertyPill(
                            Icons.Rounded.Flag, if (priority == Priority.MEDIUM) "Priority" else priority.label,
                            active = priority != Priority.MEDIUM, tint = priority.color(),
                        ) { menu = Menu.PRIORITY }
                        DropdownMenu(menu == Menu.PRIORITY, { menu = null }, shape = RoundedCornerShape(14.dp)) {
                            Priority.entries.reversed().forEach { p ->
                                MenuRow(p.label, selected = priority == p, leading = Icons.Rounded.Flag, color = p.color()) { priority = p; menu = null }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { val d = draft(); close { onMoreDetails(d) } }) { Text("More details") }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { add() }, enabled = title.isNotBlank(), modifier = Modifier.height(46.dp).testTag("save"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text("Add task", fontWeight = FontWeight.SemiBold)
                }
            }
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
}
