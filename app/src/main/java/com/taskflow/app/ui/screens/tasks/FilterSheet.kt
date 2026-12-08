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

                Label("Categories")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { c ->
                        val on = c.id in filter.categoryIds
                        CategoryChip(c, on) { onChange(filter.copy(categoryIds = if (on) filter.categoryIds - c.id else filter.categoryIds + c.id)) }
                    }
                }

                Label("Due date")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Today", filter.dateFrom == today && filter.dateTo == today) { onChange(filter.copy(dateFrom = today, dateTo = today)) }
                    ChoiceChip("Next 7 days", filter.dateFrom == today && filter.dateTo == today + 7) { onChange(filter.copy(dateFrom = today, dateTo = today + 7)) }
                    ChoiceChip("Next 30 days", filter.dateFrom == today && filter.dateTo == today + 30) { onChange(filter.copy(dateFrom = today, dateTo = today + 30)) }
                    val custom = (filter.dateFrom != null || filter.dateTo != null) &&
                        !(filter.dateFrom == today && filter.dateTo in listOf(today, today + 7, today + 30))
                    PropertyPill(
                        Icons.Rounded.DateRange, if (custom) rangeLabel(filter.dateFrom, filter.dateTo) { formats.date(it) } else "Custom range",
                        active = custom, onClear = if (filter.dateFrom != null || filter.dateTo != null) ({ onChange(filter.copy(dateFrom = null, dateTo = null)) }) else null,
                    ) { pickRange = true }
                }

                Label("Priority")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Priority.entries.reversed().forEach { p ->
                        val on = p in filter.priorities
                        ChoiceChip(p.label, on, p.color()) { onChange(filter.copy(priorities = if (on) filter.priorities - p else filter.priorities + p)) }
                    }
                }

                Label("Status")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS, TaskStatus.COMPLETED, TaskStatus.CANCELLED).forEach { s ->
                        val on = s in filter.statuses
                        ChoiceChip(s.label, on) { onChange(filter.copy(statuses = if (on) filter.statuses - s else filter.statuses + s)) }
                    }
                }

                Label("When")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Timing.entries.forEach { t ->
                        val on = t in filter.timings
                        ChoiceChip(t.label, on) { onChange(filter.copy(timings = if (on) filter.timings - t else filter.timings + t)) }
                    }
                }

                Label("Repeat")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Any", filter.recurring == null) { onChange(filter.copy(recurring = null)) }
                    ChoiceChip("Repeating", filter.recurring == true) { onChange(filter.copy(recurring = true)) }
                    ChoiceChip("One-time", filter.recurring == false) { onChange(filter.copy(recurring = false)) }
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
private fun Label(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
    )
}
