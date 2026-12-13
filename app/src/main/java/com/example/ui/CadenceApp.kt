package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.model.ScheduledOccurrence
import com.example.data.model.TimelineViewMode
import com.example.domain.HabitStreakInfo
import com.example.ui.components.HabitMilestonesDetailDialog
import com.example.ui.components.MilestoneCelebrationDialog
import com.example.ui.components.OccurrenceDetailsSheet
import com.example.ui.components.RescheduleOccurrenceDialog
import com.example.ui.components.contentOn
import com.example.ui.screens.ActivityEditorScreen
import com.example.ui.screens.CategoryEditorSheet
import com.example.ui.screens.HabitsScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.LocalCadenceColors
import com.example.ui.viewmodel.CadenceViewModel

enum class CadenceTab(val label: String, val selectedIcon: ImageVector, val icon: ImageVector) {
    TODAY("Today", Icons.Rounded.Today, Icons.Outlined.Today),
    ROUTINES("Routines", Icons.Rounded.Widgets, Icons.Outlined.Widgets),
    INSIGHTS("Insights", Icons.Rounded.Insights, Icons.Outlined.Insights),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
fun CadenceApp(
    viewModel: CadenceViewModel,
    requestedTab: String? = null,
    onRequestedTabConsumed: () -> Unit = {}
) {
    val snackbarHostState = remember { SnackbarHostState() }

    val timelineState by viewModel.timelineState.collectAsStateWithLifecycle()
    val upcomingState by viewModel.upcomingState.collectAsStateWithLifecycle()
    val analyticsState by viewModel.analyticsState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val localBackups by viewModel.localBackups.collectAsStateWithLifecycle()
    val dailyHabitStreaks by viewModel.dailyHabitStreaks.collectAsStateWithLifecycle()
    val milestoneCelebration by viewModel.milestoneCelebration.collectAsStateWithLifecycle()
    val deepLinkReschedule by viewModel.deepLinkReschedule.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(CadenceTab.TODAY) }
    var showEditor by remember { mutableStateOf(false) }
    var editingActivity by remember { mutableStateOf<ActivityEntity?>(null) }
    var rescheduleTarget by remember { mutableStateOf<ScheduledOccurrence?>(null) }
    var detailsTarget by remember { mutableStateOf<ScheduledOccurrence?>(null) }
    var showCategoryEditor by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var selectedHabitStreak by remember { mutableStateOf<HabitStreakInfo?>(null) }

    fun openEditor(activity: ActivityEntity?) {
        editingActivity = activity
        showEditor = true
    }

    // Test / shortcut navigation from launch intents.
    LaunchedEffect(requestedTab) {
        when (requestedTab) {
            null -> Unit
            "today" -> { tab = CadenceTab.TODAY; viewModel.setTimelineViewMode(TimelineViewMode.DAY) }
            "list" -> { tab = CadenceTab.TODAY; viewModel.setTimelineViewMode(TimelineViewMode.DATE_WISE_LIST) }
            "habits", "routines" -> tab = CadenceTab.ROUTINES
            "insights" -> tab = CadenceTab.INSIGHTS
            "settings" -> tab = CadenceTab.SETTINGS
            "editor" -> openEditor(null)
        }
        if (requestedTab != null) onRequestedTabConsumed()
    }

