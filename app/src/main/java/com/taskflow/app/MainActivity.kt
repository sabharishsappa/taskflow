package com.taskflow.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.ui.components.Formats
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.navigation.AppNavigation
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as TaskflowApp).container)
    }

    /** Task to open from a notification tap; consumed by the navigation host. */
    private val pendingTaskId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.settings.value == null }
        enableEdgeToEdge()
        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val prefs = settings ?: return@setContent
            val formats = remember(prefs.datePattern, prefs.use24Hour) { Formats(prefs.datePattern, prefs.use24Hour) }
            TaskflowTheme(mode = prefs.themeMode) {
                CompositionLocalProvider(LocalFormats provides formats) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        AppNavigation(
                            viewModel = viewModel,
                            container = (application as TaskflowApp).container,
                            pendingTaskId = pendingTaskId.value,
                            onPendingTaskConsumed = { pendingTaskId.value = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_TASK_ID, -1L) ?: -1L
        if (id > 0) pendingTaskId.value = id
    }

    companion object {
        const val EXTRA_TASK_ID = "open_task_id"
    }
}
