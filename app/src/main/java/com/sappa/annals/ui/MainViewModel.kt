package com.sappa.annals.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sappa.annals.AppContainer
import com.sappa.annals.core.time.DateStyle
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.data.db.EntrySummary
import com.sappa.annals.data.db.ReminderEntity
import com.sappa.annals.data.db.TagEntity
import com.sappa.annals.data.db.TagWithCount
import com.sappa.annals.data.prefs.AppSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** State shared by the main tabs. Room flows keep everything live after any change. */
class MainViewModel(val c: AppContainer) : ViewModel() {
    private fun <T> StateFlowOf(flow: kotlinx.coroutines.flow.Flow<T>, initial: T): StateFlow<T> =
        flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val settings: StateFlow<AppSettings> = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val categories: StateFlow<List<CategoryEntity>> = StateFlowOf(c.repo.categories.observeAll(), emptyList())
    val categoryMap: StateFlow<Map<String, CategoryEntity>> = StateFlowOf(c.repo.categories.observeAll().map { l -> l.associateBy { it.id } }, emptyMap())
    val tags: StateFlow<List<TagEntity>> = StateFlowOf(c.repo.tags.observeAll(), emptyList())
    val tagMap: StateFlow<Map<String, TagEntity>> = StateFlowOf(c.repo.tags.observeAll().map { l -> l.associateBy { it.id } }, emptyMap())
    val tagCounts: StateFlow<List<TagWithCount>> = StateFlowOf(c.repo.tags.withCounts(), emptyList())

    val timeline: StateFlow<List<EntrySummary>?> = StateFlowOf(c.repo.entries.timeline(), null)
    val recent: StateFlow<List<EntrySummary>> = StateFlowOf(c.repo.entries.recentlyAdded(6), emptyList())
    val accessed: StateFlow<List<EntrySummary>> = StateFlowOf(c.repo.entries.recentlyAccessed(6), emptyList())
    val pinned: StateFlow<List<EntrySummary>> = StateFlowOf(c.repo.entries.pinned(), emptyList())
    val drafts: StateFlow<List<EntrySummary>> = StateFlowOf(c.repo.entries.drafts(), emptyList())
    val activeReminders: StateFlow<List<ReminderEntity>> = StateFlowOf(c.repo.reminders.observeActive(), emptyList())
    val entryCount: StateFlow<Int> = StateFlowOf(c.repo.entries.countActive(), 0)

    fun dateText(epochDay: Long): String = settings.value.dateStyle.format(LocalDate.ofEpochDay(epochDay))
    val dateStyle: DateStyle get() = settings.value.dateStyle

    fun quickAdd(title: String, date: LocalDate, time: Int?, categoryId: String?, tagNames: List<String>, body: String, done: (String) -> Unit) {
        viewModelScope.launch {
            val ids = tagNames.mapNotNull { c.repo.getOrCreateTag(it)?.id }
            val id = c.repo.quickAdd(title, date, time, categoryId, ids, body)
            done(id)
        }
    }

    fun newDraft(date: LocalDate = LocalDate.now(), title: String = "", body: String = "", done: (String) -> Unit) {
        viewModelScope.launch { done(c.repo.newDraft(title = title, date = date, body = body)) }
    }

    fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
