package com.sappa.sable.ui.drawer

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sappa.sable.theme.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far the drawer is open, from 0 to 1. It follows the finger, then settles either way. */
@Stable
class DrawerState(private val scope: CoroutineScope) {
    var motion = Motion()

    private val position = Animatable(0f)
    private var settling: Job? = null

    /** Read this only while drawing or placing, so that a moving drawer doesn't recompose anything. */
    val progress: Float get() = position.value

    /** True from the moment any of the drawer shows. */
    val isVisible by derivedStateOf { position.value > 0f }

    /** True once the drawer is open or on its way there. */
    var isOpen by mutableStateOf(false)
        private set

    /** Where the drawer comes in from: 1 for below, -1 for above, 0 for a plain fade. */
    var direction by mutableIntStateOf(1)
        private set

    /** Set when the drawer was opened to search, so that the keyboard comes up. */
    var wantsKeyboard by mutableStateOf(false)
        private set

    private var isLettingGo by mutableStateOf(false)

    /**
     * Whether the search field may take the focus. Before Android 9, a window hands the focus straight to
     * the first text field it can find, which would bring the keyboard up behind the home screen.
     */
    val canFocusSearch: Boolean get() = isOpen && !isLettingGo

    /** Runs [clearFocus] without letting the search field take the focus back. */
    fun letGoOfSearch(clearFocus: () -> Unit) {
        isLettingGo = true
        clearFocus()
        isLettingGo = false
    }

    fun beginDrag(direction: Int) {
        settling?.cancel()
        this.direction = direction
    }

    fun dragTo(progress: Float) {
        settling?.cancel()
        settling = scope.launch { position.snapTo(progress.coerceIn(0f, ALMOST_OPEN)) }
    }

    fun open(keyboard: Boolean, direction: Int = this.direction) {
        this.direction = direction
        wantsKeyboard = keyboard
        isOpen = true
        settle(1f)
    }

    fun close() {
        isOpen = false
        wantsKeyboard = false
        settle(0f)
    }

    /** Closes without an animation, for when the drawer is already out of sight. */
    fun closeNow() {
        isOpen = false
        wantsKeyboard = false
        settling?.cancel()
        settling = scope.launch { position.snapTo(0f) }
    }

    private companion object {
        /** While a finger is down the drawer never quite arrives, so the screen under the finger stays in place. */
        const val ALMOST_OPEN = 0.999f
    }

    private fun settle(target: Float) {
        settling?.cancel()
        settling = scope.launch { position.animateTo(target, motion.spec()) }
    }
}