    var requestedStartupPermission by remember { mutableStateOf(false) }
    val startupPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.refreshNotifications()
    }
    LaunchedEffect(preferences.alwaysOnTimelineEnabled) {
        if (!requestedStartupPermission &&
            preferences.alwaysOnTimelineEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !viewModel.hasNotificationPermission()
        ) {
            requestedStartupPermission = true
            startupPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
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

    BackHandler(enabled = tab != CadenceTab.TODAY && !showEditor) { tab = CadenceTab.TODAY }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            label = "tabs"
        ) { current ->
            when (current) {
                CadenceTab.TODAY -> TodayScreen(
                    timelineState = timelineState,
                    upcomingState = upcomingState,
                    preferences = preferences,
                    onPreviousDay = viewModel::selectPreviousDay,
                    onNextDay = viewModel::selectNextDay,
                    onSelectToday = viewModel::selectToday,
                    onSelectDate = viewModel::selectDate,
                    onSelectFilter = viewModel::selectTimelineFilter,
                    onSelectViewMode = { viewModel.setTimelineViewMode(it) },
                    onExpandHorizon = viewModel::expandDateWiseHorizon,
                    onTogglePastDays = viewModel::toggleIncludePastDaysInList,
                    onComplete = viewModel::completeOccurrence,
                    onSkip = viewModel::skipOccurrence,
                    onUndo = viewModel::undoOccurrence,
                    onOpenOccurrence = { detailsTarget = it },
                    onCreateActivity = { openEditor(null) },
                    onLoadStarterRoutine = viewModel::loadStarterRoutine,
                    onStreakClick = { selectedHabitStreak = it }
                )
                CadenceTab.ROUTINES -> HabitsScreen(
                    activities = activities,
                    categories = categories,
                    streaks = dailyHabitStreaks,
                    use24HourFormat = preferences.use24HourFormat,
                    onCreateNew = { openEditor(null) },
                    onEditActivity = { openEditor(it) },
                    onStatusChange = { act, st -> viewModel.setActivityStatus(act.id, act.name, st) },
                    onDeletePermanently = { viewModel.deleteActivityPermanently(it.id, it.name) },
                    onAddCategory = { editingCategory = null; showCategoryEditor = true },
                    onEditCategory = { editingCategory = it; showCategoryEditor = true },
                    onStreakClick = { selectedHabitStreak = it },
                    onLoadStarterRoutine = viewModel::loadStarterRoutine
                )
                CadenceTab.INSIGHTS -> InsightsScreen(
                    snapshot = analyticsState,
                    timelineState = timelineState,
                    preferences = preferences,
                    dailyHabitStreaks = dailyHabitStreaks.values.sortedWith(
                        compareByDescending<HabitStreakInfo> { it.currentStreak }.thenByDescending { it.longestStreak }
                    ),
                    onSelectTimeframe = viewModel::selectTimeframe,
                    onCompleteOccurrence = viewModel::completeOccurrence,
                    onUndoOccurrence = viewModel::undoOccurrence,
                    onHabitStreakClick = { selectedHabitStreak = it }
                )
                CadenceTab.SETTINGS -> SettingsScreen(
                    preferences = preferences,
                    categories = categories,
                    localBackups = localBackups,
                    totalActivitiesCount = activities.size,
                    hasNotificationPermission = viewModel.hasNotificationPermission(),
                    onSetThemeMode = { viewModel.setThemeMode(it) },
                    onSetColorTheme = { viewModel.setColorTheme(it) },
                    onSetDisplaySize = { viewModel.setDisplaySize(it) },
                    onSetFontStyle = { viewModel.setFontStyle(it) },
                    onSetUse24Hour = { viewModel.setUse24HourFormat(it) },
                    onSetShowCompleted = { viewModel.setShowCompletedInTimeline(it) },
                    onSetShowSkipped = { viewModel.setShowSkippedInTimeline(it) },
                    onSetTimelineViewMode = { viewModel.setTimelineViewMode(it) },
                    onSetUpcomingCount = { viewModel.setUpcomingEventsCount(it) },
                    onSetRemindersEnabled = { viewModel.setRemindersGloballyEnabled(it) },
                    onSetAlwaysOnTimeline = { viewModel.setAlwaysOnTimelineEnabled(it) },
                    onRefreshNotifications = { viewModel.refreshNotifications() },
                    onSetDefaultReminderOffset = { viewModel.setDefaultReminderOffset(it) },
                    onSendTestNotification = viewModel::sendTestNotification,
                    onAddCategory = { editingCategory = null; showCategoryEditor = true },
                    onEditCategory = { editingCategory = it; showCategoryEditor = true },
                    onDeleteCategory = viewModel::deleteCategory,
                    onOpenRoutines = { tab = CadenceTab.ROUTINES },
                    onBackUpNow = viewModel::createManualBackupNow,
                    onSetBackupScheduleFrequency = { viewModel.setBackupScheduleFrequency(it) },
                    onSetBackupScheduleTime = { h, m -> viewModel.setBackupScheduleTime(h, m) },
                    onSetBackupRetentionCount = { viewModel.setBackupRetentionCount(it) },
                    onSetBackupFolder = { uri, label -> viewModel.setBackupFolder(uri, label) },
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

        // Floating dock + snackbar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.widthIn(max = 560.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            FloatingDock(
                current = tab,
                onSelect = { tab = it },
                onAdd = { openEditor(null) }
            )
        }

        AnimatedVisibility(
            visible = showEditor,
            enter = slideInVertically(tween(320)) { it / 2 } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it / 2 } + fadeOut(tween(200))
        ) {
            ActivityEditorScreen(
                initialActivity = editingActivity,
                categories = categories,
                use24HourFormat = preferences.use24HourFormat,
                defaultReminderOffsetMinutes = preferences.defaultReminderOffsetMinutes,
                onDismiss = { showEditor = false },
                onSave = { entity ->
                    viewModel.saveActivity(entity, isEdit = editingActivity != null)
                    showEditor = false
                },
                onQuickAddCategory = {
                    editingCategory = null
                    showCategoryEditor = true
                }
            )
        }
    }

    detailsTarget?.let { target ->
        // Keep the sheet in sync with live data (e.g. after completion elsewhere).
        val live = (timelineState.allItemsForDay + timelineState.dateWiseSections.flatMap { it.items } + upcomingState.events)
            .firstOrNull { it.uniqueKey == target.uniqueKey } ?: target
        OccurrenceDetailsSheet(
            occurrence = live,
            use24HourFormat = preferences.use24HourFormat,
            streakInfo = dailyHabitStreaks[live.activityId],
            onDismiss = { detailsTarget = null },
            onComplete = { viewModel.completeOccurrence(live) },
            onSkip = { viewModel.skipOccurrence(live) },
            onUndo = { viewModel.undoOccurrence(live) },
            onSnooze = { viewModel.snoozeOccurrence(live, it) },
            onReschedule = {
                detailsTarget = null
                rescheduleTarget = live
            },
            onEdit = {
                detailsTarget = null
                activities.firstOrNull { it.id == live.activityId }?.let { openEditor(it) }
            },
            onStreakClick = {
                dailyHabitStreaks[live.activityId]?.let {
                    detailsTarget = null
                    selectedHabitStreak = it
                }
            }
        )
    }

    rescheduleTarget?.let { target ->
        RescheduleOccurrenceDialog(
            occurrence = target,
            use24HourFormat = preferences.use24HourFormat,
            onDismiss = { rescheduleTarget = null },
            onConfirm = { day, h, m ->
                viewModel.rescheduleOccurrence(target, day, h, m)
                rescheduleTarget = null
            }
        )
    }

    if (showCategoryEditor) {
        CategoryEditorSheet(
            initialCategory = editingCategory,
            nextSortOrder = categories.size,
            onDismiss = { showCategoryEditor = false },
            onSave = {
                viewModel.saveCategory(it)
                showCategoryEditor = false
            }
        )
    }

    selectedHabitStreak?.let { streak ->
        HabitMilestonesDetailDialog(
            streakInfo = dailyHabitStreaks[streak.activityId] ?: streak,
            onDismiss = { selectedHabitStreak = null }
        )
    }

    milestoneCelebration?.let {
        MilestoneCelebrationDialog(event = it, onDismiss = viewModel::dismissMilestoneCelebration)
    }
}

