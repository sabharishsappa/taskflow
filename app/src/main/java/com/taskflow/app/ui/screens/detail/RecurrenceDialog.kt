package com.taskflow.app.ui.screens.detail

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceEngine
import com.taskflow.app.domain.RecurrenceEngine.short
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.RecurrenceUnit
import com.taskflow.app.ui.components.ChoiceChip
import com.taskflow.app.ui.components.DatePickerModal
import com.taskflow.app.ui.components.LocalFormats
import java.time.DayOfWeek
import java.time.LocalDate

private enum class EndMode { NEVER, ON_DATE, AFTER }

/**
 * Full repeat editor: frequency, interval, weekdays, day of month and how the series ends. Shows a plain-language
 * summary and the next few dates so the rule is easy to check.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurrenceDialog(initial: RecurrenceRule, anchorDate: Long?, weekStart: DayOfWeek, onDismiss: () -> Unit, onSave: (RecurrenceRule) -> Unit) {
    val formats = LocalFormats.current
    val anchor = LocalDate.ofEpochDay(anchorDate ?: DateUtils.today())
    var freq by remember { mutableStateOf(if (initial.repeats) initial.frequency else Recurrence.DAILY) }
    var interval by remember { mutableStateOf(initial.interval.coerceAtLeast(1)) }
    var unit by remember { mutableStateOf(initial.unit) }
    var weekdays by remember { mutableStateOf(initial.weekdays) }
    var monthDay by remember { mutableStateOf(initial.monthDay) }
    var endMode by remember { mutableStateOf(if (initial.maxCount != null) EndMode.AFTER else if (initial.endDate != null) EndMode.ON_DATE else EndMode.NEVER) }
    var endDate by remember { mutableStateOf(initial.endDate ?: anchor.plusMonths(3).toEpochDay()) }
    var count by remember { mutableStateOf(initial.maxCount ?: 10) }
    var pickEnd by remember { mutableStateOf(false) }

    val effUnit = if (freq == Recurrence.CUSTOM) unit else RecurrenceRule(freq).effectiveUnit
    val rule = RecurrenceRule(
        frequency = freq, interval = if (freq == Recurrence.CUSTOM) interval else 1, unit = unit,
        weekdays = if (effUnit == RecurrenceUnit.WEEK) weekdays else emptySet(),
        monthDay = if (effUnit == RecurrenceUnit.MONTH) monthDay else null,
        endDate = if (endMode == EndMode.ON_DATE) endDate else null,
        maxCount = if (endMode == EndMode.AFTER) count else null,
    )
    val preview = remember(rule, anchor) {
        val first = RecurrenceEngine.firstOnOrAfter(rule, anchor, anchor)
        generateSequence(first) { RecurrenceEngine.next(rule, anchor, it) }.take(minOf(4, rule.maxCount ?: 4)).toList()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repeat") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Recurrence.DAILY, Recurrence.WEEKLY, Recurrence.MONTHLY, Recurrence.YEARLY, Recurrence.CUSTOM).forEach { r ->
                        ChoiceChip(r.label, freq == r) { freq = r }
                    }
                }
                if (freq == Recurrence.CUSTOM) {
                    Sub("Every")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedIconButton(onClick = { interval = (interval - 1).coerceAtLeast(1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Remove, "Fewer") }
                        Text(interval.toString(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(52.dp), textAlign = TextAlign.Center)
                        OutlinedIconButton(onClick = { interval = (interval + 1).coerceAtMost(365) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, "More") }
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RecurrenceUnit.entries.forEach { u -> ChoiceChip(if (interval == 1) u.singular else u.plural, unit == u) { unit = u } }
                    }
                }
                if (effUnit == RecurrenceUnit.WEEK) {
                    Sub("On")
                    val order = DayOfWeek.entries.let { all -> all.drop(weekStart.ordinal) + all.take(weekStart.ordinal) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        order.forEach { d ->
                            val on = d in weekdays || (weekdays.isEmpty() && d == anchor.dayOfWeek)
                            Box(
                                Modifier.size(34.dp).clip(CircleShape)
                                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable {
                                        val base = weekdays.ifEmpty { setOf(anchor.dayOfWeek) }
                                        weekdays = if (d in base) (base - d) else base + d
                                    }
                                    .semantics { contentDescription = d.name.lowercase().replaceFirstChar { it.uppercase() } + if (on) ", selected" else "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    d.short().take(2), style = MaterialTheme.typography.labelMedium,
                                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                if (effUnit == RecurrenceUnit.MONTH) {
                    Sub("On day")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChoiceChip("Same as start (${anchor.dayOfMonth})", monthDay == null) { monthDay = null }
                        ChoiceChip(if (monthDay != null) "Day $monthDay" else "Choose day", monthDay != null) { monthDay = monthDay ?: anchor.dayOfMonth }
                    }
                    if (monthDay != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedIconButton(onClick = { monthDay = ((monthDay ?: 1) - 1).coerceAtLeast(1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Remove, "Earlier day") }
                            Text(monthDay.toString(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(52.dp), textAlign = TextAlign.Center)
                            OutlinedIconButton(onClick = { monthDay = ((monthDay ?: 1) + 1).coerceAtMost(31) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, "Later day") }
                        }
                        if ((monthDay ?: 0) > 28) Text(
                            "Shorter months use their last day.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Sub("Ends")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChoiceChip("Never", endMode == EndMode.NEVER) { endMode = EndMode.NEVER }
                    ChoiceChip(if (endMode == EndMode.ON_DATE) "On ${formats.date(endDate, relative = false)}" else "On a date", endMode == EndMode.ON_DATE) {
                        endMode = EndMode.ON_DATE; pickEnd = true
                    }
                    ChoiceChip("After…", endMode == EndMode.AFTER) { endMode = EndMode.AFTER }
                }
                if (endMode == EndMode.AFTER) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedIconButton(onClick = { count = (count - 1).coerceAtLeast(1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Remove, "Fewer times") }
                        Text(count.toString(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(52.dp), textAlign = TextAlign.Center)
                        OutlinedIconButton(onClick = { count = (count + 1).coerceAtMost(999) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, "More times") }
                        Spacer(Modifier.width(8.dp))
                        Text("times", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(12.dp)
                ) {
                    Text(RecurrenceEngine.describe(rule), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    if (preview.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Next: " + preview.joinToString(", ") { formats.date(it.toEpochDay(), relative = false) },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(rule) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (pickEnd) DatePickerModal(endDate, onDismiss = { pickEnd = false }) { endDate = it }
}

@Composable
private fun Sub(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}
