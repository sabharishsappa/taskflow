package com.sappa.sable.theme

import android.app.Activity
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.system.Haptics
import com.sappa.sable.system.LocalHaptics

private val LocalPalette = staticCompositionLocalOf<Palette> { error("SableTheme is missing") }

/** Short access to the current theme from any composable. */
object Sable {
    val colors: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current
    val type: Type @Composable @ReadOnlyComposable get() = LocalType.current
    val motion: Motion @Composable @ReadOnlyComposable get() = LocalMotion.current
    val haptics: Haptics @Composable @ReadOnlyComposable get() = LocalHaptics.current
}

/** Turns the stored settings into colours, type, motion and touch feedback for everything inside. */
@Composable
fun SableTheme(settings: LauncherSettings, content: @Composable () -> Unit) {
    val systemIsDark = isSystemInDarkTheme()
    val palette = remember(settings.theme, settings.accent, settings.background, settings.text, systemIsDark) {
        Palette.of(settings, systemIsDark)
    }
    val type = remember(
        settings.font, settings.fontWeight, settings.fontScale, settings.lineSpacing,
        settings.clockSize, settings.clockWeight, settings.homeTextSize, settings.drawerTextSize,
    ) { Type(settings) }
    val motion = remember(settings.animations, settings.animationSpeed) {
        Motion(settings.animations, settings.animationSpeed)
    }
    val view = LocalView.current
    val haptics = remember(view, settings.haptics) { Haptics(view, settings.haptics) }
    val scheme = remember(palette) {
        (if (palette.isLight) lightColorScheme() else darkColorScheme()).copy(
            primary = palette.accent,
            onPrimary = palette.background,
            background = palette.background,
            onBackground = palette.text,
            surface = palette.background,
            onSurface = palette.text,
            onSurfaceVariant = palette.secondary,
            surfaceContainerLow = palette.raised,
            surfaceContainerHigh = palette.raised,
            inverseSurface = palette.raised,
            inverseOnSurface = palette.text,
            inversePrimary = palette.accent,
            outline = palette.divider,
            outlineVariant = palette.divider,
        )
    }
    MaterialTheme(colorScheme = scheme, motionScheme = remember(motion) { motion.asMaterialScheme() }) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalType provides type,
            LocalMotion provides motion,
            LocalHaptics provides haptics,
            LocalTextSelectionColors provides
                TextSelectionColors(palette.accent, palette.accent.copy(alpha = 0.3f)),
            content = content,
        )
    }
}

/** Matches the window behind the content: status bar icons, the backdrop, and the wallpaper if it shows. */
@Composable
fun WindowBackdrop(activity: Activity, showWallpaper: Boolean) {
    val palette = Sable.colors
    SideEffect {
        val window = activity.window
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = palette.isLight
            isAppearanceLightNavigationBars = palette.isLight
        }
        if (showWallpaper) {
            window.setBackgroundDrawable(android.graphics.Color.TRANSPARENT.toDrawable())
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(palette.background.toArgb().toDrawable())
        }
    }
}

/** Clear system bars on every Android version. [WindowBackdrop] then picks icons that suit the theme. */
fun ComponentActivity.drawBehindSystemBars() {
    val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = clear, navigationBarStyle = clear)
}
