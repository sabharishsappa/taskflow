package com.taskflow.app.ui.screens.tasks

import com.taskflow.app.ui.components.asColor
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.automirrored.rounded.Label
import com.taskflow.app.ui.components.MultiSelectRow
import com.taskflow.app.ui.components.SelectRow
import com.taskflow.app.ui.components.Choice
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.Timing
import com.taskflow.app.ui.components.CategoryChip
import com.taskflow.app.ui.components.ChoiceChip
import com.taskflow.app.ui.components.DateRangePickerModal
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.PropertyPill
import com.taskflow.app.ui.components.color

/** Filters apply as you tap, so the list behind the sheet updates live. All filters combine. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    filter: TaskFilter,
    categories: List<Category>,
    onChange: (TaskFilter) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val formats = LocalFormats.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickRange by remember { mutableStateOf(false) }
    val today = DateUtils.today()

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Filters", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (!filter.isEmpty) TextButton(onClick = onClear) { Text("Clear all") }
                }

                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                    MultiSelectRow(
                        Icons.AutoMirrored.Rounded.Label, "Categories", categories.map { Choice(it.id, it.name, color = it.color.asColor()) }, filter.categoryIds,
                        onToggle = { id -> onChange(filter.copy(categoryIds = if (id in filter.categoryIds) filter.categoryIds - id else filter.categoryIds + id)) },
                        empty = "Any", onClear = { onChange(filter.copy(categoryIds = emptySet())) },
                    )
                    Line()
                    val custom = (filter.dateFrom != null || filter.dateTo != null) &&
                        !(filter.dateFrom == today && filter.dateTo in listOf(today, today + 7, today + 30))
                    val dateKey = when {
                        filter.dateFrom == null && filter.dateTo == null -> 0
                        filter.dateFrom == today && filter.dateTo == today -> 1
                        filter.dateFrom == today && filter.dateTo == today + 7 -> 2
                        filter.dateFrom == today && filter.dateTo == today + 30 -> 3
                        else -> 4
                    }
                    SelectRow(
                        Icons.Rounded.DateRange, "Due date",
                        listOf(Choice(0, "Any"), Choice(1, "Today"), Choice(2, "Next 7 days"), Choice(3, "Next 30 days"),
                            Choice(4, if (custom) rangeLabel(filter.dateFrom, filter.dateTo) { formats.date(it) } else "Custom range…")),
                        dateKey,
                        { k ->
                            when (k) {
                                0 -> onChange(filter.copy(dateFrom = null, dateTo = null))
                                1 -> onChange(filter.copy(dateFrom = today, dateTo = today))
                                2 -> onChange(filter.copy(dateFrom = today, dateTo = today + 7))
                                3 -> onChange(filter.copy(dateFrom = today, dateTo = today + 30))
                                else -> pickRange = true
                            }
                        },
                    )
                    Line()
                    MultiSelectRow(
                        Icons.Rounded.Flag, "Priority", Priority.entries.reversed().map { Choice(it, it.label, color = it.color()) }, filter.priorities,
                        onToggle = { p -> onChange(filter.copy(priorities = if (p in filter.priorities) filter.priorities - p else filter.priorities + p)) },
                        empty = "Any", onClear = { onChange(filter.copy(priorities = emptySet())) },
                    )
                    Line()
                    MultiSelectRow(
                        Icons.Rounded.TaskAlt, "Status",
                        listOf(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS, TaskStatus.COMPLETED, TaskStatus.CANCELLED).map { Choice(it, it.label) }, filter.statuses,
                        onToggle = { x -> onChange(filter.copy(statuses = if (x in filter.statuses) filter.statuses - x else filter.statuses + x)) },
                        empty = "Any", onClear = { onChange(filter.copy(statuses = emptySet())) },
                    )
                    Line()
                    MultiSelectRow(
                        Icons.Rounded.Schedule, "When", Timing.entries.map { Choice(it, it.label) }, filter.timings,
                        onToggle = { x -> onChange(filter.copy(timings = if (x in filter.timings) filter.timings - x else filter.timings + x)) },
                        empty = "Any", onClear = { onChange(filter.copy(timings = emptySet())) },
                    )
                    Line()
                    SelectRow(
                        Icons.Rounded.Repeat, "Repeat", listOf(Choice<Boolean?>(null, "Any"), Choice<Boolean?>(true, "Repeating"), Choice<Boolean?>(false, "One-time")),
                        filter.recurring, { onChange(filter.copy(recurring = it)) },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            Button(
                onClick = onDismiss, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(48.dp),
            ) { Text("Show results", fontWeight = FontWeight.SemiBold) }
        }
    }
    if (pickRange) {
        DateRangePickerModal(filter.dateFrom, filter.dateTo, onDismiss = { pickRange = false }) { from, to ->
            onChange(filter.copy(dateFrom = from, dateTo = to)); pickRange = false
        }
    }
}

@Composable
private fun Line() = androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Label(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
    )
}
