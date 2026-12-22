package com.taskflow.app.ui.screens.timeline

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Habit
import com.taskflow.app.domain.TimelineEntry
import com.taskflow.app.domain.TimelineLogic
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.components.color
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.compositeOver
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Tasks and habits for the coming days, one day at a time, in time order. Items without a time sit at the end of their day. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineScreen(
    viewModel: MainViewModel, onOpenMenu: () -> Unit, onOpenTask: (Long) -> Unit, onOpenHabit: (Habit) -> Unit, bottomPadding: Dp,
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val prefs = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val showDone = prefs.showCompleted
    val today = DateUtils.today()
    val days = remember(tasks, habits, prefs.tasksEnabled, prefs.habitsEnabled, showDone, today) {
        TimelineLogic.build(tasks, habits, today, 14, prefs.tasksEnabled, prefs.habitsEnabled, includeDone = showDone)
    }
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val todayDay = days.firstOrNull { it.day == today }
    val left = todayDay?.entries?.count { e -> e.task?.let { !it.completed } ?: e.habit?.let { !it.doneOn(today) } ?: false } ?: 0

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = bottomPadding + 104.dp),
    ) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenMenu) { Icon(Icons.Rounded.Menu, "Menu") }
                Column(Modifier.weight(1f).padding(start = 2.dp)) {
                    Text("Timeline", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp, lineHeight = 34.sp))
                    Text(
                        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")) + if (left > 0) " · $left left today" else " · all clear today",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { viewModel.setShowCompleted(!showDone) }) {
                    Icon(if (showDone) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (showDone) "Hide completed" else "Show completed")
                }
            }
        }
        item(key = "hero") {
            val all = remember(tasks, habits, prefs.tasksEnabled, prefs.habitsEnabled, today) {
                TimelineLogic.build(tasks, habits, today, 1, prefs.tasksEnabled, prefs.habitsEnabled, includeDone = true).firstOrNull { it.day == today }?.entries.orEmpty()
            }
            val total = all.size
            val doneCount = all.count { e -> e.task?.completed ?: e.habit?.doneOn(today) ?: false }
            val overdueCount = days.firstOrNull { it.day == null }?.entries?.size ?: 0
            TodayHero(doneCount, total, overdueCount)
        }
        if (days.all { it.entries.isEmpty() }) {
            item(key = "empty") { EmptyState(Icons.Rounded.WbSunny, "A clear runway", "Tasks with a date and your habits appear here in time order.") }
        }
        days.forEach { day ->
            stickyHeader(key = "d-${day.day}") { DayHeader(day.day, today, day.entries.size) }
            if (day.entries.isEmpty()) {
                item(key = "free-${day.day}") {
                    Text(
                        "Nothing planned", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 82.dp, top = 4.dp, bottom = 12.dp),
                    )
                }
            }
            day.entries.forEachIndexed { i, e ->
                item(key = "${day.day}-${e.key}") {
                    TimelineRow(
                        e, day.day ?: today, today, first = i == 0, last = i == day.entries.lastIndex,
                        modifier = Modifier.animateItem(),
                        onToggle = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            e.task?.let { viewModel.complete(it) } ?: e.habit?.let { viewModel.tapHabit(it.id, today) }
                        },
                        onOpen = { e.task?.let { onOpenTask(it.id) } ?: e.habit?.let(onOpenHabit) },
                        onSnooze = e.task?.takeIf { !it.completed }?.let { t -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.reschedule(t, maxOf(today, t.dueDate ?: today) + 1)
                        } },
                        showDay = day.day == null,
                    )
                }
            }
            item(key = "gap-${day.day}") { Spacer(Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun DayHeader(day: Long?, today: Long, count: Int) {
    val title = when (day) {
        null -> "Overdue"
        today -> "Today"
        today + 1 -> "Tomorrow"
        else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEEE"))
    }
    val sub = day?.let { LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("d MMM")) }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            color = if (day == null) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurface,
        )
        if (sub != null) {
            Spacer(Modifier.width(8.dp))
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        if (count > 0) Text("$count", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TimelineRow(
    e: TimelineEntry, day: Long, today: Long, first: Boolean, last: Boolean, showDay: Boolean, modifier: Modifier = Modifier,
    onToggle: () -> Unit, onOpen: () -> Unit, onSnooze: (() -> Unit)?,
) {
    val formats = LocalFormats.current
    val t = e.task
    val h = e.habit
    val done = t?.completed ?: h!!.doneOn(day)
    val overdue = t != null && !t.completed && DateUtils.isOverdue(t)
    val color = when {
        overdue -> TaskflowColors.extended.danger
        t != null -> t.categories.firstOrNull()?.color?.asColor() ?: MaterialTheme.colorScheme.primary
        else -> h!!.color.asColor()
    }
    val rail = MaterialTheme.colorScheme.outlineVariant
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp)) {
        // time column: the hour on top, AM/PM small below, so it stays narrow
        Column(Modifier.width(TIME_COL).padding(top = 12.dp)) {
            val label = when {
                showDay && t?.dueDate != null -> LocalDate.ofEpochDay(t.dueDate).format(DateTimeFormatter.ofPattern("d MMM"))
                e.minutes != null -> formats.time(e.minutes)
                else -> "Any"
            }
            TimeLabel(label, if (overdue) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurfaceVariant, bold = e.minutes != null)
        }
        // rail
        Box(Modifier.width(14.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(2.dp).height(18.dp).background(if (first) Color.Transparent else rail))
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (done) color.copy(alpha = 0.4f) else color))
                Box(Modifier.width(2.dp).weight(1f).background(if (last) Color.Transparent else rail))
            }
        }
        Spacer(Modifier.width(8.dp))
        // card, swipe right to complete, left to move to tomorrow
        TimelineSwipe(Modifier.weight(1f).padding(vertical = 4.dp), canComplete = (t != null || day == today), done = done, onComplete = onToggle, onSnooze = onSnooze) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onOpen).padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp).alpha(if (done) 0.55f else 1f)
                .semantics { contentDescription = (if (t != null) "Task " else "Habit ") + (t?.title ?: h!!.name) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (h != null) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Text(h.icon, fontSize = 17.sp)
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    t?.title ?: h!!.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
                val meta = buildList {
                    if (t != null) {
                        if (overdue) add("Overdue")
                        t.categories.firstOrNull()?.let { add(it.name) }
                        if (t.subtasks.isNotEmpty()) add("${t.subtaskDone}/${t.subtasks.size} subtasks")
                        if (t.repeats) add("Repeats")
                    } else if (h != null) {
                        add("Habit")
                        if (h.target > 1) add("${h.countOn(day)}/${h.target}")
                    }
                }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        meta, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        color = if (overdue) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            t?.priority?.color()?.takeIf { !t.completed }?.let {
                Box(Modifier.padding(end = 6.dp).size(8.dp).clip(CircleShape).background(it))
            }
            val canCheck = t != null || day == today
            if (canCheck) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onToggle)
                        .semantics { contentDescription = if (done) "Mark not done" else "Mark done" },
                    contentAlignment = Alignment.Center,
                ) {
                    val scale by animateFloatAsState(if (done) 1f else 0.92f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "check")
                    Box(
                        Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape)
                            .then(if (done) Modifier.background(color) else Modifier.border(2.dp, color, CircleShape)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
    }
}

