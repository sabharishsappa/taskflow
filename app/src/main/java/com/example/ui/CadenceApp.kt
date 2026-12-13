package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewTimeline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.model.ScheduledOccurrence
import com.example.domain.HabitStreakInfo
import com.example.ui.components.HabitMilestonesDetailDialog
import com.example.ui.components.MilestoneCelebrationDialog
import com.example.ui.components.RescheduleOccurrenceDialog
import com.example.ui.screens.ActivityEditorDialog
import com.example.ui.screens.CategoryEditorDialog
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.ManageActivitiesDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TimelineScreen
import com.example.ui.viewmodel.CadenceViewModel

private enum class CadenceDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TIMELINE("timeline", R.string.nav_timeline, Icons.Rounded.ViewTimeline, Icons.Outlined.ViewTimeline),
    INSIGHTS("insights", R.string.nav_insights, Icons.Rounded.Insights, Icons.Outlined.Insights),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
fun CadenceApp(viewModel: CadenceViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val timelineState by viewModel.timelineState.collectAsStateWithLifecycle()
    val analyticsState by viewModel.analyticsState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val localBackups by viewModel.localBackups.collectAsStateWithLifecycle()
    val dailyHabitStreaks by viewModel.dailyHabitStreaks.collectAsStateWithLifecycle()
    val milestoneCelebration by viewModel.milestoneCelebration.collectAsStateWithLifecycle()
    val deepLinkReschedule by viewModel.deepLinkReschedule.collectAsStateWithLifecycle()

    // Shared modal states
    var showActivityEditor by remember { mutableStateOf(false) }
    var editingActivity by remember { mutableStateOf<ActivityEntity?>(null) }
    var rescheduleTarget by remember { mutableStateOf<ScheduledOccurrence?>(null) }
    var showManageActivities by remember { mutableStateOf(false) }
    var showCategoryEditor by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var selectedHabitStreak by remember { mutableStateOf<HabitStreakInfo?>(null) }

    var requestedStartupNotifPermission by remember { mutableStateOf(false) }
    val startupNotifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.refreshNotifications()
        }
    }

    LaunchedEffect(preferences.alwaysOnTimelineEnabled) {
        if (!requestedStartupNotifPermission &&
            preferences.alwaysOnTimelineEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !viewModel.hasNotificationPermission()
        ) {
            requestedStartupNotifPermission = true
            startupNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(deepLinkReschedule, activities) {
        val target = deepLinkReschedule ?: return@LaunchedEffect
        val resolved = viewModel.resolveOccurrenceForDeepLink(target.first, target.second)
        if (resolved != null) {
            rescheduleTarget = resolved
            viewModel.clearDeepLinkReschedule()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route ?: CadenceDestination.TIMELINE.route

    fun navigateTo(dest: CadenceDestination) {
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentRoute == CadenceDestination.TIMELINE.route) {
                    FloatingActionButton(
                        onClick = {
                            editingActivity = null
                            showActivityEditor = true
                        },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_activity")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_add_activity)
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        CadenceDestination.entries.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        CadenceDestination.entries.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = CadenceDestination.TIMELINE.route
                    ) {
                        composable(CadenceDestination.TIMELINE.route) {
                            TimelineScreen(
                                timelineState = timelineState,
                                preferences = preferences,
                                onPreviousDay = viewModel::selectPreviousDay,
                                onNextDay = viewModel::selectNextDay,
                                onSelectToday = viewModel::selectToday,
                                onSelectDate = viewModel::selectDate,
                                onSelectFilter = viewModel::selectTimelineFilter,
                                onSelectViewMode = viewModel::setTimelineViewMode,
                                onExpandDateWiseHorizon = viewModel::expandDateWiseHorizon,
                                onToggleIncludePastDays = viewModel::toggleIncludePastDaysInList,
                                onComplete = viewModel::completeOccurrence,
                                onSkip = viewModel::skipOccurrence,
                                onUndo = viewModel::undoOccurrence,
                                onActivityClick = { occ ->
                                    val found = activities.firstOrNull { it.id == occ.activityId }
                                    if (found != null) {
                                        editingActivity = found
                                        showActivityEditor = true
                                    }
                                },
                                onCreateActivityClick = {
                                    editingActivity = null
                                    showActivityEditor = true
                                },
                                onManageActivitiesClick = { showManageActivities = true },
                                onLoadStarterRoutine = viewModel::loadStarterRoutine,
                                onStreakClick = { selectedHabitStreak = it }
                            )
                        }

                        composable(CadenceDestination.INSIGHTS.route) {
                            InsightsScreen(
                                snapshot = analyticsState,
                                timelineState = timelineState,
                                preferences = preferences,
                                dailyHabitStreaks = dailyHabitStreaks.values.sortedWith(
                                    compareByDescending<HabitStreakInfo> { it.currentStreak }
                                        .thenByDescending { it.longestStreak }
                                ),
                                onSelectTimeframe = viewModel::selectTimeframe,
                                onCompleteOccurrence = viewModel::completeOccurrence,
                                onUndoOccurrence = viewModel::undoOccurrence,
                                onHabitStreakClick = { selectedHabitStreak = it }
                            )
                        }

                        composable(CadenceDestination.SETTINGS.route) {
                            SettingsScreen(
                                preferences = preferences,
                                categories = categories,
                                localBackups = localBackups,
                                totalActivitiesCount = activities.size,
                                hasNotificationPermission = viewModel.hasNotificationPermission(),
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetColorTheme = viewModel::setColorTheme,
                                onSetDisplaySize = viewModel::setDisplaySize,
                                onSetFontStyle = viewModel::setFontStyle,
                                onSetUse24Hour = viewModel::setUse24HourFormat,
                                onSetShowCompleted = viewModel::setShowCompletedInTimeline,
                                onSetShowSkipped = viewModel::setShowSkippedInTimeline,
                                onSetTimelineViewMode = viewModel::setTimelineViewMode,
                                onSetRemindersEnabled = viewModel::setRemindersGloballyEnabled,
                                onSetAlwaysOnTimeline = viewModel::setAlwaysOnTimelineEnabled,
                                onRefreshNotifications = viewModel::refreshNotifications,
                                onSetDefaultReminderOffset = viewModel::setDefaultReminderOffset,
                                onSendTestNotification = viewModel::sendTestNotification,
                                onAddCategory = {
                                    editingCategory = null
                                    showCategoryEditor = true
                                },
                                onEditCategory = {
                                    editingCategory = it
                                    showCategoryEditor = true
                                },
                                onDeleteCategory = viewModel::deleteCategory,
                                onManageActivities = { showManageActivities = true },
                                onBackUpNow = viewModel::createManualBackupNow,
                                onSetBackupScheduleFrequency = viewModel::setBackupScheduleFrequency,
                                onSetBackupScheduleTime = viewModel::setBackupScheduleTime,
                                onSetBackupRetentionCount = viewModel::setBackupRetentionCount,
                                onSetBackupFolder = viewModel::setBackupFolder,
                                onRestoreLocalBackup = viewModel::restoreLocalBackup,
                                onReadLocalBackupJson = { viewModel.readLocalBackupJson(it) },
                                onDeleteLocalBackup = viewModel::deleteLocalBackup,
                                onGenerateCsv = { viewModel.generateCsvExport() },
                                onImportCsv = viewModel::importCsvContent,
                                onGenerateBackupJson = { viewModel.generateJsonBackup() },
                                onRestoreBackupJson = viewModel::restoreBackupContent,
                                onNotify = viewModel::notifyMessage
                            )
                        }
                    }
                }
            }
        }
    }

    // Shared Dialogs
    if (showActivityEditor) {
        ActivityEditorDialog(
            initialActivity = editingActivity,
            categories = categories,
            use24HourFormat = preferences.use24HourFormat,
            defaultReminderOffsetMinutes = preferences.defaultReminderOffsetMinutes,
            onDismiss = { showActivityEditor = false },
            onSave = { entity ->
                viewModel.saveActivity(entity, isEdit = editingActivity != null)
                showActivityEditor = false
            },
            onQuickAddCategory = {
                editingCategory = null
                showCategoryEditor = true
            }
        )
    }

    rescheduleTarget?.let { target ->
        RescheduleOccurrenceDialog(
            occurrence = target,
            use24HourFormat = preferences.use24HourFormat,
            onDismiss = { rescheduleTarget = null },
            onConfirm = { newDay, newHour, newMin ->
                viewModel.rescheduleOccurrence(target, newDay, newHour, newMin)
                rescheduleTarget = null
            }
        )
    }

    if (showManageActivities) {
        ManageActivitiesDialog(
            activities = activities,
            categories = categories,
            use24HourFormat = preferences.use24HourFormat,
            onDismiss = { showManageActivities = false },
            onCreateNew = {
                showManageActivities = false
                editingActivity = null
                showActivityEditor = true
            },
            onEditActivity = { act ->
                showManageActivities = false
                editingActivity = act
                showActivityEditor = true
            },
            onStatusChange = { act, newStatus ->
                viewModel.setActivityStatus(act.id, act.name, newStatus)
            },
            onDeletePermanently = { act ->
                viewModel.deleteActivityPermanently(act.id, act.name)
            }
        )
    }

    if (showCategoryEditor) {
        CategoryEditorDialog(
            initialCategory = editingCategory,
            nextSortOrder = categories.size,
            onDismiss = { showCategoryEditor = false },
            onSave = { cat ->
                viewModel.saveCategory(cat)
                showCategoryEditor = false
            }
        )
    }

    selectedHabitStreak?.let { streak ->
        // Keep displayed streak live if updated while open
        val liveStreak = dailyHabitStreaks[streak.activityId] ?: streak
        HabitMilestonesDetailDialog(
            streakInfo = liveStreak,
            onDismiss = { selectedHabitStreak = null }
        )
    }

    milestoneCelebration?.let { celebration ->
        MilestoneCelebrationDialog(
            event = celebration,
            onDismiss = viewModel::dismissMilestoneCelebration
        )
    }
}
