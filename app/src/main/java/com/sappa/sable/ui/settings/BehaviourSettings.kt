package com.sappa.sable.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sappa.sable.R
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.ui.common.displayName

@Composable
fun BehaviourSettings(
    settings: LauncherSettings,
    catalog: Catalog,
    update: Update,
    go: (String) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.settings_behaviour), onBack) {
        SwitchRow(stringResource(R.string.haptics), settings.haptics, stringResource(R.string.haptics_note)) { value ->
            update { it.copy(haptics = value) }
        }
        SwitchRow(stringResource(R.string.animations), settings.animations) { value ->
            update { it.copy(animations = value) }
        }
        if (settings.animations) {
            ChoiceRow(
                title = stringResource(R.string.animation_speed),
                options = listOf(
                    0.6f to stringResource(R.string.speed_slow),
                    1f to stringResource(R.string.speed_normal),
                    1.6f to stringResource(R.string.speed_fast),
                ),
                selected = settings.animationSpeed,
            ) { value -> update { it.copy(animationSpeed = value) } }
        }
        SwitchRow(stringResource(R.string.rotate), settings.rotate, stringResource(R.string.rotate_note)) { value ->
            update { it.copy(rotate = value) }
        }

        SectionTitle(stringResource(R.string.section_search))
        SwitchRow(stringResource(R.string.search_keyboard), settings.searchKeyboard) { value ->
            update { it.copy(searchKeyboard = value) }
        }
        SwitchRow(stringResource(R.string.auto_launch), settings.autoLaunch, stringResource(R.string.auto_launch_note)) {
                value ->
            update { it.copy(autoLaunch = value) }
        }

        SectionTitle(stringResource(R.string.section_buttons))
        NavRow(stringResource(R.string.back_button), settings.backAction.displayName(catalog)) {
            go(Routes.action(ActionSlot.BACK))
        }
        NavRow(stringResource(R.string.home_button), settings.homeAction.displayName(catalog)) {
            go(Routes.action(ActionSlot.HOME))
        }
    }
}
