package com.taskflow.app.ui.screens.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.ui.components.CompactTaskRow
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.screens.tasks.FilterSheet
import com.taskflow.app.ui.screens.tasks.SmallChip
import com.taskflow.app.ui.screens.tasks.ToolbarButton
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.Spacing
import com.taskflow.app.ui.theme.TaskflowColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun CalendarScreen(
    viewModel: MainViewModel,
    selectedDate: Long,
    onSelectDate: (Long) -> Unit,
    onOpenTask: (Long) -> Unit,
) {
    val tasks by viewModel.calendarTasks.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val savedViews by viewModel.savedViews.collectAsStateWithLifecycle()
    val weekStart = settings?.weekStart ?: DayOfWeek.MONDAY
    var weekMode by rememberSaveable { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    val selected = LocalDate.ofEpochDay(selectedDate)
    // Anchor = the month (or week) currently displayed; independent from the selected day.
    var anchor by rememberSaveable { mutableStateOf(selectedDate) }
    var direction by remember { mutableIntStateOf(0) }
    val anchorDate = LocalDate.ofEpochDay(anchor)
    val byDay = remember(tasks) { tasks.groupBy { it.dueDate!! } }
    val formats = LocalFormats.current

    fun shift(step: Int) {
        direction = step
        anchor = (if (weekMode) anchorDate.plusWeeks(step.toLong()) else anchorDate.plusMonths(step.toLong())).toEpochDay()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = Spacing.screen, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Calendar", style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (weekMode) weekTitle(anchorDate, weekStart) else anchorDate.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ToolbarButton(Icons.Rounded.FilterList, "Filters", badge = filter.activeCount) { showFilters = true }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.screen), verticalAlignment = Alignment.CenterVertically) {
            SmallChip("Month", !weekMode) { weekMode = false }
            Spacer(Modifier.width(6.dp))
            SmallChip("Week", weekMode) { weekMode = true; anchor = selectedDate }
            Spacer(Modifier.weight(1f))
            SmallChip("Today", false) { onSelectDate(DateUtils.today()); anchor = DateUtils.today() }
            IconButton(onClick = { shift(-1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous") }
            IconButton(onClick = { shift(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next") }
        }
        Spacer(Modifier.height(4.dp))
        TfCard(modifier = Modifier.padding(horizontal = Spacing.screen).fillMaxWidth(), contentPadding = 10.dp) {
            Column(Modifier.pointerInput(weekMode) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onHorizontalDrag = { _, d -> total += d },
                    onDragEnd = { if (total > 80) shift(-1) else if (total < -80) shift(1) },
                )
            }) {
                WeekdayHeader(weekStart)
                Spacer(Modifier.height(4.dp))
                AnimatedContent(
                    targetState = anchor to weekMode,
                    transitionSpec = {
                        val dir = direction
                        (slideInHorizontally { w -> if (dir >= 0) w / 3 else -w / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { w -> if (dir >= 0) -w / 3 else w / 3 } + fadeOut()) using SizeTransform(clip = true)
                    },
                    label = "calendar",
                ) { (a, wk) ->
                    val days = if (wk) weekDays(LocalDate.ofEpochDay(a), weekStart) else monthDays(YearMonth.from(LocalDate.ofEpochDay(a)), weekStart)
                    val month = YearMonth.from(LocalDate.ofEpochDay(a))
                    Column {
                        days.chunked(7).forEach { week ->
                            Row(Modifier.fillMaxWidth()) {
                                week.forEach { day ->
                                    DayCell(
                                        day = day,
                                        inMonth = wk || YearMonth.from(day) == month,
                                        selected = day == selected,
                                        tasks = byDay[day.toEpochDay()].orEmpty(),
                                        tall = wk,
                                        modifier = Modifier.weight(1f),
                                    ) { onSelectDate(day.toEpochDay()) }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        val dayTasks = byDay[selectedDate].orEmpty()
        Row(Modifier.padding(horizontal = Spacing.screen), verticalAlignment = Alignment.Bottom) {
            Text(formats.date(selectedDate), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text(
                selected.format(DateTimeFormatter.ofPattern("EEEE, MMM d")) + " · ${dayTasks.size} ${if (dayTasks.size == 1) "task" else "tasks"}",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        if (dayTasks.isEmpty()) {
            EmptyState(Icons.Rounded.EventAvailable, "Nothing scheduled", "Tap + to add a task on this day.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(dayTasks.sortedWith(compareBy<TaskItem>({ it.status.isClosed }, { it.dueTime ?: Int.MAX_VALUE })), key = { it.id }) { t ->
                    TfCard(contentPadding = 4.dp, modifier = Modifier.animateItem()) {
                        CompactTaskRow(t, onClick = { onOpenTask(t.id) }, onToggle = { viewModel.toggleComplete(t) })
                    }
                }
            }
        }
    }

    if (showFilters) {
        FilterSheet(
            initial = filter, categories = categories, savedViews = savedViews,
            onApply = { viewModel.setFilter(it) },
            onSaveView = { name, f -> viewModel.setFilter(f); viewModel.saveCurrentView(name) },
            onDeleteView = { viewModel.deleteView(it) },
            onDismiss = { showFilters = false },
        )
    }
}

private fun weekTitle(anchor: LocalDate, weekStart: DayOfWeek): String {
    val start = anchor.with(TemporalAdjusters.previousOrSame(weekStart))
    val end = start.plusDays(6)
    val f = DateTimeFormatter.ofPattern("MMM d")
    return "${start.format(f)} – ${end.format(f)}, ${end.year}"
}

private fun weekDays(anchor: LocalDate, weekStart: DayOfWeek): List<LocalDate> {
    val start = anchor.with(TemporalAdjusters.previousOrSame(weekStart))
    return (0..6).map { start.plusDays(it.toLong()) }
}

private fun monthDays(month: YearMonth, weekStart: DayOfWeek): List<LocalDate> {
    val start = month.atDay(1).with(TemporalAdjusters.previousOrSame(weekStart))
    val end = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(weekStart.minus(1)))
    val count = (end.toEpochDay() - start.toEpochDay() + 1).toInt()
    return (0 until count).map { start.plusDays(it.toLong()) }
}

@Composable
private fun WeekdayHeader(weekStart: DayOfWeek) {
    Row(Modifier.fillMaxWidth()) {
        (0..6).forEach { i ->
            val d = weekStart.plus(i.toLong())
            Text(
                d.getDisplayName(TextStyle.NARROW, Locale.getDefault()), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, inMonth: Boolean, selected: Boolean, tasks: List<TaskItem>, tall: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val isToday = day == LocalDate.now()
    val primary = MaterialTheme.colorScheme.primary
    val open = tasks.filter { !it.status.isClosed }
    val hasOverdue = open.any { DateUtils.isOverdue(it) }
    Column(
        modifier
            .padding(2.dp)
            .then(if (tall) Modifier.height(76.dp) else Modifier.aspectRatio(1f))
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) primary else Color.Transparent)
            .then(if (isToday && !selected) Modifier.border(1.dp, primary.copy(alpha = 0.5f), RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            day.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday || selected) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                selected -> MaterialTheme.colorScheme.onPrimary
                !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                isToday -> primary
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
        Spacer(Modifier.height(4.dp))
        if (tall && tasks.isNotEmpty()) {
            Text(
                "${tasks.size}", style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            tasks.sortedByDescending { it.priority.level }.take(3).forEach { t ->
                val c = when {
                    selected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = if (t.status == TaskStatus.COMPLETED) 0.5f else 1f)
                    t.status == TaskStatus.COMPLETED -> TaskflowColors.extended.success.copy(alpha = 0.6f)
                    hasOverdue && DateUtils.isOverdue(t) -> TaskflowColors.extended.danger
                    else -> t.category?.color?.let { Color(it.toInt()) } ?: primary
                }
                Box(Modifier.size(5.dp).clip(CircleShape).background(c))
            }
        }
    }
}
