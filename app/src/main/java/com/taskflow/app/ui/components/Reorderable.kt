package com.taskflow.app.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * A small, non-lazy reorderable column (subtask lists are short). Drag the handle to move an item;
 * [onMove] is called with the final order when the drag ends.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    keyOf: (T) -> Any,
    onMove: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    itemContent: @Composable (item: T, handle: @Composable () -> Unit) -> Unit,
) {
    var working by remember { mutableStateOf<List<T>?>(null) }
    val list = working ?: items
    var draggingKey by remember { mutableStateOf<Any?>(null) }
    var offsetY by remember { mutableStateOf(0f) }
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val haptics = LocalHapticFeedback.current
    val currentItems by rememberUpdatedState(items)
    val currentOnMove by rememberUpdatedState(onMove)

    LaunchedEffect(items) { if (draggingKey == null) working = null }

    Column(modifier) {
        list.forEach { item ->
            val k = keyOf(item)
            key(k) {
            val dragging = draggingKey == k
            Box(
                Modifier
                    .onSizeChanged { heights[k] = it.height }
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (dragging) offsetY else 0f
                        shadowElevation = if (dragging) 8f else 0f
                        scaleX = if (dragging) 1.02f else 1f; scaleY = if (dragging) 1.02f else 1f
                    }
            ) {
                itemContent(item) {
                    Box(
                        Modifier.size(36.dp).pointerInput(k) {
                            detectDragGestures(
                                onDragStart = {
                                    working = currentItems
                                    draggingKey = k; offsetY = 0f
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    offsetY += amount.y
                                    val cur = working ?: return@detectDragGestures
                                    val idx = cur.indexOfFirst { keyOf(it) == k }
                                    if (idx < 0) return@detectDragGestures
                                    if (offsetY > 0 && idx < cur.lastIndex) {
                                        val h = heights[keyOf(cur[idx + 1])] ?: 0
                                        if (offsetY > h / 2f) {
                                            working = cur.toMutableList().apply { add(idx + 1, removeAt(idx)) }
                                            offsetY -= h
                                        }
                                    } else if (offsetY < 0 && idx > 0) {
                                        val h = heights[keyOf(cur[idx - 1])] ?: 0
                                        if (-offsetY > h / 2f) {
                                            working = cur.toMutableList().apply { add(idx - 1, removeAt(idx)) }
                                            offsetY += h
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val result = working
                                    draggingKey = null; offsetY = 0f
                                    if (result != null && result.map(keyOf) != currentItems.map(keyOf)) currentOnMove(result) else working = null
                                },
                                onDragCancel = { draggingKey = null; offsetY = 0f; working = null },
                            )
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.DragIndicator, "Drag to reorder", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                    }
                }
            }
            }
        }
    }
}
