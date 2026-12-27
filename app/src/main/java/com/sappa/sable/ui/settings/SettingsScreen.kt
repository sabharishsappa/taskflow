package com.sappa.sable.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sappa.sable.BuildConfig
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R
import com.sappa.sable.SettingsActivity
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.system.DefaultHome
import com.sappa.sable.theme.Sable

object Routes {
    const val ROOT = "root"
    const val HOME = "home"
    const val FAVOURITES = "favourites"
    const val ADD_FAVOURITES = "add_favourites"
    const val DRAWER = "drawer"
    const val ORDER = "order"
    const val APPEARANCE = "appearance"
    const val COLOR = "color/{which}"
    const val GESTURES = "gestures"
    const val ACTION = "action/{slot}"
    const val BEHAVIOUR = "behaviour"
    const val HIDDEN = "hidden"
    const val ADD_HIDDEN = "add_hidden"
    const val BACKUP = "backup"
    const val PRIVACY = "privacy"
    const val PHONE_APPS = "phone_apps"

    fun color(which: ColorSlot) = "color/${which.name}"
    fun action(slot: ActionSlot) = "action/${slot.name}"

    /** Pages that can be opened from outside the settings. Hidden apps are left out on purpose. */
    val external = setOf(ROOT, FAVOURITES)
}

/** Goes back one page, and ignores a second tap while the first is still moving. */
private fun NavHostController.back(onExit: () -> Unit) {
    if (currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != true) return
    if (!popBackStack()) onExit()
}

private fun NavHostController.go(route: String) {
    if (currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) navigate(route)
}

@Composable
fun SettingsScreen(
    viewModel: LauncherViewModel,
    settings: LauncherSettings,
    start: String,
    request: SettingsActivity.Request,
    onExit: () -> Unit,
) {
    val nav = rememberNavController()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val motion = Sable.motion
    val back = { nav.back(onExit) }
    val update = viewModel::update

    LaunchedEffect(request) {
        if (request.number > 0) {
            nav.navigate(request.route) {
                popUpTo(nav.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = nav,
        startDestination = start,
        modifier = Modifier.fillMaxSize().background(Sable.colors.background).semantics { testTagsAsResourceId = true },
        enterTransition = { fadeIn(motion.spec()) + slideInHorizontally(motion.spec()) { it / 12 } },
        exitTransition = { fadeOut(motion.spec()) },
        popEnterTransition = { fadeIn(motion.spec()) },
        popExitTransition = { fadeOut(motion.spec()) + slideOutHorizontally(motion.spec()) { it / 12 } },
    ) {
        composable(Routes.ROOT) { SettingsHome(viewModel, settings, catalog, nav::go, back) }
        composable(Routes.HOME) { HomeSettings(settings, catalog, update, nav::go, back) }
        composable(Routes.FAVOURITES) { FavouritesScreen(viewModel, settings, catalog, nav::go, back) }
        composable(Routes.ADD_FAVOURITES) {
            AppPicker(
                title = stringResource(R.string.favourites_add),
                apps = catalog.visible,
                settings = settings,
                isSelected = { app -> catalog.favourites.any { it.key == app.key } },
                onToggle = { app, selected -> if (selected) viewModel.pin(app) else viewModel.unpin(app) },
                onBack = back,
            )
        }
        composable(Routes.DRAWER) { DrawerSettings(settings, catalog, update, nav::go, back) }
        composable(Routes.ORDER) { DrawerOrderScreen(viewModel, settings, back) }
        composable(Routes.APPEARANCE) { AppearanceSettings(settings, catalog, update, nav::go, back) }
        composable(Routes.COLOR) { entry ->
            val slot = ColorSlot.entries.firstOrNull { it.name == entry.arguments?.getString("which") }
            if (slot != null) ColorScreen(slot, settings, update, back)
        }
        composable(Routes.GESTURES) { GestureSettings(settings, catalog, nav::go, back) }
        composable(Routes.ACTION) { entry ->
            val slot = ActionSlot.entries.firstOrNull { it.name == entry.arguments?.getString("slot") }
            if (slot != null) ActionPicker(slot, settings, catalog, update, back)
        }
        composable(Routes.BEHAVIOUR) { BehaviourSettings(settings, catalog, update, nav::go, back) }
        composable(Routes.HIDDEN) { HiddenAppsScreen(viewModel, settings, catalog, nav::go, back) }
        composable(Routes.ADD_HIDDEN) {
            AppPicker(
                title = stringResource(R.string.hidden_add),
                apps = catalog.visible,
                settings = settings,
                isSelected = { false },
                onToggle = { app, _ -> viewModel.hide(app) },
                onBack = back,
            )
        }
        composable(Routes.BACKUP) { BackupScreen(viewModel, back) }
        composable(Routes.PRIVACY) { PrivacyScreen(back) }
        composable(Routes.PHONE_APPS) { PhoneAppsScreen(viewModel, settings, catalog, back) }
    }
}

@Composable
private fun SettingsHome(
    viewModel: LauncherViewModel,
    settings: LauncherSettings,
    catalog: Catalog,
    go: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        isDefault = DefaultHome.isDefault(context)
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    SettingsPage(stringResource(R.string.app_name), onBack) {
        if (!isDefault) {
            NavRow(stringResource(R.string.set_default), stringResource(R.string.set_default_note)) {
                DefaultHome.request(context, request)
            }
        }
        SwitchRow(stringResource(R.string.keypad), settings.keypad, stringResource(R.string.keypad_note)) { value ->
            viewModel.update { it.copy(keypad = value) }
        }
        if (settings.keypad) KeypadRows(viewModel, settings, catalog, go) else ClassicRows(catalog, go)
        NavRow(stringResource(R.string.settings_backup), stringResource(R.string.settings_backup_note)) {
            go(Routes.BACKUP)
        }
        NavRow(stringResource(R.string.settings_privacy), stringResource(R.string.settings_privacy_note)) {
            go(Routes.PRIVACY)
        }
        if (isDefault) {
            NavRow(stringResource(R.string.change_default), stringResource(R.string.change_default_note)) {
                DefaultHome.request(context, request)
            }
        }
        Note(stringResource(R.string.version, BuildConfig.VERSION_NAME))
    }
}

/** The settings of the home screen with every app. */
@Composable
private fun ClassicRows(catalog: Catalog, go: (String) -> Unit) {
    NavRow(stringResource(R.string.settings_home), stringResource(R.string.settings_home_note)) { go(Routes.HOME) }
    NavRow(stringResource(R.string.settings_drawer), stringResource(R.string.settings_drawer_note)) {
        go(Routes.DRAWER)
    }
    NavRow(stringResource(R.string.settings_appearance), stringResource(R.string.settings_appearance_note)) {
        go(Routes.APPEARANCE)
    }
    NavRow(stringResource(R.string.settings_gestures), stringResource(R.string.settings_gestures_note)) {
        go(Routes.GESTURES)
    }
    NavRow(stringResource(R.string.settings_behaviour), stringResource(R.string.settings_behaviour_note)) {
        go(Routes.BEHAVIOUR)
    }
    NavRow(
        stringResource(R.string.settings_hidden),
        if (catalog.hidden.isEmpty()) {
            stringResource(R.string.hidden_none)
        } else {
            pluralStringResource(R.plurals.hidden_count, catalog.hidden.size, catalog.hidden.size)
        },
    ) { go(Routes.HIDDEN) }
}
