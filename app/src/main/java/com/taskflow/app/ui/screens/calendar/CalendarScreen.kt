package com.taskflow.app.ui.screens.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.TaskGroup
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskLogic
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.TaskView
import com.taskflow.app.ui.components.DeleteTaskDialog
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.components.rememberCompletionController
import com.taskflow.app.ui.components.taskGroups
import com.taskflow.app.ui.screens.tasks.TaskActionsSheet
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(
    viewModel: MainViewModel, selected: Long, onSelect: (Long) -> Unit, onOpenTask: (Long) -> Unit, bottomPadding: Dp,
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val weekStart = viewModel.settings.collectAsStateWithLifecycle().value?.weekStart ?: DayOfWeek.MONDAY
    var month by rememberSaveable { mutableStateOf(YearMonth.from(LocalDate.ofEpochDay(selected)).toString()) }
    val ym = YearMonth.parse(month)
    val controller = rememberCompletionController()
    var actionsFor by remember { mutableStateOf<TaskItem?>(null) }
    var deleting by remember { mutableStateOf<TaskItem?>(null) }
    val today = DateUtils.today()

    val byDay = remember(tasks) { tasks.filter { !it.archived && it.dueDate != null }.groupBy { it.dueDate!! } }
    val showDone = viewModel.settings.collectAsStateWithLifecycle().value?.showCompleted ?: false
    val dayTasks = (byDay[selected] ?: emptyList()).filter { showDone || !it.completed }.sortedWith(TaskLogic.comparator(SortField.DUE, TaskView.ALL))
    val groups = if (dayTasks.isEmpty()) emptyList() else listOf(TaskGroup("day$selected", "", false, null, dayTasks))

    fun go(delta: Long) { month = ym.plusMonths(delta).toString() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Calendar", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, lineHeight = 36.sp))
                Text(ym.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected != today || ym != YearMonth.now()) {
                Text(
                    "Today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelect(today); month = YearMonth.now().toString() }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            IconButton(onClick = { go(-1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous month") }
            IconButton(onClick = { go(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next month") }
        }

        // Month grid inside an inset card.
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .pointerInput(month) {
                    var total = 0f
                    detectHorizontalDragGestures(onDragEnd = { if (total > 80) go(-1) else if (total < -80) go(1); total = 0f }) { _, d -> total += d }
                },
        ) {
            val order = DayOfWeek.entries.let { all -> all.drop(weekStart.ordinal) + all.take(weekStart.ordinal) }
            Row(Modifier.fillMaxWidth()) {
                order.forEach { d ->
                    Text(
                        d.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            AnimatedContent(ym, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) }, label = "month") { m ->
                val first = m.atDay(1)
                val lead = (first.dayOfWeek.value - weekStart.value + 7) % 7
                val start = first.minusDays(lead.toLong())
                val weeks = ((lead + m.lengthOfMonth() + 6) / 7)
                Column {
                    repeat(weeks) { w ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(7) { i ->
                                val date = start.plusDays((w * 7 + i).toLong())
                                val epoch = date.toEpochDay()
                                DayCell(
                                    date = date, inMonth = date.month == m.month, isToday = epoch == today, isSelected = epoch == selected,
                                    tasks = byDay[epoch] ?: emptyList(), onClick = { onSelect(epoch); if (date.month != m.month) month = YearMonth.from(date).toString() },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        val sel = LocalDate.ofEpochDay(selected)
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (selected - today) { 0L -> "Today"; 1L -> "Tomorrow"; -1L -> "Yesterday"; else -> sel.format(DateTimeFormatter.ofPattern("EEEE")) },
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(6.dp))
            Text(sel.format(DateTimeFormatter.ofPattern("d MMMM")), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("${dayTasks.count { !it.completed }} pending", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 96.dp)) {
            if (groups.isEmpty()) item(key = "empty") {
                EmptyState(Icons.Rounded.EventAvailable, "Nothing on this day", "Tap + to add a task for ${sel.format(DateTimeFormatter.ofPattern("MMM d"))}.")
            }
            taskGroups(
                groups, controller, showCategories = { true },
                onComplete = { viewModel.complete(it) }, onOpen = { onOpenTask(it.id) },
                onDelete = { if (it.repeats && !it.completed) deleting = it else viewModel.delete(it) },
                onLongPress = { actionsFor = it }, sticky = false,
                onToggleSubtask = { st, d -> viewModel.toggleSubtask(st.id, d) },
            )
        }
    }
    actionsFor?.let { t ->
        TaskActionsSheet(t, viewModel, onDismiss = { actionsFor = null }, onOpen = { onOpenTask(t.id) },
            onDelete = { if (t.repeats && !t.completed) deleting = t else viewModel.delete(t) })
    }
    deleting?.let { t -> DeleteTaskDialog(t, onDismiss = { deleting = null }) { s -> deleting = null; viewModel.delete(t, s) } }
}

@Composable
private fun DayCell(date: LocalDate, inMonth: Boolean, isToday: Boolean, isSelected: Boolean, tasks: List<TaskItem>, onClick: () -> Unit, modifier: Modifier) {
    val pending = tasks.filter { !it.completed }
    val overdue = pending.isNotEmpty() && date.toEpochDay() < DateUtils.today()
    val primary = MaterialTheme.colorScheme.primary
    val dots = (pending.ifEmpty { tasks }).map { t -> t.categories.firstOrNull()?.color?.asColor() ?: MaterialTheme.colorScheme.onSurfaceVariant }.distinct().take(3)
    Column(
        modifier.aspectRatio(0.92f).padding(2.dp).clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) primary else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { contentDescription = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM")) + ", ${pending.size} pending" + if (isSelected) ", selected" else "" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape)
                .then(if (isToday && !isSelected) Modifier.border(1.5.dp, primary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                date.dayOfMonth.toString(), style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    overdue -> TaskflowColors.extended.danger
                    !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            dots.forEach { c ->
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f) else c.copy(alpha = if (pending.isEmpty()) 0.35f else 1f)))
            }
        }
    }
}
