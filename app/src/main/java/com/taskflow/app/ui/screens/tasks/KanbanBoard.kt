package com.taskflow.app.ui.screens.tasks

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.ui.components.CompletionCheck
import com.taskflow.app.ui.components.DueLabel
import com.taskflow.app.ui.components.PriorityFlag
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.components.ThinProgress
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.theme.Spacing
import com.taskflow.app.ui.theme.TaskflowColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private class DragState {
    var task by mutableStateOf<TaskItem?>(null)
    var cardBounds by mutableStateOf(Rect.Zero)
    var dragOffset by mutableStateOf(Offset.Zero)
    var touchInCard by mutableStateOf(Offset.Zero)
    val pointer: Offset get() = cardBounds.topLeft + touchInCard + dragOffset
}

/**
 * Status board. Long-press a card, drag it to another column and release to change its status.
 * The board scrolls horizontally on its own when a card is dragged near an edge.
 */
@Composable
fun KanbanBoard(
    tasks: List<TaskItem>,
    onOpenTask: (Long) -> Unit,
    onToggle: (TaskItem) -> Unit,
    onMove: (TaskItem, TaskStatus) -> Unit,
) {
    val drag = remember { DragState() }
    val columnBounds = remember { mutableStateMapOf<TaskStatus, Rect>() }
    val cardBounds = remember { mutableStateMapOf<Long, Rect>() }
    var rootOffset by remember { mutableStateOf(Offset.Zero) }
    var boardWidth by remember { mutableStateOf(0f) }
    val scroll = rememberScrollState()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val grouped = remember(tasks) { tasks.groupBy { it.status } }

    val hovered: TaskStatus? = drag.task?.let { _ ->
        columnBounds.entries.firstOrNull { it.value.contains(drag.pointer) }?.key
    }

    // Edge auto-scroll while dragging.
    LaunchedEffect(drag.task) {
        while (drag.task != null) {
            val x = drag.pointer.x - rootOffset.x
            val edge = with(density) { 56.dp.toPx() }
            when {
                x < edge -> scroll.scrollBy(-18f)
                x > boardWidth - edge -> scroll.scrollBy(18f)
            }
            delay(16)
        }
    }

    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            rootOffset = it.positionInRoot(); boardWidth = it.size.width.toFloat()
        }
    ) {
        Row(
            Modifier.fillMaxSize().horizontalScroll(scroll, enabled = drag.task == null).padding(horizontal = Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TaskStatus.entries.forEach { status ->
                val items = grouped[status].orEmpty()
                val isTarget = hovered == status && drag.task?.status != status
                val border by animateColorAsState(if (isTarget) TaskflowColors.status(status) else Color.Transparent, label = "colBorder")
                Column(
                    Modifier
                        .width(280.dp)
                        .fillMaxHeight()
                        .padding(bottom = 88.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (isTarget) 1f else 0.7f))
                        .border(1.5.dp, border, RoundedCornerShape(18.dp))
                        .onGloballyPositioned { columnBounds[status] = it.boundsInRoot() }
                        .padding(10.dp)
                ) {
                    Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(TaskflowColors.status(status)))
                        Spacer(Modifier.width(8.dp))
                        Text(status.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Text(items.size.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (items.isEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(14.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Drop tasks here", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        items(items, key = { it.id }) { task ->
                            val dragging = drag.task?.id == task.id
                            BoardCard(
                                task = task,
                                onClick = { onOpenTask(task.id) },
                                onToggle = { onToggle(task) },
                                modifier = Modifier
                                    .graphicsLayer { alpha = if (dragging) 0.25f else 1f }
                                    .onGloballyPositioned { cardBounds[task.id] = it.boundsInRoot() }
                                    .pointerInputDrag(
                                        key = task.id,
                                        onStart = { touch ->
                                            drag.task = task
                                            drag.cardBounds = cardBounds[task.id] ?: Rect.Zero
                                            drag.touchInCard = touch
                                            drag.dragOffset = Offset.Zero
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDrag = { delta -> drag.dragOffset += delta },
                                        onEnd = {
                                            val target = columnBounds.entries.firstOrNull { it.value.contains(drag.pointer) }?.key
                                            val moving = drag.task
                                            if (moving != null && target != null && target != moving.status) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onMove(moving, target)
                                            }
                                            drag.task = null
                                        },
                                        onCancel = { drag.task = null },
                                    ),
                            )
                        }
                    }
                }
            }
        }

        // Floating copy of the dragged card.
        drag.task?.let { task ->
            val pos = drag.cardBounds.topLeft + drag.dragOffset - rootOffset
            BoardCard(
                task = task, onClick = {}, onToggle = {},
                modifier = Modifier
                    .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
                    .width(with(density) { drag.cardBounds.width.toDp() })
                    .graphicsLayer { rotationZ = 2.5f; scaleX = 1.03f; scaleY = 1.03f }
                    .shadow(12.dp, RoundedCornerShape(18.dp)),
            )
        }
    }
}

private fun Modifier.pointerInputDrag(
    key: Any,
    onStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
): Modifier = this.then(
    Modifier.pointerInput(key) {
        detectDragGesturesAfterLongPress(
            onDragStart = onStart,
            onDrag = { change, amount -> change.consume(); onDrag(amount) },
            onDragEnd = onEnd,
            onDragCancel = onCancel,
        )
    }
)

@Composable
private fun BoardCard(task: TaskItem, onClick: () -> Unit, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val done = task.status == TaskStatus.COMPLETED
    TfCard(modifier = modifier.fillMaxWidth(), onClick = onClick, contentPadding = 12.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                task.category?.let {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(it.color.asColor()))
                    Spacer(Modifier.width(6.dp))
                    Text(it.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                PriorityFlag(task.priority)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(top = 4.dp),
                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                CompletionCheck(done, onToggle, color = if (done) TaskflowColors.extended.success else TaskflowColors.priority(task.priority), size = 18.dp,
                    modifier = Modifier.offset(x = 6.dp, y = (-4).dp))
            }
            if (task.dueDate != null) { Spacer(Modifier.height(6.dp)); DueLabel(task) }
            if (task.hasSubtasks) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThinProgress(task.progress, Modifier.weight(1f), height = 3.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("${task.subtaskDone}/${task.subtaskTotal}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
