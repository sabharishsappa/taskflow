package com.sappa.sable.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.home.HomeActions
import com.sappa.sable.ui.home.HomeScreen

/**
 * The real home screen, drawn small. It is laid out at full size and then scaled, so sizes, spacing and
 * positions are exactly those of the home screen and never an imitation.
 */
@Composable
fun HomePreview(settings: LauncherSettings, catalog: Catalog) {
    val window = LocalWindowInfo.current.containerSize
    val shape = remember { RoundedCornerShape(14.dp) }
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .height(280.dp)
                .clip(shape)
                .background(Sable.colors.background)
                .border(1.dp, Sable.colors.divider, shape)
                .clearAndSetSemantics {}
                // Nothing in the preview reacts to touch.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
                .layout { measurable, constraints ->
                    val full = measurable.measure(Constraints.fixed(window.width, window.height))
                    val scale = constraints.maxHeight / window.height.toFloat()
                    layout((window.width * scale).toInt(), constraints.maxHeight) {
                        full.placeWithLayer(0, 0) {
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                    }
                },
        ) {
            HomeScreen(settings, catalog, HomeActions.None, Modifier.padding(vertical = 28.dp))
        }
    }
}
