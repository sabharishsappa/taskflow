package com.sappa.sable.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import com.sappa.sable.R
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.ThemeMode
import com.sappa.sable.theme.Fonts
import com.sappa.sable.theme.Palette
import com.sappa.sable.theme.Sable
import java.util.Locale

@Composable
fun AppearanceSettings(
    settings: LauncherSettings,
    catalog: Catalog,
    update: Update,
    go: (String) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(
        title = stringResource(R.string.settings_appearance),
        onBack = onBack,
        top = { HomePreview(settings, catalog) },
    ) {
        ChoiceRow(
            title = stringResource(R.string.theme),
            options = listOf(
                ThemeMode.AMOLED to stringResource(R.string.theme_amoled),
                ThemeMode.DARK to stringResource(R.string.theme_dark),
                ThemeMode.LIGHT to stringResource(R.string.theme_light),
                ThemeMode.SYSTEM to stringResource(R.string.theme_system),
            ),
            selected = settings.theme,
            // Custom background and text colours would cover the new theme, so choosing one clears them.
        ) { value -> update { it.copy(theme = value, background = null, text = null) } }
        if (settings.theme == ThemeMode.SYSTEM) Note(stringResource(R.string.theme_system_note))

        SectionTitle(stringResource(R.string.section_colours))
        ColorSlot.entries.forEach { slot ->
            NavRow(
                stringResource(slot.title),
                slot.stored(settings)?.let(::hex) ?: stringResource(R.string.color_theme),
            ) { go(Routes.color(slot)) }
        }
        if (Palette.contrast(Sable.colors.background, Sable.colors.text) < READABLE) {
            Note(stringResource(R.string.contrast_low))
        }
        SliderRow(
            title = stringResource(R.string.wallpaper),
            value = settings.wallpaper,
            range = 0f..0.9f,
            step = 0.05f,
            display = Float::asPercent,
        ) { value -> update { it.copy(wallpaper = value) } }
        Note(stringResource(R.string.wallpaper_note))

        SectionTitle(stringResource(R.string.section_type))
        ChoiceRow(
            title = stringResource(R.string.font),
            options = Fonts.all.map { it.name to it.label },
            selected = settings.font,
        ) { value -> update { it.copy(font = value) } }
        WeightRow(stringResource(R.string.font_weight), settings.fontWeight) { value ->
            update { it.copy(fontWeight = value) }
        }
        SliderRow(
            title = stringResource(R.string.font_scale),
            value = settings.fontScale,
            range = 0.8f..1.4f,
            step = 0.05f,
            display = Float::asPercent,
        ) { value -> update { it.copy(fontScale = value) } }
        SliderRow(
            title = stringResource(R.string.line_spacing),
            value = settings.lineSpacing,
            range = 1f..1.8f,
            step = 0.1f,
            display = { String.format(Locale.getDefault(), "%.1f", it) },
        ) { value -> update { it.copy(lineSpacing = value) } }
        Note(stringResource(R.string.type_note))

        SectionTitle(stringResource(R.string.section_details))
        SwitchRow(stringResource(R.string.grey_icons), settings.greyIcons, stringResource(R.string.grey_icons_note)) {
                value ->
            update { it.copy(greyIcons = value) }
        }
        SwitchRow(stringResource(R.string.show_status_bar), settings.showStatusBar) { value ->
            update { it.copy(showStatusBar = value) }
        }
    }
}

/** The three colours a user can replace, and what each one means in the settings. */
enum class ColorSlot(val title: Int) {
    ACCENT(R.string.color_accent),
    BACKGROUND(R.string.color_background),
    TEXT(R.string.color_text);

    fun stored(settings: LauncherSettings): Int? = when (this) {
        ACCENT -> settings.accent
        BACKGROUND -> settings.background
        TEXT -> settings.text
    }

    fun current(palette: Palette): Int = when (this) {
        ACCENT -> palette.accent
        BACKGROUND -> palette.background
        TEXT -> palette.text
    }.toArgb()

    fun store(settings: LauncherSettings, color: Int?): LauncherSettings = when (this) {
        ACCENT -> settings.copy(accent = color)
        BACKGROUND -> settings.copy(background = color)
        TEXT -> settings.copy(text = color)
    }
}

internal fun hex(color: Int): String = String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)

/** Reads "#RRGGBB" or "RRGGBB". Returns null for anything else. */
internal fun parseHex(text: String): Int? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 || digits.any { it.digitToIntOrNull(16) == null }) return null
    return 0xFF000000.toInt() or digits.toInt(16)
}

private const val READABLE = 3f
