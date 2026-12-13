package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplaySize
import com.example.data.model.AppFontStyle
import com.example.data.model.ThemeMode

/**
 * Cadence 2 design tokens.
 *
 * Every colour theme is generated from one or two seed accents on top of a shared
 * neutral foundation (warm paper in light mode, deep ink in dark mode), so all
 * twelve themes feel like the same product while keeping their personality.
 */
@Immutable
data class CadenceExtendedColors(
    val completed: Color,
    val completedBg: Color,
    val overdue: Color,
    val overdueBg: Color,
    val rescheduled: Color,
    val rescheduledBg: Color,
    val skipped: Color,
    val skippedBg: Color,
    val pending: Color,
    val pendingBg: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val onHero: Color,
    val accent: Color,
    val accentSoft: Color,
    val card: Color,
    val cardMuted: Color,
    val hairline: Color,
    val dock: Color,
    val flame: Color,
    val isDark: Boolean
) {
    val heroBrush: Brush
        get() = Brush.linearGradient(listOf(heroStart, heroEnd))
}

val LocalCadenceColors = staticCompositionLocalOf {
    buildExtendedColors(AppColorTheme.FOREST_GREEN, isDark = false)
}

private object Neutral {
    // Light: warm paper
    val lBackground = Color(0xFFF4F3EF)
    val lSurface = Color(0xFFFFFFFF)
    val lContainerLowest = Color(0xFFFFFFFF)
    val lContainerLow = Color(0xFFFAF9F6)
    val lContainer = Color(0xFFF0EEE9)
    val lContainerHigh = Color(0xFFE9E7E1)
    val lContainerHighest = Color(0xFFE2DFD8)
    val lOnSurface = Color(0xFF16161A)
    val lOnSurfaceVariant = Color(0xFF6A6970)
    val lOutline = Color(0xFFCFCBC3)
    val lOutlineVariant = Color(0xFFE5E2DB)

    // Dark: deep ink
    val dBackground = Color(0xFF0A0A0D)
    val dSurface = Color(0xFF141519)
    val dContainerLowest = Color(0xFF0E0F12)
    val dContainerLow = Color(0xFF121317)
    val dContainer = Color(0xFF1A1B20)
    val dContainerHigh = Color(0xFF222329)
    val dContainerHighest = Color(0xFF2B2C33)
    val dOnSurface = Color(0xFFF3F3F6)
    val dOnSurfaceVariant = Color(0xFF9C9CA7)
    val dOutline = Color(0xFF3B3C44)
    val dOutlineVariant = Color(0xFF26272D)
}

private data class Seeds(val primary: Color, val second: Color)

private fun seedsFor(theme: AppColorTheme, dark: Boolean): Seeds = when (theme) {
    AppColorTheme.FOREST_GREEN -> if (dark) Seeds(Color(0xFF4ADE80), Color(0xFF2DD4BF)) else Seeds(Color(0xFF15803D), Color(0xFF0D9488))
    AppColorTheme.ROYAL_COBALT -> if (dark) Seeds(Color(0xFF60A5FA), Color(0xFF818CF8)) else Seeds(Color(0xFF2563EB), Color(0xFF4F46E5))
    AppColorTheme.INDIGO_DUSK -> if (dark) Seeds(Color(0xFF818CF8), Color(0xFFC084FC)) else Seeds(Color(0xFF4F46E5), Color(0xFF9333EA))
    AppColorTheme.WARM_TERRACOTTA -> if (dark) Seeds(Color(0xFFFB923C), Color(0xFFF87171)) else Seeds(Color(0xFFC2410C), Color(0xFFDC2626))
    AppColorTheme.ROSE_BERRY -> if (dark) Seeds(Color(0xFFFB7185), Color(0xFFE879F9)) else Seeds(Color(0xFFBE123C), Color(0xFFC026D3))
    AppColorTheme.SLATE_MONO -> if (dark) Seeds(Color(0xFFCBD5E1), Color(0xFF94A3B8)) else Seeds(Color(0xFF1E293B), Color(0xFF475569))
    AppColorTheme.CHARCOAL -> if (dark) Seeds(Color(0xFFB4B8C5), Color(0xFF7D8291)) else Seeds(Color(0xFF3A3D45), Color(0xFF6B6F7B))
    AppColorTheme.ELECTRIC_AQUA -> Seeds(Color(0xFF00E8FC), Color(0xFF3B82F6))
    AppColorTheme.BURNT_PEACH -> Seeds(Color(0xFFF96E46), Color(0xFFF9A846))
    AppColorTheme.TUSCAN_SUN -> Seeds(Color(0xFFF9C846), Color(0xFFF97846))
    AppColorTheme.SOFT_BLUSH -> Seeds(Color(0xFFFFB4B4), Color(0xFFFFD6E0))
    AppColorTheme.SUNSET_PALETTE -> Seeds(Color(0xFFF96E46), Color(0xFF00E8FC))
}

