package com.taskflow.app.ui.screens.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.SortOption
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskQuery
import com.taskflow.app.ui.components.CompactTaskRow
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.theme.Spacing
import com.taskflow.app.ui.theme.TaskflowColors
import java.time.format.DateTimeFormatter

private data class TimelineGroup(val key: String, val title: String, val subtitle: String?, val tone: Int, val tasks: List<TaskItem>)

/** Chronological view: overdue first, then each upcoming day, then undated tasks. */
@Composable
fun TimelineView(tasks: List<TaskItem>, onOpenTask: (Long) -> Unit, onToggle: (TaskItem) -> Unit) {
    val groups = remember(tasks) {
        val today = DateUtils.today()
        val chrono = TaskQuery.comparator(SortOption())
        val overdue = tasks.filter { DateUtils.isOverdue(it) }.sortedWith(chrono)
        // Finished tasks from previous days are history, not timeline.
        val dated = tasks.filter { it.dueDate != null && !DateUtils.isOverdue(it) && !(it.status.isClosed && it.dueDate < today) }.sortedWith(chrono)
        val undated = tasks.filter { it.dueDate == null }
        buildList {
            if (overdue.isNotEmpty()) add(TimelineGroup("overdue", "Overdue", "${overdue.size} need attention", 2, overdue))
            dated.groupBy { it.dueDate!! }.toSortedMap().forEach { (day, list) ->
                val date = DateUtils.dateOf(day)
                val title = when (day - today) { 0L -> "Today"; 1L -> "Tomorrow"; -1L -> "Yesterday"; else -> date.format(DateTimeFormatter.ofPattern("EEEE")) }
                add(TimelineGroup("d$day", title, date.format(DateTimeFormatter.ofPattern("MMM d, yyyy")), if (day == today) 1 else 0, list))
            }
            if (undated.isNotEmpty()) add(TimelineGroup("none", "No date", null, 0, undated))
        }
    }
    val line = MaterialTheme.colorScheme.outlineVariant
    LazyColumn(contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 96.dp)) {
        items(groups, key = { it.key }) { g ->
            val dot = when (g.tone) { 2 -> TaskflowColors.extended.danger; 1 -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.outline }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(22.dp).fillMaxHeight()) {
                    Box(Modifier.width(1.5.dp).fillMaxHeight().align(Alignment.TopCenter).background(line))
                    Box(Modifier.padding(top = 6.dp).size(12.dp).align(Alignment.TopCenter).clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(2.dp).clip(CircleShape).background(dot))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).padding(bottom = 18.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(g.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (g.tone == 2) dot else Color.Unspecified)
                        if (g.subtitle != null) {
                            Spacer(Modifier.width(8.dp))
                            Text(g.subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TfCard(contentPadding = 4.dp) {
                        Column {
                            g.tasks.forEach { t ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) { CompactTaskRow(t, onClick = { onOpenTask(t.id) }, onToggle = { onToggle(t) }) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
