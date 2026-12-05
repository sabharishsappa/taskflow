package com.taskflow.app.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.CompletionFilter
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TimingFilter
import com.taskflow.app.ui.components.CategoryDistribution
import com.taskflow.app.ui.components.CompactTaskRow
import com.taskflow.app.ui.components.CompletionCheck
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.ProgressRing
import com.taskflow.app.ui.components.SectionHeader
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.components.ThinProgress
import com.taskflow.app.ui.components.WeeklyBarChart
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.state.DashboardState
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.Spacing
import com.taskflow.app.ui.theme.TaskflowColors
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private enum class FocusTab(val label: String) {
    TODAY("Today"), UPCOMING("Upcoming"), OVERDUE("Overdue"), IN_PROGRESS("In progress"), HIGH("High priority"), COMPLETED("Completed")
}

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenTask: (Long) -> Unit,
    onOpenTasks: (TaskFilter?) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.dashboard.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(FocusTab.TODAY) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Header(state) }
        item {
            SummaryGrid(state, onOpenTasks)
        }
        item {
            TfCard(contentPadding = 0.dp) {
                Column(Modifier.padding(vertical = 14.dp)) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FocusTab.entries.forEach { t ->
                            val count = focusList(state, t).size
                            TabChip("${t.label}${if (count > 0) "  $count" else ""}", t == tab) { tab = t }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "focus") { current ->
                        val list = focusList(state, current)
                        Column(Modifier.padding(horizontal = 6.dp)) {
                            if (list.isEmpty()) {
                                Text(
                                    emptyText(current), style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
                                )
                            } else if (current == FocusTab.TODAY) {
                                TodayTimeline(list.take(8), onOpenTask) { viewModel.toggleComplete(it) }
                            } else {
                                list.take(5).forEach { t -> CompactTaskRow(t, onClick = { onOpenTask(t.id) }, onToggle = { viewModel.toggleComplete(t) }) }
                            }
                            if (list.isNotEmpty()) {
                                Text(
                                    "View all in Tasks", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 12.dp, top = 6.dp).clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenTasks(presetFor(current)) }.padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (state.upcoming.isNotEmpty()) {
            item {
                Column {
                    SectionHeader("Upcoming deadlines", count = state.upcoming.size, action = "Calendar", onAction = onOpenCalendar)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.upcoming.take(10), key = { it.id }) { t -> DeadlineCard(t) { onOpenTask(t.id) } }
                    }
                }
            }
        }
        item {
            TfCard {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("This week", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${state.weekly.sumOf { it.second }} tasks completed in the last 7 days",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    WeeklyBarChart(state.weekly)
                }
            }
        }
        if (state.distribution.isNotEmpty()) {
            item {
                TfCard {
                    Column {
                        Text("Active by category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(14.dp))
                        CategoryDistribution(state.distribution)
                    }
                }
            }
        }
        if (state.loaded && state.total == 0) {
            item {
                EmptyState(Icons.Rounded.Layers, "A clean slate", "Tap the + button to create your first task.")
            }
        }
    }
}

private fun focusList(s: DashboardState, t: FocusTab): List<TaskItem> = when (t) {
    FocusTab.TODAY -> s.today
    FocusTab.UPCOMING -> s.upcoming
    FocusTab.OVERDUE -> s.overdue
    FocusTab.IN_PROGRESS -> s.inProgress
    FocusTab.HIGH -> s.highPriority
    FocusTab.COMPLETED -> s.recentlyCompleted
}

private fun emptyText(t: FocusTab) = when (t) {
    FocusTab.TODAY -> "Nothing due today. Enjoy the breathing room."
    FocusTab.UPCOMING -> "No deadlines in the next 7 days."
    FocusTab.OVERDUE -> "You're all caught up. Nothing is overdue."
    FocusTab.IN_PROGRESS -> "No tasks in progress."
    FocusTab.HIGH -> "No high-priority tasks waiting."
    FocusTab.COMPLETED -> "Completed tasks will appear here."
}

private fun presetFor(t: FocusTab): TaskFilter = when (t) {
    FocusTab.TODAY -> TaskFilter(timing = TimingFilter.TODAY)
    FocusTab.UPCOMING -> TaskFilter(timing = TimingFilter.UPCOMING)
    FocusTab.OVERDUE -> TaskFilter(timing = TimingFilter.OVERDUE)
    FocusTab.IN_PROGRESS -> TaskFilter(statuses = setOf(TaskStatus.IN_PROGRESS))
    FocusTab.HIGH -> TaskFilter(priorities = setOf(Priority.HIGH, Priority.URGENT), completion = CompletionFilter.PENDING)
    FocusTab.COMPLETED -> TaskFilter(completion = CompletionFilter.COMPLETED)
}

@Composable
private fun Header(state: DashboardState) {
    val hour = LocalTime.now().hour
    val greeting = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Good night" }
    val todayDone = state.today.count { it.status == TaskStatus.COMPLETED }
    val todayTotal = state.today.size
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d")).uppercase(),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(greeting, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                when {
                    todayTotal == 0 -> "No tasks scheduled for today"
                    todayDone == todayTotal -> "All $todayTotal of today's tasks are done"
                    else -> "$todayDone of $todayTotal tasks done today"
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ProgressRing(if (todayTotal == 0) 0f else todayDone.toFloat() / todayTotal, size = 52.dp, stroke = 5.dp) {
            Icon(Icons.Rounded.WbSunny, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SummaryGrid(state: DashboardState, onOpenTasks: (TaskFilter?) -> Unit) {
    val ext = TaskflowColors.extended
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Completion overview
        TfCard(onClick = { onOpenTasks(TaskFilter()) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(state.completionRate, size = 64.dp, stroke = 7.dp, color = ext.success) {
                    Text("${(state.completionRate * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Overall completion", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${state.completedTotal} of ${state.total} tasks completed",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    ThinProgress(state.completionRate, color = ext.success)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Active", state.active, Icons.Rounded.Layers, MaterialTheme.colorScheme.primary, Modifier.weight(1f)) {
                onOpenTasks(TaskFilter(completion = CompletionFilter.PENDING))
            }
            StatCard("Done today", state.completedToday, Icons.Rounded.CheckCircleOutline, ext.success, Modifier.weight(1f)) {
                onOpenTasks(TaskFilter(completion = CompletionFilter.COMPLETED))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Pending", state.pending, Icons.Rounded.HourglassEmpty, ext.warning, Modifier.weight(1f)) {
                onOpenTasks(TaskFilter(statuses = setOf(TaskStatus.NOT_STARTED, TaskStatus.ON_HOLD)))
            }
            StatCard("Overdue", state.overdueCount, Icons.Rounded.ErrorOutline, ext.danger, Modifier.weight(1f)) {
                onOpenTasks(TaskFilter(timing = TimingFilter.OVERDUE))
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: Int, icon: ImageVector, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    TfCard(modifier = modifier, onClick = onClick, contentPadding = 14.dp) {
        Column {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(value.toString(), style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TabChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text, style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TodayTimeline(tasks: List<TaskItem>, onOpen: (Long) -> Unit, onToggle: (TaskItem) -> Unit) {
    val formats = LocalFormats.current
    val line = MaterialTheme.colorScheme.outlineVariant
    Column {
        tasks.forEachIndexed { i, t ->
            val done = t.status == TaskStatus.COMPLETED
            val overdue = DateUtils.isOverdue(t)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(t.id) }.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t.dueTime?.let { formats.time(it) } ?: "All day",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (overdue) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(64.dp).padding(start = 10.dp), maxLines = 1,
                )
                Box(Modifier.width(18.dp).height(52.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(1.5.dp).fillMaxSize().padding(vertical = 0.dp).background(if (tasks.size > 1) line else Color.Transparent))
                    Box(
                        Modifier.size(10.dp).clip(CircleShape)
                            .background(if (done) TaskflowColors.extended.success else t.category?.color?.asColor() ?: MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        t.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    )
                    val sub = listOfNotNull(t.category?.name, if (t.hasSubtasks) "${t.subtaskDone}/${t.subtaskTotal} subtasks" else null).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                CompletionCheck(done, { onToggle(t) }, color = if (done) TaskflowColors.extended.success else TaskflowColors.priority(t.priority), size = 20.dp)
            }
        }
    }
}

@Composable
private fun DeadlineCard(task: TaskItem, onClick: () -> Unit) {
    val formats = LocalFormats.current
    val days = (task.dueDate ?: 0) - DateUtils.today()
    val accent = task.category?.color?.asColor() ?: MaterialTheme.colorScheme.primary
    TfCard(modifier = Modifier.width(184.dp), onClick = onClick, contentPadding = 14.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.width(6.dp))
                Text(task.category?.name ?: "No category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Text(
                    if (days == 1L) "1 day" else "$days days", style = MaterialTheme.typography.labelSmall,
                    color = if (days <= 1) TaskflowColors.extended.warning else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(40.dp))
            Spacer(Modifier.height(8.dp))
            Text(formats.due(task.dueDate, task.dueTime) ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (task.hasSubtasks) {
                Spacer(Modifier.height(8.dp))
                ThinProgress(task.progress, height = 3.dp)
            }
        }
    }
}
