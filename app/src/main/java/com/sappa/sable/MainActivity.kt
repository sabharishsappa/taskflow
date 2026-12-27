package com.sappa.sable

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.ThemeMode
import com.sappa.sable.theme.SableTheme
import com.sappa.sable.theme.WindowBackdrop
import com.sappa.sable.theme.drawBehindSystemBars
import com.sappa.sable.ui.LauncherScreen
import com.sappa.sable.ui.keypad.KeypadColors
import com.sappa.sable.ui.keypad.KeypadScreen
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** The home screen itself. Settings live in their own activity, so their memory is freed on leaving them. */
class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels { LauncherViewModel.Factory }

    /** Sends true if the home button was pressed while the home screen was already showing. */
    private val homePresses = Channel<Boolean>(Channel.CONFLATED)
    private val homeEvents = homePresses.receiveAsFlow()
    private var isShowing = false
    private var wantsStatusBar = true

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindSystemBars()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            settings?.let { current ->
                LaunchedEffect(current.rotate) {
                    requestedOrientation = if (current.rotate) {
                        ActivityInfo.SCREEN_ORIENTATION_USER
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_NOSENSOR
                    }
                }
                // The keypad phone's own screen already has the time and the battery.
                val statusBar = current.showStatusBar && !current.keypad
                LaunchedEffect(statusBar) {
                    wantsStatusBar = statusBar
                    showStatusBar(statusBar)
                }
                if (current.keypad) {
                    SableTheme(current.forKeypad()) {
                        WindowBackdrop(this@MainActivity, showWallpaper = false)
                        KeypadScreen(this@MainActivity, viewModel, current, homeEvents)
                    }
                } else {
                    SableTheme(current) {
                        WindowBackdrop(this@MainActivity, showWallpaper = current.wallpaper > 0f)
                        LauncherScreen(this@MainActivity, viewModel, current, homeEvents)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses.trySend(isShowing)
    }

    // A new intent pauses the activity for a moment, so "showing" is tracked by start and stop.
    override fun onStart() {
        super.onStart()
        window.decorView.post { isShowing = true }
    }

    // Older Android versions bring the status bar back after a visit to another app.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !wantsStatusBar) showStatusBar(false)
    }

    override fun onStop() {
        super.onStop()
        isShowing = false
    }

    /** The phone's body has one look, whatever colours are chosen for the other home screen. */
    private fun LauncherSettings.forKeypad() = LauncherSettings(
        theme = ThemeMode.DARK,
        background = KeypadColors.Body.toArgb(),
        haptics = haptics,
        animations = animations,
        animationSpeed = animationSpeed,
    )

    private fun showStatusBar(show: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (show) show(WindowInsetsCompat.Type.statusBars()) else hide(WindowInsetsCompat.Type.statusBars())
        }
    }
}