private val TIME_COL = 46.dp

@Composable
private fun TimeLabel(text: String, color: Color, bold: Boolean, modifier: Modifier = Modifier) {
    val parts = text.split(' ', '\u202F', limit = 2)
    Column(modifier) {
        Text(parts[0], style = MaterialTheme.typography.labelMedium, color = color, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        if (parts.size > 1) Text(parts[1], style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp), color = color.copy(alpha = 0.8f), maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimelineSwipe(
    modifier: Modifier, canComplete: Boolean, done: Boolean, onComplete: () -> Unit, onSnooze: (() -> Unit)?, content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        positionalThreshold = { it * 0.35f },
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> onComplete()
                SwipeToDismissBoxValue.EndToStart -> onSnooze?.invoke()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
    )
    SwipeToDismissBox(
        state = state, modifier = modifier,
        enableDismissFromStartToEnd = canComplete,
        enableDismissFromEndToStart = onSnooze != null,
        backgroundContent = {
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val c = if (toEnd) TaskflowColors.extended.success else MaterialTheme.colorScheme.tertiary
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(c).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (toEnd) Arrangement.Start else Arrangement.End,
            ) {
                Icon(if (toEnd) Icons.Rounded.Check else Icons.Rounded.Snooze, null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(if (toEnd) (if (done) "Undo" else "Done") else "Tomorrow", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        },
    ) { content() }
}

/** The summary card at the top of the timeline: today's progress, in the accent colour. */
@Composable
private fun TodayHero(done: Int, total: Int, overdue: Int) {
    val p = MaterialTheme.colorScheme.primary
    val progress by androidx.compose.animation.core.animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, label = "progress")
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(p, p.copy(alpha = 0.78f).compositeOver(Color(0xFF101225)))))
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Today, $done of $total done" + if (overdue > 0) ", $overdue overdue" else "" },
    ) {
        Text("TODAY", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f), fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$done", style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold)
            Text(" / $total done", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 5.dp))
            Spacer(Modifier.weight(1f))
            if (overdue > 0) {
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("$overdue overdue", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(Color.White))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            when { total == 0 -> "Nothing planned for today"; done == total -> "All done. Enjoy the rest of your day"; else -> "${total - done} still to go" },
            style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f),
        )
    }
}
