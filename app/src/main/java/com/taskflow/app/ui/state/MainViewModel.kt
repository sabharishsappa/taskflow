package com.taskflow.app.ui.state

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.taskflow.app.AppContainer
import com.taskflow.app.data.repo.AppSettings
import com.taskflow.app.data.repo.SavedView
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.CompletionFilter
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.SortOption
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskQuery
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TaskViewMode
import com.taskflow.app.domain.ThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

data class UiMessage(val text: String, val actionLabel: String? = null, val action: (suspend () -> Unit)? = null)

data class CategoryCount(val category: Category?, val count: Int)

data class DashboardState(
    val active: Int = 0,
    val completedToday: Int = 0,
    val pending: Int = 0,
    val overdueCount: Int = 0,
    val inProgressCount: Int = 0,
    val completionRate: Float = 0f,
    val completedTotal: Int = 0,
    val total: Int = 0,
    val today: List<TaskItem> = emptyList(),
    val upcoming: List<TaskItem> = emptyList(),
    val overdue: List<TaskItem> = emptyList(),
    val inProgress: List<TaskItem> = emptyList(),
    val highPriority: List<TaskItem> = emptyList(),
    val recentlyCompleted: List<TaskItem> = emptyList(),
    val distribution: List<CategoryCount> = emptyList(),
    val weekly: List<Pair<LocalDate, Int>> = emptyList(),
    val loaded: Boolean = false,
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val settingsRepo = container.settings

    val settings: StateFlow<AppSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val allTasks: StateFlow<List<TaskItem>> = repo.tasks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories: StateFlow<List<Category>> = repo.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val savedViews: StateFlow<List<SavedView>> = repo.savedViews.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _filter = MutableStateFlow(TaskFilter())
    val filter: StateFlow<TaskFilter> = _filter
    private val _sort = MutableStateFlow<SortOption?>(null)
    private val _viewMode = MutableStateFlow<TaskViewMode?>(null)

    val sort: StateFlow<SortOption> = combine(_sort, settings) { s, prefs -> s ?: prefs?.defaultSort ?: SortOption() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SortOption())
    val viewMode: StateFlow<TaskViewMode> = combine(_viewMode, settings) { v, prefs -> v ?: prefs?.defaultView ?: TaskViewMode.LIST }
        .stateIn(viewModelScope, SharingStarted.Eagerly, TaskViewMode.LIST)

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    /** Top-level, non-archived tasks after the shared filter and sort. Used by list, board and timeline. */
    val visibleTasks: StateFlow<List<TaskItem>> = combine(allTasks, filter, sort, settings) { tasks, f, s, prefs ->
        val showCompleted = prefs?.showCompleted ?: true
        val explicitClosed = f.completion == CompletionFilter.COMPLETED || f.statuses.any { it.isClosed }
        TaskQuery.apply(
            tasks.filter { it.parentId == null && !it.archived && (showCompleted || explicitClosed || !it.status.isClosed) },
            f, s,
        ).sortedBy { it.status.isClosed } // open work first; stable, so the chosen order is kept within each group
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Tasks shown on the calendar: includes dated subtasks so independent subtask deadlines are visible. */
    val calendarTasks: StateFlow<List<TaskItem>> = combine(allTasks, filter, sort) { tasks, f, s ->
        TaskQuery.apply(tasks.filter { !it.archived && it.dueDate != null }, f, s)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val subtasksByParent: StateFlow<Map<Long, List<TaskItem>>> = allTasks.map { tasks ->
        tasks.filter { it.parentId != null }.groupBy { it.parentId!! }.mapValues { (_, v) -> v.sortedWith(compareBy({ it.position }, { it.id })) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val archivedTasks: StateFlow<List<TaskItem>> = allTasks.map { list -> list.filter { it.archived && it.parentId == null }.sortedByDescending { it.updatedAt } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dashboard: StateFlow<DashboardState> = allTasks.map { buildDashboard(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, DashboardState())

    private fun buildDashboard(all: List<TaskItem>): DashboardState {
        val today = DateUtils.today()
        val now = System.currentTimeMillis()
        val tasks = all.filter { it.parentId == null && !it.archived }
        val open = tasks.filter { !it.status.isClosed }
        val overdue = open.filter { DateUtils.isOverdue(it, now) }
        val byDue = TaskQuery.comparator(SortOption())
        val counted = tasks.filter { it.status != TaskStatus.CANCELLED }
        val completedAll = all.filter { !it.archived && it.parentId == null && it.completedAt != null && it.status == TaskStatus.COMPLETED }
        val weekly = (6 downTo 0).map { back ->
            val day = LocalDate.now().minusDays(back.toLong())
            day to completedAll.count { DateUtils.epochDayOfMillis(it.completedAt!!) == day.toEpochDay() }
        }
        val dist = open.groupBy { it.category?.id }
            .map { (_, items) -> CategoryCount(items.first().category, items.size) }
            .sortedByDescending { it.count }
        return DashboardState(
            active = open.size,
            completedToday = completedAll.count { DateUtils.epochDayOfMillis(it.completedAt!!) == today },
            pending = open.count { it.status == TaskStatus.NOT_STARTED || it.status == TaskStatus.ON_HOLD },
            overdueCount = overdue.size,
            inProgressCount = open.count { it.status == TaskStatus.IN_PROGRESS },
            completionRate = if (counted.isEmpty()) 0f else counted.count { it.status == TaskStatus.COMPLETED }.toFloat() / counted.size,
            completedTotal = counted.count { it.status == TaskStatus.COMPLETED },
            total = counted.size,
            today = tasks.filter { it.dueDate == today && it.status != TaskStatus.CANCELLED }
                .sortedWith(compareBy<TaskItem>({ it.status == TaskStatus.COMPLETED }, { it.dueTime ?: Int.MAX_VALUE })),
            upcoming = open.filter { it.dueDate != null && it.dueDate > today && it.dueDate <= today + 7 }.sortedWith(byDue),
            overdue = overdue.sortedWith(byDue),
            inProgress = open.filter { it.status == TaskStatus.IN_PROGRESS }.sortedWith(byDue),
            highPriority = open.filter { it.priority == Priority.HIGH || it.priority == Priority.URGENT }
                .sortedWith(compareByDescending<TaskItem> { it.priority.level }.then(byDue)),
            recentlyCompleted = completedAll.sortedByDescending { it.completedAt }.take(5),
            distribution = dist,
            weekly = weekly,
            loaded = true,
        )
    }

    // ------------------------------------------------------------ filter state

    fun setQuery(q: String) = _filter.update { it.copy(query = q) }
    fun setFilter(f: TaskFilter) { _filter.value = f }
    fun clearFilters() { _filter.value = TaskFilter(query = _filter.value.query) }
    fun setSort(s: SortOption) { _sort.value = s }
    fun setViewMode(v: TaskViewMode) { _viewMode.value = v }
    fun filterByCategory(id: Long) { _filter.value = TaskFilter(categoryIds = setOf(id)) }
    fun applyPreset(f: TaskFilter) { _filter.value = f }

    private inline fun MutableStateFlow<TaskFilter>.update(block: (TaskFilter) -> TaskFilter) { value = block(value) }

    // ----------------------------------------------------------------- actions

    private fun launchSafe(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() } catch (e: Exception) { _messages.emit(UiMessage(e.message ?: "Something went wrong")) }
    }

    fun toggleComplete(task: TaskItem) = launchSafe {
        repo.toggleComplete(task.id)
        if (task.status != TaskStatus.COMPLETED) {
            _messages.emit(UiMessage("Completed \"${task.title}\"", "Undo") { repo.setStatus(task.id, task.status) })
        }
    }

    fun setStatus(task: TaskItem, status: TaskStatus) = launchSafe { repo.setStatus(task.id, status) }

    fun delete(task: TaskItem) = launchSafe {
        val snapshot = repo.delete(task.id) ?: return@launchSafe
        _messages.emit(UiMessage("Task deleted", "Undo") { repo.restore(snapshot) })
    }

    fun duplicate(task: TaskItem) = launchSafe {
        repo.duplicate(task.id)
        _messages.emit(UiMessage("Task duplicated"))
    }

    fun setArchived(task: TaskItem, archived: Boolean) = launchSafe {
        repo.setArchived(task.id, archived)
        _messages.emit(
            if (archived) UiMessage("Task archived", "Undo") { repo.setArchived(task.id, false) }
            else UiMessage("Task restored")
        )
    }

    fun reschedule(task: TaskItem, date: Long?, time: Int?) = launchSafe {
        repo.reschedule(task.id, date, time ?: task.dueTime)
        _messages.emit(UiMessage("Rescheduled"))
    }

    fun createCategory(name: String, color: Long, icon: String) = launchSafe { repo.createCategory(name, color, icon) }
    fun updateCategory(c: Category) = launchSafe { repo.updateCategory(c) }
    fun deleteCategory(c: Category) = launchSafe {
        repo.deleteCategory(c.id)
        _messages.emit(UiMessage("Category \"${c.name}\" deleted. Its tasks are now uncategorized."))
    }

    fun saveCurrentView(name: String) = launchSafe {
        repo.saveView(name, _filter.value)
        _messages.emit(UiMessage("Saved view \"$name\""))
    }
    fun deleteView(v: SavedView) = launchSafe { repo.deleteView(v.id) }

    // ---------------------------------------------------------------- settings

    fun setTheme(v: ThemeMode) = launchSafe { settingsRepo.setTheme(v) }
    fun setDefaultView(v: TaskViewMode) = launchSafe { settingsRepo.setDefaultView(v); _viewMode.value = null }
    fun setDefaultSort(v: SortOption) = launchSafe { settingsRepo.setDefaultSort(v); _sort.value = null }
    fun setWeekStart(v: DayOfWeek) = launchSafe { settingsRepo.setWeekStart(v) }
    fun setDatePattern(v: String) = launchSafe { settingsRepo.setDatePattern(v) }
    fun setUse24Hour(v: Boolean) = launchSafe { settingsRepo.setUse24Hour(v) }
    fun setShowCompleted(v: Boolean) = launchSafe { settingsRepo.setShowCompleted(v) }
    fun setReminderOffset(v: Int) = launchSafe { settingsRepo.setReminderOffset(v) }
    fun setSnooze(v: Int) = launchSafe { settingsRepo.setSnooze(v) }
    fun setNotifications(v: Boolean) = launchSafe { settingsRepo.setNotifications(v); container.scheduler.rescheduleAll() }
    fun setDueNotifications(v: Boolean) = launchSafe { settingsRepo.setDueNotifications(v); container.scheduler.rescheduleAll() }
    fun setDigest(v: Boolean) = launchSafe { settingsRepo.setDigest(v); container.scheduler.scheduleDigest() }
    fun setDigestMinutes(v: Int) = launchSafe { settingsRepo.setDigestMinutes(v); container.scheduler.rescheduleAll() }
    fun refreshAlarms() = launchSafe { container.scheduler.rescheduleAll() }

    // ------------------------------------------------------------------ backup

    fun exportBackup(uri: Uri) = launchSafe {
        val n = container.backup.exportJson(uri)
        _messages.emit(UiMessage("Backup saved ($n tasks)"))
    }

    fun importBackup(uri: Uri) = launchSafe {
        val n = container.backup.importJson(uri)
        _messages.emit(UiMessage("Restored $n tasks from backup"))
    }

    fun exportCsv(uri: Uri) = launchSafe {
        val n = container.backup.exportCsv(uri)
        _messages.emit(UiMessage("Exported $n tasks to CSV"))
    }

    fun loadSampleData() = launchSafe {
        repo.seedSampleData()
        _messages.emit(UiMessage("Sample tasks added"))
    }

    fun message(text: String) = launchSafe { _messages.emit(UiMessage(text)) }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(container) as T
    }
}
