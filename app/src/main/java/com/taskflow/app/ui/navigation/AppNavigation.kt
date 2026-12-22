package com.taskflow.app.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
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
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material.icons.outlined.ViewTimeline
import com.taskflow.app.ui.screens.timeline.TimelineScreen
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import com.taskflow.app.domain.Habit
import com.taskflow.app.ui.screens.habits.HabitEditorSheet
import com.taskflow.app.ui.screens.habits.HabitsScreen
import com.taskflow.app.ui.screens.insights.InsightsScreen
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.taskflow.app.domain.SavedView
import com.taskflow.app.ui.components.asColor
import kotlinx.coroutines.launch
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
    TIMELINE("Timeline", Icons.Rounded.ViewTimeline, Icons.Outlined.ViewTimeline),
    TASKS("Tasks", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt),
    HABITS("Habits", Icons.Rounded.SelfImprovement, Icons.Outlined.SelfImprovement),
    CALENDAR("Calendar", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

/** Habit being edited; habit null means a new one. */
private data class HabitEdit(val habit: Habit?)

/** What the quick-add sheet should start with; null when closed. */
private data class QuickAdd(val date: Long?, val category: Long?)

@Composable
fun AppNavigation(
    viewModel: MainViewModel, pendingTaskId: Long?, onPendingTaskConsumed: () -> Unit,
    pendingTab: String? = null, onPendingTabConsumed: () -> Unit = {},
) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    var quickAdd by remember { mutableStateOf<QuickAdd?>(null) }
    var tab by rememberSaveable { mutableStateOf(Tab.TIMELINE) }
    var calendarDay by rememberSaveable { mutableStateOf(DateUtils.today()) }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val onHome = route == null || route == "home"
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val prefs = viewModel.settings.collectAsStateWithLifecycle().value
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var habitEditor by remember { mutableStateOf<HabitEdit?>(null) }
    val tasksOn = prefs?.tasksEnabled ?: true
    val habitsOn = prefs?.habitsEnabled ?: true
    // Keep the shown tab valid when a module is switched off.
    LaunchedEffect(tasksOn, habitsOn, tab) {
        if ((tab == Tab.TASKS || tab == Tab.CALENDAR) && !tasksOn) tab = Tab.TIMELINE
        if (tab == Tab.HABITS && !habitsOn) tab = Tab.TIMELINE
    }
    LaunchedEffect(pendingTab) {
        if (pendingTab != null) {
            if (pendingTab == "habits" && habitsOn) tab = Tab.HABITS
            nav.popBackStack("home", inclusive = false)
            onPendingTabConsumed()
        }
    }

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
                    tasksOn = tasksOn, habitsOn = habitsOn,
                    onOpenInsights = { nav.navigate("insights") { launchSingleTop = true } },
                    onEditHabit = { habitEditor = HabitEdit(it) },
                    onAdd = {
                        if (tab == Tab.HABITS || (tab == Tab.TIMELINE && !tasksOn)) { habitEditor = HabitEdit(null); return@Home }
                        quickAdd = when (tab) {
                            Tab.CALENDAR -> QuickAdd(calendarDay, null)
                            Tab.TIMELINE -> QuickAdd(DateUtils.today(), null)
                            else -> QuickAdd(if (viewModel.tasksState.value.query.view == TaskView.TODAY) DateUtils.today() else null, null)
                        }
                    },
                    onOpenCategory = { nav.navigate("category/$it") },
                    onOpenCategories = { nav.navigate("categories") { launchSingleTop = true } },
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
            composable("categories") {
                CategoriesScreen(viewModel, onOpenCategory = { nav.navigate("category/$it") }, bottomPadding = 0.dp, onBack = { nav.popBackStack() })
            }
            composable("insights") { InsightsScreen(viewModel, onBack = { nav.popBackStack() }) }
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
    habitEditor?.let { e ->
        HabitEditorSheet(e.habit, onDismiss = { habitEditor = null }) { d ->
            if (e.habit == null) viewModel.createHabit(d) else viewModel.updateHabit(e.habit.id, d)
            habitEditor = null
        }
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
    onOpenTask: (Long) -> Unit, onAdd: () -> Unit, onOpenCategory: (Long) -> Unit, onOpenCategories: () -> Unit,
    onOpenArchive: () -> Unit, onOpenImport: () -> Unit,
    tasksOn: Boolean, habitsOn: Boolean, onOpenInsights: () -> Unit, onEditHabit: (Habit?) -> Unit,
) {
    NotificationPermissionOnce()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    fun closeThen(action: () -> Unit) { action(); scope.launch { drawer.close() } }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    ModalNavigationDrawer(
        drawerState = drawer, gesturesEnabled = drawer.isOpen,
        drawerContent = {
            AppDrawer(
                viewModel, tasksOn, habitsOn,
                onInsights = { closeThen(onOpenInsights) },
                onView = { v -> closeThen { viewModel.setView(v); onTab(Tab.TASKS) } },
                onSaved = { sv -> closeThen { viewModel.applySavedView(sv); onTab(Tab.TASKS) } },
                onTab = { t -> closeThen { onTab(t) } },
                onCategory = { id -> closeThen { onOpenCategory(id) } },
                onCategories = { closeThen(onOpenCategories) },
                onArchive = { closeThen(onOpenArchive) },
                onImport = { closeThen(onOpenImport) },
            )
        },
    ) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        floatingActionButton = {
            if (tab != Tab.SETTINGS) {
                FloatingActionButton(
                    onClick = onAdd, shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 1.dp),
                ) { Icon(Icons.Rounded.Add, if (tab == Tab.HABITS || (tab == Tab.TIMELINE && !tasksOn)) "Add habit" else "Add task", Modifier.size(28.dp)) }
            }
        },
        bottomBar = {
            // A floating, rounded tab bar: lighter than a full-width bar and it keeps the content in view.
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 10.dp, top = 6.dp)) {
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 0.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, com.taskflow.app.ui.theme.TaskflowColors.extended.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tab.entries.filter { t ->
                            when (t) { Tab.TIMELINE -> true; Tab.TASKS -> tasksOn; Tab.HABITS -> habitsOn; Tab.CALENDAR -> false; Tab.SETTINGS -> true }
                        }.forEach { t ->
                            val on = t == tab
                            val bg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent, label = "tab")
                            Column(
                                Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp, horizontal = 2.dp).clip(RoundedCornerShape(20.dp)).background(bg)
                                    .clickable { onTab(t) }.semantics { contentDescription = t.label; selected = on; role = androidx.compose.ui.semantics.Role.Tab },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(if (on) t.on else t.off, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    t.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            AnimatedContent(tab, transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) }, label = "tab") { t ->
                when (t) {
                    Tab.TIMELINE -> TimelineScreen(
                        viewModel, onOpenMenu = { scope.launch { drawer.open() } }, onOpenTask = onOpenTask,
                        onOpenHabit = { onEditHabit(it) }, bottomPadding = 0.dp,
                    )
                    Tab.TASKS -> TasksScreen(viewModel, onOpenTask = onOpenTask, bottomPadding = 0.dp, onOpenMenu = { scope.launch { drawer.open() } })
                    Tab.HABITS -> HabitsScreen(
                        viewModel, onOpenMenu = { scope.launch { drawer.open() } }, onOpenInsights = onOpenInsights,
                        onEdit = onEditHabit, bottomPadding = 0.dp,
                    )
                    Tab.CALENDAR -> CalendarScreen(viewModel, calendarDay, onCalendarDay, onOpenTask, bottomPadding = 0.dp)
                    Tab.SETTINGS -> SettingsScreen(viewModel, onOpenArchive, onOpenImport, bottomPadding = 0.dp)
                }
            }
        }
    }
    }
}

