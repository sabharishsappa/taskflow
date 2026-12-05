package com.taskflow.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.taskflow.app.AppContainer
import com.taskflow.app.data.repo.ActivityDraft
import com.taskflow.app.data.repo.AppSettings
import com.taskflow.app.data.repo.CompletionResult
import com.taskflow.app.data.repo.DeletedActivity
import com.taskflow.app.domain.Activity
import com.taskflow.app.domain.ActivityFilter
import com.taskflow.app.domain.ActivityGroup
import com.taskflow.app.domain.ActivityLogic
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Grouping
import com.taskflow.app.domain.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val loaded: Boolean = false,
    val groups: List<ActivityGroup> = emptyList(),
    val visibleCount: Int = 0,
    val pendingCount: Int = 0,
    val totalCount: Int = 0,
    val categories: List<Category> = emptyList(),
    val filter: ActivityFilter = ActivityFilter(),
    val grouping: Grouping = Grouping.DATE,
)

/** One-shot messages with an optional undo. */
data class UiMessage(val text: String, val undo: (() -> Unit)? = null)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val settingsRepo = container.settings

    val settings: StateFlow<AppSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val filter = MutableStateFlow(ActivityFilter())

    /** Re-emits every minute so "overdue" stays accurate while the app is open. */
    private val clock = flow { while (true) { emit(System.currentTimeMillis()); delay(60_000) } }

    val activities: StateFlow<List<Activity>> = repo.activities.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories: StateFlow<List<Category>> = repo.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<MainUiState> = combine(repo.activities, repo.categories, filter, settingsRepo.settings, clock) { all, cats, f, s, now ->
        // Drop filters on categories that were deleted.
        val valid = f.copy(categoryIds = f.categoryIds.filter { id -> cats.any { it.id == id } }.toSet())
        val visible = ActivityLogic.filter(all, valid)
        val groups = when (s.grouping) {
            Grouping.DATE -> ActivityLogic.groupByDate(visible, DateUtils.today(), now)
            Grouping.CATEGORY -> ActivityLogic.groupByCategory(visible, cats)
        }
        MainUiState(true, groups, visible.size, all.count { !it.completed }, all.size, cats, valid, s.grouping)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState())

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun setFilter(f: ActivityFilter) { filter.value = f }
    fun clearFilters() { filter.value = ActivityFilter() }
    fun setGrouping(g: Grouping) = viewModelScope.launch { settingsRepo.setGrouping(g) }
    fun setTheme(t: ThemeMode) = viewModelScope.launch { settingsRepo.setTheme(t) }
    fun setUse24Hour(v: Boolean) = viewModelScope.launch { settingsRepo.setUse24Hour(v) }

    fun toggleComplete(a: Activity) = viewModelScope.launch {
        if (a.completed) {
            repo.setCompleted(a.id, false)
            return@launch
        }
        val result = repo.setCompleted(a.id, true) ?: return@launch
        announceCompletion(a, result)
    }

    private fun announceCompletion(a: Activity, result: CompletionResult) {
        val text = if (result.nextDate != null) "Completed. Next on ${java.time.LocalDate.ofEpochDay(result.nextDate).format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))}"
        else "Completed"
        _messages.tryEmit(UiMessage(text) { viewModelScope.launch { repo.undoCompletion(result, a) } })
    }

    fun delete(a: Activity) = viewModelScope.launch {
        val snapshot: DeletedActivity = repo.delete(a.id) ?: return@launch
        _messages.tryEmit(UiMessage("Activity deleted") { viewModelScope.launch { repo.restore(snapshot) } })
    }

    /** Saves the editor. Completing a repeating activity from the editor also schedules its next occurrence. */
    fun save(existing: Activity?, draft: ActivityDraft) = viewModelScope.launch {
        val completingNow = draft.completed && existing?.completed != true
        val id = repo.save(existing?.id, if (completingNow) draft.copy(completed = false) else draft)
        if (completingNow) {
            val result = repo.setCompleted(id, true) ?: return@launch
            val saved = activities.value.firstOrNull { it.id == id }
                ?: existing?.copy(recurrence = draft.recurrence, interval = draft.interval, unit = draft.unit)
            if (saved != null) announceCompletion(saved, result)
        }
    }

    fun createCategory(name: String, color: Long, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        onCreated(repo.createCategory(name, color))
    }
    fun updateCategory(id: Long, name: String, color: Long) = viewModelScope.launch { repo.updateCategory(id, name, color) }
    fun deleteCategory(id: Long) = viewModelScope.launch {
        repo.deleteCategory(id)
        filter.value = filter.value.copy(categoryIds = filter.value.categoryIds - id)
    }

    fun schedulerCanExact() = container.scheduler.canScheduleExact()
    fun rescheduleAll() = viewModelScope.launch { container.scheduler.rescheduleAll() }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(container) as T
    }
}
