package com.sappa.sable.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.Gesture
import com.sappa.sable.model.LauncherAction
import com.sappa.sable.model.LauncherAction.System
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.Glyph
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.displayName
import com.sappa.sable.ui.common.title

/** Every place an action can be assigned to. */
enum class ActionSlot(@param:StringRes val title: Int, val gesture: Gesture? = null) {
    SWIPE_UP(R.string.gesture_up, Gesture.SWIPE_UP),
    SWIPE_DOWN(R.string.gesture_down, Gesture.SWIPE_DOWN),
    SWIPE_LEFT(R.string.gesture_left, Gesture.SWIPE_LEFT),
    SWIPE_RIGHT(R.string.gesture_right, Gesture.SWIPE_RIGHT),
    DOUBLE_TAP(R.string.gesture_double, Gesture.DOUBLE_TAP),
    LONG_PRESS(R.string.gesture_long, Gesture.LONG_PRESS),
    TAP_CLOCK(R.string.gesture_clock, Gesture.TAP_CLOCK),
    TAP_DATE(R.string.gesture_date, Gesture.TAP_DATE),
    QUICK_START(R.string.quick_start),
    QUICK_END(R.string.quick_end),
    BACK(R.string.back_button),
    HOME(R.string.home_button);

    fun get(settings: LauncherSettings): LauncherAction = when (this) {
        QUICK_START -> settings.quickStart
        QUICK_END -> settings.quickEnd
        BACK -> settings.backAction
        HOME -> settings.homeAction
        else -> settings.action(checkNotNull(gesture))
    }

    fun set(settings: LauncherSettings, action: LauncherAction): LauncherSettings = when (this) {
        QUICK_START -> settings.copy(quickStart = action)
        QUICK_END -> settings.copy(quickEnd = action)
        BACK -> settings.copy(backAction = action)
        HOME -> settings.copy(homeAction = action)
        else -> settings.withAction(checkNotNull(gesture), action)
    }
}

@Composable
fun GestureSettings(settings: LauncherSettings, catalog: Catalog, go: (String) -> Unit, onBack: () -> Unit) {
    SettingsPage(stringResource(R.string.settings_gestures), onBack) {
        ActionSlot.entries.filter { it.gesture != null }.forEach { slot ->
            NavRow(stringResource(slot.title), slot.get(settings).displayName(catalog)) { go(Routes.action(slot)) }
        }
        NavRow(stringResource(R.string.gesture_app), stringResource(R.string.gesture_app_does), enabled = false) {}
        Note(stringResource(R.string.gesture_note))
        if (settings.longPress != System.LAUNCHER_SETTINGS) Note(stringResource(R.string.gesture_settings_note))
    }
}

/** A list of actions, followed by every app. */
@Composable
fun ActionPicker(
    slot: ActionSlot,
    settings: LauncherSettings,
    catalog: Catalog,
    update: Update,
    onBack: () -> Unit,
) {
    val selected = slot.get(settings)
    val select = { action: LauncherAction ->
        update { slot.set(it, action) }
        onBack()
    }
    PageFrame(stringResource(slot.title), onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(System.entries, key = { it.id }) { action ->
                val note = when (action) {
                    System.REST -> stringResource(R.string.action_rest_note)
                    System.NOTIFICATIONS, System.QUICK_SETTINGS -> stringResource(R.string.action_panel_note)
                    else -> null
                }
                OptionRow(stringResource(action.title), note, action == selected) { select(action) }
            }
            item(key = "apps") { SectionTitle(stringResource(R.string.action_open_app)) }
            items(catalog.visible, key = { it.key.toString() }) { app ->
                val action = LauncherAction.OpenApp(app.key)
                OptionRow(app.label, null, action == selected) { select(action) }
            }
        }
    }
}

@Composable
private fun OptionRow(title: String, note: String?, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(
                selected = isSelected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = 52.dp)
            .padding(horizontal = PageMargin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Label(title, color = if (isSelected) Sable.colors.accent else Sable.colors.text)
            if (note != null) Label(note, style = Sable.type.caption, color = Sable.colors.secondary)
        }
        if (isSelected) Glyph(R.drawable.ic_check, null, color = Sable.colors.accent)
    }
}
