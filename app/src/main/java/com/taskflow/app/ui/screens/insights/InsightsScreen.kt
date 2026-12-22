package com.taskflow.app.ui.screens.insights

import androidx.compose.material.icons.rounded.DateRange
import com.taskflow.app.ui.components.SelectRow
import com.taskflow.app.ui.components.Choice
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.HabitLogic
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.screens.tasks.SimpleToggle
import com.taskflow.app.ui.state.MainViewModel
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val RANGES = listOf(7, 30, 90)

/** Simple statistics for tasks and habits. Shows only the modules that are turned on. */
@Composable
fun InsightsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val prefs = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    var rangeIdx by rememberSaveable { mutableIntStateOf(0) }
    val days = RANGES[rangeIdx]
    val today = DateUtils.today()
    val active = habits.filter { !it.archived }
    val habitStats = remember(habits, days, today) { active.associateWith { HabitLogic.stats(it, today, days) } }
    val consistency = if (habitStats.isEmpty()) 0f else habitStats.values.map { it.rate }.average().toFloat()

    val from = today - days + 1
    val zone = java.time.ZoneId.systemDefault()
    fun dayOf(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()
    val completed = tasks.filter { it.status == TaskStatus.COMPLETED && it.completedAt != null && dayOf(it.completedAt) >= from }
    val withDue = completed.filter { it.dueDate != null }
    val onTime = withDue.count { it.completedAt!! <= DateUtils.dueInstant(it.dueDate!!, it.dueTime) }
    val overdueNow = tasks.count { !it.archived && !it.completed && DateUtils.isOverdue(it) }
    val pending = tasks.count { !it.archived && !it.completed }
    val chartDays = minOf(days, 14)
    val perDay = (today - chartDays + 1..today).map { d -> completed.count { dayOf(it.completedAt!!) == d } }

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.statusBarsPadding().fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Insights", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp, lineHeight = 34.sp))
            }
        }
        item {
            Box(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface)) {
                SelectRow(Icons.Rounded.DateRange, "Period", RANGES.mapIndexed { i, d -> Choice(i, "Last $d days") }, rangeIdx, { rangeIdx = it })
            }
        }

        if (prefs.habitsEnabled && active.isNotEmpty()) {
            item { ConsistencyCard(consistency, habitStats.values.sumOf { it.done }, habitStats.values.sumOf { it.expected }, days) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("🔥", "${habitStats.values.maxOfOrNull { it.currentStreak } ?: 0}", "Current streak", Modifier.weight(1f))
                    Tile("🏆", "${habitStats.values.maxOfOrNull { it.bestStreak } ?: 0}", "Best streak", Modifier.weight(1f))
                }
            }
            item {
                Card("Habit check-ins, last $chartDays days") {
                    Bars(HabitLogic.dailyRates(active, today, chartDays), today, MaterialTheme.colorScheme.primary, percent = true)
                }
            }
            item {
                Card("By habit") {
                    habitStats.entries.sortedByDescending { it.value.rate }.forEach { (h, s) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(h.icon, fontSize = 18.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(h.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${(s.rate * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(5.dp))
                                Progress(s.rate, h.color.asColor())
                                Text(
                                    "${s.done} of ${s.expected} · streak ${s.currentStreak} · best ${s.bestStreak}",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (prefs.tasksEnabled) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("✅", "${completed.size}", "Tasks done", Modifier.weight(1f))
                    Tile("⏱️", if (withDue.isEmpty()) "–" else "${onTime * 100 / withDue.size}%", "On time", Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("📋", "$pending", "Open tasks", Modifier.weight(1f))
                    Tile("⚠️", "$overdueNow", "Overdue now", Modifier.weight(1f))
                }
            }
            item {
                Card("Tasks completed, last $chartDays days") {
                    val max = (perDay.maxOrNull() ?: 0).coerceAtLeast(1)
                    Bars(perDay.map { it.toFloat() / max }, today, Color(0xFF2E9E6B), labels = perDay.map { it.toString() })
                }
            }
        }
    }
}

@Composable
private fun ConsistencyCard(rate: Float, done: Int, expected: Int, days: Int) {
    val anim by animateFloatAsState(rate, label = "consistency")
    val word = when { rate >= 0.85f -> "Excellent"; rate >= 0.65f -> "Steady"; rate >= 0.4f -> "Building"; else -> "Getting started" }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, Color(0xFF2E3A9E)))).padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 11.dp.toPx()
                    drawArc(Color.White.copy(alpha = 0.2f), -90f, 360f, false, style = Stroke(w))
                    drawArc(Color.White, -90f, 360f * anim, false, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(rate * 100).toInt()}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    Text("score", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text("CONSISTENCY", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.2.sp)
                Text(word, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                Text("$done of $expected check-ins in $days days", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Tile(emoji: String, value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
        Text(emoji, fontSize = 20.sp)
        Spacer(Modifier.height(8.dp))
        Text(value, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun Progress(value: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
    }
}

@Composable
private fun Bars(values: List<Float>, today: Long, color: Color, percent: Boolean = false, labels: List<String>? = null) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val n = values.size.coerceAtLeast(1)
        val gap = 6.dp.toPx()
        val bw = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val x = i * (bw + gap)
            drawRoundRect(track, Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 3))
            val h = size.height * v.coerceIn(0f, 1f)
            if (h > 0f) drawRoundRect(color, Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 3))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        values.indices.forEach { i ->
            val d = LocalDate.ofEpochDay(today - values.size + 1 + i)
            val text = if (values.size <= 7) d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2) else if (i % 2 == 0) "${d.dayOfMonth}" else ""
            Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    if (percent) {
        val avg = if (values.isEmpty()) 0 else (values.average() * 100).toInt()
        Text("Average $avg% a day", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    } else if (labels != null) {
        Text("${labels.sumOf { it.toInt() }} completed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}
