package com.sappa.sable.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.theme.Motion
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.GlyphButton
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.pressable
import kotlin.math.roundToInt

/** The one side margin used on every settings page. */
val PageMargin = 28.dp

/** A page with a back arrow and a large title. [top] stays in place while the rest scrolls. */
@Composable
fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    top: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    PageFrame(title, onBack, top) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 40.dp),
            content = content,
        )
    }
}

/** [SettingsPage] without its own scrolling, for pages built around a list. */
@Composable
fun PageFrame(
    title: String,
    onBack: () -> Unit,
    top: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Sable.colors.background), contentAlignment = Alignment.TopCenter) {
        // On tablets a full-width row puts the name and its switch too far apart to connect.
        Column(Modifier.safeDrawingPadding().widthIn(max = 640.dp).fillMaxSize()) {
            GlyphButton(
                icon = R.drawable.ic_back,
                description = stringResource(R.string.back),
                onClick = onBack,
                modifier = Modifier.padding(start = PageMargin - 12.dp, top = 8.dp),
            )
            Label(
                text = title,
                style = Sable.type.title,
                modifier = Modifier.padding(horizontal = PageMargin, vertical = 12.dp).semantics { heading() },
            )
            top()
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Label(
        text = text,
        style = Sable.type.caption,
        color = Sable.colors.secondary,
        modifier = Modifier.padding(start = PageMargin, end = PageMargin, top = 28.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
fun Note(text: String) {
    Label(
        text = text,
        style = Sable.type.caption,
        color = Sable.colors.secondary,
        modifier = Modifier.padding(horizontal = PageMargin, vertical = 8.dp),
    )
}

/** A row that opens something. [value] shows the current choice. */
@Composable
fun NavRow(title: String, value: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .pressable(enabled = enabled, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = PageMargin, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Label(title)
        if (value != null) Label(value, style = Sable.type.caption, color = Sable.colors.secondary)
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    val haptics = Sable.haptics
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onValueChange = {
                    haptics.tick()
                    onChange(it)
                },
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = PageMargin, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Label(title)
            if (note != null) Label(note, style = Sable.type.caption, color = Sable.colors.secondary)
        }
        SwitchMark(checked)
    }
}

/** On is a filled pill and off is an outline, so the state never depends on colour alone. */
@Composable
private fun SwitchMark(checked: Boolean) {
    val position by animateFloatAsState(if (checked) 1f else 0f, Sable.motion.spec(Motion.QUICK), label = "switch")
    val colors = Sable.colors
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.size(40.dp, 22.dp)) {
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(colors.accent, cornerRadius = corner, alpha = position)
        drawRoundRect(colors.secondary, cornerRadius = corner, style = Stroke(1.5.dp.toPx()), alpha = 1f - position)
        val inset = size.height / 2
        val along = inset + (size.width - size.height) * position
        drawCircle(
            color = lerp(colors.secondary, colors.background, position),
            radius = size.height / 2 - 5.dp.toPx(),
            center = Offset(if (rightToLeft) size.width - along else along, inset),
        )
    }
}

/** A few options as plain words. The chosen one is bright and underlined. */
@Composable
fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val haptics = Sable.haptics
    Column(Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 10.dp)) {
        Label(title)
        FlowRow(
            Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            options.forEach { (option, name) ->
                val isSelected = option == selected
                Column(
                    Modifier
                        .selectable(
                            selected = isSelected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton,
                            onClick = {
                                haptics.tick()
                                onSelect(option)
                            },
                        )
                        .heightIn(min = 48.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Label(name, color = if (isSelected) Sable.colors.accent else Sable.colors.secondary)
                    Box(
                        Modifier.padding(top = 3.dp).size(18.dp, 2.dp)
                            .graphicsLayer { alpha = if (isSelected) 1f else 0f }
                            .background(Sable.colors.accent),
                    )
                }
            }
        }
    }
}

/**
 * A slider that shows its value. [onChange] runs while dragging, so previews follow the finger. The
 * value is written to storage by the view model, which only keeps the latest one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    display: (Float) -> String,
    onChange: (Float) -> Unit,
) {
    val haptics = Sable.haptics
    // Follows the finger at once. The stored value arrives a moment later and would make it stutter.
    var dragged by remember { mutableFloatStateOf(value) }
    var isDragging by remember { mutableStateOf(false) }
    val shown = if (isDragging) dragged else value
    val text = display(shown)

    Column(Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(title, Modifier.weight(1f))
            Label(text, color = Sable.colors.secondary)
        }
        val state = remember(range) { SliderState(value = shown, trackRange = range) }
        state.value = shown
        Slider(
            state = state,
            onValueChange = { raw ->
                val snapped = (range.start + ((raw - range.start) / step).roundToInt() * step)
                    .coerceIn(range.start, range.endInclusive)
                if (snapped != shown) {
                    haptics.tick()
                    onChange(snapped)
                }
                dragged = snapped
                isDragging = true
            },
            onValueChangeFinished = { isDragging = false },
            modifier = Modifier.height(48.dp).semantics {
                contentDescription = title
                stateDescription = text
            },
            thumb = { Box(Modifier.size(18.dp).clip(CircleShape).background(Sable.colors.accent)) },
            track = { state ->
                val active = Sable.colors.accent
                val rest = Sable.colors.divider
                val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
                Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                    val fraction = (state.value - range.start) / (range.endInclusive - range.start)
                    val split = size.width * if (rightToLeft) 1f - fraction else fraction
                    drawRect(if (rightToLeft) rest else active, size = size.copy(width = split))
                    drawRect(
                        color = if (rightToLeft) active else rest,
                        topLeft = Offset(split, 0f),
                        size = size.copy(width = size.width - split),
                    )
                }
            },
        )
    }
}
