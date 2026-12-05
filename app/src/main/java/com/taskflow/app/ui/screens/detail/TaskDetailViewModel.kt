package com.taskflow.app.ui.screens.detail

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.taskflow.app.AppContainer
import com.taskflow.app.data.db.ActivityEntity
import com.taskflow.app.data.db.AttachmentEntity
import com.taskflow.app.data.db.ReminderEntity
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DetailLoad {
    data object Loading : DetailLoad
    data object Missing : DetailLoad
    data class Ready(val task: TaskItem) : DetailLoad
}

class TaskDetailViewModel(private val container: AppContainer, private val taskId: Long) : ViewModel() {
    private val repo = container.repository

    val task: StateFlow<DetailLoad> = repo.observeTask(taskId)
        .map { if (it == null) DetailLoad.Missing else DetailLoad.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DetailLoad.Loading)
    val subtasks: StateFlow<List<TaskItem>> = repo.observeSubtasks(taskId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val reminders: StateFlow<List<ReminderEntity>> = repo.observeReminders(taskId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val attachments: StateFlow<List<AttachmentEntity>> = repo.observeAttachments(taskId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val activity: StateFlow<List<ActivityEntity>> = repo.observeActivity(taskId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addSubtask(title: String) = viewModelScope.launch { repo.addSubtask(taskId, title) }
    fun reorder(list: List<TaskItem>) = viewModelScope.launch { repo.reorderSubtasks(taskId, list.map { it.id }) }
    fun setStatus(status: TaskStatus) = viewModelScope.launch { repo.setStatus(taskId, status) }
    fun addReminder(at: Long) = viewModelScope.launch { repo.addReminder(taskId, at) }
    fun deleteReminder(r: ReminderEntity) = viewModelScope.launch { repo.deleteReminder(r) }
    fun deleteAttachment(a: AttachmentEntity) = viewModelScope.launch { repo.deleteAttachment(a) }

    fun addAttachment(context: Context, uri: Uri, onError: (String) -> Unit) = viewModelScope.launch {
        try {
            val resolver = context.contentResolver
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val (name, size) = withContext(Dispatchers.IO) {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { c.getString(it) }
                        val s = c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { if (c.isNull(it)) 0L else c.getLong(it) } ?: 0L
                        (n ?: "Attachment") to s
                    } else null
                } ?: ("Attachment" to 0L)
            }
            repo.addAttachment(taskId, uri.toString(), name, resolver.getType(uri), size)
        } catch (e: Exception) {
            onError("Couldn't attach the file")
        }
    }

    class Factory(private val container: AppContainer, private val taskId: Long) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = TaskDetailViewModel(container, taskId) as T
    }
}
