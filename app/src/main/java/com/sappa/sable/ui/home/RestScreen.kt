package com.sappa.sable.ui.home

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.sappa.sable.R
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.Label
import kotlinx.coroutines.delay

/**
 * A fully black screen at the lowest brightness, until the phone locks at its usual timeout.
 *
 * A normal app can't switch the screen off. The ways around that are an accessibility service, which
 * can read everything on screen, or device admin, which resets fingerprint unlock and blocks
 * uninstalling. On an AMOLED screen, black pixels are off, so this gets close without either.
 */
@Composable
fun RestScreen(activity: Activity, showStatusBar: Boolean, onWake: () -> Unit) {
    DisposableEffect(activity) {
        val window = activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF
        }
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            window.attributes = window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            bars.show(WindowInsetsCompat.Type.navigationBars())
            if (showStatusBar) bars.show(WindowInsetsCompat.Type.statusBars())
        }
    }
    BackHandler(onBack = onWake)

    val hint = remember { Animatable(1f) }
    val motion = Sable.motion
    LaunchedEffect(Unit) {
        delay(1_200)
        hint.animateTo(0f, motion.spec(600))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.rest_wake),
                onClick = onWake,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Label(
            text = stringResource(R.string.rest_hint),
            color = Color(0xFF888888),
            modifier = Modifier.graphicsLayer { alpha = hint.value },
        )
    }
}
