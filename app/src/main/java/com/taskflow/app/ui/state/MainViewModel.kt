package com.taskflow.app.ui.state

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.taskflow.app.AppContainer
import com.taskflow.app.backup.AutoBackupWorker
import com.taskflow.app.backup.BackupPreview
import com.taskflow.app.backup.ParseResult
import com.taskflow.app.backup.RestoreMode
import com.taskflow.app.data.repo.AppSettings
import com.taskflow.app.data.repo.BackupFrequency
import com.taskflow.app.data.repo.CompletionResult
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.EditScope
import com.taskflow.app.domain.Grouping
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.SavedView
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskGroup
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskLogic
import com.taskflow.app.domain.TaskQuery
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TaskView
import com.taskflow.app.domain.ThemeMode
import com.taskflow.app.excel.DuplicateMode
import com.taskflow.app.excel.ImportPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

data class TasksUiState(
    val loaded: Boolean = false,
    val query: TaskQuery = TaskQuery(),
    val groups: List<TaskGroup> = emptyList(),
    val visibleCount: Int = 0,
    val counts: Map<TaskView, Int> = emptyMap(),
    val categories: List<Category> = emptyList(),
    val savedViews: List<SavedView> = emptyList(),
    val activeSavedView: String? = null,
    /** Open tasks per category, priority and schedule, for the chip rows on the home screen. */
    val categoryCounts: Map<Long, Int> = emptyMap(),
    val priorityCounts: Map<Priority, Int> = emptyMap(),
    val scheduledCount: Int = 0,
    val unscheduledCount: Int = 0,
)

/** One-shot message with an optional undo. */
data class UiMessage(val text: String, val undo: (() -> Unit)? = null)

