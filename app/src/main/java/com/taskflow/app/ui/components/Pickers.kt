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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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

/**
 * Time of day on three scroll wheels (hour, minute, AM/PM), so any minute can be chosen, not only steps of five.
 */
@Composable
fun TimePickerModal(initialMinutes: Int?, is24Hour: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val m = initialMinutes ?: (9 * 60)
    var hour by remember { mutableStateOf(m / 60) }
    var minute by remember { mutableStateOf(m % 60) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        title = { Text("Time") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth().height(WHEEL_ITEM).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        if (is24Hour) {
                            Wheel((0..23).map { "%02d".format(it) }, hour, "Hour", Modifier.width(72.dp)) { hour = it }
                        } else {
                            Wheel((1..12).map { it.toString() }, (hour % 12 + 11) % 12, "Hour", Modifier.width(72.dp)) { i -> hour = (i + 1) % 12 + if (hour >= 12) 12 else 0 }
                        }
                        Text(":", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 2.dp))
                        Wheel((0..59).map { "%02d".format(it) }, minute, "Minute", Modifier.width(72.dp)) { minute = it }
                        if (!is24Hour) {
                            Spacer(Modifier.width(8.dp))
                            Wheel(listOf("AM", "PM"), if (hour >= 12) 1 else 0, "AM or PM", Modifier.width(72.dp), loop = false) { i -> hour = hour % 12 + i * 12 }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(9 * 60 to "Morning", 13 * 60 to "Noon", 18 * 60 to "Evening", 21 * 60 to "Night").forEach { (mins, label) ->
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { hour = mins / 60; minute = mins % 60 }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(hour * 60 + minute); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private val WHEEL_ITEM = 44.dp

/** A snapping scroll wheel. [loop] repeats the values so it can spin past the ends. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(values: List<String>, selected: Int, label: String, modifier: Modifier = Modifier, loop: Boolean = true, onChange: (Int) -> Unit) {
    val n = values.size
    val repeat = if (loop) 200 else 1
    val base = if (loop) (repeat / 2) * n else 0
    val state = rememberLazyListState(initialFirstVisibleItemIndex = base + selected)
    val fling = rememberSnapFlingBehavior(state)
    val centered by remember { derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > 0 && state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.let { state.firstVisibleItemScrollOffset > it / 2 } == true) 1 else 0 } }
    LaunchedEffect(state.isScrollInProgress) { if (!state.isScrollInProgress) onChange(centered % n) }
    LaunchedEffect(selected) { if (!state.isScrollInProgress && centered % n != selected) state.scrollToItem(centered - centered % n + selected) }
    LazyColumn(
        state = state, flingBehavior = fling, horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(vertical = WHEEL_ITEM * 2),
        modifier = modifier.height(WHEEL_ITEM * 5).semantics { contentDescription = "$label ${values[selected.coerceIn(0, n - 1)]}" },
    ) {
        items(n * repeat) { i ->
            val on = i == centered
            Box(Modifier.height(WHEEL_ITEM).fillMaxWidth().clickable { onChange(i % n) }, contentAlignment = Alignment.Center) {
                Text(
                    values[i % n],
                    style = if (on) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                )
            }
        }
    }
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
