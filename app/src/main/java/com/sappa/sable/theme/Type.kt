package com.sappa.sable.theme

import android.graphics.Typeface
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sappa.sable.R
import com.sappa.sable.model.LauncherSettings

/** A font the user can choose. [name] is what gets stored. */
@Immutable
data class FontChoice(val name: String, val label: String, val family: FontFamily)

object Fonts {
    @OptIn(ExperimentalTextApi::class)
    private val geist = FontFamily(
        (100..900 step 100).map { weight ->
            Font(
                R.font.geist,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
            )
        },
    )

    /** Font families Android defines. A phone without one falls back to its standard font. */
    private val systemFamilies = listOf(
        "sans-serif-condensed" to "Condensed",
        "serif" to "Serif",
        "monospace" to "Monospace",
        "serif-monospace" to "Typewriter",
        "casual" to "Casual",
        "cursive" to "Cursive",
        "sans-serif-smallcaps" to "Small caps",
    )

    /** The fonts this phone really has. Families that fall back to the standard font are left out. */
    val all: List<FontChoice> by lazy {
        val standard = Typeface.create("sans-serif", Typeface.NORMAL)
        buildList {
            add(FontChoice(LauncherSettings.FONT_GEIST, "Geist", geist))
            add(FontChoice("sans-serif", "Phone font", FontFamily(standard)))
            systemFamilies.forEach { (name, label) ->
                val typeface = Typeface.create(name, Typeface.NORMAL)
                if (typeface != standard && typeface != Typeface.DEFAULT) {
                    add(FontChoice(name, label, FontFamily(typeface)))
                }
            }
        }
    }

    // The default font is found without asking the phone about the others, which keeps the first frame quick.
    fun family(name: String): FontFamily =
        if (name == LauncherSettings.FONT_GEIST) geist else (all.firstOrNull { it.name == name } ?: all.first()).family
}

/** The launcher's text styles, built from the user's typography settings. */
@Immutable
class Type(private val settings: LauncherSettings) {
    private val family = Fonts.family(settings.font)
    private val weight = FontWeight(settings.fontWeight)

    /** Text in the settings screens, sheets and hints. */
    val title = style(32, FontWeight(300), tight = true)
    val heading = style(20)
    val body = style(17)
    val caption = style(14)

    val clock = style(settings.clockSize, FontWeight(settings.clockWeight), tight = true)
        .copy(fontFeatureSettings = "tnum", lineHeight = 1.em)
    val date = style(17)
    val homeApp = style(settings.homeTextSize)
    val drawerApp = style(settings.drawerTextSize)

    private fun style(size: Int, weight: FontWeight = this.weight, tight: Boolean = false) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = (size * settings.fontScale).sp,
        lineHeight = settings.lineSpacing.em,
        letterSpacing = if (tight) (-0.02).em else TextUnit.Unspecified,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

val LocalType = staticCompositionLocalOf { Type(LauncherSettings()) }
