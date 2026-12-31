package com.sappa.annals.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sappa.annals.AppContainer
import com.sappa.annals.MainActivity
import com.sappa.annals.ui.screens.AttachmentViewerScreen
import com.sappa.annals.ui.screens.BackupScreen
import com.sappa.annals.ui.screens.CalendarScreen
import com.sappa.annals.ui.screens.CategoriesScreen
import com.sappa.annals.ui.screens.DataToolsScreen
import com.sappa.annals.ui.screens.EditorScreen
import com.sappa.annals.ui.screens.EntryDetailScreen
import com.sappa.annals.ui.screens.EntryListScreen
import com.sappa.annals.ui.screens.ExportScreen
import com.sappa.annals.ui.screens.HomeScreen
import com.sappa.annals.ui.screens.LockScreen
import com.sappa.annals.ui.screens.QuickEntrySheet
import com.sappa.annals.ui.screens.RemindersScreen
import com.sappa.annals.ui.screens.SearchScreen
import com.sappa.annals.ui.screens.SecurityScreen
import com.sappa.annals.ui.screens.SettingsScreen
import com.sappa.annals.ui.screens.AppearanceScreen
import com.sappa.annals.ui.screens.StatsScreen
import com.sappa.annals.ui.screens.TagHistoryScreen
import com.sappa.annals.ui.screens.TagsScreen
import com.sappa.annals.ui.screens.TimelineScreen
import com.sappa.annals.ui.screens.AboutScreen
import com.sappa.annals.ui.theme.AnnalsTheme
import kotlinx.coroutines.launch

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("no container") }
val LocalActivity = staticCompositionLocalOf<MainActivity> { error("no activity") }
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("no snackbar") }

