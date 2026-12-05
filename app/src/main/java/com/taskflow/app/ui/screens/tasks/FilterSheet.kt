package com.taskflow.app.ui.screens.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.taskflow.app.data.repo.SavedView
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.CompletionFilter
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TimingFilter
import com.taskflow.app.ui.components.CategoryIcons
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.theme.TaskflowColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    initial: TaskFilter,
    categories: List<Category>,
    savedViews: List<SavedView>,
    onApply: (TaskFilter) -> Unit,
    onSaveView: (String, TaskFilter) -> Unit,
    onDeleteView: (SavedView) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var f by remember { mutableStateOf(initial) }
    var showRange by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    val formats = LocalFormats.current

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { f = TaskFilter(query = f.query) }, enabled = f.activeCount > 0) { Text("Clear all") }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                if (savedViews.isNotEmpty()) {
                    Label("Saved views")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        savedViews.forEach { v ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SmallChip(v.name, selected = v.filter == f, icon = Icons.Rounded.Bookmark) { f = v.filter.copy(query = f.query) }
                                IconButton(onClick = { onDeleteView(v) }, modifier = Modifier.width(28.dp)) {
                                    Icon(Icons.Rounded.Close, "Delete saved view ${v.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Label("Status")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskStatus.entries.forEach { s ->
                        SmallChip(s.label, s in f.statuses, color = TaskflowColors.status(s)) { f = f.copy(statuses = f.statuses.toggle(s)) }
                    }
                }
                Label("Priority")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Priority.entries.reversed().forEach { p ->
                        SmallChip(p.label, p in f.priorities, color = TaskflowColors.priority(p)) { f = f.copy(priorities = f.priorities.toggle(p)) }
                    }
                }
                Label("Category")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { c ->
                        SmallChip(c.name, c.id in f.categoryIds, icon = CategoryIcons.get(c.icon), color = c.color.asColor()) {
                            f = f.copy(categoryIds = f.categoryIds.toggle(c.id))
                        }
                    }
                }
                Label("Completion")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompletionFilter.entries.forEach { c -> SmallChip(c.label, f.completion == c) { f = f.copy(completion = c) } }
                }
                Label("Due")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimingFilter.entries.forEach { t -> SmallChip(t.label, f.timing == t) { f = f.copy(timing = t) } }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { showRange = true }) {
                        Icon(Icons.Rounded.DateRange, null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (f.dateFrom == null && f.dateTo == null) "Date range"
                            else "${f.dateFrom?.let { formats.date(it, false) } ?: "Any"} – ${f.dateTo?.let { formats.date(it, false) } ?: "Any"}"
                        )
                    }
                    if (f.dateFrom != null || f.dateTo != null) {
                        IconButton(onClick = { f = f.copy(dateFrom = null, dateTo = null) }) { Icon(Icons.Rounded.Close, "Clear date range") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow("Has reminders", f.hasReminder) { f = f.copy(hasReminder = it) }
                ToggleRow("Has subtasks", f.hasSubtasks) { f = f.copy(hasSubtasks = it) }
                Spacer(Modifier.height(12.dp))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { showSave = true }, enabled = f.activeCount > 0, modifier = Modifier.weight(1f)) { Text("Save as view") }
                Button(onClick = { onApply(f); onDismiss() }, modifier = Modifier.weight(1f)) { Text("Apply") }
            }
        }
    }

    if (showRange) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = f.dateFrom?.let { LocalDate.ofEpochDay(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() },
            initialSelectedEndDateMillis = f.dateTo?.let { LocalDate.ofEpochDay(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() },
        )
        DatePickerDialog(
            onDismissRequest = { showRange = false },
            confirmButton = {
                TextButton(onClick = {
                    f = f.copy(
                        dateFrom = state.selectedStartDateMillis?.let { utcMillisToEpochDay(it) },
                        dateTo = (state.selectedEndDateMillis ?: state.selectedStartDateMillis)?.let { utcMillisToEpochDay(it) },
                    )
                    showRange = false
                }) { Text("Done") }
            },
            dismissButton = { TextButton(onClick = { showRange = false }) { Text("Cancel") } },
        ) {
            DateRangePicker(state, modifier = Modifier.height(480.dp), title = { Text("Due between", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }

    if (showSave) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Save view") },
            text = {
                OutlinedTextField(name, { name = it.take(30) }, label = { Text("Name") }, singleLine = true, placeholder = { Text("e.g. Urgent work") })
            },
            confirmButton = {
                TextButton(onClick = { onSaveView(name.trim(), f); showSave = false; onDismiss() }, enabled = name.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSave = false }) { Text("Cancel") } },
        )
    }
}

fun utcMillisToEpochDay(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
fun epochDayToUtcMillis(day: Long): Long = LocalDate.ofEpochDay(day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private fun <T> Set<T>.toggle(v: T): Set<T> = if (v in this) this - v else this + v

@Composable
private fun Label(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

