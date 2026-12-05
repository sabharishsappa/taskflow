package com.taskflow.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.NextWeek
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.taskflow.app.domain.DateUtils
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private fun dayToUtc(day: Long) = LocalDate.ofEpochDay(day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
private fun utcToDay(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerModal(initial: Long?, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = dayToUtc(initial ?: DateUtils.today()))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onPick(utcToDay(it)) }; onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state, showModeToggle = true) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerModal(initialMinutes: Int?, is24Hour: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val m = initialMinutes ?: (9 * 60)
    val state = rememberTimePickerState(m / 60, m % 60, is24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Picks a date, then a time, and returns epoch millis. */
@Composable
fun DateTimePickerFlow(initialMillis: Long?, is24Hour: Boolean, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val initial = initialMillis?.let { DateUtils.toLocalDateTime(it) }
    var date by remember { mutableStateOf<Long?>(null) }
    if (date == null) {
        DatePickerModal(initial?.toLocalDate()?.toEpochDay(), onDismiss = { if (date == null) onDismiss() }) { date = it }
    } else {
        TimePickerModal(initial?.let { it.hour * 60 + it.minute }, is24Hour, onDismiss = onDismiss) { minutes ->
            onPick(DateUtils.millisOf(LocalDate.ofEpochDay(date!!), minutes))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RescheduleSheet(currentDate: Long?, onDismiss: () -> Unit, onPick: (Long?) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var custom by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val fmt = DateTimeFormatter.ofPattern("EEE, MMM d")
    val saturday = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
    val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text("Reschedule", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            SheetOption(Icons.Rounded.Today, "Today", today.format(fmt)) { onPick(today.toEpochDay()); onDismiss() }
            SheetOption(Icons.Rounded.WbTwilight, "Tomorrow", today.plusDays(1).format(fmt)) { onPick(today.plusDays(1).toEpochDay()); onDismiss() }
            SheetOption(Icons.Rounded.Weekend, "This weekend", saturday.format(fmt)) { onPick(saturday.toEpochDay()); onDismiss() }
            SheetOption(Icons.Rounded.NextWeek, "Next week", monday.format(fmt)) { onPick(monday.toEpochDay()); onDismiss() }
            if (currentDate != null) {
                val plus = LocalDate.ofEpochDay(currentDate).plusDays(1)
                SheetOption(Icons.Rounded.CalendarMonth, "Push by one day", plus.format(fmt)) { onPick(plus.toEpochDay()); onDismiss() }
            }
            SheetOption(Icons.Rounded.CalendarMonth, "Pick a date…", null) { custom = true }
            if (currentDate != null) SheetOption(Icons.Rounded.EventBusy, "Remove due date", null) { onPick(null); onDismiss() }
        }
    }
    if (custom) DatePickerModal(currentDate, onDismiss = { custom = false }) { onPick(it); onDismiss() }
}

@Composable
private fun SheetOption(icon: ImageVector, title: String, value: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
