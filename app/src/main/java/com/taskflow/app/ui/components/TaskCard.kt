package com.taskflow.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.ui.theme.TaskflowColors

@Composable
fun DueLabel(task: TaskItem, modifier: Modifier = Modifier) {
    val formats = LocalFormats.current
    val text = formats.due(task.dueDate, task.dueTime) ?: return
    val overdue = DateUtils.isOverdue(task)
    val today = task.dueDate == DateUtils.today() && !task.status.isClosed
    val color = when {
        overdue -> TaskflowColors.extended.danger
        today -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Schedule, null, tint = color, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(3.dp))
        Text(
            if (overdue) "Overdue · $text" else text,
            style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1,
            fontWeight = if (overdue || today) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
fun TaskMetaRow(task: TaskItem, modifier: Modifier = Modifier, showCategory: Boolean = true) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showCategory) task.category?.let { CategoryLabel(it) }
        DueLabel(task)
        if (task.hasSubtasks) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TaskAlt, null, tint = muted, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(3.dp))
                Text("${task.subtaskDone}/${task.subtaskTotal}", style = MaterialTheme.typography.labelMedium, color = muted)
            }
        }
        if (task.reminderCount > 0) Icon(Icons.Rounded.NotificationsNone, "Has reminders", tint = muted, modifier = Modifier.size(14.dp))
        if (task.attachmentCount > 0) Icon(Icons.Rounded.AttachFile, "Has attachments", tint = muted, modifier = Modifier.size(14.dp))
    }
}

/**
 * Primary task row. Tap opens details, the circle completes in one tap,
 * and the chevron expands notes and subtasks inline.
 */
@Composable
fun TaskCard(
    task: TaskItem,
    onClick: () -> Unit,
    onToggleComplete: () -> Unit,
    modifier: Modifier = Modifier,
    subtasks: List<TaskItem> = emptyList(),
    expanded: Boolean = false,
    onExpandToggle: (() -> Unit)? = null,
    onToggleSubtask: (TaskItem) -> Unit = {},
    onSubtaskClick: (TaskItem) -> Unit = {},
    showStatus: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    val done = task.status == TaskStatus.COMPLETED
    val cancelled = task.status == TaskStatus.CANCELLED
    val priorityColor = TaskflowColors.priority(task.priority)
    TfCard(modifier = modifier.fillMaxWidth().animateContentSize(), onClick = onClick, onLongClick = onLongClick, contentPadding = 0.dp) {
        Column(Modifier.padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                CompletionCheck(checked = done, onToggle = onToggleComplete, color = if (done) TaskflowColors.extended.success else priorityColor, size = 22.dp)
                Column(Modifier.weight(1f).padding(top = 7.dp)) {
                    if (task.parentTitle != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SubdirectoryArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(12.dp))
                            Text(task.parentTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            task.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (done || cancelled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (done || cancelled) TextDecoration.LineThrough else null,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        PriorityFlag(task.priority)
                    }
                    Spacer(Modifier.height(6.dp))
                    TaskMetaRow(task)
                    if (showStatus && task.status != TaskStatus.NOT_STARTED && !done) {
                        Spacer(Modifier.height(8.dp))
                        StatusPill(task.status)
                    }
                    if (task.hasSubtasks) {
                        Spacer(Modifier.height(10.dp))
                        ThinProgress(task.progress, color = if (task.progress >= 1f) TaskflowColors.extended.success else MaterialTheme.colorScheme.primary, height = 3.dp)
                    }
                }
                if (onExpandToggle != null && (task.hasSubtasks || task.description.isNotBlank())) {
                    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chev")
                    IconButton(onClick = onExpandToggle, modifier = Modifier.padding(top = 2.dp).size(36.dp)) {
                        Icon(Icons.Rounded.ExpandMore, if (expanded) "Collapse" else "Expand", modifier = Modifier.rotate(rotation), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else Spacer(Modifier.width(8.dp))
            }
            AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(start = 44.dp, end = 8.dp, top = 8.dp)) {
                    if (task.description.isNotBlank()) {
                        Text(task.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                    }
                    subtasks.forEach { s -> SubtaskRow(s, onToggle = { onToggleSubtask(s) }, onClick = { onSubtaskClick(s) }) }
                }
            }
        }
    }
}

@Composable
fun SubtaskRow(task: TaskItem, onToggle: () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val done = task.status == TaskStatus.COMPLETED
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompletionCheck(done, onToggle, color = if (done) TaskflowColors.extended.success else MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp)
        Column(Modifier.weight(1f)) {
            Text(
                task.title, style = MaterialTheme.typography.bodyMedium,
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (task.dueDate != null || task.hasSubtasks) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DueLabel(task)
                    if (task.hasSubtasks) Text("${task.subtaskDone}/${task.subtaskTotal} subtasks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        trailing()
    }
}

@Composable
fun CompactTaskRow(task: TaskItem, onClick: () -> Unit, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val done = task.status == TaskStatus.COMPLETED
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(end = 12.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompletionCheck(done, onToggle, color = if (done) TaskflowColors.extended.success else TaskflowColors.priority(task.priority), size = 20.dp)
        Column(Modifier.weight(1f)) {
            Text(
                task.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                textDecoration = if (done) TextDecoration.LineThrough else null,
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            TaskMetaRow(task)
        }
        task.category?.let {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(it.color.asColor()))
        }
    }
}
