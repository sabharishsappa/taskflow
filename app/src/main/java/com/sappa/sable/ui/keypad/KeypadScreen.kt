package com.sappa.sable.ui.keypad

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R
import com.sappa.sable.SettingsActivity
import com.sappa.sable.model.LauncherAction
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.system.DefaultHome
import com.sappa.sable.ui.home.RestScreen
import kotlinx.coroutines.flow.Flow

private enum class MenuItem(val text: Int) {
    TORCH(R.string.action_torch),
    QUICK_SETTINGS(R.string.action_quick_settings),
    REST(R.string.action_rest),
    SET_DEFAULT(R.string.menu_set_default),
    SETTINGS(R.string.menu_settings),
}

/** The home screen as a keypad phone. It shows the chosen apps, and offers no way to the others. */
@Composable
fun KeypadScreen(
    activity: ComponentActivity,
    viewModel: LauncherViewModel,
    settings: LauncherSettings,
    homePresses: Flow<Boolean>,
) {
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val apps by viewModel.phoneApps.collectAsStateWithLifecycle()
    val notices by viewModel.notices.collectAsStateWithLifecycle()

    var state by remember { mutableStateOf(KeypadState()) }
    var isSetUp by remember { mutableStateOf(false) }
    var resting by remember { mutableStateOf(false) }
    var isDefault by remember { mutableStateOf(true) }
    var inboxAllowed by remember { mutableStateOf(true) }
    val askForDefault = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    // Both can change in Android's settings, so they are checked on every return.
    LifecycleResumeEffect(viewModel) {
        isDefault = DefaultHome.isDefault(activity)
        inboxAllowed = viewModel.inbox.isAllowed()
        viewModel.inbox.reconnect()
        onPauseOrDispose {}
    }
    LifecycleStartEffect(Unit) {
        onStopOrDispose {
            state = KeypadState()
            resting = false
        }
    }
    LaunchedEffect(homePresses) {
        homePresses.collect {
            state = KeypadState()
            resting = false
        }
    }

    // Once the apps are there, losing all of them later leads to the setup again.
    LaunchedEffect(catalog.phone.isEmpty()) { if (catalog.phone.isNotEmpty()) isSetUp = false }

    if (catalog.isLoaded && catalog.phone.isEmpty() && !isSetUp) {
        SetupScreen(viewModel, settings, catalog, onDone = {
            viewModel.choosePhoneApps(it)
            // Shows the phone at once. Its apps follow as soon as they are stored.
            isSetUp = true
            if (!DefaultHome.isDefault(activity)) DefaultHome.request(activity, askForDefault)
        })
        return
    }

    val menu = remember(isDefault) { MenuItem.entries.filter { it != MenuItem.SET_DEFAULT || !isDefault } }
    val names = remember(apps) { apps.map { it.entry.label } }
    val contents = Contents(
        apps = apps.size,
        notices = notices.size,
        menu = menu.size,
        inboxAllowed = inboxAllowed,
        match = remember(names, state.typed) { Spelling.match(names, state.typed) },
    )

    fun run(effect: Effect) {
        when (effect) {
            is Effect.OpenApp -> apps.getOrNull(effect.index)?.let { viewModel.open(it.entry.key) }
            is Effect.OpenNotice -> notices.getOrNull(effect.index)?.let(viewModel::open)
            is Effect.ClearNotice -> notices.getOrNull(effect.index)?.let(viewModel::clear)
            is Effect.Dial -> viewModel.dial(effect.number)
            is Effect.RunMenu -> when (menu.getOrNull(effect.index)) {
                MenuItem.TORCH -> viewModel.run(LauncherAction.System.TORCH)
                MenuItem.QUICK_SETTINGS -> viewModel.run(LauncherAction.System.QUICK_SETTINGS)
                MenuItem.REST -> resting = true
                MenuItem.SET_DEFAULT -> DefaultHome.request(activity, askForDefault)
                MenuItem.SETTINGS -> activity.startActivity(Intent(activity, SettingsActivity::class.java))
                null -> Unit
            }
            Effect.OpenPhone -> viewModel.run(LauncherAction.System.PHONE)
            Effect.AllowInbox -> viewModel.inbox.askForAccess(activity)
            Effect.Rest -> resting = true
        }
    }
    fun press(key: Key) {
        val result = state.press(key, contents)
        state = result.state
        result.effect?.let(::run)
    }
    // Tapping a row is the same as moving to it and pressing OK. While typing, the only row is the match.
    fun tap(row: Int) {
        if (!state.isTyping) state = state.copy(selected = row)
        press(Key.Ok)
    }

    BackHandler { if (!state.isAtRest) state = KeypadState() }

    val content = LcdContent(state, contents, apps, notices, menu.map { stringResource(it.text) }, settings.clockFormat)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(KeypadColors.Body)
            .semantics { testTagsAsResourceId = true }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val tall = maxHeight >= 640.dp
        if (maxWidth > maxHeight) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Lcd(content, ::press, ::tap, Modifier.weight(1f).fillMaxHeight())
                Keys(::press, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Lcd(content, ::press, ::tap, Modifier.weight(1f).fillMaxWidth())
                // On a short phone the screen gets more of the room.
                Keys(::press, Modifier.weight(if (tall) 0.92f else 0.78f).fillMaxWidth())
            }
        }
    }
    if (resting) RestScreen(activity, showStatusBar = false, onWake = { resting = false })
}
