package com.taskflow.app.ui.screens.habits

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Habit
import com.taskflow.app.domain.HabitLogic
import com.taskflow.app.domain.HabitSchedule
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.MenuRow
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.state.MainViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HabitsScreen(
    viewModel: MainViewModel, onOpenMenu: () -> Unit, onOpenInsights: () -> Unit, onEdit: (Habit?) -> Unit, bottomPadding: Dp,
) {
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val today = DateUtils.today()
    var deleting by remember { mutableStateOf<Habit?>(null) }
    var showPaused by rememberSaveable { mutableStateOf(false) }
    val active = habits.filter { !it.archived }
    val paused = habits.filter { it.archived }
    val todayList = active.filter { HabitLogic.isOpenToday(it, today) || it.doneOn(today) }
        .sortedWith(compareBy({ it.doneOn(today) }, { it.reminderMinutes ?: Int.MAX_VALUE }))
    val others = active - todayList.toSet()
    val done = todayList.count { it.doneOn(today) }

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 104.dp),
    ) {
        item(key = "header") {
            Row(Modifier.statusBarsPadding().fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenMenu) { Icon(Icons.Rounded.Menu, "Menu") }
                Column(Modifier.weight(1f).padding(start = 2.dp)) {
                    Text("Habits", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp, lineHeight = 34.sp))
                }
                IconButton(onClick = onOpenInsights) { Icon(Icons.AutoMirrored.Rounded.ShowChart, "Insights") }
            }
        }
        if (active.isEmpty() && paused.isEmpty()) {
            item(key = "empty") {
                EmptyState(Icons.Rounded.SelfImprovement, "Build a routine", "Add habits you want to keep, like drinking water or reading. Tick them off each day and watch your streaks grow.") {
                    FilledTonalButton(onClick = { onEdit(null) }) { Text("Add your first habit") }
                }
            }
            return@LazyColumn
        }
        item(key = "hero") { HeroCard(done, todayList.size, active, today, today) }
        if (todayList.isNotEmpty()) {
            item(key = "h-today") { SectionLabel("Today", todayList.size) }
            items(todayList, key = { "t-${it.id}" }) { h -> HabitCard(h, today, viewModel, onEdit, onDelete = { deleting = h }) }
        }
        if (others.isNotEmpty()) {
            item(key = "h-rest") { SectionLabel("Not due today", others.size) }
            items(others, key = { "n-${it.id}" }) { h -> HabitCard(h, today, viewModel, onEdit, onDelete = { deleting = h }, muted = true) }
        }
        if (paused.isNotEmpty()) {
            item(key = "h-paused") {
                Text(
                    if (showPaused) "Hide paused (${paused.size})" else "Show paused (${paused.size})",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 14.dp).clip(RoundedCornerShape(10.dp)).clickable { showPaused = !showPaused }.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            if (showPaused) items(paused, key = { "p-${it.id}" }) { h -> HabitCard(h, today, viewModel, onEdit, onDelete = { deleting = h }, muted = true) }
        }
    }

    deleting?.let { h ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${h.name}\"?") },
            text = { Text("Its check-ins and streak history are deleted too. Pause it instead to keep the history.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteHabit(h.id); deleting = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionLabel(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        Text(count.toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HeroCard(done: Int, total: Int, active: List<Habit>, today: Long, day: Long) {
    val pct = if (total == 0) 0f else done.toFloat() / total
    val anim by animateFloatAsState(pct, label = "ring")
    val bestStreak = active.maxOfOrNull { HabitLogic.stats(it, today, 30).currentStreak } ?: 0
    val primary = MaterialTheme.colorScheme.primary
    val dayLabel = if (day == today) "TODAY" else LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE, d MMM")).uppercase()
    Box(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(primary, Color(0xFF2E3A9E))))
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dayLabel, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f), letterSpacing = 1.2.sp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$done", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.SemiBold, lineHeight = 46.sp)
                    Text(" / $total", color = Color.White.copy(alpha = 0.7f), fontSize = 22.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                Text(
                    when { total == 0 -> "Nothing scheduled"; done >= total -> "All done. Nice work!"; else -> "${total - done} still to go" },
                    color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🔥 ${bestStreak}d best current streak", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 10.dp.toPx()
                    drawArc(Color.White.copy(alpha = 0.2f), -90f, 360f, false, style = Stroke(w))
                    drawArc(Color.White, -90f, 360f * anim, false, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(pct * 100).toInt()}%", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("done", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun WeekStrip(active: List<Habit>, today: Long, selected: Long, onSelect: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (today - 6..today).forEach { d ->
            val date = LocalDate.ofEpochDay(d)
            val on = d == selected
            val due = active.filter { HabitLogic.isDue(it, d) && it.schedule !is HabitSchedule.TimesPerWeek }
            val rate = if (due.isEmpty()) 0f else due.count { it.doneOn(d) }.toFloat() / due.size
            val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface, label = "day")
            val fg = if (on) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(bg).clickable { onSelect(d) }.padding(vertical = 10.dp)
                    .semantics { contentDescription = "Day ${date.dayOfMonth}" + if (on) ", selected" else "" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.7f))
                Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleMedium, color = fg, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                val dot = when { due.isEmpty() -> Color.Transparent; rate >= 1f -> Color(0xFF2E9E6B); rate > 0f -> Color(0xFFE0954F); d == today -> Color.Transparent; else -> fg.copy(alpha = 0.2f) }
                Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HabitCard(h: Habit, day: Long, viewModel: MainViewModel, onEdit: (Habit?) -> Unit, onDelete: () -> Unit, muted: Boolean = false) {
    val color = h.color.asColor()
    val count = h.countOn(day)
    val done = h.doneOn(day)
    val today = DateUtils.today()
    val streak = remember(h.log, today) { HabitLogic.stats(h, today, 400).currentStreak }
    var menu by remember { mutableStateOf(false) }
    val formats = LocalFormats.current
    Box(Modifier.padding(bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface)
                .combinedClickable(onClick = { onEdit(h) }, onLongClick = { menu = true })
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
                .alpha(if (muted) 0.6f else 1f)
                .semantics(mergeDescendants = false) { contentDescription = "Habit ${h.name}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text(h.icon, fontSize = 22.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(h.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = buildList {
                    add(h.schedule.label())
                    if (h.schedule is HabitSchedule.TimesPerWeek) add("${HabitLogic.doneInWeek(h, day)}/${(h.schedule as HabitSchedule.TimesPerWeek).times} this week")
                    h.reminderMinutes?.let { add(formats.time(it)) }
                    if (h.target > 1) add("$count/${h.target}")
                }.joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    (today - 6..today).forEach { d ->
                        val on = h.doneOn(d)
                        val partial = !on && h.countOn(d) > 0
                        val due = HabitLogic.isDue(h, d)
                        Box(
                            Modifier.size(16.dp).clip(CircleShape)
                                .background(
                                    when {
                                        on -> color
                                        partial -> color.copy(alpha = 0.35f)
                                        due -> MaterialTheme.colorScheme.surfaceContainerHighest
                                        else -> Color.Transparent
                                    }
                                )
                                .then(if (d == today && !on) Modifier.border(1.5.dp, color, CircleShape) else Modifier)
                                .clickable(enabled = !h.archived) { viewModel.setHabitCount(h.id, d, if (on) 0 else h.target) }
                                .semantics { contentDescription = "${h.name} on ${LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())}" + if (on) ", done" else "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                fontSize = 8.sp, color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (streak > 0) {
                Row(
                    Modifier.padding(end = 10.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFF1E6)).padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text("🔥 $streak", style = MaterialTheme.typography.labelMedium, color = Color(0xFFB4561E)) }
            }
            CheckButton(h, count, done, color, enabled = !h.archived) { viewModel.tapHabit(h.id, day) }
        }
        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(14.dp)) {
            MenuRow("Edit", leading = Icons.Rounded.Edit) { menu = false; onEdit(h) }
            if (h.target > 1 && count > 0) MenuRow("Undo one check-in", leading = Icons.Rounded.Check) { menu = false; viewModel.setHabitCount(h.id, day, count - 1) }
            MenuRow(if (h.archived) "Resume" else "Pause", leading = if (h.archived) Icons.Rounded.PlayArrow else Icons.Rounded.Pause) { menu = false; viewModel.archiveHabit(h.id, !h.archived) }
            MenuRow("Delete", leading = Icons.Rounded.Delete, color = MaterialTheme.colorScheme.error) { menu = false; onDelete() }
        }
    }
}

@Composable
private fun CheckButton(h: Habit, count: Int, done: Boolean, color: Color, enabled: Boolean, onTap: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val progress by animateFloatAsState(if (h.target <= 1) (if (done) 1f else 0f) else count.toFloat() / h.target, label = "progress")
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.size(42.dp).clip(CircleShape).then(if (done) Modifier.background(color) else Modifier)
            .clickable(enabled = enabled) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onTap() }
            .semantics { contentDescription = if (done) "Done ${h.name}, tap to undo" else "Check in ${h.name}" },
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(24.dp))
        } else {
            Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                val w = 3.dp.toPx()
                drawArc(track, -90f, 360f, false, style = Stroke(w))
                if (progress > 0f) drawArc(color, -90f, 360f * progress, false, style = Stroke(w, cap = StrokeCap.Round))
            }
            if (h.target > 1) Text("+1", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}
