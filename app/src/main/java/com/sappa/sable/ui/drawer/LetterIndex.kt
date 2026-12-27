package com.sappa.sable.ui.drawer

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sappa.sable.theme.Sable

/**
 * Letters down the side of the drawer. Touch one, or slide along them, to jump. Screen readers skip it,
 * because search does the same job better there.
 */
@Composable
fun LetterIndex(
    letters: List<String>,
    onLetter: (position: Int) -> Unit,
    onActive: (letter: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = Sable.haptics
    val current by rememberUpdatedState(letters)
    val jump by rememberUpdatedState(onLetter)
    val report by rememberUpdatedState(onActive)
    var active by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(40.dp)
            .clearAndSetSemantics {}
            .pointerInput(haptics) {
                fun select(y: Float) {
                    if (current.isEmpty()) return
                    val position = (y / size.height * current.size).toInt().coerceIn(current.indices)
                    if (position != active) {
                        active = position
                        haptics.tick()
                        report(current[position])
                        jump(position)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    try {
                        select(down.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            select(change.position.y)
                        }
                    } finally {
                        active = null
                        report(null)
                    }
                }
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEachIndexed { position, letter ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val color = if (position == active) Sable.colors.accent else Sable.colors.secondary
                BasicText(
                    text = letter,
                    style = Sable.type.caption.copy(textAlign = TextAlign.Center, lineHeight = 14.sp),
                    color = { color },
                    maxLines = 1,
                    // A long alphabet on a short screen shrinks instead of being cut off.
                    autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 12.sp, stepSize = 1.sp),
                )
            }
        }
    }
}
