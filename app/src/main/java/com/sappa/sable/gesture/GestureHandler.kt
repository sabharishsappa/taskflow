package com.sappa.sable.gesture

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import com.sappa.sable.model.Gesture
import kotlin.math.abs

/** What the home screen does in response to touches that no app row or button has used. */
interface GestureHandler {
    /** The finger has moved far enough to be a swipe. */
    fun onSwipeStart(gesture: Gesture)

    /** [distance] is how far the finger is along the swipe's own direction, in pixels. */
    fun onSwipeMove(gesture: Gesture, distance: Float)

    /** [velocity] is in pixels per second along the swipe's own direction. */
    fun onSwipeEnd(gesture: Gesture, distance: Float, velocity: Float)

    /** Android took the touch over, for example for its own back or home gesture. */
    fun onSwipeCancel(gesture: Gesture)

    fun onDoubleTap()

    fun onLongPress()
}

object Swipes {
    /** The direction of a movement, or null while it is still within the touch [slop]. */
    fun classify(dx: Float, dy: Float, slop: Float): Gesture? = when {
        maxOf(abs(dx), abs(dy)) < slop -> null
        // Sideways swipes must be clearly sideways. Thumbs move in arcs, and up or down is the usual intent.
        abs(dx) > abs(dy) * 1.5f -> if (dx < 0) Gesture.SWIPE_LEFT else Gesture.SWIPE_RIGHT
        else -> if (dy < 0) Gesture.SWIPE_UP else Gesture.SWIPE_DOWN
    }

    /** How far a movement goes along the direction of [gesture]. Negative means back towards the start. */
    fun along(gesture: Gesture, dx: Float, dy: Float): Float = when (gesture) {
        Gesture.SWIPE_UP -> -dy
        Gesture.SWIPE_DOWN -> dy
        Gesture.SWIPE_LEFT -> -dx
        Gesture.SWIPE_RIGHT -> dx
        else -> 0f
    }

    /** Whether a released swipe counts. A quick flick counts even if it is short. */
    fun isCommitted(distance: Float, velocity: Float, needed: Float, flick: Float): Boolean =
        when {
            velocity > flick -> true
            velocity < -flick -> false
            else -> distance > needed
        }
}

/**
 * Detects swipes, double taps and long presses.
 *
 * Swipes may start anywhere, including on an app. Double taps and long presses only count on empty
 * space, so they never compete with an app's own tap and long press. Touches that start within
 * [topGuard] or [bottomGuard] are left to Android, because that is where its notification and home
 * gestures begin.
 */
fun Modifier.launcherGestures(
    handler: GestureHandler,
    doubleTapEnabled: Boolean,
    topGuard: Int,
    bottomGuard: Int,
): Modifier = pointerInput(handler, doubleTapEnabled, topGuard, bottomGuard) {
    awaitEachGesture { detect(this@pointerInput, handler, doubleTapEnabled, topGuard, bottomGuard) }
}

private suspend fun AwaitPointerEventScope.detect(
    scope: PointerInputScope,
    handler: GestureHandler,
    doubleTapEnabled: Boolean,
    topGuard: Int,
    bottomGuard: Int,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    if (down.position.y < topGuard || down.position.y > scope.size.height - bottomGuard) return
    val onEmptySpace = !down.isConsumed

    val moved = if (onEmptySpace) {
        var result: Moved? = null
        val finished = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            result = awaitMove(down)
            true
        }
        if (finished == null) {
            handler.onLongPress()
            consumeUntilUp()
            return
        }
        result
    } else {
        awaitMove(down)
    }

    when {
        moved != null -> trackSwipe(handler, down, moved)
        onEmptySpace && doubleTapEnabled && lifted -> awaitSecondTap(handler)
    }
}

/** True after [awaitMove] ended because the finger was lifted, and not because the touch was taken over. */
private val AwaitPointerEventScope.lifted: Boolean
    get() = currentEvent.changes.all { !it.pressed && it.previousPressed } && currentEvent.changes.none { it.isConsumed }

private class Moved(val gesture: Gesture, val change: PointerInputChange)

private suspend fun AwaitPointerEventScope.awaitMove(down: PointerInputChange): Moved? {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: return null
        // A second finger, a lifted finger, or a list that has started to scroll all end the swipe.
        if (event.changes.size > 1 || change.changedToUp() || !change.pressed || change.isConsumed) return null
        val total = change.position - down.position
        Swipes.classify(total.x, total.y, viewConfiguration.touchSlop)?.let {
            change.consume()
            return Moved(it, change)
        }
    }
}

private suspend fun AwaitPointerEventScope.trackSwipe(
    handler: GestureHandler,
    down: PointerInputChange,
    moved: Moved,
) {
    val gesture = moved.gesture
    val velocity = VelocityTracker().apply {
        addPointerInputChange(down)
        addPointerInputChange(moved.change)
    }
    var travelled = Offset.Zero
    var ended = false
    handler.onSwipeStart(gesture)
    try {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            velocity.addPointerInputChange(change)
            if (!change.pressed) {
                // A cancelled touch arrives as an "up" that is already consumed.
                if (!change.isConsumed) {
                    val speed = velocity.calculateVelocity()
                    ended = true
                    handler.onSwipeEnd(
                        gesture,
                        Swipes.along(gesture, travelled.x, travelled.y),
                        Swipes.along(gesture, speed.x, speed.y),
                    )
                }
                break
            }
            travelled += change.positionChange()
            change.consume()
            handler.onSwipeMove(gesture, Swipes.along(gesture, travelled.x, travelled.y))
        }
    } finally {
        if (!ended) handler.onSwipeCancel(gesture)
    }
}

private suspend fun AwaitPointerEventScope.awaitSecondTap(handler: GestureHandler) {
    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
        awaitFirstDown(requireUnconsumed = false)
    } ?: return
    if (second.isConsumed) return
    // Released in place: a double tap. Moved: the start of something else.
    if (awaitMove(second) == null && lifted) handler.onDoubleTap()
}

private suspend fun AwaitPointerEventScope.consumeUntilUp() {
    do {
        val event = awaitPointerEvent()
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}
