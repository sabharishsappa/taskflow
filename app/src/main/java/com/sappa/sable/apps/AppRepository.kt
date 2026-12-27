package com.sappa.sable.apps

import com.sappa.sable.data.DataStoreManager
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.Library
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Joins the installed apps with the user's choices about them. */
class AppRepository(
    private val discovery: AppDiscoveryManager,
    private val store: DataStoreManager,
    private val defaults: DefaultFavourites,
    private val scope: CoroutineScope,
) {
    val catalog: StateFlow<Catalog> =
        combine(discovery.apps.filterNotNull(), store.library, ::build)
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(scope, SharingStarted.Eagerly, Catalog())

    fun start() {
        discovery.start()
        scope.launch {
            discovery.removed.collect { (packageName, user) ->
                store.updateLibrary { it.without(packageName, user) }
            }
        }
        scope.launch(Dispatchers.Default) { chooseFirstFavourites() }
    }

    /** On the very first run, the home screen starts with a few everyday apps instead of nothing. */
    private suspend fun chooseFirstFavourites() {
        combine(discovery.apps, discovery.isFresh, store.library) { apps, fresh, library ->
            if (fresh && !library.seeded) apps else null
        }.filterNotNull().distinctUntilChanged().collect { apps ->
            val chosen = defaults.choose(apps.map { it.key })
            store.updateLibrary { library ->
                when {
                    library.seeded -> library
                    library.favourites.isEmpty() -> library.copy(favourites = chosen, seeded = true)
                    else -> library.copy(seeded = true)
                }
            }
        }
    }

    private fun build(installed: List<InstalledApp>, library: Library): Catalog {
        val entries = AppSorter.byName(
            installed.map { app ->
                val label = library.names[app.key] ?: app.label
                AppEntry(
                    key = app.key,
                    label = label,
                    originalLabel = app.label,
                    isSystem = app.isSystem,
                    isOtherProfile = app.isOtherProfile,
                    installedAt = app.installedAt,
                    revision = app.revision,
                    search = SearchText.of(label, app.label),
                )
            },
        )
        val (hidden, visible) = entries.partition { it.key in library.hidden }
        return Catalog(
            visible = visible,
            hidden = hidden,
            favourites = library.favourites.mapNotNull { Catalog.resolve(it, visible) }.distinctBy { it.key },
            phone = library.phoneApps.mapNotNull { Catalog.resolve(it, entries) }.distinctBy { it.key },
            isLoaded = true,
        )
    }
}
