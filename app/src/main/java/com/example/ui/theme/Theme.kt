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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplaySize
import com.example.data.model.AppFontStyle
import com.example.data.model.ThemeMode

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
    val isDark: Boolean
)

val LocalCadenceColors = staticCompositionLocalOf {
    buildExtendedColors(AppColorTheme.FOREST_GREEN, isDark = false)
}

private fun buildColorScheme(colorTheme: AppColorTheme, darkTheme: Boolean): ColorScheme {
    return if (!darkTheme) {
        when (colorTheme) {
            AppColorTheme.FOREST_GREEN -> lightColorScheme(
                primary = ForestLightPrimary,
                onPrimary = Color.White,
                primaryContainer = ForestLightPrimaryContainer,
                onPrimaryContainer = ForestLightOnPrimaryContainer,
                secondary = ForestLightSecondary,
                onSecondary = Color.White,
                secondaryContainer = ForestLightSecondaryContainer,
                onSecondaryContainer = ForestLightOnSecondaryContainer,
                tertiary = Color(0xFF047857),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFD1FAE5),
                onTertiaryContainer = Color(0xFF064E3B),
                background = ForestLightBackground,
                onBackground = LightOnSurface,
                surface = LightSurface,
                onSurface = LightOnSurface,
                surfaceVariant = ForestLightSurfaceVariant,
                onSurfaceVariant = LightOnSurfaceVariant,
                surfaceContainerLow = ForestLightSurfaceLow,
                surfaceContainer = LightSurface,
                surfaceContainerHigh = ForestLightSurfaceHigh,
                outline = ForestLightOutline,
                outlineVariant = ForestLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.ROYAL_COBALT -> lightColorScheme(
                primary = CobaltLightPrimary,
                onPrimary = Color.White,
                primaryContainer = CobaltLightPrimaryContainer,
                onPrimaryContainer = CobaltLightOnPrimaryContainer,
                secondary = Color(0xFF0284C7),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE0F2FE),
                onSecondaryContainer = Color(0xFF0C4A6E),
                background = CobaltLightBackground,
                onBackground = Color(0xFF151B26),
                surface = LightSurface,
                onSurface = Color(0xFF151B26),
                surfaceVariant = CobaltLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF525E73),
                surfaceContainerLow = Color(0xFFEEF3FB),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFE1E9F7),
                outline = Color(0xFFBCCAE3),
                outlineVariant = CobaltLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.INDIGO_DUSK -> lightColorScheme(
                primary = IndigoLightPrimary,
                onPrimary = Color.White,
                primaryContainer = IndigoLightPrimaryContainer,
                onPrimaryContainer = IndigoLightOnPrimaryContainer,
                secondary = Color(0xFF7C3AED),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFEDE9FE),
                onSecondaryContainer = Color(0xFF4C1D95),
                background = IndigoLightBackground,
                onBackground = Color(0xFF171726),
                surface = LightSurface,
                onSurface = Color(0xFF171726),
                surfaceVariant = IndigoLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF565670),
                surfaceContainerLow = Color(0xFFF1F1FB),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFE5E5F8),
                outline = Color(0xFFC5C5EA),
                outlineVariant = IndigoLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.WARM_TERRACOTTA -> lightColorScheme(
                primary = TerracottaLightPrimary,
                onPrimary = Color.White,
                primaryContainer = TerracottaLightPrimaryContainer,
                onPrimaryContainer = TerracottaLightOnPrimaryContainer,
                secondary = Color(0xFFD97706),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFEF3C7),
                onSecondaryContainer = Color(0xFF78350F),
                background = TerracottaLightBackground,
                onBackground = Color(0xFF211712),
                surface = LightSurface,
                onSurface = Color(0xFF211712),
                surfaceVariant = TerracottaLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF6B584E),
                surfaceContainerLow = Color(0xFFFAF2EC),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFF2E3D7),
                outline = Color(0xFFDEC5B1),
                outlineVariant = TerracottaLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.ROSE_BERRY -> lightColorScheme(
                primary = RoseLightPrimary,
                onPrimary = Color.White,
                primaryContainer = RoseLightPrimaryContainer,
                onPrimaryContainer = RoseLightOnPrimaryContainer,
                secondary = Color(0xFFDB2777),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFCE7F3),
                onSecondaryContainer = Color(0xFF831843),
                background = RoseLightBackground,
                onBackground = Color(0xFF221418),
                surface = LightSurface,
                onSurface = Color(0xFF221418),
                surfaceVariant = RoseLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF6D535B),
                surfaceContainerLow = Color(0xFFFAEEF1),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFF3DFE4),
                outline = Color(0xFFDFBFC8),
                outlineVariant = RoseLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.SLATE_MONO -> lightColorScheme(
                primary = SlateLightPrimary,
                onPrimary = Color.White,
                primaryContainer = SlateLightPrimaryContainer,
                onPrimaryContainer = SlateLightOnPrimaryContainer,
                secondary = Color(0xFF475569),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFF1F5F9),
                onSecondaryContainer = Color(0xFF1E293B),
                background = SlateLightBackground,
                onBackground = Color(0xFF131820),
                surface = LightSurface,
                onSurface = Color(0xFF131820),
                surfaceVariant = SlateLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF566070),
                surfaceContainerLow = Color(0xFFF2F4F8),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFE5EAF0),
                outline = Color(0xFFC4CEDB),
                outlineVariant = SlateLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.CHARCOAL -> lightColorScheme(
                primary = CharcoalLightPrimary,
                onPrimary = Color.White,
                primaryContainer = CharcoalLightPrimaryContainer,
                onPrimaryContainer = CharcoalLightOnPrimaryContainer,
                secondary = Color(0xFF6B7080),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFECEEF3),
                onSecondaryContainer = Color(0xFF282B33),
                tertiary = TuscanSunLightPrimary,
                onTertiary = Color.White,
                background = CharcoalLightBackground,
                onBackground = Color(0xFF1C1E24),
                surface = LightSurface,
                onSurface = Color(0xFF1C1E24),
                surfaceVariant = CharcoalLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF545863),
                surfaceContainerLow = Color(0xFFF1F2F6),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFE4E6ED),
                outline = Color(0xFFC2C6D1),
                outlineVariant = CharcoalLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.ELECTRIC_AQUA -> lightColorScheme(
                primary = ElectricAquaLightPrimary,
                onPrimary = Color.White,
                primaryContainer = ElectricAquaLightPrimaryContainer,
                onPrimaryContainer = ElectricAquaLightOnPrimaryContainer,
                secondary = ElectricAquaExact,
                onSecondary = Color(0xFF00363D),
                secondaryContainer = Color(0xFFDCFBFD),
                onSecondaryContainer = Color(0xFF00414A),
                tertiary = CharcoalExact,
                onTertiary = Color.White,
                background = ElectricAquaLightBackground,
                onBackground = Color(0xFF0E2124),
                surface = LightSurface,
                onSurface = Color(0xFF0E2124),
                surfaceVariant = ElectricAquaLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF426269),
                surfaceContainerLow = Color(0xFFEBFBFD),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFD5F5F9),
                outline = Color(0xFFA6E3EC),
                outlineVariant = ElectricAquaLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.BURNT_PEACH -> lightColorScheme(
                primary = BurntPeachLightPrimary,
                onPrimary = Color.White,
                primaryContainer = BurntPeachLightPrimaryContainer,
                onPrimaryContainer = BurntPeachLightOnPrimaryContainer,
                secondary = TuscanSunLightPrimary,
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFEF3D0),
                onSecondaryContainer = Color(0xFF4A3500),
                tertiary = CharcoalExact,
                onTertiary = Color.White,
                background = BurntPeachLightBackground,
                onBackground = Color(0xFF261714),
                surface = LightSurface,
                onSurface = Color(0xFF261714),
                surfaceVariant = BurntPeachLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF6E544C),
                surfaceContainerLow = Color(0xFFFFF2EE),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFFCE2DA),
                outline = Color(0xFFECC2B5),
                outlineVariant = BurntPeachLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.TUSCAN_SUN -> lightColorScheme(
                primary = TuscanSunLightPrimary,
                onPrimary = Color.White,
                primaryContainer = TuscanSunLightPrimaryContainer,
                onPrimaryContainer = TuscanSunLightOnPrimaryContainer,
                secondary = BurntPeachExact,
                onSecondary = Color.White,
                secondaryContainer = SoftBlushExact,
                onSecondaryContainer = Color(0xFF5C2214),
                tertiary = CharcoalExact,
                onTertiary = Color.White,
                background = TuscanSunLightBackground,
                onBackground = Color(0xFF241D0B),
                surface = LightSurface,
                onSurface = Color(0xFF241D0B),
                surfaceVariant = TuscanSunLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF6B5D38),
                surfaceContainerLow = Color(0xFFFFF8E3),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFFCEEC2),
                outline = Color(0xFFE6CE83),
                outlineVariant = TuscanSunLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.SOFT_BLUSH -> lightColorScheme(
                primary = SoftBlushLightPrimary,
                onPrimary = Color.White,
                primaryContainer = SoftBlushLightPrimaryContainer,
                onPrimaryContainer = SoftBlushLightOnPrimaryContainer,
                secondary = BurntPeachExact,
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFFEFEA),
                onSecondaryContainer = Color(0xFF692513),
                tertiary = CharcoalExact,
                onTertiary = Color.White,
                background = SoftBlushLightBackground,
                onBackground = Color(0xFF29181B),
                surface = LightSurface,
                onSurface = Color(0xFF29181B),
                surfaceVariant = SoftBlushLightSurfaceVariant,
                onSurfaceVariant = Color(0xFF6E5257),
                surfaceContainerLow = Color(0xFFFFEFEF),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFFCE0E0),
                outline = Color(0xFFEBC0C0),
                outlineVariant = SoftBlushLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )

            AppColorTheme.SUNSET_PALETTE -> lightColorScheme(
                primary = BurntPeachExact,
                onPrimary = Color.White,
                primaryContainer = SoftBlushExact,
                onPrimaryContainer = CharcoalExact,
                secondary = ElectricAquaLightPrimary,
                onSecondary = Color.White,
                secondaryContainer = ElectricAquaLightPrimaryContainer,
                onSecondaryContainer = ElectricAquaLightOnPrimaryContainer,
                tertiary = TuscanSunExact,
                onTertiary = Color(0xFF332400),
                tertiaryContainer = Color(0xFFFEF3D0),
                onTertiaryContainer = Color(0xFF3D2B00),
                background = SunsetLightBackground,
                onBackground = Color(0xFF2A2C33),
                surface = LightSurface,
                onSurface = Color(0xFF2A2C33),
                surfaceVariant = SunsetLightSurfaceVariant,
                onSurfaceVariant = CharcoalExact,
                surfaceContainerLow = Color(0xFFFFF0F0),
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFFCE0E0),
                outline = Color(0xFFE5BDBD),
                outlineVariant = SunsetLightOutlineVariant,
                error = LightError,
                onError = LightOnError,
                errorContainer = LightErrorContainer,
                onErrorContainer = LightOnErrorContainer
            )
        }
    } else {
        when (colorTheme) {
            AppColorTheme.FOREST_GREEN -> darkColorScheme(
                primary = ForestDarkPrimary,
                onPrimary = ForestDarkOnPrimary,
                primaryContainer = ForestDarkPrimaryContainer,
                onPrimaryContainer = ForestDarkOnPrimaryContainer,
                secondary = ForestDarkSecondary,
                onSecondary = ForestDarkOnPrimary,
                secondaryContainer = ForestDarkSecondaryContainer,
                onSecondaryContainer = ForestDarkOnPrimaryContainer,
                background = ForestDarkBackground,
                onBackground = DarkOnSurface,
                surface = ForestDarkSurface,
                onSurface = DarkOnSurface,
                surfaceVariant = ForestDarkSurfaceVariant,
                onSurfaceVariant = DarkOnSurfaceVariant,
                surfaceContainerLow = ForestDarkSurfaceLow,
                surfaceContainer = ForestDarkSurface,
                surfaceContainerHigh = ForestDarkSurfaceHigh,
                outline = ForestDarkOutline,
                outlineVariant = ForestDarkOutlineVariant,
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.ROYAL_COBALT -> darkColorScheme(
                primary = CobaltDarkPrimary,
                onPrimary = CobaltDarkOnPrimary,
                primaryContainer = CobaltDarkPrimaryContainer,
                onPrimaryContainer = Color(0xFFDBEAFE),
                secondary = Color(0xFF38BDF8),
                onSecondary = Color(0xFF082F49),
                secondaryContainer = Color(0xFF075985),
                onSecondaryContainer = Color(0xFFE0F2FE),
                background = CobaltDarkBackground,
                onBackground = Color(0xFFF1F5FB),
                surface = CobaltDarkSurface,
                onSurface = Color(0xFFF1F5FB),
                surfaceVariant = CobaltDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFF98A7C2),
                surfaceContainerLow = Color(0xFF101623),
                surfaceContainer = CobaltDarkSurface,
                surfaceContainerHigh = Color(0xFF222E47),
                outline = Color(0xFF334466),
                outlineVariant = Color(0xFF202B42),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.INDIGO_DUSK -> darkColorScheme(
                primary = IndigoDarkPrimary,
                onPrimary = IndigoDarkOnPrimary,
                primaryContainer = IndigoDarkPrimaryContainer,
                onPrimaryContainer = Color(0xFFE0E7FF),
                secondary = Color(0xFFA78BFA),
                onSecondary = Color(0xFF2E1065),
                secondaryContainer = Color(0xFF5B21B6),
                onSecondaryContainer = Color(0xFFEDE9FE),
                background = IndigoDarkBackground,
                onBackground = Color(0xFFF2F2FA),
                surface = IndigoDarkSurface,
                onSurface = Color(0xFFF2F2FA),
                surfaceVariant = IndigoDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFF9C9CB8),
                surfaceContainerLow = Color(0xFF131321),
                surfaceContainer = IndigoDarkSurface,
                surfaceContainerHigh = Color(0xFF282842),
                outline = Color(0xFF3B3B61),
                outlineVariant = Color(0xFF252540),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.WARM_TERRACOTTA -> darkColorScheme(
                primary = TerracottaDarkPrimary,
                onPrimary = TerracottaDarkOnPrimary,
                primaryContainer = TerracottaDarkPrimaryContainer,
                onPrimaryContainer = Color(0xFFFFEDD5),
                secondary = Color(0xFFFBBF24),
                onSecondary = Color(0xFF451A03),
                secondaryContainer = Color(0xFF78350F),
                onSecondaryContainer = Color(0xFFFEF3C7),
                background = TerracottaDarkBackground,
                onBackground = Color(0xFFFAF3EE),
                surface = TerracottaDarkSurface,
                onSurface = Color(0xFFFAF3EE),
                surfaceVariant = TerracottaDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFFB8A397),
                surfaceContainerLow = Color(0xFF1C140F),
                surfaceContainer = TerracottaDarkSurface,
                surfaceContainerHigh = Color(0xFF362820),
                outline = Color(0xFF523D31),
                outlineVariant = Color(0xFF33251D),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.ROSE_BERRY -> darkColorScheme(
                primary = RoseDarkPrimary,
                onPrimary = RoseDarkOnPrimary,
                primaryContainer = RoseDarkPrimaryContainer,
                onPrimaryContainer = Color(0xFFFFE4E6),
                secondary = Color(0xFFF472B6),
                onSecondary = Color(0xFF500724),
                secondaryContainer = Color(0xFF831843),
                onSecondaryContainer = Color(0xFFFCE7F3),
                background = RoseDarkBackground,
                onBackground = Color(0xFFFAF2F4),
                surface = RoseDarkSurface,
                onSurface = Color(0xFFFAF2F4),
                surfaceVariant = RoseDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFFB89BA4),
                surfaceContainerLow = Color(0xFF1D1015),
                surfaceContainer = RoseDarkSurface,
                surfaceContainerHigh = Color(0xFF3B222B),
                outline = Color(0xFF573440),
                outlineVariant = Color(0xFF361F27),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.SLATE_MONO -> darkColorScheme(
                primary = SlateDarkPrimary,
                onPrimary = SlateDarkOnPrimary,
                primaryContainer = SlateDarkPrimaryContainer,
                onPrimaryContainer = Color(0xFFF1F5F9),
                secondary = Color(0xFF94A3B8),
                onSecondary = Color(0xFF0F172A),
                secondaryContainer = Color(0xFF1E293B),
                onSecondaryContainer = Color(0xFFE2E8F0),
                background = SlateDarkBackground,
                onBackground = Color(0xFFF1F5F9),
                surface = SlateDarkSurface,
                onSurface = Color(0xFFF1F5F9),
                surfaceVariant = SlateDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFF9AA5B4),
                surfaceContainerLow = Color(0xFF13181F),
                surfaceContainer = SlateDarkSurface,
                surfaceContainerHigh = Color(0xFF28313D),
                outline = Color(0xFF3B4757),
                outlineVariant = Color(0xFF242C37),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.CHARCOAL -> darkColorScheme(
                primary = CharcoalDarkPrimary,
                onPrimary = CharcoalDarkOnPrimary,
                primaryContainer = CharcoalDarkPrimaryContainer,
                onPrimaryContainer = Color(0xFFECEEF3),
                secondary = TuscanSunExact,
                onSecondary = Color(0xFF2E2100),
                secondaryContainer = Color(0xFF544214),
                onSecondaryContainer = Color(0xFFFFF0C2),
                background = CharcoalDarkBackground,
                onBackground = Color(0xFFF1F2F6),
                surface = CharcoalDarkSurface,
                onSurface = Color(0xFFF1F2F6),
                surfaceVariant = CharcoalDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFFA0A5B5),
                surfaceContainerLow = Color(0xFF17191E),
                surfaceContainer = CharcoalDarkSurface,
                surfaceContainerHigh = Color(0xFF30343E),
                outline = Color(0xFF474C59),
                outlineVariant = Color(0xFF2C2F38),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.ELECTRIC_AQUA -> darkColorScheme(
                primary = ElectricAquaDarkPrimary,
                onPrimary = ElectricAquaDarkOnPrimary,
                primaryContainer = ElectricAquaDarkPrimaryContainer,
                onPrimaryContainer = Color(0xFFC2F9FF),
                secondary = TuscanSunExact,
                onSecondary = Color(0xFF2E2100),
                secondaryContainer = Color(0xFF5C4404),
                onSecondaryContainer = Color(0xFFFFF0C2),
                background = ElectricAquaDarkBackground,
                onBackground = Color(0xFFEAFBFD),
                surface = ElectricAquaDarkSurface,
                onSurface = Color(0xFFEAFBFD),
                surfaceVariant = ElectricAquaDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFF8BB7BF),
                surfaceContainerLow = Color(0xFF0B181C),
                surfaceContainer = ElectricAquaDarkSurface,
                surfaceContainerHigh = Color(0xFF1E3940),
                outline = Color(0xFF2C545E),
                outlineVariant = Color(0xFF1B333A),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.BURNT_PEACH -> darkColorScheme(
                primary = BurntPeachDarkPrimary,
                onPrimary = BurntPeachDarkOnPrimary,
                primaryContainer = BurntPeachDarkPrimaryContainer,
                onPrimaryContainer = SoftBlushExact,
                secondary = TuscanSunExact,
                onSecondary = Color(0xFF2E2100),
                secondaryContainer = Color(0xFF6B4E00),
                onSecondaryContainer = Color(0xFFFFF0C2),
                background = BurntPeachDarkBackground,
                onBackground = Color(0xFFFCF2EF),
                surface = BurntPeachDarkSurface,
                onSurface = Color(0xFFFCF2EF),
                surfaceVariant = BurntPeachDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFFC2A39A),
                surfaceContainerLow = Color(0xFF1D1310),
                surfaceContainer = BurntPeachDarkSurface,
                surfaceContainerHigh = Color(0xFF3C2822),
                outline = Color(0xFF593C33),
                outlineVariant = Color(0xFF36241F),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.TUSCAN_SUN -> darkColorScheme(
                primary = TuscanSunDarkPrimary,
                onPrimary = TuscanSunDarkOnPrimary,
                primaryContainer = TuscanSunDarkPrimaryContainer,
                onPrimaryContainer = Color(0xFFFFF0C2),
                secondary = BurntPeachExact,
                onSecondary = Color(0xFF330F05),
                secondaryContainer = Color(0xFF7A2810),
                onSecondaryContainer = SoftBlushExact,
                background = TuscanSunDarkBackground,
                onBackground = Color(0xFFFAF6EB),
                surface = TuscanSunDarkSurface,
                onSurface = Color(0xFFFAF6EB),
                surfaceVariant = TuscanSunDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFFBFB493),
                surfaceContainerLow = Color(0xFF1B170D),
                surfaceContainer = TuscanSunDarkSurface,
                surfaceContainerHigh = Color(0xFF38311D),
                outline = Color(0xFF54492B),
                outlineVariant = Color(0xFF332C1A),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.SOFT_BLUSH -> darkColorScheme(
                primary = SoftBlushDarkPrimary,
                onPrimary = SoftBlushDarkOnPrimary,
                primaryContainer = SoftBlushDarkPrimaryContainer,
                onPrimaryContainer = SoftBlushExact,
                secondary = BurntPeachExact,
                onSecondary = Color(0xFF330F05),
                secondaryContainer = Color(0xFF7D2B14),
                onSecondaryContainer = SoftBlushExact,
                background = SoftBlushDarkBackground,
                onBackground = Color(0xFFFCF3F4),
                surface = SoftBlushDarkSurface,
                onSurface = Color(0xFFFCF3F4),
                surfaceVariant = SoftBlushDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFFC2A3A8),
                surfaceContainerLow = Color(0xFF1D1316),
                surfaceContainer = SoftBlushDarkSurface,
                surfaceContainerHigh = Color(0xFF3D2A30),
                outline = Color(0xFF5C3E47),
                outlineVariant = Color(0xFF38262C),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )

            AppColorTheme.SUNSET_PALETTE -> darkColorScheme(
                primary = BurntPeachExact,
                onPrimary = Color(0xFF2B0C03),
                primaryContainer = CharcoalExact,
                onPrimaryContainer = SoftBlushExact,
                secondary = ElectricAquaExact,
                onSecondary = Color(0xFF00363D),
                secondaryContainer = Color(0xFF005C66),
                onSecondaryContainer = Color(0xFFC2F9FF),
                tertiary = TuscanSunExact,
                onTertiary = Color(0xFF2E2100),
                tertiaryContainer = Color(0xFF6B4E00),
                onTertiaryContainer = Color(0xFFFFF0C2),
                background = SunsetDarkBackground,
                onBackground = SoftBlushExact,
                surface = SunsetDarkSurface,
                onSurface = Color(0xFFFAF3F3),
                surfaceVariant = SunsetDarkSurfaceVariant,
                onSurfaceVariant = Color(0xFFB4B7C4),
                surfaceContainerLow = Color(0xFF1B1D24),
                surfaceContainer = SunsetDarkSurface,
                surfaceContainerHigh = Color(0xFF353845),
                outline = Color(0xFF545863),
                outlineVariant = Color(0xFF323540),
                error = DarkError,
                onError = DarkOnError,
                errorContainer = DarkErrorContainer,
                onErrorContainer = DarkOnErrorContainer
            )
        }
    }
}

