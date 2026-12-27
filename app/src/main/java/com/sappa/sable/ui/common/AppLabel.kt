package com.sappa.sable.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.apps.IconLoader
import com.sappa.sable.model.AppEntry
import com.sappa.sable.theme.Sable

val LocalIconLoader = staticCompositionLocalOf<IconLoader?> { null }

private val Grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** An app's name, with its icon if the user wants icons. */
@Composable
fun AppLabel(
    app: AppEntry,
    style: TextStyle,
    showIcon: Boolean,
    greyIcon: Boolean,
    modifier: Modifier = Modifier,
) {
    val profile = if (app.isOtherProfile) stringResource(R.string.work_app, app.label) else null
    Row(
        modifier = if (profile != null) modifier.semantics { contentDescription = profile } else modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (showIcon) {
            val size = with(LocalDensity.current) { (style.fontSize * 1.35f).toDp() }.coerceIn(24.dp, 56.dp)
            AppIcon(app, size, greyIcon)
        }
        Label(app.label, Modifier.weight(1f, fill = false), style = style, maxLines = 1)
        // Two apps with the same name are common with a work profile, so the work one is marked.
        if (app.isOtherProfile && !showIcon) {
            Label(stringResource(R.string.work_mark), style = Sable.type.caption, color = Sable.colors.secondary)
        }
    }
}

@Composable
private fun AppIcon(app: AppEntry, size: Dp, grey: Boolean) {
    val loader = LocalIconLoader.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    // Not keyed by revision: after an update the old icon stays until the new one is ready.
    var icon by remember(app.key, pixels) { mutableStateOf(loader?.cached(app, pixels)) }
    LaunchedEffect(app.key, app.revision, pixels) {
        loader?.load(app, pixels)?.let { icon = it }
    }
    val bitmap = icon
    if (bitmap == null) {
        Spacer(Modifier.size(size))
    } else {
        Image(bitmap, null, Modifier.size(size), colorFilter = if (grey) Grey else null)
    }
}
