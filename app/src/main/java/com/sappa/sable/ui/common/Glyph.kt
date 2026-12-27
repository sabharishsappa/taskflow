package com.sappa.sable.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sappa.sable.theme.Sable

/** A thin line icon. Give a [description] unless text next to it already says the same. */
@Composable
fun Glyph(
    @DrawableRes icon: Int,
    description: String?,
    modifier: Modifier = Modifier,
    color: Color = Sable.colors.text,
    size: Dp = 24.dp,
) {
    Image(
        painter = painterResource(icon),
        contentDescription = description,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(color),
    )
}

/** A [Glyph] with a full 48 dp touch target. */
@Composable
fun GlyphButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Sable.colors.text,
) {
    Box(modifier.size(48.dp).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        Glyph(icon, description, color = color)
    }
}