/** The menu behind the top-left button: lists, categories, saved views and settings. */
@Composable
private fun AppDrawer(
    viewModel: MainViewModel, tasksOn: Boolean, habitsOn: Boolean, onInsights: () -> Unit, onView: (TaskView) -> Unit, onSaved: (SavedView) -> Unit, onTab: (Tab) -> Unit,
    onCategory: (Long) -> Unit, onCategories: () -> Unit, onArchive: () -> Unit, onImport: () -> Unit,
) {
    val state by viewModel.tasksState.collectAsStateWithLifecycle()
    ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.width(300.dp)) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text(
                "Taskflow", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 12.dp),
            )
            if (tasksOn) {
            DrawerRow("All tasks", Icons.Rounded.TaskAlt, state.counts[TaskView.ALL]) { onView(TaskView.ALL) }
            DrawerRow("Important", Icons.Rounded.Star, state.counts[TaskView.IMPORTANT]) { onView(TaskView.IMPORTANT) }
            DrawerRow("Completed", Icons.Rounded.CheckCircle, null) { onView(TaskView.COMPLETED) }
            DrawerRow("Calendar", Icons.Rounded.CalendarMonth, null) { onTab(Tab.CALENDAR) }
            }
            if (habitsOn) DrawerRow("Habits", Icons.Rounded.SelfImprovement, null) { onTab(Tab.HABITS) }
            DrawerRow("Insights", Icons.AutoMirrored.Rounded.ShowChart, null, onClick = onInsights)
            if (tasksOn) {
            DrawerSection("Categories", action = "Manage", onAction = onCategories)
            state.categories.forEach { c ->
                DrawerRow(c.name, null, state.categoryCounts[c.id], dot = c.color.asColor()) { onCategory(c.id) }
            }
            }
            if (tasksOn && state.savedViews.isNotEmpty()) {
                DrawerSection("Saved views")
                state.savedViews.forEach { sv ->
                    DrawerRow(sv.name, Icons.Rounded.Bookmark, null, trailing = {
                        IconButton(onClick = { viewModel.deleteSavedView(sv.id) }) {
                            Icon(Icons.Rounded.Close, "Remove saved view ${sv.name}", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }) { onSaved(sv) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            if (tasksOn) {
                DrawerRow("Archived tasks", Icons.Rounded.Archive, null, onClick = onArchive)
                DrawerRow("Excel import", Icons.Rounded.UploadFile, null, onClick = onImport)
            }
            DrawerRow("Settings", Icons.Rounded.Settings, null) { onTab(Tab.SETTINGS) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DrawerSection(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        if (action != null) {
            Text(
                action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun DrawerRow(
    label: String, icon: ImageVector?, count: Int?, dot: Color? = null,
    trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(start = 16.dp, end = 8.dp)
            .semantics { contentDescription = "Menu $label" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
            else if (dot != null) Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        }
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1)
        if (count != null && count > 0) {
            Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
        }
        trailing?.invoke()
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
