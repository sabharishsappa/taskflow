package com.sappa.sable.ui.common

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sappa.sable.R
import com.sappa.sable.theme.Motion
import com.sappa.sable.theme.Sable

/** Returns [list] with the item at [from] moved to [to]. */
fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
    if (from == to || from !in list.indices || to !in list.indices) return list
    return list.toMutableList().apply { add(to, removeAt(from)) }
}

@Stable
private class ReorderState(val list: LazyListState) {
    var draggedKey by mutableStateOf<Any?>(null)
    var offset by mutableFloatStateOf(0f)

    fun itemInfo(key: Any?): LazyListItemInfo? =
        key?.let { wanted -> list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == wanted } }

    /** Pixels per frame to scroll while the dragged row is held against the top or bottom edge. */
    fun edgeScroll(speed: Float): Float {
        val item = itemInfo(draggedKey) ?: return 0f
        val top = item.offset + offset
        return when {
            top < list.layoutInfo.viewportStartOffset -> -speed
            top + item.size > list.layoutInfo.viewportEndOffset -> speed
            else -> 0f
        }
    }
}

/**
 * A list whose rows can be dragged by a handle. Screen readers get "Move up" and "Move down" instead.
 * [onReorder] runs once, when the row is dropped.
 */
@Composable
fun <T : Any> ReorderableList(
    items: List<T>,
    key: (T) -> Any,
    onReorder: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    footer: (@Composable LazyItemScope.() -> Unit)? = null,
    row: @Composable (item: T, handle: Modifier) -> Unit,
) {
    var working by remember(items) { mutableStateOf(items) }
    val listState = rememberLazyListState()
    val state = remember(listState) { ReorderState(listState) }
    val save by rememberUpdatedState(onReorder)
    val haptics by rememberUpdatedState(Sable.haptics)
    val moveUp = stringResource(R.string.move_up)
    val moveDown = stringResource(R.string.move_down)
    val edgeSpeed = with(LocalDensity.current) { 9.dp.toPx() }

    /** Swaps the dragged row with a neighbour once it covers more than half of it. */
    fun settle() {
        val dragged = state.itemInfo(state.draggedKey) ?: return
        val middle = dragged.offset + state.offset + dragged.size / 2f
        val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != dragged.key && it.index < working.size && middle > it.offset && middle < it.offset + it.size
        } ?: return
        // Moving the first visible row would make the list scroll along with it, so hold the position.
        if (dragged.index == listState.firstVisibleItemIndex || target.index == listState.firstVisibleItemIndex) {
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
        working = moved(working, dragged.index, target.index)
        state.offset += dragged.offset - target.offset
        haptics.tick()
    }

    LaunchedEffect(state.draggedKey) {
        while (state.draggedKey != null) {
            withFrameNanos {}
            val amount = state.edgeScroll(edgeSpeed)
            if (amount != 0f) {
                state.offset += listState.scrollBy(amount)
                settle()
            }
        }
    }

    LazyColumn(modifier, listState, contentPadding) {
        itemsIndexed(working, key = { _, item -> key(item) }) { index, item ->
            val itemKey = key(item)
            val isDragged = state.draggedKey == itemKey
            val handle = Modifier.pointerInput(itemKey) {
                detectDragGestures(
                    onDragStart = {
                        haptics.confirm()
                        state.offset = 0f
                        state.draggedKey = itemKey
                    },
                    onDragEnd = {
                        state.draggedKey = null
                        save(working)
                    },
                    onDragCancel = {
                        state.draggedKey = null
                        save(working)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        state.offset += amount.y
                        settle()
                    },
                )
            }
            Box(
                Modifier
                    .then(
                        when {
                            isDragged -> Modifier.zIndex(1f).graphicsLayer {
                                translationY = state.offset
                                alpha = 0.85f
                            }
                            Sable.motion.enabled -> Modifier.animateItem(
                                placementSpec = Sable.motion.spec(Motion.QUICK),
                            )
                            else -> Modifier
                        },
                    )
                    .semantics(mergeDescendants = true) {
                        customActions = listOfNotNull(
                            CustomAccessibilityAction(moveUp) {
                                save(moved(working, index, index - 1))
                                true
                            }.takeIf { index > 0 },
                            CustomAccessibilityAction(moveDown) {
                                save(moved(working, index, index + 1))
                                true
                            }.takeIf { index < working.lastIndex },
                        )
                    },
            ) { row(item, handle) }
        }
        if (footer != null) item(key = "footer", content = footer)
    }
}
