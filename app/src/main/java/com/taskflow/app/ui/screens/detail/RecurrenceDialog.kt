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
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Numbers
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
import com.taskflow.app.ui.components.Choice
import com.taskflow.app.ui.components.MultiSelectRow
import com.taskflow.app.ui.components.SelectRow
import com.taskflow.app.ui.components.DatePickerModal
import com.taskflow.app.ui.components.LocalFormats
import java.time.DayOfWeek
import java.time.LocalDate

private enum class EndMode { NEVER, ON_DATE, AFTER }

/** What the person picks in the first dropdown. Several modes map onto a weekly rule with different days. */
private enum class Mode(val label: String) {
    DAILY("Every day"), WEEKDAYS("Weekdays (Mon–Fri)"), DAYS("On chosen days"), WEEKLY("Every week"),
    MONTHLY("Every month"), YEARLY("Every year"), CUSTOM("Custom interval"),
}

private val MON_FRI = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

/**
 * Repeat editor built from dropdowns: how often, which days (tick several), day of month, and how the series ends.
 * A plain-language summary and the next few dates make the rule easy to check.
 */
@Composable
fun RecurrenceDialog(initial: RecurrenceRule, anchorDate: Long?, weekStart: DayOfWeek, onDismiss: () -> Unit, onSave: (RecurrenceRule) -> Unit) {
    val formats = LocalFormats.current
    val anchor = LocalDate.ofEpochDay(anchorDate ?: DateUtils.today())
    var mode by remember {
        mutableStateOf(
            when {
                !initial.repeats || initial.frequency == Recurrence.DAILY -> Mode.DAILY
                initial.frequency == Recurrence.WEEKLY && initial.weekdays == MON_FRI -> Mode.WEEKDAYS
                initial.frequency == Recurrence.WEEKLY && (initial.weekdays.size > 1 || (initial.weekdays.size == 1 && initial.weekdays.first() != anchor.dayOfWeek)) -> Mode.DAYS
                initial.frequency == Recurrence.WEEKLY -> Mode.WEEKLY
                initial.frequency == Recurrence.MONTHLY -> Mode.MONTHLY
                initial.frequency == Recurrence.YEARLY -> Mode.YEARLY
                else -> Mode.CUSTOM
            }
        )
    }
    var interval by remember { mutableStateOf(initial.interval.coerceAtLeast(1)) }
    var unit by remember { mutableStateOf(if (initial.frequency == Recurrence.CUSTOM) initial.unit else RecurrenceUnit.DAY) }
    var days by remember { mutableStateOf(initial.weekdays.ifEmpty { setOf(anchor.dayOfWeek) }) }
    var monthDay by remember { mutableStateOf(initial.monthDay) }
    var endMode by remember { mutableStateOf(if (initial.maxCount != null) EndMode.AFTER else if (initial.endDate != null) EndMode.ON_DATE else EndMode.NEVER) }
    var endDate by remember { mutableStateOf(initial.endDate ?: anchor.plusMonths(3).toEpochDay()) }
    var count by remember { mutableStateOf(initial.maxCount ?: 10) }
    var pickEnd by remember { mutableStateOf(false) }

    val freq = when (mode) {
        Mode.DAILY -> Recurrence.DAILY
        Mode.WEEKDAYS, Mode.DAYS, Mode.WEEKLY -> Recurrence.WEEKLY
        Mode.MONTHLY -> Recurrence.MONTHLY
        Mode.YEARLY -> Recurrence.YEARLY
        Mode.CUSTOM -> Recurrence.CUSTOM
    }
    val effUnit = if (freq == Recurrence.CUSTOM) unit else RecurrenceRule(freq).effectiveUnit
    val weekdays = when (mode) {
        Mode.WEEKDAYS -> MON_FRI
        Mode.DAYS -> days.ifEmpty { setOf(anchor.dayOfWeek) }
        Mode.WEEKLY -> setOf(anchor.dayOfWeek)
        Mode.CUSTOM -> if (effUnit == RecurrenceUnit.WEEK) days.ifEmpty { setOf(anchor.dayOfWeek) } else emptySet()
        else -> emptySet()
    }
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
    val order = DayOfWeek.entries.let { all -> all.drop(weekStart.ordinal) + all.take(weekStart.ordinal) }
    val dayChoices = order.map { Choice(it, it.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        title = { Text("Repeat") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                    SelectRow(Icons.Rounded.Repeat, "Repeats", Mode.entries.map { Choice(it, it.label) }, mode, { mode = it })
                    if (mode == Mode.CUSTOM) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Every", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Stepper(interval, 1, 365, "interval") { interval = it }
                        }
                        SelectRow(Icons.Rounded.Straighten, "Unit", RecurrenceUnit.entries.map { Choice(it, if (interval == 1) it.singular else it.plural) }, unit, { unit = it })
                    }
                    if (mode == Mode.DAYS || (mode == Mode.CUSTOM && effUnit == RecurrenceUnit.WEEK)) {
                        MultiSelectRow(
                            Icons.Rounded.CalendarViewWeek, "Days", dayChoices, days,
                            onToggle = { d -> days = if (d in days) days - d else days + d },
                            empty = anchor.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() },
                        )
                    }
                    if (effUnit == RecurrenceUnit.MONTH) {
                        SelectRow(
                            Icons.Rounded.Event, "On day",
                            listOf(Choice<Int?>(null, "Same as start (${anchor.dayOfMonth})")) + (1..31).map { Choice<Int?>(it, "Day $it", hint = if (it > 28) "Shorter months use their last day" else null) },
                            monthDay, { monthDay = it },
                        )
                    }
                    SelectRow(
                        Icons.Rounded.EventAvailable, "Ends",
                        listOf(Choice(EndMode.NEVER, "Never"), Choice(EndMode.ON_DATE, if (endMode == EndMode.ON_DATE) "On ${formats.date(endDate, relative = false)}" else "On a date"), Choice(EndMode.AFTER, "After a number of times")),
                        endMode, { endMode = it; if (it == EndMode.ON_DATE) pickEnd = true },
                    )
                    if (endMode == EndMode.AFTER) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Times", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Stepper(count, 1, 999, "times") { count = it }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)).padding(14.dp)) {
                    Text(RecurrenceEngine.describe(rule), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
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
private fun Stepper(value: Int, min: Int, max: Int, what: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton(onClick = { onChange((value - 1).coerceAtLeast(min)) }, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.Remove, "Fewer $what") }
        Text(value.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
        OutlinedIconButton(onClick = { onChange((value + 1).coerceAtMost(max)) }, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.Add, "More $what") }
    }
}
