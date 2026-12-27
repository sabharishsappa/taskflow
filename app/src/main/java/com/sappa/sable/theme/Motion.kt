package com.sappa.sable.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/** Every animation takes its timing from here, so one setting can slow, speed up or stop all of them. */
@Immutable
data class Motion(val enabled: Boolean = true, val speed: Float = 1f) {

    fun <T> spec(millis: Int = STANDARD): FiniteAnimationSpec<T> =
        if (enabled) tween((millis / speed).toInt(), easing = FastOutSlowInEasing) else snap()

    /** The same timing for Material's own parts, such as the bottom sheet. */
    fun asMaterialScheme(): MotionScheme = object : MotionScheme {
        override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spec()
        override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spec(QUICK)
        override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spec(SLOW)
        override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = spec()
        override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = spec(QUICK)
        override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = spec(SLOW)
    }

    companion object {
        const val SLOW = 320
        const val STANDARD = 220
        const val QUICK = 120
    }
}

val LocalMotion = staticCompositionLocalOf { Motion() }
