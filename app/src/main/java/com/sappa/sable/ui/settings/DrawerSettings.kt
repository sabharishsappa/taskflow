package com.sappa.sable.ui.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.DrawerSort
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.ui.common.ReorderableList
import kotlin.math.roundToInt

@Composable
fun DrawerSettings(
    settings: LauncherSettings,
    catalog: Catalog,
    update: Update,
    go: (String) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.settings_drawer), onBack) {
        ChoiceRow(
            title = stringResource(R.string.sort),
            options = listOf(
                DrawerSort.NAME to stringResource(R.string.sort_name),
                DrawerSort.NAME_REVERSED to stringResource(R.string.sort_name_reversed),
                DrawerSort.MOST_USED to stringResource(R.string.sort_used),
                DrawerSort.NEWEST to stringResource(R.string.sort_newest),
                DrawerSort.CUSTOM to stringResource(R.string.sort_custom),
            ),
            selected = settings.drawerSort,
        ) { value -> update { it.copy(drawerSort = value) } }
        if (settings.drawerSort == DrawerSort.CUSTOM) {
            NavRow(stringResource(R.string.order_edit), stringResource(R.string.order_edit_note)) { go(Routes.ORDER) }
        }
        DisplayChoice(settings.drawerDisplay) { value -> update { it.copy(drawerDisplay = value) } }
        SliderRow(
            title = stringResource(R.string.text_size),
            value = settings.drawerTextSize.toFloat(),
            range = LauncherSettings.TEXT_SIZES.asFloats(),
            step = 1f,
            display = Float::asCount,
        ) { value -> update { it.copy(drawerTextSize = value.roundToInt()) } }
        SliderRow(
            title = stringResource(R.string.row_spacing),
            value = settings.drawerSpacing.toFloat(),
            range = LauncherSettings.SPACINGS.asFloats(),
            step = 2f,
            display = Float::asCount,
        ) { value -> update { it.copy(drawerSpacing = value.roundToInt()) } }
        SwitchRow(stringResource(R.string.show_index), settings.showIndex, stringResource(R.string.show_index_note)) {
                value ->
            update { it.copy(showIndex = value) }
        }

        SectionTitle(stringResource(R.string.section_shortcuts))
        SwitchRow(stringResource(R.string.show_recent), settings.showRecent) { value ->
            update { it.copy(showRecent = value) }
        }
        SwitchRow(stringResource(R.string.show_frequent), settings.showFrequent) { value ->
            update { it.copy(showFrequent = value) }
        }
        Note(stringResource(R.string.counts_note))

        SectionTitle(stringResource(R.string.section_search))
        SwitchRow(stringResource(R.string.search_keyboard), settings.searchKeyboard) { value ->
            update { it.copy(searchKeyboard = value) }
        }
        SwitchRow(stringResource(R.string.drawer_keyboard), settings.drawerKeyboard) { value ->
            update { it.copy(drawerKeyboard = value) }
        }
        SwitchRow(stringResource(R.string.auto_launch), settings.autoLaunch, stringResource(R.string.auto_launch_note)) {
                value ->
            update { it.copy(autoLaunch = value) }
        }
        SwitchRow(stringResource(R.string.search_hidden), settings.searchHidden) { value ->
            update { it.copy(searchHidden = value) }
        }
        NavRow(
            stringResource(R.string.settings_hidden),
            if (catalog.hidden.isEmpty()) stringResource(R.string.hidden_none) else "${catalog.hidden.size}",
        ) { go(Routes.HIDDEN) }
    }
}

@Composable
fun DrawerOrderScreen(viewModel: LauncherViewModel, settings: LauncherSettings, onBack: () -> Unit) {
    val apps by viewModel.customOrder.collectAsStateWithLifecycle()
    PageFrame(stringResource(R.string.order_edit), onBack) {
        ReorderableList(
            items = apps,
            key = { it.key.toString() },
            onReorder = viewModel::reorderDrawer,
            contentPadding = PaddingValues(bottom = 40.dp),
        ) { app, handle -> DraggableAppRow(app, settings, handle) }
    }
}
