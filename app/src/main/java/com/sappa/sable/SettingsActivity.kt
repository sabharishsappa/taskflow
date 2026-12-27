package com.sappa.sable

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.sable.theme.SableTheme
import com.sappa.sable.theme.WindowBackdrop
import com.sappa.sable.theme.drawBehindSystemBars
import com.sappa.sable.ui.common.LocalIconLoader
import com.sappa.sable.ui.settings.Routes
import com.sappa.sable.ui.settings.ScreenLock
import com.sappa.sable.ui.settings.SettingsScreen

/** Settings also appear as an app of their own, so they can be reached from any launcher. */
class SettingsActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels { LauncherViewModel.Factory }

    /** Raised by one for every request, so that asking for the same page twice still opens it. */
    private var request by mutableStateOf(Request(Routes.ROOT, 0))

    data class Request(val route: String, val number: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        drawBehindSystemBars()
        super.onCreate(savedInstanceState)
        val start = routeOf(intent)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            settings?.let { current ->
                SableTheme(current) {
                    WindowBackdrop(this@SettingsActivity, showWallpaper = false)
                    CompositionLocalProvider(LocalIconLoader provides viewModel.icons) {
                        // While the keypad phone is on, the way to the other apps leads through here.
                        ScreenLock(
                            locked = current.keypad,
                            title = stringResource(R.string.settings_entry),
                            reason = stringResource(R.string.settings_unlock),
                            onCancel = ::finish,
                        ) {
                            SettingsScreen(viewModel, current, start, request, onExit = ::finish)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = Request(routeOf(intent), request.number + 1)
    }

    /** Other apps can start this activity, so only pages that exist are accepted. */
    private fun routeOf(intent: Intent): String =
        intent.getStringExtra(EXTRA_ROUTE)?.takeIf { it in Routes.external } ?: Routes.ROOT

    companion object {
        const val EXTRA_ROUTE = "route"
    }
}
