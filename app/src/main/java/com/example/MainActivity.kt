package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notifications.ReminderScheduler
import com.example.ui.CadenceApp
import com.example.ui.theme.CadenceTheme
import com.example.ui.viewmodel.CadenceViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: CadenceViewModel by viewModels {
        val app = application as CadenceApplication
        CadenceViewModel.Factory(app.repository)
    }

    private val requestedTab = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            CadenceTheme(
                themeMode = prefs.themeMode,
                colorTheme = prefs.colorTheme,
                displaySize = prefs.displaySize,
                fontStyle = prefs.fontStyle
            ) {
                CadenceApp(
                    viewModel = viewModel,
                    requestedTab = requestedTab.value,
                    onRequestedTabConsumed = { requestedTab.value = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshNotifications()
        viewModel.refreshLocalBackups()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_TAB)?.let {
            requestedTab.value = it
            intent.removeExtra(EXTRA_TAB)
        }
        if (intent.getBooleanExtra(ReminderScheduler.EXTRA_OPEN_RESCHEDULE, false)) {
            val activityId = intent.getLongExtra(ReminderScheduler.EXTRA_ACTIVITY_ID, -1L)
            val originalDay = intent.getLongExtra(ReminderScheduler.EXTRA_ORIGINAL_DAY, -1L)
            if (activityId > 0L && originalDay >= 0L) {
                viewModel.triggerDeepLinkReschedule(activityId, originalDay)
            }
            intent.removeExtra(ReminderScheduler.EXTRA_OPEN_RESCHEDULE)
        }
    }

    companion object {
        const val EXTRA_TAB = "tab"
    }
}
