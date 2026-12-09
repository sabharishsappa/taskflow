package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.Formatters
import com.example.ui.screens.AnalyticsReportsScreen
import com.example.ui.screens.BatteryDetailScreen
import com.example.ui.screens.ControlScreen
import com.example.ui.screens.CpuThermalDetailScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.NetworkDetailScreen
import com.example.ui.screens.NotificationStudioScreen
import com.example.ui.screens.RamDetailScreen
import com.example.ui.screens.ScreenTimeScreen
import com.example.ui.screens.StorageDetailScreen
import com.example.ui.screens.SystemInfoScreen
import com.example.ui.screens.WidgetsStudioScreen
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

enum class MainModule(
    val title: String,
    val shortLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    OVERVIEW("Home", "Home", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    MEMORY("Performance", "Speed", Icons.Filled.Memory, Icons.Outlined.Memory),
    RESOURCES("Battery, Network & Storage", "Vitals", Icons.Filled.Storage, Icons.Outlined.Storage),
    USAGE("Usage & Device", "Usage", Icons.Filled.Schedule, Icons.Outlined.Schedule),
    EXTENSIONS("Customize", "Customize", Icons.Filled.Tune, Icons.Outlined.Tune)
}

enum class SubModule(
    val parent: MainModule,
    val title: String,
    val shortLabel: String,
    val icon: ImageVector
) {
    LIVE_PULSE(MainModule.OVERVIEW, "Overview", "Today", Icons.Outlined.Dashboard),
    REPORTS(MainModule.OVERVIEW, "Reports", "Reports", Icons.Outlined.Assessment),

    RAM(MainModule.MEMORY, "Memory", "Memory", Icons.Outlined.Memory),
    CPU_THERMAL(MainModule.MEMORY, "CPU & Temperature", "CPU & Temp", Icons.Outlined.DeveloperBoard),

    BATTERY(MainModule.RESOURCES, "Battery", "Battery", Icons.Outlined.BatteryStd),
    NETWORK(MainModule.RESOURCES, "Network", "Network", Icons.Outlined.Speed),
    STORAGE(MainModule.RESOURCES, "Storage", "Storage", Icons.Outlined.Storage),

    SCREEN_TIME(MainModule.USAGE, "Screen Time", "Screen Time", Icons.Outlined.Schedule),
    DEVICE_INFO(MainModule.USAGE, "About Device", "Device", Icons.Outlined.PhoneAndroid),

    NOTIFICATION(MainModule.EXTENSIONS, "Status Bar Notification", "Notification", Icons.Outlined.NotificationsActive),
    WIDGETS(MainModule.EXTENSIONS, "Home Screen Widgets", "Widgets", Icons.Outlined.Widgets),
    PRIVACY_CONTROL(MainModule.EXTENSIONS, "Settings & Privacy", "Settings", Icons.Outlined.Tune);

    companion object {
        fun forModule(module: MainModule): List<SubModule> = entries.filter { it.parent == module }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RamLensApp(viewModel: SystemMonitorViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val history by viewModel.telemetryHistory.collectAsStateWithLifecycle()
    val snapshotCount by viewModel.snapshotCount.collectAsStateWithLifecycle()
    val bootHistory by viewModel.bootHistory.collectAsStateWithLifecycle()
    val accents = LocalRamLensAccents.current

    // Pause polling completely when backgrounded to minimize RAM/CPU usage
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.setForegroundActive(true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.setForegroundActive(false)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    var activeModule by rememberSaveable { mutableStateOf(MainModule.OVERVIEW) }
    var activeSubModule by rememberSaveable { mutableStateOf(SubModule.LIVE_PULSE) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var pullRefreshing by remember { mutableStateOf(false) }
    var refreshSpins by remember { mutableIntStateOf(0) }
    val refreshRotation by animateFloatAsState(
        targetValue = refreshSpins * 360f,
        animationSpec = tween(700),
        label = "refresh_spin"
    )

    fun selectSubModule(sub: SubModule) {
        activeModule = sub.parent
        activeSubModule = sub
        when (sub) {
            SubModule.NETWORK -> viewModel.refreshNetworkDetails()
            SubModule.STORAGE -> viewModel.refreshStorageDetails()
            SubModule.SCREEN_TIME, SubModule.REPORTS -> viewModel.refreshPermissions()
            else -> Unit
        }
    }

    fun selectMainModule(module: MainModule) {
        if (activeModule != module) {
            activeModule = module
            val firstSub = SubModule.forModule(module).first()
            selectSubModule(firstSub)
        }
    }

    // Back closes drawer first, or returns to Intelligence Hub -> Live Pulse
    BackHandler(enabled = drawerState.isOpen || activeSubModule != SubModule.LIVE_PULSE) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            selectSubModule(SubModule.LIVE_PULSE)
        }
    }

    val currentSubs = remember(activeModule) { SubModule.forModule(activeModule) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            RamLensNavigationDrawer(
                uiState = uiState,
                activeSubModule = activeSubModule,
                onSelectSubModule = { sub ->
                    selectSubModule(sub)
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 640.dp

            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .auroraBackground(),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("drawer_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = stringResource(R.string.cd_menu)
                                )
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = if (activeSubModule == SubModule.LIVE_PULSE) "DevicePulse" else activeSubModule.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = null,
                                        tint = accents.thermalGood,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "Private · works offline",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setThemeMode(
                                        if (accents.isDark) com.example.data.local.AppThemeMode.LIGHT
                                        else com.example.data.local.AppThemeMode.DARK
                                    )
                                },
                                modifier = Modifier.testTag("topbar_theme_button")
                            ) {
                                Icon(
                                    imageVector = if (accents.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                    contentDescription = if (accents.isDark) "Switch to light theme" else "Switch to dark theme"
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    refreshSpins += 1
                                    viewModel.refreshAllModules()
                                },
                                modifier = Modifier.testTag("topbar_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.cd_refresh),
                                    modifier = Modifier.rotate(refreshRotation)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent
                        )
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            HorizontalDivider(color = accents.cardBorder.copy(alpha = 0.5f))
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                MainModule.entries.forEach { module ->
                                    val selected = activeModule == module
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectMainModule(module)
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = accents.brandStart,
                                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                            indicatorColor = accents.brandStart.copy(alpha = 0.16f),
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) module.selectedIcon else module.unselectedIcon,
                                                contentDescription = module.title
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = module.shortLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("nav_${module.name.lowercase()}")
                                    )
                                }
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
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            MainModule.entries.forEach { module ->
                                val selected = activeModule == module
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectMainModule(module) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) module.selectedIcon else module.unselectedIcon,
                                            contentDescription = module.title
                                        )
                                    },
                                    label = { Text(module.shortLabel) },
                                    modifier = Modifier.testTag("rail_${module.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        if (currentSubs.size > 1) {
                            SubModuleSwitcherBar(
                                subModules = currentSubs,
                                activeSubModule = activeSubModule,
                                onSelect = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectSubModule(it)
                                }
                            )
                        }
                        PullToRefreshBox(
                            isRefreshing = pullRefreshing,
                            onRefresh = {
                                pullRefreshing = true
                                viewModel.refreshAllModules()
                                scope.launch {
                                    delay(900)
                                    pullRefreshing = false
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                        AnimatedContent(
                            targetState = activeSubModule,
                            transitionSpec = {
                                (fadeIn(tween(220, delayMillis = 60)) +
                                    slideInVertically(tween(260)) { it / 24 })
                                    .togetherWith(fadeOut(tween(120)))
                            },
                            label = "screen_transition",
                            modifier = Modifier.fillMaxSize()
                        ) { shownSub ->
                            when (shownSub) {
                                SubModule.LIVE_PULSE -> DashboardScreen(
                                    uiState = uiState,
                                    history = history,
                                    onOpenRam = { selectSubModule(SubModule.RAM) },
                                    onOpenBattery = { selectSubModule(SubModule.BATTERY) },
                                    onOpenStorage = { selectSubModule(SubModule.STORAGE) },
                                    onOpenNetwork = { selectSubModule(SubModule.NETWORK) },
                                    onOpenScreenTime = { selectSubModule(SubModule.SCREEN_TIME) },
                                    onOpenCpuThermal = { selectSubModule(SubModule.CPU_THERMAL) },
                                    onOpenReports = { selectSubModule(SubModule.REPORTS) },
                                    onOpenWidgets = { selectSubModule(SubModule.WIDGETS) },
                                    onOpenNotificationStudio = { selectSubModule(SubModule.NOTIFICATION) }
                                )

                                SubModule.REPORTS -> AnalyticsReportsScreen(
                                    uiState = uiState,
                                    history = history,
                                    bootHistory = bootHistory,
                                    weeklyScreenTime = uiState.todayScreenTime
                                )

                                SubModule.RAM -> RamDetailScreen(
                                    ram = uiState.ram,
                                    history = history,
                                    embedded = true
                                )

                                SubModule.CPU_THERMAL -> CpuThermalDetailScreen(
                                    cpu = uiState.cpuThermal,
                                    embedded = true
                                )

                                SubModule.BATTERY -> BatteryDetailScreen(
                                    battery = uiState.battery,
                                    history = history,
                                    todayUsage = uiState.todayScreenTime,
                                    embedded = true
                                )

                                SubModule.NETWORK -> NetworkDetailScreen(
                                    network = uiState.network,
                                    history = history,
                                    embedded = true
                                )

                                SubModule.STORAGE -> StorageDetailScreen(
                                    storage = uiState.storage,
                                    history = history,
                                    onSelectSafFolder = { viewModel.onSafFolderSelected(it) },
                                    onClearSafFolder = { viewModel.clearInspectedFolder() },
                                    embedded = true
                                )

                                SubModule.SCREEN_TIME -> ScreenTimeScreen(
                                    snapshot = uiState.filteredScreenTime,
                                    onSelectFilter = { filter, start, end ->
                                        viewModel.selectUsageFilter(filter, start, end)
                                    },
                                    onRefresh = { viewModel.refreshPermissions() }
                                )

                                SubModule.DEVICE_INFO -> SystemInfoScreen(
                                    deviceInfo = uiState.deviceInfo,
                                    bootHistory = bootHistory
                                )

                                SubModule.NOTIFICATION -> NotificationStudioScreen(
                                    uiState = uiState,
                                    preferences = preferences,
                                    onToggleNotification = { viewModel.setPersistentNotificationEnabled(it) },
                                    onSelectLayoutStyle = { viewModel.setNotificationLayoutStyle(it) },
                                    onToggleMetric = { key, enabled ->
                                        viewModel.setNotificationMetric(key, enabled)
                                    },
                                    onSelectRefreshInterval = { viewModel.setRefreshIntervalSeconds(it) },
                                    onRefreshPermissions = { viewModel.refreshPermissions() }
                                )

                                SubModule.WIDGETS -> WidgetsStudioScreen(
                                    uiState = uiState
                                )

                                SubModule.PRIVACY_CONTROL -> ControlScreen(
                                    preferences = preferences,
                                    permissionMatrix = uiState.permissionMatrix,
                                    localSnapshotCount = snapshotCount,
                                    onToggleNotification = { viewModel.setPersistentNotificationEnabled(it) },
                                    onSelectNotificationStyle = { viewModel.setNotificationLayoutStyle(it) },
                                    onToggleNotificationMetric = { key, enabled ->
                                        viewModel.setNotificationMetric(key, enabled)
                                    },
                                    onSelectRefreshInterval = { viewModel.setRefreshIntervalSeconds(it) },
                                    onSelectThemeMode = { viewModel.setThemeMode(it) },
                                    onClearHistory = { viewModel.clearLocalHistory() },
                                    onRefreshPermissions = { viewModel.refreshPermissions() }
                                )
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubModuleSwitcherBar(
    subModules: List<SubModule>,
    activeSubModule: SubModule,
    onSelect: (SubModule) -> Unit
) {
    val accents = LocalRamLensAccents.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (accents.isDark) 0.06f else 0.05f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        subModules.forEach { sub ->
            val selected = sub == activeSubModule
            val bg by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                animationSpec = tween(220),
                label = "seg_bg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(220),
                label = "seg_fg"
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .then(
                        if (selected) Modifier.drawBehind {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    listOf(accents.brandStart.copy(alpha = 0.16f), accents.brandEnd.copy(alpha = 0.12f))
                                )
                            )
                        } else Modifier
                    )
                    .clickable { onSelect(sub) }
                    .padding(horizontal = 6.dp, vertical = 9.dp)
                    .testTag("submodule_${sub.name.lowercase()}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = sub.icon,
                    contentDescription = null,
                    tint = if (selected) accents.brandStart else fg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = sub.shortLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Soft colour glow behind the whole app, so screens feel layered instead of flat. */
@Composable
fun Modifier.auroraBackground(): Modifier {
    val accents = LocalRamLensAccents.current
    val base = MaterialTheme.colorScheme.background
    val alphaA = if (accents.isDark) 0.30f else 0.45f
    val alphaB = if (accents.isDark) 0.22f else 0.35f
    return this.drawBehind {
        drawRect(base)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(accents.auroraA.copy(alpha = alphaA), Color.Transparent),
                center = Offset(size.width * 0.1f, 0f),
                radius = size.width * 0.95f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(accents.auroraB.copy(alpha = alphaB), Color.Transparent),
                center = Offset(size.width * 0.95f, size.height * 0.12f),
                radius = size.width * 0.8f
            )
        )
    }
}

@Composable
private fun RamLensNavigationDrawer(
    uiState: SystemUiState,
    activeSubModule: SubModule,
    onSelectSubModule: (SubModule) -> Unit
) {
    val accents = LocalRamLensAccents.current
    ModalDrawerSheet(
        modifier = Modifier.width(304.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp)
        ) {
            // Drawer Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = accents.ram,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "DevicePulse",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = accents.thermalGood,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "100% Offline System Intelligence",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                // Compact Live Telemetry Ribbon inside Drawer
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, accents.cardBorder.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        DrawerMiniMetric("RAM", Formatters.formatPercent(uiState.ram.utilizationPercent), accents.ram)
                        DrawerMiniMetric("BAT", "${uiState.battery.percentage}%", accents.battery)
                        DrawerMiniMetric("TEMP", Formatters.formatTemp(uiState.battery.temperatureCelsius), accents.thermalWarn)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = accents.cardBorder.copy(alpha = 0.5f))

            MainModule.entries.forEachIndexed { modIdx, module ->
                val moduleAccent = accents.segmentPalette[modIdx % accents.segmentPalette.size]
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = module.title.uppercase(),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = moduleAccent,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                SubModule.forModule(module).forEach { sub ->
                    val badgeText = when (sub) {
                        SubModule.LIVE_PULSE -> "Live"
                        SubModule.REPORTS -> "Daily/7d"
                        SubModule.RAM -> Formatters.formatPercent(uiState.ram.utilizationPercent)
                        SubModule.CPU_THERMAL -> uiState.cpuThermal.thermalStatusLabel
                        SubModule.BATTERY -> "${uiState.battery.percentage}%"
                        SubModule.NETWORK -> uiState.network.connectionType
                        SubModule.STORAGE -> Formatters.formatBytes(uiState.storage.availableBytes)
                        SubModule.SCREEN_TIME -> if (uiState.todayScreenTime.hasPermission) {
                            Formatters.formatDurationCompact(uiState.todayScreenTime.totalScreenTimeMillis)
                        } else "Setup"
                        SubModule.DEVICE_INFO -> "${uiState.deviceInfo.sensors.size} sens"
                        SubModule.NOTIFICATION -> "Stats"
                        SubModule.WIDGETS -> "2×2 / 4×2"
                        SubModule.PRIVACY_CONTROL -> "Offline"
                    }

                    NavigationDrawerItem(
                        label = {
                            Text(
                                text = sub.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (activeSubModule == sub) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        selected = activeSubModule == sub,
                        onClick = { onSelectSubModule(sub) },
                        icon = {
                            Icon(
                                imageVector = sub.icon,
                                contentDescription = null,
                                tint = if (activeSubModule == sub) moduleAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        badge = {
                            Text(
                                text = badgeText,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = if (activeSubModule == sub) moduleAccent
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier
                            .padding(NavigationDrawerItemDefaults.ItemPadding)
                            .testTag("drawer_item_${sub.name.lowercase()}")
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DrawerMiniMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
