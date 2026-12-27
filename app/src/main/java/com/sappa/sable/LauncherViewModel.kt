package com.sappa.sable

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sappa.sable.apps.AppRole
import com.sappa.sable.apps.AppSearch
import com.sappa.sable.apps.AppSorter
import com.sappa.sable.apps.IconLoader
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.AppKey
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.DrawerSort
import com.sappa.sable.model.LauncherAction
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.Library
import com.sappa.sable.model.Usage
import com.sappa.sable.system.AppShortcut
import com.sappa.sable.system.Inbox
import com.sappa.sable.system.InboxItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One line of the app drawer. */
@Immutable
sealed interface DrawerRow {
    val id: String

    data class Heading(val kind: Kind) : DrawerRow {
        override val id get() = "heading-$kind"
    }

    /** [section] keeps ids unique, since an app can be both recent and in the full list. */
    data class App(val entry: AppEntry, val section: Kind) : DrawerRow {
        override val id = "$section-${entry.key}"
    }

    enum class Kind { RECENT, FREQUENT, ALL }
}

@Immutable
data class DrawerContent(
    val query: String = "",
    val rows: List<DrawerRow> = emptyList(),
    /** Letters for the side index, each with the position of its first row. */
    val index: List<Pair<String, Int>> = emptyList(),
) {
    val firstMatch: AppEntry? get() = rows.firstNotNullOfOrNull { (it as? DrawerRow.App)?.entry }
}

/** An app of the keypad phone. [role] picks its picture, and is null if the app has none of the usual jobs. */
@Immutable
data class PhoneApp(val entry: AppEntry, val role: AppRole?)

/** A notification together with the app it came from. */
@Immutable
data class Notice(val item: InboxItem, val app: AppEntry)

/** State and actions for every screen. The two activities each have their own copy over the same data. */
class LauncherViewModel(private val container: AppContainer) : ViewModel() {
    private val store = container.store
    private val system = container.system

    val icons: IconLoader get() = container.icons

    /** Null until the stored settings have been read, so that no screen flashes the defaults. */
    val settings: StateFlow<LauncherSettings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val catalog: StateFlow<Catalog> = container.apps.catalog

    /** The keypad phone's apps with a picture for its screen. */
    val phoneApps: StateFlow<List<PhoneApp>> = catalog
        .map { catalog -> catalog.phone.map { PhoneApp(it, container.roles.of(it.key.packageName)) } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val inbox: Inbox get() = container.inbox

    /** Notifications of the keypad phone's own apps, newest first. The others are never shown. */
    val notices: StateFlow<List<Notice>> = combine(container.inbox.items, catalog) { items, catalog ->
        items.values
            .mapNotNull { item ->
                catalog.phone.firstOrNull { it.key.packageName == item.packageName && it.key.user == item.user }
                    ?.let { Notice(item, it) }
            }
            .sortedByDescending { it.item.time }
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var query by mutableStateOf("")
        private set

    private data class DrawerOptions(
        val sort: DrawerSort,
        val recent: Boolean,
        val frequent: Boolean,
        val searchHidden: Boolean,
    )

    private val options = settings.filterNotNull()
        .map { DrawerOptions(it.drawerSort, it.showRecent, it.showFrequent, it.searchHidden) }
        .distinctUntilChanged()

    private val order = store.library.map { it.order }.distinctUntilChanged()

    val drawer: StateFlow<DrawerContent> =
        combine(catalog, options, order, store.usage, snapshotFlow { query }, ::buildDrawer)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, DrawerContent())

    private val _onlyMatch = Channel<AppEntry>(Channel.CONFLATED)

    /** The one app left after typing, when opening it straight away is turned on. */
    val onlyMatch: Flow<AppEntry> = _onlyMatch.receiveAsFlow()

    init {
        viewModelScope.launch { watchForOnlyMatch() }
    }

    fun search(text: String) {
        query = text
    }

    // region Opening things

    fun open(key: AppKey) {
        val current = settings.value ?: return
        // A pinned app may have moved to a new activity in an update.
        val target = catalog.value.find(key)?.key ?: key
        if (system.open(target, current.animations) && current.usesLaunchCounts) {
            viewModelScope.launch { store.recordLaunch(target) }
        }
    }

    fun open(shortcut: AppShortcut) {
        system.open(shortcut, animate())
    }

    fun dial(number: String) {
        system.dial(number, animate())
    }

    fun open(notice: Notice) {
        // Some notifications have nothing to open, so their app is opened instead.
        if (!container.inbox.open(notice.item)) open(notice.app.key)
    }

    fun clear(notice: Notice) = container.inbox.clear(notice.item)

    /** Runs everything except the actions that belong to the launcher's own screens. */
    fun run(action: LauncherAction) {
        when (action) {
            is LauncherAction.OpenApp -> open(action.key)
            is LauncherAction.System -> system.run(action, animate())
        }
    }

    fun searchWeb(text: String) {
        system.searchWeb(text.trim(), animate())
    }

    fun showInfo(app: AppEntry) {
        system.showAppInfo(app)
    }

    fun uninstall(app: AppEntry) {
        system.uninstall(app)
    }

    suspend fun shortcuts(app: AppEntry): List<AppShortcut> =
        withContext(Dispatchers.IO) { system.shortcuts(app) }

    private fun animate() = settings.value?.animations ?: true

    // endregion

    // region Choices about apps

    fun pin(app: AppEntry) = updateLibrary { it.pin(app.key) }

    fun unpin(app: AppEntry) = updateLibrary { library ->
        // The stored key can be an older activity of the same app, so remove what is shown for it.
        library.favourites
            .filter { Catalog.resolve(it, catalog.value.visible)?.key == app.key }
            .fold(library.unpin(app.key)) { next, key -> next.unpin(key) }
    }

    fun reorderFavourites(apps: List<AppEntry>) = updateLibrary { library ->
        val shown = apps.map { it.key }
        // Pinned apps that are away for now, such as paused work apps, stay pinned.
        val away = library.favourites.filter { Catalog.resolve(it, catalog.value.visible) == null }
        library.copy(favourites = shown + away)
    }

    fun togglePhoneApp(key: AppKey) = updateLibrary { it.togglePhoneApp(key) }

    fun choosePhoneApps(keys: List<AppKey>) =
        updateLibrary { it.copy(phoneApps = keys.take(Library.MAX_PHONE_APPS)) }

    /** The app that makes calls. The keypad phone always has it. */
    fun phoneApp(catalog: Catalog): AppEntry? {
        val dialler = container.roles.dialler ?: return null
        return (catalog.visible + catalog.hidden)
            .firstOrNull { it.key.packageName == dialler && !it.isOtherProfile }
    }

    fun hide(app: AppEntry) = updateLibrary { it.hide(app.key) }

    fun restore(app: AppEntry) = updateLibrary { it.restore(app.key) }

    /** Puts the app back exactly where it was, for "Undo" after hiding. */
    fun undoHide(app: AppEntry, position: Int) = updateLibrary { library ->
        val shown = library.restore(app.key)
        if (position < 0 || app.key in shown.favourites) {
            shown
        } else {
            val favourites = shown.favourites.toMutableList()
            favourites.add(position.coerceAtMost(favourites.size), app.key)
            shown.copy(favourites = favourites)
        }
    }

    fun rename(app: AppEntry, name: String?) =
        updateLibrary { it.rename(app.key, name?.takeIf { text -> text.trim() != app.originalLabel }) }

    fun reorderDrawer(apps: List<AppEntry>) = updateLibrary { it.copy(order = apps.map { app -> app.key }) }

    private fun updateLibrary(change: (Library) -> Library) {
        viewModelScope.launch { store.updateLibrary(change) }
    }

    // endregion

    fun update(change: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch {
            var countsNoLongerUsed = false
            store.updateSettings { before ->
                change(before).also { countsNoLongerUsed = before.usesLaunchCounts && !it.usesLaunchCounts }
            }
            // Turning off the last feature that uses launch counts also deletes them.
            if (countsNoLongerUsed) store.clearUsage()
        }
    }

    fun saveBackup(target: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(container.backup.save(target)) }
    }