private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
}

/** Darkens (light mode) or lightens (dark mode) a seed until it reads as text on the surface. */
private fun readable(seed: Color, surface: Color, dark: Boolean, minContrast: Float = 3.2f): Color {
    var c = seed
    var i = 0
    val target = if (dark) Color.White else Color.Black
    while (contrast(c, surface) < minContrast && i < 20) {
        c = lerp(c, target, 0.1f)
        i++
    }
    return c
}

private fun onColorFor(bg: Color): Color =
    if (bg.luminance() > 0.45f) Color(0xFF15151A) else Color.White

private fun buildColorScheme(theme: AppColorTheme, dark: Boolean): ColorScheme {
    val seeds = seedsFor(theme, dark)
    return if (!dark) {
        val primary = readable(seeds.primary, Neutral.lSurface, dark = false)
        val secondary = readable(seeds.second, Neutral.lSurface, dark = false)
        val primaryContainer = lerp(Neutral.lSurface, seeds.primary, 0.16f)
        val secondaryContainer = lerp(Neutral.lSurface, seeds.second, 0.14f)
        lightColorScheme(
            primary = primary,
            onPrimary = onColorFor(primary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = lerp(primary, Color.Black, 0.35f),
            inversePrimary = lerp(seeds.primary, Color.White, 0.4f),
            secondary = secondary,
            onSecondary = onColorFor(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = lerp(secondary, Color.Black, 0.4f),
            tertiary = Color(0xFFE38B10),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFEFD6),
            onTertiaryContainer = Color(0xFF5C3300),
            background = Neutral.lBackground,
            onBackground = Neutral.lOnSurface,
            surface = Neutral.lSurface,
            onSurface = Neutral.lOnSurface,
            surfaceVariant = Neutral.lContainer,
            onSurfaceVariant = Neutral.lOnSurfaceVariant,
            surfaceTint = Color.Transparent,
            inverseSurface = Color(0xFF232328),
            inverseOnSurface = Color(0xFFF4F3EF),
            error = Color(0xFFD93A3F),
            onError = Color.White,
            errorContainer = Color(0xFFFDE3E3),
            onErrorContainer = Color(0xFF6B1114),
            outline = Neutral.lOutline,
            outlineVariant = Neutral.lOutlineVariant,
            scrim = Color.Black,
            surfaceBright = Neutral.lSurface,
            surfaceDim = Neutral.lContainerHigh,
            surfaceContainerLowest = Neutral.lContainerLowest,
            surfaceContainerLow = Neutral.lContainerLow,
            surfaceContainer = Neutral.lContainer,
            surfaceContainerHigh = Neutral.lContainerHigh,
            surfaceContainerHighest = Neutral.lContainerHighest
        )
    } else {
        val primary = readable(seeds.primary, Neutral.dSurface, dark = true, minContrast = 4f)
        val secondary = readable(seeds.second, Neutral.dSurface, dark = true, minContrast = 4f)
        val primaryContainer = lerp(Neutral.dSurface, seeds.primary, 0.24f)
        val secondaryContainer = lerp(Neutral.dSurface, seeds.second, 0.2f)
        darkColorScheme(
            primary = primary,
            onPrimary = onColorFor(primary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = lerp(primary, Color.White, 0.55f),
            inversePrimary = lerp(seeds.primary, Color.Black, 0.3f),
            secondary = secondary,
            onSecondary = onColorFor(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = lerp(secondary, Color.White, 0.55f),
            tertiary = Color(0xFFFFB547),
            onTertiary = Color(0xFF3A2000),
            tertiaryContainer = Color(0xFF3D2A0E),
            onTertiaryContainer = Color(0xFFFFDDB0),
            background = Neutral.dBackground,
            onBackground = Neutral.dOnSurface,
            surface = Neutral.dSurface,
            onSurface = Neutral.dOnSurface,
            surfaceVariant = Neutral.dContainer,
            onSurfaceVariant = Neutral.dOnSurfaceVariant,
            surfaceTint = Color.Transparent,
            inverseSurface = Color(0xFFEDEDF0),
            inverseOnSurface = Color(0xFF15151A),
            error = Color(0xFFFF6B6B),
            onError = Color(0xFF3B0708),
            errorContainer = Color(0xFF4A1416),
            onErrorContainer = Color(0xFFFFDADA),
            outline = Neutral.dOutline,
            outlineVariant = Neutral.dOutlineVariant,
            scrim = Color.Black,
            surfaceBright = Neutral.dContainerHigh,
            surfaceDim = Neutral.dBackground,
            surfaceContainerLowest = Neutral.dContainerLowest,
            surfaceContainerLow = Neutral.dContainerLow,
            surfaceContainer = Neutral.dContainer,
            surfaceContainerHigh = Neutral.dContainerHigh,
            surfaceContainerHighest = Neutral.dContainerHighest
        )
    }
}

fun buildExtendedColors(theme: AppColorTheme, isDark: Boolean): CadenceExtendedColors {
    val seeds = seedsFor(theme, isDark)
    val surface = if (isDark) Neutral.dSurface else Neutral.lSurface
    fun bg(c: Color, amount: Float) = lerp(surface, c, amount)

    val completed = if (isDark) Color(0xFF3DDC84) else Color(0xFF138A43)
    val overdue = if (isDark) Color(0xFFFF6B6B) else Color(0xFFD93A3F)
    val rescheduled = if (isDark) Color(0xFFA594F9) else Color(0xFF6447D6)
    val skipped = if (isDark) Color(0xFF8A8C98) else Color(0xFF80828E)
    val pending = if (isDark) Color(0xFFFFC53D) else Color(0xFFD98A00)
    val amount = if (isDark) 0.2f else 0.12f

    // Hero gradient: rich and saturated in both modes so white text always reads.
    val heroStart: Color
    val heroEnd: Color
    if (isDark) {
        heroStart = lerp(seeds.primary, Color.Black, 0.45f)
        heroEnd = lerp(seeds.second, Color.Black, 0.6f)
    } else {
        heroStart = lerp(seeds.primary, Color.Black, if (seeds.primary.luminance() > 0.4f) 0.35f else 0.05f)
        heroEnd = lerp(seeds.second, Color.Black, if (seeds.second.luminance() > 0.4f) 0.45f else 0.2f)
    }
    val accent = readable(seeds.primary, surface, isDark, if (isDark) 4f else 3.2f)

    return CadenceExtendedColors(
        completed = completed,
        completedBg = bg(completed, amount),
        overdue = overdue,
        overdueBg = bg(overdue, amount),
        rescheduled = rescheduled,
        rescheduledBg = bg(rescheduled, amount),
        skipped = skipped,
        skippedBg = bg(skipped, amount),
        pending = pending,
        pendingBg = bg(pending, amount),
        heroStart = heroStart,
        heroEnd = heroEnd,
        onHero = Color.White,
        accent = accent,
        accentSoft = bg(seeds.primary, if (isDark) 0.22f else 0.14f),
        card = surface,
        cardMuted = if (isDark) Neutral.dContainerLow else Neutral.lContainerLow,
        hairline = if (isDark) Color(0x14FFFFFF) else Color(0x0F000000),
        dock = if (isDark) Color(0xFF1C1D22) else Color(0xFFFFFFFF),
        flame = if (isDark) Color(0xFFFF9F43) else Color(0xFFE8740C),
        isDark = isDark
    )
}

/** Seed preview colour for the theme picker, independent of light/dark mode. */
fun themePreviewColors(theme: AppColorTheme, dark: Boolean): Pair<Color, Color> {
    val s = seedsFor(theme, dark)
    return s.primary to s.second
}

val CadenceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun CadenceTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorTheme: AppColorTheme = AppColorTheme.FOREST_GREEN,
    displaySize: AppDisplaySize = AppDisplaySize.DEFAULT,
    fontStyle: AppFontStyle = AppFontStyle.CADENCE,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = remember(colorTheme, darkTheme) { buildColorScheme(colorTheme, darkTheme) }
    val extendedColors = remember(colorTheme, darkTheme) { buildExtendedColors(colorTheme, darkTheme) }
    val typography = remember(fontStyle) { buildCadenceTypography(fontStyle) }
    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density * displaySize.densityScale,
        fontScale = baseDensity.fontScale * displaySize.fontScale
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalCadenceColors provides extendedColors,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = CadenceShapes
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides colorScheme.onBackground,
                content = content
            )
        }
    }
}
