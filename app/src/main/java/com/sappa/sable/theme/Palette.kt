package com.sappa.sable.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.ThemeMode

@Immutable
data class Palette(
    val background: Color,
    val text: Color,
    val secondary: Color,
    val divider: Color,
    val accent: Color,
    /** The background of a bottom sheet or a dialog. */
    val raised: Color,
) {
    val isLight: Boolean get() = background.luminance() > 0.4f

    companion object {
        private val Amoled = Palette(
            background = Color(0xFF000000),
            text = Color(0xFFFFFFFF),
            secondary = Color(0xFF888888),
            divider = Color(0xFF1F1F1F),
            accent = Color(0xFFFFFFFF),
            raised = Color(0xFF101010),
        )
        private val Dark = Palette(
            background = Color(0xFF131416),
            text = Color(0xFFECEDEE),
            secondary = Color(0xFF8D9095),
            divider = Color(0xFF2A2C30),
            accent = Color(0xFFECEDEE),
            raised = Color(0xFF1D1F22),
        )
        private val Light = Palette(
            background = Color(0xFFFAFAF9),
            text = Color(0xFF111111),
            secondary = Color(0xFF6B6B6B),
            divider = Color(0xFFE2E2E0),
            accent = Color(0xFF111111),
            raised = Color(0xFFFFFFFF),
        )

        fun of(settings: LauncherSettings, systemIsDark: Boolean): Palette {
            val base = when (settings.theme) {
                ThemeMode.AMOLED -> Amoled
                ThemeMode.DARK -> Dark
                ThemeMode.LIGHT -> Light
                ThemeMode.SYSTEM -> if (systemIsDark) Amoled else Light
            }
            if (settings.background == null && settings.text == null) {
                return settings.accent?.let { base.copy(accent = Color(it)) } ?: base
            }
            // Greys are mixed from the chosen pair, so they stay readable on any background.
            val background = settings.background?.let(::Color) ?: base.background
            val text = settings.text?.let(::Color) ?: bestTextOn(background, base.text)
            return Palette(
                background = background,
                text = text,
                secondary = lerp(background, text, 0.62f),
                divider = lerp(background, text, 0.14f),
                accent = settings.accent?.let(::Color) ?: text,
                raised = lerp(background, text, 0.06f),
            )
        }

        /** Keeps [preferred] if it can be read on [background], and otherwise picks black or white. */
        private fun bestTextOn(background: Color, preferred: Color): Color = when {
            contrast(background, preferred) >= MIN_CONTRAST -> preferred
            contrast(background, Color.White) >= contrast(background, Color.Black) -> Color.White
            else -> Color.Black
        }

        /** The WCAG contrast ratio, from 1 to 21. */
        fun contrast(a: Color, b: Color): Float {
            val first = a.luminance() + 0.05f
            val second = b.luminance() + 0.05f
            return maxOf(first, second) / minOf(first, second)
        }

        const val MIN_CONTRAST = 4.5f
    }
}
