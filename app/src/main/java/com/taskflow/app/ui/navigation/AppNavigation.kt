package com.taskflow.app.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.TaskView
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.screens.calendar.CalendarScreen
import com.taskflow.app.ui.screens.categories.CategoriesScreen
import com.taskflow.app.ui.screens.detail.TaskDetailScreen
import com.taskflow.app.ui.screens.settings.ImportScreen
import com.taskflow.app.ui.screens.settings.SettingsScreen
import com.taskflow.app.ui.screens.tasks.ArchiveScreen
import com.taskflow.app.ui.screens.tasks.CategoryTasksScreen
import com.taskflow.app.ui.screens.tasks.QuickAddSheet
import com.taskflow.app.ui.screens.tasks.TasksScreen
import com.taskflow.app.ui.state.MainViewModel
import java.time.DayOfWeek

private enum class Tab(val label: String, val on: ImageVector, val off: ImageVector) {
    TASKS("Tasks", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt),
    CALENDAR("Calendar", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    CATEGORIES("Categories", Icons.Rounded.Category, Icons.Outlined.Category),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

/** What the quick-add sheet should start with; null when closed. */
private data class QuickAdd(val date: Long?, val category: Long?)

@Composable
fun AppNavigation(viewModel: MainViewModel, pendingTaskId: Long?, onPendingTaskConsumed: () -> Unit) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    var quickAdd by remember { mutableStateOf<QuickAdd?>(null) }
    var tab by rememberSaveable { mutableStateOf(Tab.TASKS) }
    var calendarDay by rememberSaveable { mutableStateOf(DateUtils.today()) }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val onHome = route == null || route == "home"
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val prefs = viewModel.settings.collectAsStateWithLifecycle().value
    val busy by viewModel.busy.collectAsStateWithLifecycle()

    fun openTask(id: Long) = nav.navigate("task/$id") { launchSingleTop = true }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { m ->
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(m.text, actionLabel = if (m.undo != null) "Undo" else null, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) m.undo?.invoke()
        }
    }
    LaunchedEffect(pendingTaskId) {
        if (pendingTaskId != null) { openTask(pendingTaskId); onPendingTaskConsumed() }
    }

    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = nav, startDestination = "home",
            enterTransition = { fadeIn(tween(160)) + slideInHorizontally(tween(220)) { it / 12 } },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(160)) },
            popExitTransition = { fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { it / 12 } },
        ) {
            composable("home") {
                Home(
                    viewModel, tab, onTab = { tab = it }, calendarDay = calendarDay, onCalendarDay = { calendarDay = it },
                    onOpenTask = ::openTask,
                    onAdd = {
                        quickAdd = when (tab) {
                            Tab.CALENDAR -> QuickAdd(calendarDay, null)
                            else -> QuickAdd(if (viewModel.tasksState.value.query.view == TaskView.TODAY) DateUtils.today() else null, null)
                        }
                    },
                    onOpenCategory = { nav.navigate("category/$it") },
                    onOpenArchive = { nav.navigate("archive") },
                    onOpenImport = { nav.navigate("import") { launchSingleTop = true } },
                )
            }
            composable(
                "task/{id}?date={date}&cat={cat}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("date") { type = NavType.LongType; defaultValue = Long.MIN_VALUE },
                    navArgument("cat") { type = NavType.LongType; defaultValue = 0L },
                ),
            ) { e ->
                val a = e.arguments!!
                TaskDetailScreen(
                    viewModel, a.getLong("id"), a.getLong("date").takeIf { it != Long.MIN_VALUE }, a.getLong("cat").takeIf { it > 0 },
                    onClose = { nav.popBackStack() },
                    onOpenTask = { id -> nav.popBackStack(); openTask(id) },
                )
            }
            composable("category/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                val id = e.arguments!!.getLong("id")
                CategoryTasksScreen(viewModel, id, onBack = { nav.popBackStack() }, onOpenTask = ::openTask, onAdd = { quickAdd = QuickAdd(null, id) })
            }
            composable("archive") { ArchiveScreen(viewModel, onBack = { nav.popBackStack() }, onOpenTask = ::openTask) }
            composable("import") { ImportScreen(viewModel, onClose = { nav.popBackStack() }) }
        }

        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (onHome) 80.dp else 76.dp),
        )
    }

    quickAdd?.let { q ->
        QuickAddSheet(
            categories = categories, initialDate = q.date, initialCategory = q.category, weekStart = prefs?.weekStart ?: DayOfWeek.MONDAY,
            onAdd = { viewModel.create(it) },
            onMoreDetails = { d -> viewModel.handoff = d; nav.navigate("task/0") },
            onDismiss = { quickAdd = null },
        )
    }
    busy?.let { label ->
        Dialog(onDismissRequest = {}) {
            TfCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun Home(
    viewModel: MainViewModel, tab: Tab, onTab: (Tab) -> Unit, calendarDay: Long, onCalendarDay: (Long) -> Unit,
    onOpenTask: (Long) -> Unit, onAdd: () -> Unit, onOpenCategory: (Long) -> Unit, onOpenArchive: () -> Unit, onOpenImport: () -> Unit,
) {
    NotificationPermissionOnce()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        floatingActionButton = {
            if (tab != Tab.SETTINGS) {
                FloatingActionButton(
                    onClick = onAdd, shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 1.dp),
                ) { Icon(Icons.Rounded.Add, "Add task", Modifier.size(28.dp)) }
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        val on = t == tab
                        NavigationBarItem(
                            selected = on, onClick = { onTab(t) },
                            icon = { Icon(if (on) t.on else t.off, null) },
                            label = { Text(t.label, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            AnimatedContent(tab, transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) }, label = "tab") { t ->
                when (t) {
                    Tab.TASKS -> TasksScreen(viewModel, onOpenTask = onOpenTask, bottomPadding = 0.dp)
                    Tab.CALENDAR -> CalendarScreen(viewModel, calendarDay, onCalendarDay, onOpenTask, bottomPadding = 0.dp)
                    Tab.CATEGORIES -> CategoriesScreen(viewModel, onOpenCategory, bottomPadding = 0.dp)
                    Tab.SETTINGS -> SettingsScreen(viewModel, onOpenArchive, onOpenImport, bottomPadding = 0.dp)
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionOnce() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (!asked && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