    fun loadBackup(source: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(container.backup.load(source)) }
    }

    /** All visible apps in the user's own order, for the screen that edits it. */
    val customOrder: StateFlow<List<AppEntry>> =
        combine(catalog, order) { catalog, order ->
            AppSorter.sort(catalog.visible, DrawerSort.CUSTOM, order, emptyMap(), 0L)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun buildDrawer(
        catalog: Catalog,
        options: DrawerOptions,
        order: List<AppKey>,
        usage: Map<AppKey, Usage>,
        query: String,
    ): DrawerContent {
        if (query.isNotBlank()) {
            val pool = if (options.searchHidden) catalog.visible + catalog.hidden else catalog.visible
            val rows = AppSearch.filter(pool, query).map { DrawerRow.App(it, DrawerRow.Kind.ALL) }
            return DrawerContent(query, rows)
        }

        val now = System.currentTimeMillis()
        val sorted = AppSorter.sort(catalog.visible, options.sort, order, usage, now)
        val rows = buildList {
            fun section(kind: DrawerRow.Kind, apps: List<AppEntry>) {
                if (apps.isEmpty()) return
                add(DrawerRow.Heading(kind))
                apps.mapTo(this) { DrawerRow.App(it, kind) }
            }
            if (options.recent) section(DrawerRow.Kind.RECENT, AppSorter.recent(catalog.visible, usage, SHORT_LIST))
            if (options.frequent) {
                section(DrawerRow.Kind.FREQUENT, AppSorter.frequent(catalog.visible, usage, now, SHORT_LIST))
            }
            if (isNotEmpty()) add(DrawerRow.Heading(DrawerRow.Kind.ALL))
            sorted.mapTo(this) { DrawerRow.App(it, DrawerRow.Kind.ALL) }
        }
        val byName = options.sort == DrawerSort.NAME || options.sort == DrawerSort.NAME_REVERSED
        return DrawerContent(query, rows, if (byName) indexOf(rows) else emptyList())
    }

    private fun indexOf(rows: List<DrawerRow>): List<Pair<String, Int>> {
        val seen = LinkedHashMap<String, Int>()
        rows.forEachIndexed { position, row ->
            if (row is DrawerRow.App && row.section == DrawerRow.Kind.ALL) {
                seen.putIfAbsent(AppSorter.indexLetter(row.entry.label), position)
            }
        }
        return seen.toList()
    }

    /** Waits for a pause in typing, so an app never opens in the middle of a word. */
    private suspend fun watchForOnlyMatch() {
        drawer.collectLatest { content ->
            if (settings.value?.autoLaunch != true || content.query.trim().length < MIN_AUTO_QUERY) return@collectLatest
            val only = content.rows.singleOrNull() as? DrawerRow.App ?: return@collectLatest
            delay(AUTO_LAUNCH_PAUSE_MS)
            if (query == content.query) _onlyMatch.send(only.entry)
        }
    }

    companion object {
        private const val SHORT_LIST = 5
        private const val MIN_AUTO_QUERY = 2
        private const val AUTO_LAUNCH_PAUSE_MS = 250L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { LauncherViewModel((this[APPLICATION_KEY] as SableApp).container) }
        }
    }
}
