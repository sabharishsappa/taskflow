package com.taskflow.app.ui.screens.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.taskflow.app.AppContainer
import com.taskflow.app.data.repo.SubtaskDraft
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.TaskStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditableSubtask(val key: Long, val id: Long?, val title: String, val done: Boolean)

data class EditorState(
    val loaded: Boolean = false,
    val isEdit: Boolean = false,
    val parentTitle: String? = null,
    val title: String = "",
    val description: String = "",
    val categoryId: Long? = null,
    val dueDate: Long? = null,
    val dueTime: Int? = null,
    val priority: Priority = Priority.MEDIUM,
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val reminders: List<Long> = emptyList(),
    val subtasks: List<EditableSubtask> = emptyList(),
    val titleError: Boolean = false,
    val saving: Boolean = false,
    val dirty: Boolean = false,
    val defaultReminderOffset: Int = -1,
)

class TaskEditorViewModel(
    private val container: AppContainer,
    private val taskId: Long?,
    private val parentId: Long?,
    initialDate: Long?,
    initialCategoryId: Long?,
) : ViewModel() {
    private val repo = container.repository
    private val _state = MutableStateFlow(EditorState(dueDate = initialDate, categoryId = initialCategoryId))
    val state: StateFlow<EditorState> = _state
    private var nextKey = -1L

    init {
        viewModelScope.launch {
            val prefs = container.settings.current()
            val parent = parentId?.let { repo.getTask(it) }
            if (taskId != null) {
                val t = repo.getTask(taskId)
                if (t != null) {
                    val kids = repo.getChildren(taskId)
                    _state.value = EditorState(
                        loaded = true, isEdit = true,
                        parentTitle = t.parentId?.let { repo.getTask(it)?.title },
                        title = t.title, description = t.description, categoryId = t.categoryId,
                        dueDate = t.dueDate, dueTime = t.dueTime, priority = t.priority, status = t.status,
                        reminders = repo.getReminders(taskId).map { it.triggerAt },
                        subtasks = kids.map { EditableSubtask(it.id, it.id, it.title, it.status == TaskStatus.COMPLETED) },
                        defaultReminderOffset = prefs.defaultReminderOffset,
                    )
                    return@launch
                }
            }
            _state.update {
                it.copy(
                    loaded = true, parentTitle = parent?.title,
                    categoryId = it.categoryId ?: parent?.categoryId,
                    priority = parent?.priority ?: it.priority,
                    defaultReminderOffset = prefs.defaultReminderOffset,
                )
            }
        }
    }

    private fun edit(block: (EditorState) -> EditorState) = _state.update { block(it).copy(dirty = true) }

    fun setTitle(v: String) = edit { it.copy(title = v, titleError = false) }
    fun setDescription(v: String) = edit { it.copy(description = v) }
    fun setCategory(id: Long?) = edit { it.copy(categoryId = id) }
    fun setPriority(p: Priority) = edit { it.copy(priority = p) }
    fun setStatus(s: TaskStatus) = edit { it.copy(status = s) }
    fun setDueDate(d: Long?) = edit { it.copy(dueDate = d, dueTime = if (d == null) null else it.dueTime) }
    fun setDueTime(m: Int?) = edit { it.copy(dueTime = m) }
    fun addReminder(at: Long) = edit { if (at in it.reminders) it else it.copy(reminders = (it.reminders + at).sorted()) }
    fun removeReminder(at: Long) = edit { it.copy(reminders = it.reminders - at) }

    fun addSubtask(title: String) {
        if (title.isBlank()) return
        edit { it.copy(subtasks = it.subtasks + EditableSubtask(nextKey--, null, title.trim(), false)) }
    }
    fun updateSubtask(key: Long, title: String) = edit { s -> s.copy(subtasks = s.subtasks.map { if (it.key == key) it.copy(title = title) else it }) }
    fun toggleSubtask(key: Long) = edit { s -> s.copy(subtasks = s.subtasks.map { if (it.key == key) it.copy(done = !it.done) else it }) }
    fun removeSubtask(key: Long) = edit { s -> s.copy(subtasks = s.subtasks.filterNot { it.key == key }) }
    fun reorderSubtasks(list: List<EditableSubtask>) = edit { it.copy(subtasks = list) }

    /** Due moment used for relative reminder presets. */
    fun dueMoment(s: EditorState = _state.value): Long? = s.dueDate?.let { DateUtils.dueNotifyInstant(it, s.dueTime, 9 * 60) }

    fun save(onError: (String) -> Unit, onDone: (Long?) -> Unit) {
        val s = _state.value
        if (s.title.isBlank()) { _state.update { it.copy(titleError = true) }; return }
        if (s.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                var reminders = s.reminders
                // New tasks with a due date get the default reminder from Settings.
                if (!s.isEdit && reminders.isEmpty() && s.dueDate != null && s.defaultReminderOffset >= 0) {
                    val at = dueMoment(s)!! - s.defaultReminderOffset * 60_000L
                    if (at > System.currentTimeMillis()) reminders = listOf(at)
                }
                val draft = TaskDraft(
                    title = s.title, description = s.description, categoryId = s.categoryId,
                    dueDate = s.dueDate, dueTime = s.dueTime, priority = s.priority, status = s.status,
                    reminders = reminders,
                    subtasks = s.subtasks.map { SubtaskDraft(it.id, it.title, it.done) },
                    parentId = parentId,
                )
                val id = if (s.isEdit && taskId != null) { repo.updateTask(taskId, draft); taskId } else repo.createTask(draft)
                _state.update { it.copy(saving = false, dirty = false) }
                onDone(id)
            } catch (e: Exception) {
                _state.update { it.copy(saving = false) }
                onError(e.message ?: "Couldn't save the task")
            }
        }
    }

    class Factory(
        private val container: AppContainer, private val taskId: Long?, private val parentId: Long?,
        private val date: Long?, private val categoryId: Long?,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = TaskEditorViewModel(container, taskId, parentId, date, categoryId) as T
    }
}
