package com.sappa.sable.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R
import com.sappa.sable.SettingsActivity
import com.sappa.sable.gesture.GestureHandler
import com.sappa.sable.gesture.Swipes
import com.sappa.sable.gesture.launcherGestures
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.Gesture
import com.sappa.sable.model.LauncherAction
import com.sappa.sable.model.LauncherAction.System
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.system.AppShortcut
import com.sappa.sable.system.DefaultHome
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.apps.AppManagementBottomSheet
import com.sappa.sable.ui.apps.AppMenuActions
import com.sappa.sable.ui.apps.RenameDialog
import com.sappa.sable.ui.common.LocalIconLoader
import com.sappa.sable.ui.drawer.AppDrawer
import com.sappa.sable.ui.drawer.DrawerActions
import com.sappa.sable.ui.drawer.DrawerState
import com.sappa.sable.ui.drawer.rememberHideKeyboard
import com.sappa.sable.ui.home.HomeActions
import com.sappa.sable.ui.home.HomeScreen
import com.sappa.sable.ui.home.RestScreen
import com.sappa.sable.ui.home.Welcome
import com.sappa.sable.ui.settings.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Home and drawer in one place, with the gestures, menus and overlays that connect them. */
@Composable
fun LauncherScreen(
    activity: Activity,
    viewModel: LauncherViewModel,
    settings: LauncherSettings,
    homePresses: Flow<Boolean>,
) {
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val drawerContent by viewModel.drawer.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val drawer = remember { DrawerState(scope) }
    drawer.motion = Sable.motion
    val hideKeyboard by rememberUpdatedState(rememberHideKeyboard())

    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    var renaming by remember { mutableStateOf<AppEntry?>(null) }
    var resting by remember { mutableStateOf(false) }
    val messages = remember { SnackbarHostState() }
    val currentSettings by rememberUpdatedState(settings)

    val perform = remember(viewModel, drawer) {
        { action: LauncherAction ->
            when (action) {
                System.DRAWER -> drawer.open(keyboard = currentSettings.drawerKeyboard, direction = 1)
                System.SEARCH -> drawer.open(keyboard = currentSettings.searchKeyboard, direction = -1)
                System.REST -> resting = true
                System.LAUNCHER_SETTINGS -> activity.openSettings()
                else -> viewModel.run(action)
            }
        }
    }

    // region Events from outside

    LaunchedEffect(homePresses) {
        homePresses.collect { wasShowing ->
            val nothingOpen = !drawer.isOpen && menuFor == null && renaming == null && !resting
            menuFor = null
            renaming = null
            resting = false
            if (drawer.isOpen) {
                if (wasShowing) drawer.close() else drawer.closeNow()
            } else if (wasShowing && nothingOpen) {
                perform(currentSettings.homeAction)
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.onlyMatch.collect {
            if (drawer.isOpen) {
                hideKeyboard()
                viewModel.open(it.key)
            }
        }
    }
    // Leaving for another app or locking the phone always comes back to a clean home screen.
    LifecycleStartEffect(drawer) {
        onStopOrDispose {
            resting = false
            menuFor = null
            if (renaming == null) drawer.closeNow()
        }
    }
    // An app that was uninstalled or hidden can't keep its menu open.
    LaunchedEffect(catalog) {
        menuFor = menuFor?.let { open -> catalog.find(open.key)?.takeIf { it.key == open.key } }
    }

    BackHandler {
        when {
            drawer.isOpen && viewModel.query.isNotEmpty() -> viewModel.search("")
            drawer.isOpen -> drawer.close()
            else -> perform(settings.backAction)
        }
    }

    // endregion

    val homeActions = remember(viewModel, perform) {
        object : HomeActions {
            override fun open(app: AppEntry) = viewModel.open(app.key)
            override fun manage(app: AppEntry) { menuFor = app }
            override fun run(action: LauncherAction) = perform(action)
            override fun chooseFavourites() = activity.openSettings(Routes.FAVOURITES)
        }
    }
    val drawerActions = remember(viewModel) {
        object : DrawerActions {
            override fun search(text: String) = viewModel.search(text)

            override fun open(app: AppEntry) {
                hideKeyboard()
                viewModel.open(app.key)
            }

            override fun manage(app: AppEntry) { menuFor = app }

            override fun searchWeb(text: String) {
                hideKeyboard()
                viewModel.searchWeb(text)
            }
        }
    }

    val density = LocalDensity.current
    val haptics = Sable.haptics
    val gestures = remember(drawer, perform, haptics, density) {
        HomeGestures(
            drawer = drawer,
            settings = { currentSettings },
            perform = perform,
            onRecognised = haptics::confirm,
            travel = with(density) { 260.dp.toPx() },
            needed = with(density) { 56.dp.toPx() },
            flick = with(density) { 500.dp.toPx() },
        )
    }
    val topGuard = WindowInsets.statusBars.getTop(density)
    val bottomGuard = WindowInsets.mandatorySystemGestures.getBottom(density)

    CompositionLocalProvider(LocalIconLoader provides viewModel.icons) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Sable.colors.background.copy(alpha = 1f - settings.wallpaper))
                .semantics { testTagsAsResourceId = true },
        ) {
            HomeScreen(
                settings = settings,
                catalog = catalog,
                actions = homeActions,
                modifier = Modifier
                    .fillMaxSize()
                    .shownWhile { drawer.progress < 1f }
                    .graphicsLayer { alpha = 1f - (drawer.progress * 2f).coerceAtMost(1f) }
                    .launcherGestures(gestures, settings.doubleTap != System.NONE, topGuard, bottomGuard)
                    // Not the keyboard: it belongs to the drawer, and must never squeeze the home screen.
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
            )
            AppDrawer(
                state = drawer,
                settings = settings,
                query = viewModel.query,
                content = drawerContent,
                actions = drawerActions,
                modifier = Modifier
                    .shownWhile { drawer.isVisible }
                    .graphicsLayer {
                        alpha = ((drawer.progress - 0.25f) / 0.75f).coerceIn(0f, 1f)
                        translationY = (1f - drawer.progress) * 64.dp.toPx() * drawer.direction
                    }
                    .safeDrawingPadding(),
            )
            SnackbarHost(messages, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()) {
                Snackbar(it, Modifier.padding(horizontal = 8.dp), shape = RoundedCornerShape(12.dp))
            }
            Overlays(activity, viewModel, settings, resting, onWake = { resting = false })
        }

        val menuActions = rememberMenuActions(viewModel, activity, scope, messages, catalog.favourites)
        menuFor?.let { app ->
            AppManagementBottomSheet(
                app = app,
                isPinned = catalog.favourites.any { it.key == app.key },
                isHidden = catalog.hidden.any { it.key == app.key },
                actions = menuActions,
                onRename = { renaming = app },
                onDismiss = { menuFor = null },
            )
        }
        renaming?.let { app ->
            RenameDialog(app, onRename = { viewModel.rename(app, it) }, onDismiss = { renaming = null })
        }
    }
}

