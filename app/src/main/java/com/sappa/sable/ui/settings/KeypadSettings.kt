package com.sappa.sable.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.ClockFormat
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.Library
import com.sappa.sable.ui.keypad.PhoneAppList

/** The settings that matter while the keypad phone is on. The other home screen's settings are left out. */
@Composable
fun KeypadRows(viewModel: LauncherViewModel, settings: LauncherSettings, catalog: Catalog, go: (String) -> Unit) {
    val context = LocalContext.current
    var inboxAllowed by remember { mutableStateOf(viewModel.inbox.isAllowed()) }
    LifecycleResumeEffect(viewModel) {
        inboxAllowed = viewModel.inbox.isAllowed()
        onPauseOrDispose {}
    }
    NavRow(
        stringResource(R.string.phone_apps),
        catalog.phone.joinToString { it.label }.ifEmpty { stringResource(R.string.favourites_none) },
    ) { go(Routes.PHONE_APPS) }
    NavRow(
        stringResource(R.string.inbox_access),
        stringResource(if (inboxAllowed) R.string.inbox_access_on else R.string.inbox_access_off),
    ) { viewModel.inbox.askForAccess(context) }
    ChoiceRow(
        title = stringResource(R.string.section_clock),
        options = listOf(
            ClockFormat.H24 to stringResource(R.string.clock_24),
            ClockFormat.H12 to stringResource(R.string.clock_12),
        ),
        selected = settings.clockFormat,
    ) { value -> viewModel.update { it.copy(clockFormat = value) } }
    SwitchRow(stringResource(R.string.haptics), settings.haptics, stringResource(R.string.haptics_note)) { value ->
        viewModel.update { it.copy(haptics = value) }
    }
}

@Composable
fun PhoneAppsScreen(viewModel: LauncherViewModel, settings: LauncherSettings, catalog: Catalog, onBack: () -> Unit) {
    val phone = remember(catalog) { viewModel.phoneApp(catalog)?.key }
    PageFrame(
        title = stringResource(R.string.phone_apps),
        onBack = onBack,
        top = { Note(stringResource(R.string.phone_apps_note, catalog.phone.size, Library.MAX_PHONE_APPS)) },
    ) {
        PhoneAppList(
            catalog = catalog,
            settings = settings,
            chosen = catalog.phone.map { it.key },
            fixed = phone?.takeIf { key -> catalog.phone.any { it.key == key } },
            onToggle = viewModel::togglePhoneApp,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
