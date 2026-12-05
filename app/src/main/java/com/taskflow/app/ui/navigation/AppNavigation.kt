package com.taskflow.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.taskflow.app.ui.screens.categories.CategoriesScreen
import com.taskflow.app.ui.screens.main.MainScreen
import com.taskflow.app.ui.screens.settings.SettingsScreen
import com.taskflow.app.ui.state.MainViewModel

/** Three destinations: the activity list, categories and settings. */
@Composable
fun AppNavigation(viewModel: MainViewModel, pendingTaskId: Long?, onPendingTaskConsumed: () -> Unit) {
    val nav = rememberNavController()
    NavHost(
        navController = nav, startDestination = "main",
        enterTransition = { fadeIn(tween(120)) }, exitTransition = { fadeOut(tween(90)) },
        popEnterTransition = { fadeIn(tween(120)) }, popExitTransition = { fadeOut(tween(90)) },
    ) {
        composable("main") {
            MainScreen(
                viewModel = viewModel,
                pendingTaskId = pendingTaskId,
                onPendingTaskConsumed = onPendingTaskConsumed,
                onOpenCategories = { nav.navigate("categories") { launchSingleTop = true } },
                onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } },
            )
        }
        composable("categories") { CategoriesScreen(viewModel, onBack = { nav.popBackStack() }) }
        composable("settings") { SettingsScreen(viewModel, onBack = { nav.popBackStack() }) }
    }
}