@Composable
private fun Overlays(
    activity: Activity,
    viewModel: LauncherViewModel,
    settings: LauncherSettings,
    resting: Boolean,
    onWake: () -> Unit,
) {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        isDefault = DefaultHome.isDefault(context)
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    if (!settings.welcomed) {
        Welcome(
            isDefaultHome = isDefault,
            onSetDefault = { DefaultHome.request(context, request) },
            onDone = { viewModel.update { it.copy(welcomed = true) } },
        )
    }
    if (resting) RestScreen(activity, settings.showStatusBar, onWake)
}

@Composable
private fun rememberMenuActions(
    viewModel: LauncherViewModel,
    activity: Activity,
    scope: CoroutineScope,
    messages: SnackbarHostState,
    favourites: List<AppEntry>,
): AppMenuActions {
    val resources = LocalResources.current
    val pinned by rememberUpdatedState(favourites)
    return remember(viewModel, scope, messages, resources) {
        object : AppMenuActions {
            override suspend fun shortcuts(app: AppEntry) = viewModel.shortcuts(app)
            override fun open(app: AppEntry) = viewModel.open(app.key)
            override fun open(shortcut: AppShortcut) = viewModel.open(shortcut)
            override fun pin(app: AppEntry) = viewModel.pin(app).also { show(R.string.pinned, app) }
            override fun unpin(app: AppEntry) = viewModel.unpin(app)
            override fun rearrange() = activity.openSettings(Routes.FAVOURITES)
            override fun rename(app: AppEntry, name: String?) = viewModel.rename(app, name)
            override fun restore(app: AppEntry) = viewModel.restore(app)
            override fun showInfo(app: AppEntry) = viewModel.showInfo(app)
            override fun uninstall(app: AppEntry) = viewModel.uninstall(app)

            override fun hide(app: AppEntry) {
                val position = pinned.indexOfFirst { it.key == app.key }
                viewModel.hide(app)
                scope.launch {
                    messages.currentSnackbarData?.dismiss()
                    val result = messages.showSnackbar(
                        message = resources.getString(R.string.hidden, app.label),
                        actionLabel = resources.getString(R.string.undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoHide(app, position)
                }
            }

            private fun show(text: Int, app: AppEntry) {
                scope.launch {
                    messages.currentSnackbarData?.dismiss()
                    messages.showSnackbar(resources.getString(text, app.label), duration = SnackbarDuration.Short)
                }
            }
        }
    }
}

/** Connects recognised gestures to actions. Swipes that open the drawer move it with the finger. */
private class HomeGestures(
    private val drawer: DrawerState,
    private val settings: () -> LauncherSettings,
    private val perform: (LauncherAction) -> Unit,
    private val onRecognised: () -> Unit,
    private val travel: Float,
    private val needed: Float,
    private val flick: Float,
) : GestureHandler {

    private fun opensDrawer(gesture: Gesture) =
        settings().action(gesture).let { it == System.DRAWER || it == System.SEARCH }

    override fun onSwipeStart(gesture: Gesture) {
        if (!opensDrawer(gesture)) return
        drawer.beginDrag(
            when (gesture) {
                Gesture.SWIPE_UP -> 1
                Gesture.SWIPE_DOWN -> -1
                else -> 0
            },
        )
    }

    override fun onSwipeMove(gesture: Gesture, distance: Float) {
        if (opensDrawer(gesture)) drawer.dragTo(distance / travel)
    }

    override fun onSwipeEnd(gesture: Gesture, distance: Float, velocity: Float) {
        val action = settings().action(gesture)
        val committed = Swipes.isCommitted(distance, velocity, needed, flick)
        when {
            !opensDrawer(gesture) -> if (committed) perform(action)
            committed -> drawer.open(
                keyboard = settings().let { if (action == System.SEARCH) it.searchKeyboard else it.drawerKeyboard },
            )
            else -> drawer.close()
        }
    }

    override fun onSwipeCancel(gesture: Gesture) {
        if (opensDrawer(gesture)) drawer.close()
    }

    override fun onDoubleTap() {
        onRecognised()
        perform(settings().doubleTap)
    }

    override fun onLongPress() {
        if (settings().longPress == System.NONE) return
        onRecognised()
        perform(settings().longPress)
    }
}

/**
 * Leaves the content out of drawing, touch and screen readers while [visible] is false, but keeps it
 * composed. The drawer then opens on its first frame, without building its list during the swipe.
 */
private fun Modifier.shownWhile(visible: () -> Boolean): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {
        if (visible()) placeable.place(0, 0)
    }
}

private fun Activity.openSettings(route: String? = null) {
    startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_ROUTE, route))
}
