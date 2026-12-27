package com.sappa.sable.system

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/** Touch feedback through the view system, which needs no permission and follows the phone's setting. */
@Immutable
class Haptics(private val view: View?, private val enabled: Boolean) {

    /** A long press or a gesture was recognised. */
    fun confirm() = perform(HapticFeedbackConstants.LONG_PRESS)

    /** A small step, such as the next letter in the index. */
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    private fun perform(constant: Int) {
        if (enabled) view?.performHapticFeedback(constant)
    }
}

val LocalHaptics = staticCompositionLocalOf { Haptics(null, false) }
