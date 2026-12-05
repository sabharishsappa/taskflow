package com.taskflow.app.ui.screens.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.taskflow.app.domain.ActivityFilter
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.CompletionFilter
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.ui.components.DateRangePickerModal
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.asColor

/** Filters apply immediately, so the list behind the sheet updates as you tap. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    filter: ActivityFilter,
    categories: List<Category>,
    onChange: (ActivityFilter) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val formats = LocalFormats.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickRange by remember { mutableStateOf(false) }
    val today = DateUtils.today()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface, shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text("Filters", style = MaterialTheme.typography.titleLarge)

                Label("Status")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    CompletionFilter.entries.forEachIndexed { i, c ->
                        SegmentedButton(
                            selected = filter.completion == c, onClick = { onChange(filter.copy(completion = c)) },
                            shape = SegmentedButtonDefaults.itemShape(i, CompletionFilter.entries.size),
                        ) { Text(c.label) }
                    }
                }

                Label("Due date")
                val presets = listOf(
                    "Any" to (null to null),
                    "Today" to (today to today),
                    "Next 7 days" to (today to today + 6),
                    "Next 30 days" to (today to today + 29),
                )
                val current = filter.dateFrom to filter.dateTo
                val isPreset = presets.any { it.second == current }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (label, range) ->
                        FilterChip(
                            selected = current == range,
                            onClick = { onChange(filter.copy(dateFrom = range.first, dateTo = range.second)) },
                            label = { Text(label) },
                        )
                    }
                    FilterChip(
                        selected = !isPreset,
                        onClick = { pickRange = true },
                        label = { Text(if (!isPreset) rangeLabel(filter.dateFrom, filter.dateTo) { formats.date(it) } else "Custom range") },
                        leadingIcon = { Icon(Icons.Rounded.DateRange, null, Modifier.size(18.dp)) },
                    )
                }

                Label(if (filter.categoryIds.size > 1) "Categories (any of ${filter.categoryIds.size})" else "Categories")
                if (categories.isEmpty()) {
                    Text("No categories yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { c ->
                        val on = c.id in filter.categoryIds
                        val col = c.color.asColor()
                        FilterChip(
                            selected = on,
                            onClick = { onChange(filter.copy(categoryIds = if (on) filter.categoryIds - c.id else filter.categoryIds + c.id)) },
                            label = { Text(c.name) },
                            leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(col)) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = col.copy(alpha = 0.18f)),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                TextButton(onClick = onClear, enabled = !filter.isDefault) { Text("Clear all") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDismiss) { Text("Done") }
            }
        }
    }
    if (pickRange) {
        DateRangePickerModal(filter.dateFrom, filter.dateTo, onDismiss = { pickRange = false }) { from, to ->
            onChange(filter.copy(dateFrom = from, dateTo = to))
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
    )
}
