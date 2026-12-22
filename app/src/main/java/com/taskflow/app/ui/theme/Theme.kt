package com.taskflow.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.taskflow.app.domain.CategoryPalette
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.taskflow.app.domain.ThemeMode
import com.taskflow.app.domain.AccentColor
import androidx.compose.runtime.remember

/** Design tokens: refined indigo accent on neutral, low-chroma surfaces. */
private val Indigo = Color(0xFF4F5BD5)
private val IndigoLight = Color(0xFF8E97F7)

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E9FC),
    onPrimaryContainer = Color(0xFF1E2470),
    secondary = Color(0xFF5E6472),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDEEF2),
    onSecondaryContainer = Color(0xFF22252D),
    tertiary = Color(0xFF0F9F86),
    background = Color(0xFFF4F4F7),
    onBackground = Color(0xFF14161B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14161B),
    surfaceVariant = Color(0xFFF0F1F4),
    onSurfaceVariant = Color(0xFF6A7080),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFAFC),
    surfaceContainer = Color(0xFFF3F4F7),
    surfaceContainerHigh = Color(0xFFEDEEF2),
    surfaceContainerHighest = Color(0xFFE6E8EC),
    outline = Color(0xFFD5D8DF),
    outlineVariant = Color(0xFFECEDF1),
    error = Color(0xFFDC3B3B),
    errorContainer = Color(0xFFFDE8E8),
    onErrorContainer = Color(0xFF7A1414),
    inverseSurface = Color(0xFF23262D),
    inverseOnSurface = Color(0xFFF2F3F5),
    scrim = Color(0xFF000000),
)

private val DarkColors = darkColorScheme(
    primary = IndigoLight,
    onPrimary = Color(0xFF121640),
    primaryContainer = Color(0xFF2B3070),
    onPrimaryContainer = Color(0xFFE0E3FF),
    secondary = Color(0xFFA9AEBB),
    onSecondary = Color(0xFF1B1D22),
    secondaryContainer = Color(0xFF262931),
    onSecondaryContainer = Color(0xFFE2E4E9),
    tertiary = Color(0xFF3CCFB2),
    background = Color(0xFF0B0B0E),
    onBackground = Color(0xFFECEDF0),
    surface = Color(0xFF17181C),
    onSurface = Color(0xFFECEDF0),
    surfaceVariant = Color(0xFF1E2027),
    onSurfaceVariant = Color(0xFF9BA1AE),
    surfaceContainerLowest = Color(0xFF0B0C0F),
    surfaceContainerLow = Color(0xFF14161A),
    surfaceContainer = Color(0xFF1A1C21),
    surfaceContainerHigh = Color(0xFF212329),
    surfaceContainerHighest = Color(0xFF2A2D34),
    outline = Color(0xFF3A3D47),
    outlineVariant = Color(0xFF24262D),
    error = Color(0xFFFF7A7A),
    errorContainer = Color(0xFF4A1B1B),
    onErrorContainer = Color(0xFFFFDADA),
    inverseSurface = Color(0xFFE6E7EA),
    inverseOnSurface = Color(0xFF1A1C21),
    scrim = Color(0xFF000000),
)

@Immutable
data class ExtendedColors(
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
    val cardBorder: Color,
    val isDark: Boolean,
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFF3B82F6), Color(0xFFE8EAEF), false)
}

private val base = FontFamily(
    androidx.compose.ui.text.font.Font(com.taskflow.app.R.font.inter_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(com.taskflow.app.R.font.inter_medium, FontWeight.Medium),
    androidx.compose.ui.text.font.Font(com.taskflow.app.R.font.inter_semibold, FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(com.taskflow.app.R.font.inter_bold, FontWeight.Bold),
)
val TaskflowTypography = Typography(
    displaySmall = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.1).sp),
    titleMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = base, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    bodyMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = base, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = base, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
)

val TaskflowShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val screen = 20.dp
}

/** Swaps the accent colour into a scheme, deriving soft container tones from it. */
private fun withAccent(base: ColorScheme, accent: AccentColor, dark: Boolean): ColorScheme {
    val p = Color(if (dark) accent.dark else accent.light)
    fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)
    return if (dark) base.copy(
        primary = p, onPrimary = mix(p, Color.Black, 0.82f), primaryContainer = mix(base.surface, p, 0.30f), onPrimaryContainer = mix(p, Color.White, 0.75f),
        surfaceTint = p, inversePrimary = mix(p, Color.Black, 0.3f),
    ) else base.copy(
        primary = p, onPrimary = Color.White, primaryContainer = mix(Color.White, p, 0.13f), onPrimaryContainer = mix(p, Color.Black, 0.55f),
        surfaceTint = p, inversePrimary = mix(p, Color.White, 0.4f),
    )
}

@Composable
fun TaskflowTheme(mode: ThemeMode, accent: AccentColor = AccentColor.INDIGO, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors: ColorScheme = remember(dark, accent) { withAccent(if (dark) DarkColors else LightColors, accent, dark) }
    val extended = if (dark) ExtendedColors(Color(0xFF34D399), Color(0xFFFBBF24), Color(0xFFF87171), Color(0xFF60A5FA), Color(0xFF23262E), true)
    else ExtendedColors(Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFF3B82F6), Color(0xFFE9EBF0), false)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(colorScheme = colors, typography = TaskflowTypography, shapes = TaskflowShapes, content = content)
    }
}

object TaskflowColors {
    val extended: ExtendedColors @Composable get() = LocalExtendedColors.current

    /** Muted category colours: distinct from each other, calm next to text, readable in light and dark. */
    val palette = CategoryPalette.colors
}