@Composable
private fun FloatingDock(
    current: CadenceTab,
    onSelect: (CadenceTab) -> Unit,
    onAdd: () -> Unit
) {
    val ext = LocalCadenceColors.current
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .shadow(18.dp, RoundedCornerShape(34.dp), ambientColor = Color(0x33000000), spotColor = Color(0x40000000))
            .testTag("floating_dock"),
        shape = RoundedCornerShape(34.dp),
        color = ext.dock,
        border = BorderStroke(1.dp, if (ext.isDark) ext.hairline else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val tabs = CadenceTab.entries
            tabs.take(2).forEach { t -> DockItem(t, t == current, Modifier.weight(1f)) { onSelect(t) } }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(10.dp, CircleShape, spotColor = ext.accent)
                        .clip(CircleShape)
                        .background(ext.heroBrush)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAdd()
                        }
                        .testTag("fab_add_activity"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create new activity", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
            tabs.drop(2).forEach { t -> DockItem(t, t == current, Modifier.weight(1f)) { onSelect(t) } }
        }
    }
}

@Composable
private fun DockItem(tab: CadenceTab, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ext = LocalCadenceColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag("nav_${tab.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .background(if (selected) ext.accentSoft else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (selected) tab.selectedIcon else tab.icon,
                contentDescription = tab.label,
                tint = if (selected) ext.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            tab.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) ext.accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