private data class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab("timeline", "Journal", Icons.Outlined.Timeline, Icons.Filled.Timeline),
    Tab("calendar", "Calendar", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    Tab("tags", "Tags", Icons.Outlined.Sell, Icons.Filled.Sell),
    Tab("vault", "Vault", Icons.Outlined.Key, Icons.Filled.Key),
    Tab("notes", "Notes", Icons.Outlined.Lightbulb, Icons.Filled.Lightbulb),
    Tab("settings", "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
)

/** Navigation helpers used by every screen. */
class Nav(val controller: NavHostController, val openQuick: () -> Unit) {
    fun back() { controller.popBackStack() }
    fun entry(id: String) = controller.navigate("entry/$id")
    fun editor(id: String) = controller.navigate("editor/$id")
    fun tag(id: String) = controller.navigate("tag/$id")
    fun search(tagId: String? = null, categoryId: String? = null) =
        controller.navigate("search?tag=${tagId ?: ""}&cat=${categoryId ?: ""}")
    fun go(route: String) = controller.navigate(route)
    fun viewer(attachmentId: String) = controller.navigate("viewer/$attachmentId")
    fun tab(route: String) = controller.navigate(route) {
        popUpTo(controller.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("no nav") }

@Composable
fun AnnalsRoot(activity: MainActivity, container: AppContainer) {
    val vm: MainViewModel = viewModel { MainViewModel(container) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val locked by container.lock.locked.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    AnnalsTheme(settings.themeMode, settings.accent) {
        val controller = rememberNavController()
        var showQuick by rememberSaveable { mutableStateOf(false) }
        var fullscreen by rememberSaveable { mutableStateOf(false) }
        val nav = remember(controller) { Nav(controller) { showQuick = true } }
        val scope = rememberCoroutineScope()
        val pending by activity.pendingRoute.collectAsStateWithLifecycle()

        LaunchedEffect(pending, locked) {
            val route = pending ?: return@LaunchedEffect
            if (locked) return@LaunchedEffect
            activity.pendingRoute.value = null
            // Clearing pendingRoute restarts this effect, so the work runs in a scope that survives it.
            scope.launch { when {
                route == "quick" -> showQuick = true
                route == "sample" -> {
                    com.sappa.annals.data.repo.SampleData.insert(container.repo)
                    com.sappa.annals.reminders.ReminderActions.rescheduleAll(activity.application as com.sappa.annals.AnnalsApp)
                }
                route.startsWith("reminder-open/") -> {
                    val r = container.repo.reminders.get(route.removePrefix("reminder-open/"))
                    val noteId = r?.let { com.sappa.annals.ui.screens.noteIdOfReminder(it) }
                    if (noteId != null) { nav.tab("notes"); nav.go("note/$noteId") }
                    else if (r != null) {
                        if (r.entryId != null && container.repo.entries.get(r.entryId) != null) nav.entry(r.entryId)
                        else {
                            // Create a journal entry directly from the reminder.
                            val id = container.repo.newDraft(title = r.title, body = r.note)
                            container.repo.saveReminder(r.copy(entryId = id))
                            nav.editor(id)
                        }
                    }
                }
                route == "home" -> nav.tab("timeline")
                route == "notes-demo" && com.sappa.annals.BuildConfig.DEBUG -> {
                    // Used by automated screenshots only: seeds made-up notes and opens one unlocked.
                    val id = com.sappa.annals.data.repo.SampleData.insertNotes(container.vault)
                    container.vaultSession.unlock()
                    nav.tab("notes"); nav.go("note/$id")
                }
                route == "vault-compact" && com.sappa.annals.BuildConfig.DEBUG -> {
                    // Screenshots only: the compact Vault list.
                    com.sappa.annals.data.repo.SampleData.insertVault(container.vault)
                    container.settings.setVaultCompact(true)
                    container.vaultSession.unlock()
                    nav.tab("vault")
                }
                route == "note-new-check" && com.sappa.annals.BuildConfig.DEBUG -> {
                    // Screenshots only: a new, empty checklist ready for typing.
                    val id = container.vault.createNote("Packing")
                    nav.tab("notes"); nav.go("note/$id?new=check")
                }
                route == "vault-insurance" && com.sappa.annals.BuildConfig.DEBUG -> {
                    // Screenshots only: the sample group that keeps details and documents without sub-groups.
                    com.sappa.annals.data.repo.SampleData.insertVault(container.vault)
                    val id = com.sappa.annals.data.repo.SampleData.insuranceGroup(container.vault)
                    container.vaultSession.unlock()
                    nav.tab("vault"); if (id != null) nav.go("vault/$id?new=0")
                }
                route == "vault-demo" && com.sappa.annals.BuildConfig.DEBUG -> {
                    // Used by automated screenshots only: seeds a made-up Vault group and opens it unlocked.
                    val id = com.sappa.annals.data.repo.SampleData.insertVault(container.vault)
                    container.vaultSession.unlock()
                    nav.tab("vault"); nav.go("vault/$id?new=0")
                }
                route in tabs.map { it.route } -> nav.tab(route)
                route == "editor" -> vm.newDraft { nav.editor(it) }
                else -> runCatching { nav.go(route) }
            } }
        }

        CompositionLocalProvider(LocalContainer provides container, LocalActivity provides activity, LocalNav provides nav, LocalSnackbar provides snackbar) {
            Box(Modifier.fillMaxSize()) {
                val backStack by controller.currentBackStackEntryAsState()
                val currentRoute = backStack?.destination?.route
                val showBar = currentRoute in tabs.map { it.route } && !fullscreen
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbar) },
                    bottomBar = {
                        AnimatedVisibility(showBar, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
                                tabs.forEach { t ->
                                    val selected = currentRoute == t.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { nav.tab(t.route) },
                                        icon = { Icon(if (selected) t.selectedIcon else t.icon, t.label) },
                                        label = { Text(t.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                                    )
                                }
                            }
                        }
                    },
                ) { inner ->
                    NavHost(
                        controller, startDestination = "timeline",
                        modifier = Modifier.padding(bottom = if (showBar) inner.calculateBottomPadding() else androidx.compose.ui.unit.Dp(0f)),
                        enterTransition = { fadeIn(androidx.compose.animation.core.tween(220)) + slideInHorizontally(androidx.compose.animation.core.tween(260)) { it / 12 } },
                        exitTransition = { fadeOut(androidx.compose.animation.core.tween(180)) },
                        popEnterTransition = { fadeIn(androidx.compose.animation.core.tween(220)) },
                        popExitTransition = { fadeOut(androidx.compose.animation.core.tween(180)) + slideOutHorizontally(androidx.compose.animation.core.tween(260)) { it / 12 } },
                    ) {
                        composable("timeline") { TimelineScreen(vm, fullscreen) { fullscreen = it } }
                        composable("tags") { TagsScreen(vm) }
                        composable("calendar") { CalendarScreen(vm) }
                        composable("settings") { SettingsScreen(vm) }
                        composable("notes") { com.sappa.annals.ui.screens.NotesScreen() }
                        composable("vault") { com.sappa.annals.ui.screens.VaultScreen() }
                        composable(
                            "vault/{id}?new={new}",
                            arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("new") { type = NavType.StringType; defaultValue = "0" }),
                        ) { com.sappa.annals.ui.screens.VaultGroupScreen(it.arguments?.getString("id") ?: "", it.arguments?.getString("new") == "1") }
                        composable(
                            "note/{id}?new={new}",
                            arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("new") { type = NavType.StringType; defaultValue = "" }),
                        ) { com.sappa.annals.ui.screens.NoteScreen(it.arguments?.getString("id") ?: "", it.arguments?.getString("new") ?: "") }
                        composable("entry/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                            EntryDetailScreen(vm, it.arguments?.getString("id") ?: "")
                        }
                        composable("editor/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                            EditorScreen(vm, it.arguments?.getString("id") ?: "")
                        }
                        composable("tag/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                            TagHistoryScreen(vm, it.arguments?.getString("id") ?: "")
                        }
                        composable(
                            "search?tag={tag}&cat={cat}",
                            arguments = listOf(
                                navArgument("tag") { type = NavType.StringType; defaultValue = "" },
                                navArgument("cat") { type = NavType.StringType; defaultValue = "" },
                            ),
                        ) {
                            SearchScreen(vm, it.arguments?.getString("tag").orEmpty(), it.arguments?.getString("cat").orEmpty())
                        }
                        composable("viewer/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                            AttachmentViewerScreen(it.arguments?.getString("id") ?: "")
                        }
                        composable(
                            "reminders?entry={entry}",
                            arguments = listOf(navArgument("entry") { type = NavType.StringType; defaultValue = "" }),
                        ) { RemindersScreen(vm, it.arguments?.getString("entry").orEmpty()) }
                        composable("backup") { BackupScreen(vm) }
                        composable("security") { SecurityScreen(vm) }
                        composable("appearance") { AppearanceScreen(vm) }
                        composable(
                            "export?entry={entry}",
                            arguments = listOf(navArgument("entry") { type = NavType.StringType; defaultValue = "" }),
                        ) { ExportScreen(vm, it.arguments?.getString("entry").orEmpty()) }
                        composable("stats") { StatsScreen(vm) }
                        composable("categories") { CategoriesScreen(vm) }
                        composable("datatools") { DataToolsScreen(vm) }
                        composable("about") { AboutScreen() }
                        composable("memories") { com.sappa.annals.ui.screens.MemoriesScreen(vm) }
                        composable("webaccess") { com.sappa.annals.ui.screens.WebAccessScreen() }
                        composable("list/{kind}", arguments = listOf(navArgument("kind") { type = NavType.StringType })) {
                            EntryListScreen(vm, it.arguments?.getString("kind") ?: "favorites")
                        }
                    }
                }

                if (showQuick) {
                    QuickEntrySheet(vm, onDismiss = { showQuick = false }, onSaved = { id ->
                        showQuick = false
                        scope.launch { snackbar.showSnackbar("Entry saved") }
                        nav.entry(id)
                    }, onMore = { id -> showQuick = false; nav.editor(id) })
                }

                AnimatedVisibility(locked, enter = fadeIn(), exit = fadeOut()) {
                    LockScreen(settings.biometricEnabled)
                }
            }
        }
    }
}
