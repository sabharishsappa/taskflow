package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.local.AppThemeMode

@Immutable
data class RamLensAccents(
    val ram: Color,
    val battery: Color,
    val storage: Color,
    val networkDown: Color,
    val networkUp: Color,
    val thermalGood: Color,
    val thermalWarn: Color,
    val thermalAlert: Color,
    val cardBorder: Color,
    val segmentPalette: List<Color>,
    val systemSegment: Color,
    val isDark: Boolean = true,
    val brandStart: Color = Color(0xFF38BDF8),
    val brandEnd: Color = Color(0xFFA78BFA),
    val auroraA: Color = Color(0xFF38BDF8),
    val auroraB: Color = Color(0xFFA78BFA)
)

private val DarkAccents = RamLensAccents(
    ram = CyanPrimaryDark,
    battery = MintSecondaryDark,
    storage = VioletTertiaryDark,
    networkDown = CyanPrimaryDark,
    networkUp = AmberWarnDark,
    thermalGood = MintSecondaryDark,
    thermalWarn = AmberWarnDark,
    thermalAlert = CoralAlertDark,
    cardBorder = ObsidianBorder,
    segmentPalette = SegmentPaletteDark,
    systemSegment = SystemSegmentDark,
    isDark = true,
    brandStart = Color(0xFF38BDF8),
    brandEnd = Color(0xFFA78BFA),
    auroraA = Color(0xFF1D4ED8),
    auroraB = Color(0xFF7C3AED)
)

private val LightAccents = RamLensAccents(
    ram = CyanPrimaryLight,
    battery = MintSecondaryLight,
    storage = VioletTertiaryLight,
    networkDown = CyanPrimaryLight,
    networkUp = AmberWarnLight,
    thermalGood = MintSecondaryLight,
    thermalWarn = AmberWarnLight,
    thermalAlert = CoralAlertLight,
    cardBorder = StudioBorder,
    segmentPalette = SegmentPaletteLight,
    systemSegment = SystemSegmentLight,
    isDark = false,
    brandStart = Color(0xFF0284C7),
    brandEnd = Color(0xFF7C3AED),
    auroraA = Color(0xFF7DD3FC),
    auroraB = Color(0xFFC4B5FD)
)

val LocalRamLensAccents = staticCompositionLocalOf { DarkAccents }

private val DarkColorScheme = darkColorScheme(
    primary = CyanPrimaryDark,
    onPrimary = Color(0xFF042030),
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = MintSecondaryDark,
    onSecondary = Color(0xFF04261E),
    secondaryContainer = MintContainerDark,
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = VioletTertiaryDark,
    onTertiary = Color(0xFF1F1147),
    tertiaryContainer = VioletContainerDark,
    onTertiaryContainer = Color(0xFFDDD6FE),
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder,
    error = CoralAlertDark,
    onError = Color(0xFF3F0612)
)

private val LightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = Color(0xFF075985),
    secondary = MintSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = MintContainerLight,
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = VioletTertiaryLight,
    onTertiary = Color.White,
    tertiaryContainer = VioletContainerLight,
    onTertiaryContainer = Color(0xFF5B21B6),
    background = StudioBg,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioSurface,
    surfaceContainerLow = StudioBg,
    surfaceContainer = StudioSurfaceVariant,
    surfaceContainerHigh = StudioSurfaceHigh,
    outline = StudioBorder,
    outlineVariant = StudioBorder,
    error = CoralAlertLight,
    onError = Color.White
)

@Composable
fun RamLensTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val accents = if (darkTheme) DarkAccents else LightAccents

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalRamLensAccents provides accents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RamLensTypography,
            content = content
        )
    }
}