private fun buildExtendedColors(colorTheme: AppColorTheme, isDark: Boolean): CadenceExtendedColors {
    val (heroStart, heroEnd) = if (!isDark) {
        when (colorTheme) {
            AppColorTheme.FOREST_GREEN -> ForestLightHeroStart to ForestLightHeroEnd
            AppColorTheme.ROYAL_COBALT -> CobaltLightHeroStart to CobaltLightHeroEnd
            AppColorTheme.INDIGO_DUSK -> IndigoLightHeroStart to IndigoLightHeroEnd
            AppColorTheme.WARM_TERRACOTTA -> TerracottaLightHeroStart to TerracottaLightHeroEnd
            AppColorTheme.ROSE_BERRY -> RoseLightHeroStart to RoseLightHeroEnd
            AppColorTheme.SLATE_MONO -> SlateLightHeroStart to SlateLightHeroEnd
            AppColorTheme.CHARCOAL -> CharcoalLightHeroStart to CharcoalLightHeroEnd
            AppColorTheme.ELECTRIC_AQUA -> ElectricAquaLightHeroStart to ElectricAquaLightHeroEnd
            AppColorTheme.BURNT_PEACH -> BurntPeachLightHeroStart to BurntPeachLightHeroEnd
            AppColorTheme.TUSCAN_SUN -> TuscanSunLightHeroStart to TuscanSunLightHeroEnd
            AppColorTheme.SOFT_BLUSH -> SoftBlushLightHeroStart to SoftBlushLightHeroEnd
            AppColorTheme.SUNSET_PALETTE -> SunsetLightHeroStart to SunsetLightHeroEnd
        }
    } else {
        when (colorTheme) {
            AppColorTheme.FOREST_GREEN -> ForestDarkHeroStart to ForestDarkHeroEnd
            AppColorTheme.ROYAL_COBALT -> CobaltDarkHeroStart to CobaltDarkHeroEnd
            AppColorTheme.INDIGO_DUSK -> IndigoDarkHeroStart to IndigoDarkHeroEnd
            AppColorTheme.WARM_TERRACOTTA -> TerracottaDarkHeroStart to TerracottaDarkHeroEnd
            AppColorTheme.ROSE_BERRY -> RoseDarkHeroStart to RoseDarkHeroEnd
            AppColorTheme.SLATE_MONO -> SlateDarkHeroStart to SlateDarkHeroEnd
            AppColorTheme.CHARCOAL -> CharcoalDarkHeroStart to CharcoalDarkHeroEnd
            AppColorTheme.ELECTRIC_AQUA -> ElectricAquaDarkHeroStart to ElectricAquaDarkHeroEnd
            AppColorTheme.BURNT_PEACH -> BurntPeachDarkHeroStart to BurntPeachDarkHeroEnd
            AppColorTheme.TUSCAN_SUN -> TuscanSunDarkHeroStart to TuscanSunDarkHeroEnd
            AppColorTheme.SOFT_BLUSH -> SoftBlushDarkHeroStart to SoftBlushDarkHeroEnd
            AppColorTheme.SUNSET_PALETTE -> SunsetDarkHeroStart to SunsetDarkHeroEnd
        }
    }

    return if (!isDark) {
        CadenceExtendedColors(
            completed = StatusCompletedLight,
            completedBg = StatusCompletedBgLight,
            overdue = StatusOverdueLight,
            overdueBg = StatusOverdueBgLight,
            rescheduled = StatusRescheduledLight,
            rescheduledBg = StatusRescheduledBgLight,
            skipped = StatusSkippedLight,
            skippedBg = StatusSkippedBgLight,
            pending = StatusPendingLight,
            pendingBg = StatusPendingBgLight,
            heroStart = heroStart,
            heroEnd = heroEnd,
            isDark = false
        )
    } else {
        CadenceExtendedColors(
            completed = StatusCompletedDark,
            completedBg = StatusCompletedBgDark,
            overdue = StatusOverdueDark,
            overdueBg = StatusOverdueBgDark,
            rescheduled = StatusRescheduledDark,
            rescheduledBg = StatusRescheduledBgDark,
            skipped = StatusSkippedDark,
            skippedBg = StatusSkippedBgDark,
            pending = StatusPendingDark,
            pendingBg = StatusPendingBgDark,
            heroStart = heroStart,
            heroEnd = heroEnd,
            isDark = true
        )
    }
}

val CadenceShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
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

    val colorScheme = buildColorScheme(colorTheme, darkTheme)
    val extendedColors = buildExtendedColors(colorTheme, darkTheme)
    val typography = buildCadenceTypography(fontStyle)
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
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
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
            shapes = CadenceShapes,
            content = content
        )
    }
}
