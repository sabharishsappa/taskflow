package com.taskflow.app.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.taskflow.app.AppContainer
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.ui.screens.calendar.CalendarScreen
import com.taskflow.app.ui.screens.categories.CategoriesScreen
import com.taskflow.app.ui.screens.detail.TaskDetailScreen
import com.taskflow.app.ui.screens.editor.TaskEditorScreen
import com.taskflow.app.ui.screens.home.HomeScreen
import com.taskflow.app.ui.screens.settings.ArchiveScreen
import com.taskflow.app.ui.screens.settings.SettingsScreen
import com.taskflow.app.ui.screens.tasks.TasksScreen
import com.taskflow.app.ui.state.MainViewModel
import kotlinx.coroutines.launch

private data class TopDest(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val topDestinations = listOf(
    TopDest(Routes.HOME, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
    TopDest(Routes.TASKS, "Tasks", Icons.Outlined.CheckCircle, Icons.Rounded.CheckCircle),
    TopDest(Routes.CALENDAR, "Calendar", Icons.Outlined.CalendarMonth, Icons.Rounded.CalendarMonth),
    TopDest(Routes.CATEGORIES, "Categories", Icons.Outlined.Category, Icons.Rounded.Category),
    TopDest(Routes.SETTINGS, "Settings", Icons.Outlined.Settings, Icons.Rounded.Settings),
)

object Routes {
    const val HOME = "home"
    const val TASKS = "tasks"
    const val CALENDAR = "calendar"
    const val CATEGORIES = "categories"
    const val SETTINGS = "settings"
    const val ARCHIVE = "archive"
    const val DETAIL = "task/{id}"
    const val EDITOR = "edit?taskId={taskId}&parentId={parentId}&date={date}&categoryId={categoryId}"

    fun detail(id: Long) = "task/$id"
    fun editor(taskId: Long? = null, parentId: Long? = null, date: Long? = null, categoryId: Long? = null) =
        "edit?taskId=${taskId ?: -1}&parentId=${parentId ?: -1}&date=${date ?: Long.MIN_VALUE}&categoryId=${categoryId ?: -1}"
}

fun NavHostController.navigateTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun AppNavigation(
    viewModel: MainViewModel,
    container: AppContainer,
    pendingTaskId: Long?,
    onPendingTaskConsumed: () -> Unit,
) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val isTop = topDestinations.any { it.route == route }
    val calendarDate = rememberSaveable { mutableLongStateOf(DateUtils.today()) }

    // Notification permission (Android 13+), asked once on first launch.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.refreshAlarms()
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    var askedPermission by rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !askedPermission &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            askedPermission = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(pendingTaskId) {
        if (pendingTaskId != null) {
            nav.navigate(Routes.detail(pendingTaskId)) { launchSingleTop = true }
            onPendingTaskConsumed()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar(
                    msg.text, actionLabel = msg.actionLabel,
                    duration = if (msg.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) msg.action?.invoke()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            AnimatedVisibility(
                visible = isTop && route != Routes.SETTINGS,
                enter = scaleIn(tween(180)) + fadeIn(), exit = scaleOut(tween(150)) + fadeOut(),
            ) {
                FloatingActionButton(
                    onClick = {
                        val date = if (route == Routes.CALENDAR) calendarDate.longValue else null
                        nav.navigate(Routes.editor(date = date))
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.large,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 6.dp),
                ) { Icon(Icons.Rounded.Add, contentDescription = "New task") }
            }
        },
        bottomBar = {
            AnimatedVisibility(isTop, enter = fadeIn(tween(150)), exit = fadeOut(tween(100))) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                        topDestinations.forEach { d ->
                            val selected = route == d.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { nav.navigateTop(d.route) },
                                icon = { Icon(if (selected) d.selectedIcon else d.icon, contentDescription = d.label) },
                                label = { Text(d.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                enterTransition = { fadeIn(tween(200)) },
                exitTransition = { fadeOut(tween(150)) },
            ) {
                val openTask: (Long) -> Unit = { nav.navigate(Routes.detail(it)) }
                composable(Routes.HOME) {
                    HomeScreen(
                        viewModel = viewModel,
                        onOpenTask = openTask,
                        onOpenTasks = { preset -> preset?.let { viewModel.applyPreset(it) }; nav.navigateTop(Routes.TASKS) },
                        onOpenCalendar = { nav.navigateTop(Routes.CALENDAR) },
                        onOpenSettings = { nav.navigateTop(Routes.SETTINGS) },
                    )
                }
                composable(Routes.TASKS) { TasksScreen(viewModel = viewModel, onOpenTask = openTask) }
                composable(Routes.CALENDAR) {
                    CalendarScreen(
                        viewModel = viewModel,
                        selectedDate = calendarDate.longValue,
                        onSelectDate = { calendarDate.longValue = it },
                        onOpenTask = openTask,
                    )
                }
                composable(Routes.CATEGORIES) {
                    CategoriesScreen(viewModel = viewModel, onOpenCategory = { id ->
                        viewModel.filterByCategory(id); nav.navigateTop(Routes.TASKS)
                    })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(viewModel = viewModel, scheduler = container.scheduler, onOpenArchive = { nav.navigate(Routes.ARCHIVE) })
                }
                composable(
                    Routes.ARCHIVE,
                    enterTransition = { slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200)) },
                    popExitTransition = { slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(150)) },
                ) { ArchiveScreen(viewModel = viewModel, onBack = { nav.popBackStack() }, onOpenTask = openTask) }
                composable(
                    Routes.DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                    enterTransition = { slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200)) },
                    popExitTransition = { slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(150)) },
                ) { entry ->
                    val id = entry.arguments?.getLong("id") ?: return@composable
                    TaskDetailScreen(
                        taskId = id,
                        container = container,
                        mainViewModel = viewModel,
                        onBack = { nav.popBackStack() },
                        onEdit = { nav.navigate(Routes.editor(taskId = id)) },
                        onOpenTask = openTask,
                        onAddSubtaskDetailed = { nav.navigate(Routes.editor(parentId = id)) },
                    )
                }
                composable(
                    Routes.EDITOR,
                    arguments = listOf(
                        navArgument("taskId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("parentId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("date") { type = NavType.LongType; defaultValue = Long.MIN_VALUE },
                        navArgument("categoryId") { type = NavType.LongType; defaultValue = -1L },
                    ),
                    enterTransition = { slideInVertically(tween(280)) { it / 4 } + fadeIn(tween(200)) },
                    popExitTransition = { slideOutVertically(tween(220)) { it / 4 } + fadeOut(tween(150)) },
                ) { entry ->
                    val args = entry.arguments
                    TaskEditorScreen(
                        container = container,
                        mainViewModel = viewModel,
                        taskId = args?.getLong("taskId")?.takeIf { it > 0 },
                        parentId = args?.getLong("parentId")?.takeIf { it > 0 },
                        initialDate = args?.getLong("date")?.takeIf { it != Long.MIN_VALUE },
                        initialCategoryId = args?.getLong("categoryId")?.takeIf { it > 0 },
                        onClose = { nav.popBackStack() },
                    )
                }
            }
        }
    }
}
