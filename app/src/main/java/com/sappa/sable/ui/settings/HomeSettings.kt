package com.sappa.sable.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sappa.sable.R
import com.sappa.sable.model.AppDisplay
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.ClockFormat
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.TextAlignment
import com.sappa.sable.ui.common.displayName
import kotlin.math.roundToInt

typealias Update = ((LauncherSettings) -> LauncherSettings) -> Unit

@Composable
fun HomeSettings(
    settings: LauncherSettings,
    catalog: Catalog,
    update: Update,
    go: (String) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(
        title = stringResource(R.string.settings_home),
        onBack = onBack,
        top = { HomePreview(settings, catalog) },
    ) {
        SectionTitle(stringResource(R.string.section_apps))
        NavRow(
            stringResource(R.string.favourites),
            catalog.favourites.joinToString { it.label }.ifEmpty { stringResource(R.string.favourites_none) },
        ) { go(Routes.FAVOURITES) }
        SliderRow(
            title = stringResource(R.string.home_slots),
            value = settings.homeSlots.toFloat(),
            range = LauncherSettings.HOME_SLOTS.asFloats(),
            step = 1f,
            display = Float::asCount,
        ) { value -> update { it.copy(homeSlots = value.roundToInt()) } }
        SwitchRow(
            stringResource(R.string.home_scroll),
            settings.homeScroll,
            stringResource(R.string.home_scroll_note),
        ) { value -> update { it.copy(homeScroll = value) } }
        DisplayChoice(settings.homeDisplay) { value -> update { it.copy(homeDisplay = value) } }
        ChoiceRow(
            title = stringResource(R.string.alignment),
            options = listOf(
                TextAlignment.START to stringResource(R.string.align_start),
                TextAlignment.CENTER to stringResource(R.string.align_center),
                TextAlignment.END to stringResource(R.string.align_end),
            ),
            selected = settings.homeAlignment,
        ) { value -> update { it.copy(homeAlignment = value) } }
        SliderRow(
            title = stringResource(R.string.text_size),
            value = settings.homeTextSize.toFloat(),
            range = LauncherSettings.TEXT_SIZES.asFloats(),
            step = 1f,
            display = Float::asCount,
        ) { value -> update { it.copy(homeTextSize = value.roundToInt()) } }
        SliderRow(
            title = stringResource(R.string.spacing),
            value = settings.homeSpacing.toFloat(),
            range = LauncherSettings.SPACINGS.asFloats(),
            step = 2f,
            display = Float::asCount,
        ) { value -> update { it.copy(homeSpacing = value.roundToInt()) } }
        SliderRow(
            title = stringResource(R.string.position),
            value = settings.appsPosition,
            range = 0f..1f,
            step = 0.05f,
            display = Float::asPercent,
        ) { value -> update { it.copy(appsPosition = value) } }

        SectionTitle(stringResource(R.string.section_clock))
        ChoiceRow(
            title = stringResource(R.string.clock_format),
            options = listOf(
                ClockFormat.H24 to stringResource(R.string.clock_24),
                ClockFormat.H12 to stringResource(R.string.clock_12),
            ),
            selected = settings.clockFormat,
        ) { value -> update { it.copy(clockFormat = value) } }
        SwitchRow(stringResource(R.string.clock_seconds), settings.showSeconds) { value ->
            update { it.copy(showSeconds = value) }
        }
        SwitchRow(stringResource(R.string.show_date), settings.showDate) { value ->
            update { it.copy(showDate = value) }
        }
        SliderRow(
            title = stringResource(R.string.clock_size),
            value = settings.clockSize.toFloat(),
            range = LauncherSettings.CLOCK_SIZES.asFloats(),
            step = 2f,
            display = Float::asCount,
        ) { value -> update { it.copy(clockSize = value.roundToInt()) } }
        WeightRow(stringResource(R.string.clock_weight), settings.clockWeight) { value ->
            update { it.copy(clockWeight = value) }
        }
        SliderRow(
            title = stringResource(R.string.position),
            value = settings.clockPosition,
            range = 0f..1f,
            step = 0.05f,
            display = Float::asPercent,
        ) { value -> update { it.copy(clockPosition = value) } }

        SectionTitle(stringResource(R.string.section_quick))
        SwitchRow(stringResource(R.string.show_quick), settings.showQuickActions) { value ->
            update { it.copy(showQuickActions = value) }
        }
        NavRow(
            stringResource(R.string.quick_start),
            settings.quickStart.displayName(catalog),
            enabled = settings.showQuickActions,
        ) { go(Routes.action(ActionSlot.QUICK_START)) }
        NavRow(
            stringResource(R.string.quick_end),
            settings.quickEnd.displayName(catalog),
            enabled = settings.showQuickActions,
        ) { go(Routes.action(ActionSlot.QUICK_END)) }
    }
}

@Composable
fun DisplayChoice(selected: AppDisplay, onSelect: (AppDisplay) -> Unit) {
    ChoiceRow(
        title = stringResource(R.string.display),
        options = listOf(
            AppDisplay.TEXT to stringResource(R.string.display_text),
            AppDisplay.ICON_AND_TEXT to stringResource(R.string.display_icons),
        ),
        selected = selected,
        onSelect = onSelect,
    )
}

@Composable
fun WeightRow(title: String, value: Int, onChange: (Int) -> Unit) {
    SliderRow(
        title = title,
        value = value.toFloat(),
        range = 100f..900f,
        step = 100f,
        display = Float::asCount,
    ) { onChange(it.roundToInt()) }
}

internal fun IntRange.asFloats() = first.toFloat()..last.toFloat()
internal fun Float.asCount() = roundToInt().toString()
internal fun Float.asPercent() = "${(this * 100).roundToInt()}%"
