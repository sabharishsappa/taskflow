package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppFontStyle

val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val DmSansFamily = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal),
    Font(R.font.dm_sans, FontWeight.Medium),
    Font(R.font.dm_sans, FontWeight.SemiBold),
    Font(R.font.dm_sans, FontWeight.Bold)
)

val InterFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val NunitoFamily = FontFamily(
    Font(R.font.nunito, FontWeight.Normal),
    Font(R.font.nunito, FontWeight.Medium),
    Font(R.font.nunito, FontWeight.SemiBold),
    Font(R.font.nunito, FontWeight.Bold)
)

val LoraFamily = FontFamily(
    Font(R.font.lora, FontWeight.Normal),
    Font(R.font.lora, FontWeight.Medium),
    Font(R.font.lora, FontWeight.SemiBold),
    Font(R.font.lora, FontWeight.Bold)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

fun previewFontFamily(fontStyle: AppFontStyle): FontFamily = when (fontStyle) {
    AppFontStyle.CADENCE -> PlusJakartaSansFamily
    AppFontStyle.INTER -> InterFamily
    AppFontStyle.NUNITO -> NunitoFamily
    AppFontStyle.LORA -> LoraFamily
    AppFontStyle.JETBRAINS_MONO -> JetBrainsMonoFamily
    AppFontStyle.SYSTEM -> FontFamily.Default
}

private fun headingFamilyFor(fontStyle: AppFontStyle): FontFamily = when (fontStyle) {
    AppFontStyle.CADENCE -> PlusJakartaSansFamily
    AppFontStyle.INTER -> InterFamily
    AppFontStyle.NUNITO -> NunitoFamily
    AppFontStyle.LORA -> LoraFamily
    AppFontStyle.JETBRAINS_MONO -> JetBrainsMonoFamily
    AppFontStyle.SYSTEM -> FontFamily.Default
}

private fun bodyFamilyFor(fontStyle: AppFontStyle): FontFamily = when (fontStyle) {
    AppFontStyle.CADENCE -> DmSansFamily
    else -> headingFamilyFor(fontStyle)
}

/**
 * Cadence 2 type scale: oversized, tightly tracked display numerals and headlines
 * paired with a calm, readable body face.
 */
fun buildCadenceTypography(fontStyle: AppFontStyle): Typography {
    val h = headingFamilyFor(fontStyle)
    val b = bodyFamilyFor(fontStyle)
    return Typography(
        displayLarge = TextStyle(fontFamily = h, fontWeight = FontWeight.ExtraBold, fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-2).sp),
        displayMedium = TextStyle(fontFamily = h, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1.5).sp),
        displaySmall = TextStyle(fontFamily = h, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-1).sp),
        headlineLarge = TextStyle(fontFamily = h, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-1).sp),
        headlineMedium = TextStyle(fontFamily = h, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.6).sp),
        headlineSmall = TextStyle(fontFamily = h, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp),
        titleLarge = TextStyle(fontFamily = h, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp),
        titleMedium = TextStyle(fontFamily = h, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
        titleSmall = TextStyle(fontFamily = h, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = b, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontFamily = b, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = b, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontFamily = h, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium = TextStyle(fontFamily = h, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = TextStyle(fontFamily = h, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp)
    )
}
