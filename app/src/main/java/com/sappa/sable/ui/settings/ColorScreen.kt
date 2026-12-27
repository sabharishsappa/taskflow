package com.sappa.sable.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.theme.Palette
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.Label
import kotlin.math.roundToInt

private val AccentPresets = listOf(
    0xFFFFFFFF, 0xFFE8C547, 0xFFFF8A5B, 0xFFF2617A, 0xFFB28DFF, 0xFF6EA8FE, 0xFF4FD1C5, 0xFF7BD88F,
).map { it.toInt() }
private val BackgroundPresets = listOf(
    0xFF000000, 0xFF131416, 0xFF14181F, 0xFF161B17, 0xFF1C1613, 0xFFFAFAF9, 0xFFF3EEE4, 0xFFE9EDF0,
).map { it.toInt() }
private val TextPresets = listOf(
    0xFFFFFFFF, 0xFFD9D9D6, 0xFFEBDDC5, 0xFFC9D6DF, 0xFF111111, 0xFF2B2A28, 0xFF1F2A37, 0xFF3A2E27,
).map { it.toInt() }

/** Picks one colour from a few presets, three sliders or a hex code. Changes show at once. */
@Composable
fun ColorScreen(slot: ColorSlot, settings: LauncherSettings, update: Update, onBack: () -> Unit) {
    val palette = Sable.colors
    val current = slot.stored(settings) ?: slot.current(palette)
    // Kept separately from the colour: grey has no hue, so converting back would lose the slider's place.
    var hsv by rememberSaveable { mutableStateOf(toHsv(current)) }

    fun choose(color: Int?) = update { slot.store(it, color) }
    fun pick(color: Int) {
        hsv = toHsv(color)
        choose(color)
    }
    fun slide(index: Int, value: Float) {
        hsv = hsv.copyOf().also { it[index] = value }
        choose(android.graphics.Color.HSVToColor(hsv))
    }

    SettingsPage(stringResource(slot.title), onBack) {
        val presets = when (slot) {
            ColorSlot.ACCENT -> AccentPresets
            ColorSlot.BACKGROUND -> BackgroundPresets
            ColorSlot.TEXT -> TextPresets
        }
        FlowRow(
            Modifier.padding(horizontal = PageMargin - 6.dp, vertical = 8.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { preset -> Swatch(preset, isSelected = preset == current) { pick(preset) } }
        }
        HexRow(current, onColor = ::pick)
        SliderRow(stringResource(R.string.hue), hsv[0], 0f..359f, 1f, { "${it.roundToInt()}°" }) { slide(0, it) }
        SliderRow(stringResource(R.string.saturation), hsv[1], 0f..1f, 0.01f, Float::asPercent) { slide(1, it) }
        SliderRow(stringResource(R.string.brightness), hsv[2], 0f..1f, 0.01f, Float::asPercent) { slide(2, it) }
        val against = if (slot == ColorSlot.BACKGROUND) palette.text else palette.background
        if (Palette.contrast(Color(current), against) < 3f) Note(stringResource(R.string.contrast_low))
        NavRow(
            title = stringResource(R.string.color_reset),
            value = stringResource(R.string.color_reset_note),
            enabled = slot.stored(settings) != null,
        ) {
            choose(null)
            onBack()
        }
    }
}

@Composable
private fun Swatch(color: Int, isSelected: Boolean, onClick: () -> Unit) {
    val name = hex(color)
    Box(
        Modifier
            .size(48.dp)
            .selectable(
                selected = isSelected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) Box(Modifier.size(44.dp).border(1.5.dp, Sable.colors.text, CircleShape))
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(Color(color))
                .border(1.dp, Sable.colors.secondary.copy(alpha = 0.5f), CircleShape),
        )
    }
}

@Composable
private fun HexRow(color: Int, onColor: (Int) -> Unit) {
    // Starts again from the real colour whenever that changes by another route.
    var text by remember(color) { mutableStateOf(hex(color)) }
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.hex_code)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = PageMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(label, Modifier.weight(1f))
        BasicTextField(
            value = text,
            onValueChange = { typed ->
                if (typed.length <= 7) {
                    text = typed
                    parseHex(typed)?.let(onColor)
                }
            },
            modifier = Modifier.width(112.dp).semantics { contentDescription = label },
            singleLine = true,
            textStyle = Sable.type.body.copy(color = Sable.colors.text, fontFeatureSettings = "tnum"),
            cursorBrush = SolidColor(Sable.colors.accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
}

private fun toHsv(color: Int) = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
