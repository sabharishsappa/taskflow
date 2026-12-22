package com.taskflow.app.notifications

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.taskflow.app.TaskflowApp
import com.taskflow.app.data.db.TaskEntity
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.EditScope
import com.taskflow.app.domain.ThemeMode
import com.taskflow.app.ui.components.DateTimePickerFlow
import com.taskflow.app.ui.theme.TaskflowColors
import com.taskflow.app.ui.theme.TaskflowTheme
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Small dialog opened from a reminder's Snooze or Delete action: choose a snooze length, or confirm a delete
 * (for a repeating task, this occurrence or the whole series). Nothing else of the app is shown.
 */
class NotificationActionActivity : ComponentActivity() {
    private val container get() = (application as TaskflowApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val taskId = intent.getLongExtra(ReminderReceiver.EXTRA_TASK_ID, -1)
        val mode = intent.action
        if (taskId < 0 || (mode != MODE_SNOOZE && mode != MODE_DELETE)) { finish(); return }
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle<com.taskflow.app.data.repo.AppSettings?>(initialValue = null)
            val task by produceState<TaskEntity?>(null) { value = container.database.taskDao().get(taskId) ?: run { finish(); null } }
            TaskflowTheme(mode = settings?.themeMode ?: ThemeMode.SYSTEM, accent = settings?.accent ?: com.taskflow.app.domain.AccentColor.INDIGO) {
                val t = task ?: return@TaskflowTheme
                if (mode == MODE_SNOOZE) SnoozeDialog(t, settings?.use24Hour ?: false) else DeleteDialog(t)
            }
        }
    }

    private fun done(block: suspend () -> Unit) {
        lifecycleScope.launch {
            block()
            finish()
        }
    }

    @Composable
    private fun SnoozeDialog(t: TaskEntity, use24: Boolean) {
        var custom by remember { mutableStateOf(false) }
        val now = System.currentTimeMillis()
        val options = listOf(
            "10 minutes" to now + 10 * 60_000L,
            "30 minutes" to now + 30 * 60_000L,
            "1 hour" to now + 60 * 60_000L,
            "Tomorrow at 9:00" to DateUtils.millisOf(LocalDate.now().plusDays(1), 9 * 60),
        )
        if (custom) {
            DateTimePickerFlow(now + 60 * 60_000L, use24, onDismiss = { finish() }) { at ->
                done { container.repository.snooze(t.id, at) }
            }
            return
        }
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Snooze “${t.title}”") },
            text = {
                Column {
                    options.forEach { (label, at) ->
                        Option(label) { done { container.repository.snooze(t.id, at) } }
                    }
                    Option("Custom time…") { custom = true }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { finish() }) { Text("Cancel") } },
        )
    }

    @Composable
    private fun Option(label: String, onClick: () -> Unit) {
        Text(
            label, style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 4.dp),
        )
    }

    @Composable
    private fun DeleteDialog(t: TaskEntity) {
        LaunchedEffect(Unit) { container.scheduler.cancelNotification(t.id) }
        val repeating = t.seriesId != null
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Delete task?") },
            text = {
                Text(
                    if (repeating) "“${t.title}” repeats. Delete just this occurrence, or the whole series?"
                    else "“${t.title}” will be deleted."
                )
            },
            confirmButton = {
                Column {
                    if (repeating) {
                        TextButton(onClick = { done { container.repository.delete(t.id, EditScope.THIS) } }) {
                            Text("This occurrence", color = TaskflowColors.extended.danger)
                        }
                        TextButton(onClick = { done { container.repository.delete(t.id, EditScope.SERIES) } }) {
                            Text("Entire series", color = TaskflowColors.extended.danger)
                        }
                    } else {
                        TextButton(onClick = { done { container.repository.delete(t.id) } }) {
                            Text("Delete", color = TaskflowColors.extended.danger)
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Cancel") } },
        )
    }

    companion object {
        const val MODE_SNOOZE = "com.taskflow.app.action.SNOOZE_DIALOG"
        const val MODE_DELETE = "com.taskflow.app.action.DELETE_DIALOG"
    }
}