/** A backup file read and verified, waiting for the user to choose how to restore it. */
data class PendingRestore(val preview: BackupPreview, val source: String)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val settingsRepo = container.settings

    val settings: StateFlow<AppSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val tasks: StateFlow<List<TaskItem>> = repo.tasks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories: StateFlow<List<Category>> = repo.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val viewQuery = MutableStateFlow(TaskQuery())
    private val activeSaved = MutableStateFlow<String?>(null)

    /** Re-emits every minute so "overdue" stays accurate while the app is open. */
    private val clock = flow { while (true) { emit(System.currentTimeMillis()); delay(60_000) } }

    val tasksState: StateFlow<TasksUiState> = combine(
        combine(repo.tasks, repo.categories, ::Pair), viewQuery, settingsRepo.settings, activeSaved, clock,
    ) { (all, cats), q0, s, saved, now ->
        val today = DateUtils.today()
        // Drop filters on categories that were deleted.
        val q = q0.copy(
            sort = s.sort, grouping = s.grouping, includeCompleted = s.showCompleted,
            filter = q0.filter.copy(categoryIds = q0.filter.categoryIds.filter { id -> cats.any { it.id == id } }.toSet()),
        )
        val visible = TaskLogic.apply(all, q, today, now)
        val open = all.filter { !it.archived && !it.completed }
        TasksUiState(
            loaded = true, query = q, groups = TaskLogic.group(visible, q.grouping, cats, q.view, today, now),
            visibleCount = visible.size, counts = TaskLogic.counts(all, today, now), categories = cats,
            savedViews = s.savedViews, activeSavedView = saved,
            categoryCounts = open.flatMap { t -> t.categories.map { it.id } }.groupingBy { it }.eachCount(),
            priorityCounts = open.groupingBy { it.priority }.eachCount(),
            scheduledCount = open.count { it.dueDate != null }, unscheduledCount = open.count { it.dueDate == null },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()
    private fun say(text: String, undo: (() -> Unit)? = null) { _messages.tryEmit(UiMessage(text, undo)) }

    // ---------------------------------------------------------------- list state

    fun setView(v: TaskView) { viewQuery.value = viewQuery.value.copy(view = v); activeSaved.value = null }
    fun setSearch(s: String) { viewQuery.value = viewQuery.value.copy(search = s) }
    fun setFilter(f: TaskFilter) { viewQuery.value = viewQuery.value.copy(filter = f); activeSaved.value = null }
    fun clearFilters() { viewQuery.value = viewQuery.value.copy(filter = TaskFilter(), search = ""); activeSaved.value = null }
    fun toggleCategory(id: Long) {
        val f = viewQuery.value.filter
        setFilter(f.copy(categoryIds = if (id in f.categoryIds) f.categoryIds - id else f.categoryIds + id))
    }
    fun togglePriority(p: Priority) {
        val f = viewQuery.value.filter
        setFilter(f.copy(priorities = if (p in f.priorities) f.priorities - p else f.priorities + p))
    }
    fun setScheduled(v: Boolean?) = setFilter(viewQuery.value.filter.copy(scheduled = v))
    fun clearCategories() = setFilter(viewQuery.value.filter.copy(categoryIds = emptySet()))
    fun clearPriorities() = setFilter(viewQuery.value.filter.copy(priorities = emptySet()))
    fun toggleDateGrouping() = viewModelScope.launch {
        settingsRepo.setGrouping(if (settingsRepo.current().grouping == Grouping.DATE) Grouping.NONE else Grouping.DATE)
    }

    fun setGrouping(g: Grouping) = viewModelScope.launch { settingsRepo.setGrouping(g) }
    fun setSort(s: SortField) = viewModelScope.launch { settingsRepo.setSort(s) }

    fun applySavedView(v: SavedView) {
        viewQuery.value = v.query.copy(search = v.query.search)
        activeSaved.value = v.id
        viewModelScope.launch { settingsRepo.setGrouping(v.query.grouping); settingsRepo.setSort(v.query.sort) }
    }

    fun saveCurrentView(name: String) = viewModelScope.launch {
        val s = settingsRepo.current()
        val q = viewQuery.value.copy(sort = s.sort, grouping = s.grouping)
        val v = SavedView(UUID.randomUUID().toString(), name.trim().take(40), q)
        settingsRepo.setSavedViews(s.savedViews + v)
        activeSaved.value = v.id
        say("View \"${v.name}\" saved")
    }

    fun deleteSavedView(id: String) = viewModelScope.launch {
        val s = settingsRepo.current()
        settingsRepo.setSavedViews(s.savedViews.filterNot { it.id == id })
        if (activeSaved.value == id) activeSaved.value = null
    }

    /** Draft carried from quick add into the full editor. */
    var handoff: TaskDraft? = null

    // ---------------------------------------------------------------- task actions

    private fun dateLabel(d: Long) = LocalDate.ofEpochDay(d).format(DateTimeFormatter.ofPattern("EEE, MMM d"))

    private fun announce(result: CompletionResult, skipped: Boolean) {
        val verb = if (skipped) "Skipped" else "Completed"
        val text = result.nextDate?.let { "$verb. Next on ${dateLabel(it)}" } ?: verb
        say(text) { viewModelScope.launch { repo.undoFinish(result) } }
    }

    fun complete(t: TaskItem) = viewModelScope.launch {
        if (t.completed) { repo.setStatus(t.id, TaskStatus.NOT_STARTED); return@launch }
        repo.complete(t.id)?.let { announce(it, false) }
    }

    fun skip(t: TaskItem) = viewModelScope.launch { repo.skip(t.id)?.let { announce(it, true) } }

    fun delete(t: TaskItem, scope: EditScope = EditScope.THIS) = viewModelScope.launch {
        val snap = repo.delete(t.id, scope) ?: return@launch
        val text = when {
            scope == EditScope.SERIES -> "Repeating task deleted"
            snap.generatedId != null -> "Occurrence deleted. The series continues"
            else -> "Task deleted"
        }
        say(text) { viewModelScope.launch { repo.restore(snap) } }
    }

    fun duplicate(t: TaskItem, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        val id = repo.duplicate(t.id, t)
        say("Duplicated")
        onCreated(id)
    }

    fun setImportant(t: TaskItem, v: Boolean) = viewModelScope.launch { repo.setImportant(t.id, v) }

    fun setArchived(t: TaskItem, v: Boolean) = viewModelScope.launch {
        repo.setArchived(t.id, v)
        say(if (v) "Archived" else "Moved back to tasks") { viewModelScope.launch { repo.setArchived(t.id, !v) } }
    }

    fun reschedule(t: TaskItem, date: Long?) = viewModelScope.launch {
        val before = t.dueDate
        repo.reschedule(t.id, date)
        say(date?.let { "Moved to ${dateLabel(it)}" } ?: "Date removed") { viewModelScope.launch { repo.reschedule(t.id, before) } }
    }

    fun toggleSubtask(subtaskId: Long, done: Boolean) = viewModelScope.launch { repo.toggleSubtask(subtaskId, done) }

    fun create(d: TaskDraft, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        val completing = d.status == TaskStatus.COMPLETED
        val id = repo.create(if (completing) d.copy(status = TaskStatus.NOT_STARTED) else d)
        if (completing) repo.complete(id)
        onCreated(id)
    }

    /** Saves an edit. Completing through the editor goes through [complete] so a series moves on. */
    fun save(t: TaskItem, d: TaskDraft, scope: EditScope) = viewModelScope.launch {
        val completing = d.status == TaskStatus.COMPLETED && !t.completed
        repo.update(t.id, if (completing) d.copy(status = t.status) else d, scope)
        if (completing) repo.complete(t.id)?.let { announce(it, false) }
    }

    // ---------------------------------------------------------------- categories

    fun createCategory(name: String, color: Long, icon: String, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        onCreated(repo.createCategory(name, color, icon))
    }
    fun updateCategory(id: Long, name: String, color: Long, icon: String) = viewModelScope.launch { repo.updateCategory(id, name, color, icon) }
    fun deleteCategory(id: Long) = viewModelScope.launch {
        repo.deleteCategory(id)
        val f = viewQuery.value.filter
        viewQuery.value = viewQuery.value.copy(filter = f.copy(categoryIds = f.categoryIds - id))
    }

    // ---------------------------------------------------------------- settings

    fun setTheme(t: ThemeMode) = viewModelScope.launch { settingsRepo.setTheme(t) }
    fun setUse24Hour(v: Boolean) = viewModelScope.launch { settingsRepo.setUse24Hour(v) }
    fun setWeekStart(d: DayOfWeek) = viewModelScope.launch { settingsRepo.setWeekStart(d) }
    fun setSnooze(m: Int) = viewModelScope.launch { settingsRepo.setSnooze(m) }
    fun schedulerCanExact() = container.scheduler.canScheduleExact()
    fun rescheduleAll() = viewModelScope.launch { container.scheduler.rescheduleAll() }

    // ---------------------------------------------------------------- backup & restore

    private val _busy = MutableStateFlow<String?>(null)
    /** Label of a long-running file operation, or null. */
    val busy = _busy.asStateFlow()

    private val _pendingRestore = MutableStateFlow<PendingRestore?>(null)
    val pendingRestore = _pendingRestore.asStateFlow()

    private fun work(label: String, block: suspend () -> Unit) = viewModelScope.launch {
        _busy.value = label
        try { block() } catch (e: Exception) { say(e.message ?: "Something went wrong") } finally { _busy.value = null }
    }

    fun backupTo(uri: Uri) = work("Backing up…") {
        val n = container.backups.writeTo(uri)
        settingsRepo.setLastBackup(System.currentTimeMillis(), "Saved manually")
        say("Backup saved and verified ($n tasks)")
    }

    fun backupNow() = work("Backing up…") {
        container.backups.runAutomaticBackup().fold({ say("Backup saved and verified") }, { say("Backup failed: ${it.message}") })
    }

    fun readBackup(uri: Uri) = work("Checking backup…") {
        when (val r = container.backups.readFrom(uri)) {
            is ParseResult.Ok -> _pendingRestore.value = PendingRestore(r.preview, "Selected file")
            is ParseResult.Invalid -> say(r.reason)
        }
    }

    fun internalBackups(): List<File> = container.backups.internalBackups()

    fun readBackupFile(f: File) = work("Checking backup…") {
        when (val r = container.backups.readFile(f)) {
            is ParseResult.Ok -> _pendingRestore.value = PendingRestore(r.preview, f.name)
            is ParseResult.Invalid -> say(r.reason)
        }
    }

    fun cancelRestore() { _pendingRestore.value = null }

    fun restore(mode: RestoreMode) {
        val p = _pendingRestore.value ?: return
        _pendingRestore.value = null
        work("Restoring…") {
            val s = container.backups.restore(p.preview.data, mode)
            say(
                if (mode == RestoreMode.REPLACE) "Restored ${s.tasks} tasks and ${s.categories} categories"
                else "Merged: ${s.tasks} tasks added" + if (s.skipped > 0) ", ${s.skipped} already here" else ""
            )
        }
    }

    fun setBackupFrequency(f: BackupFrequency, context: android.content.Context) = viewModelScope.launch {
        settingsRepo.setBackupFrequency(f)
        AutoBackupWorker.schedule(context.applicationContext, f)
    }

    fun setBackupFolder(uri: String?) = viewModelScope.launch { settingsRepo.setBackupFolder(uri) }

    fun setExcelFrequency(f: BackupFrequency, context: android.content.Context) = viewModelScope.launch {
        settingsRepo.setExcelFrequency(f)
        com.taskflow.app.backup.AutoExcelWorker.schedule(context.applicationContext, f)
    }
    fun setExcelFolder(uri: String?) = viewModelScope.launch { settingsRepo.setExcelFolder(uri) }
    fun excelExportNow() = work("Exporting…") {
        container.excel.runAutomaticExport(settingsRepo).fold({ say(it) }, { say("Export failed: ${it.message}") })
    }

    // ---------------------------------------------------------------- Excel

    private val _importPreview = MutableStateFlow<ImportPreview?>(null)
    val importPreview = _importPreview.asStateFlow()

    fun exportExcel(uri: Uri) = work("Exporting…") {
        val n = container.excel.export(uri)
        say("Exported $n tasks to Excel")
    }

    fun saveTemplate(uri: Uri) = work("Saving template…") {
        container.excel.writeTemplate(uri)
        say("Sample template saved")
    }

    fun readExcel(uri: Uri, onReady: () -> Unit) = work("Reading spreadsheet…") {
        _importPreview.value = container.excel.preview(uri)
        onReady()
    }

    fun cancelImport() { _importPreview.value = null }

    fun runImport(mode: DuplicateMode, onDone: () -> Unit) {
        val p = _importPreview.value ?: return
        work("Importing…") {
            val r = container.excel.import(p, mode)
            _importPreview.value = null
            say("Import finished: ${r.message}")
            onDone()
        }
    }

    // ---------------------------------------------------------------- habits & modules

    val habits: StateFlow<List<com.taskflow.app.domain.Habit>> =
        container.habits.habits.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun tapHabit(id: Long, day: Long = DateUtils.today()) = viewModelScope.launch { container.habits.tap(id, day) }
    fun setHabitCount(id: Long, day: Long, count: Int) = viewModelScope.launch { container.habits.setCount(id, day, count) }
    fun createHabit(d: com.taskflow.app.data.repo.HabitDraft) = viewModelScope.launch { container.habits.create(d); say("Habit added") }
    fun updateHabit(id: Long, d: com.taskflow.app.data.repo.HabitDraft) = viewModelScope.launch { container.habits.update(id, d) }
    fun archiveHabit(id: Long, archived: Boolean): kotlinx.coroutines.Job = viewModelScope.launch {
        container.habits.setArchived(id, archived)
        say(if (archived) "Habit paused" else "Habit resumed", undo = { archiveHabit(id, !archived); Unit })
    }
    fun deleteHabit(id: Long) = viewModelScope.launch { container.habits.delete(id); say("Habit deleted") }

    fun setModules(tasks: Boolean, habits: Boolean) = viewModelScope.launch {
        if (!tasks && !habits) { say("Keep at least one of Tasks or Habits on"); return@launch }
        settingsRepo.setModules(tasks, habits)
    }
    fun setAgenda(on: Boolean) = viewModelScope.launch { settingsRepo.setAgenda(on) }
    fun setShowCompleted(on: Boolean) = viewModelScope.launch { settingsRepo.setShowCompleted(on) }
    fun setAccent(a: com.taskflow.app.domain.AccentColor) = viewModelScope.launch { settingsRepo.setAccent(a) }
    fun setReminderLead(m: Int) = viewModelScope.launch { settingsRepo.setReminderLead(m) }
    fun setCompact(v: Boolean) = viewModelScope.launch { settingsRepo.setCompact(v) }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(container) as T
    }
}
