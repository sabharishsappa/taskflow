package com.sappa.annals.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sappa.annals.R
import com.sappa.annals.data.prefs.ThemeMode

val Serif = FontFamily(
    Font(R.font.lora, FontWeight.Normal),
    Font(R.font.lora_medium, FontWeight.Medium),
    Font(R.font.lora_semibold, FontWeight.SemiBold),
    Font(R.font.lora_bold, FontWeight.Bold),
)
val Sans = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

data class Accent(val key: String, val label: String, val light: Color, val dark: Color, val container: Color, val containerDark: Color)

val Accents = listOf(
    Accent("INK", "Midnight ink", Color(0xFF2E3A59), Color(0xFFAFC0EC), Color(0xFFDDE3F3), Color(0xFF2B3550)),
    Accent("TEAL", "Deep teal", Color(0xFF0E5E5A), Color(0xFF7FD3C9), Color(0xFFD1ECE8), Color(0xFF16413E)),
    Accent("PLUM", "Plum", Color(0xFF5E3A6E), Color(0xFFD9B5E8), Color(0xFFEDDDF3), Color(0xFF452C51)),
    Accent("OCHRE", "Antique gold", Color(0xFF7A5A1E), Color(0xFFE6C27A), Color(0xFFF3E6C8), Color(0xFF4F3B14)),
    Accent("FOREST", "Forest", Color(0xFF2F5D3A), Color(0xFF9FD2A9), Color(0xFFD7EBDA), Color(0xFF223F29)),
    Accent("CLARET", "Claret", Color(0xFF7A2E3A), Color(0xFFF0AAB4), Color(0xFFF5DADF), Color(0xFF4F2129)),
    Accent("GRAPHITE", "Graphite", Color(0xFF3B3F46), Color(0xFFC4C8D0), Color(0xFFE2E4E8), Color(0xFF34373D)),
)

fun accentOf(key: String) = Accents.firstOrNull { it.key == key } ?: Accents.first()

/** Extra semantic colours not covered by Material's scheme. */
@Immutable
data class AnnalsColors(
    val gold: Color,
    val timelineLine: Color,
    val subtle: Color,
    val cardBorder: Color,
    val isDark: Boolean,
)

val LocalAnnalsColors = staticCompositionLocalOf {
    AnnalsColors(Color(0xFFC9A45C), Color(0xFFD9D4C7), Color(0xFF6B6F7A), Color(0xFFE7E2D6), false)
}

private fun light(a: Accent): ColorScheme = lightColorScheme(
    primary = a.light,
    onPrimary = Color.White,
    primaryContainer = a.container,
    onPrimaryContainer = a.light,
    secondary = Color(0xFF7A6A4F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0E8D8),
    onSecondaryContainer = Color(0xFF3B3222),
    tertiary = Color(0xFF9A7B3C),
    tertiaryContainer = Color(0xFFF6EBD3),
    onTertiaryContainer = Color(0xFF4A3912),
    background = Color(0xFFF7F5F0),
    onBackground = Color(0xFF1B1F2A),
    surface = Color(0xFFF7F5F0),
    onSurface = Color(0xFF1B1F2A),
    surfaceVariant = Color(0xFFECE8DF),
    onSurfaceVariant = Color(0xFF575B66),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFBF8),
    surfaceContainer = Color(0xFFF3F0E9),
    surfaceContainerHigh = Color(0xFFEDE9E0),
    surfaceContainerHighest = Color(0xFFE6E1D6),
    outline = Color(0xFFB9B4A8),
    outlineVariant = Color(0xFFE2DDD1),
    error = Color(0xFFB3261E),
)

private fun dark(a: Accent): ColorScheme = darkColorScheme(
    primary = a.dark,
    onPrimary = Color(0xFF10131A),
    primaryContainer = a.containerDark,
    onPrimaryContainer = a.dark,
    secondary = Color(0xFFD4C3A3),
    onSecondary = Color(0xFF2A2215),
    secondaryContainer = Color(0xFF3A3222),
    onSecondaryContainer = Color(0xFFEFE2C7),
    tertiary = Color(0xFFE2C27F),
    tertiaryContainer = Color(0xFF4A3B1A),
    onTertiaryContainer = Color(0xFFF5E2B8),
    background = Color(0xFF12151C),
    onBackground = Color(0xFFE6E3DC),
    surface = Color(0xFF12151C),
    onSurface = Color(0xFFE6E3DC),
    surfaceVariant = Color(0xFF2A2E38),
    onSurfaceVariant = Color(0xFFB4B6BE),
    surfaceContainerLowest = Color(0xFF0D1015),
    surfaceContainerLow = Color(0xFF181C24),
    surfaceContainer = Color(0xFF1C2029),
    surfaceContainerHigh = Color(0xFF232833),
    surfaceContainerHighest = Color(0xFF2B303C),
    outline = Color(0xFF5E636F),
    outlineVariant = Color(0xFF353A46),
    error = Color(0xFFF2B8B5),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.3).sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.5.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AnnalsTheme(mode: ThemeMode, accentKey: String, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val accent = accentOf(accentKey)
    val scheme = if (dark) dark(accent) else light(accent)
    val extra = if (dark) AnnalsColors(Color(0xFFE2C27F), Color(0xFF343946), Color(0xFF9A9DA6), Color(0xFF2A2F3A), true)
    else AnnalsColors(Color(0xFFB08A3E), Color(0xFFDCD6C8), Color(0xFF6B6F7A), Color(0xFFE7E2D6), false)
    androidx.compose.runtime.CompositionLocalProvider(LocalAnnalsColors provides extra) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
