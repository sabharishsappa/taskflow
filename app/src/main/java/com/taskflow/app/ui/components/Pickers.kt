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
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.rememberDateRangePickerState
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

/** Picks an inclusive date range (epoch days). Either end may be left open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangePickerModal(from: Long?, to: Long?, onDismiss: () -> Unit, onPick: (Long?, Long?) -> Unit) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = from?.let { dayToUtc(it) },
        initialSelectedEndDateMillis = to?.let { dayToUtc(it) },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val s = state.selectedStartDateMillis?.let { utcToDay(it) }
                    val e = state.selectedEndDateMillis?.let { utcToDay(it) } ?: s
                    onPick(s, e); onDismiss()
                },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state, modifier = Modifier.weight(1f), title = { Text("Due between", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) })
    }
}
