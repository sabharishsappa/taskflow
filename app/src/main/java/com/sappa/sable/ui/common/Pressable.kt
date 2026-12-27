package com.sappa.sable.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sappa.sable.theme.Motion
import com.sappa.sable.theme.Sable

/**
 * Sable's touch feedback: whatever is pressed dims, with no ripple. Keyboard and switch-access focus
 * gets a visible backdrop, because dimming alone would not show it.
 */
fun Modifier.pressable(
    label: String? = null,
    longLabel: String? = null,
    role: Role? = Role.Button,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val alpha by animateFloatAsState(if (pressed) 0.45f else 1f, Sable.motion.spec(Motion.QUICK), label = "press")
    val focusColor = Sable.colors.divider
    val haptics = Sable.haptics
    this
        .drawBehind { if (focused) drawRoundRect(focusColor, cornerRadius = CornerRadius(8.dp.toPx())) }
        .combinedClickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClickLabel = label,
            role = role,
            onLongClickLabel = longLabel,
            onLongClick = onLongClick?.let {
                {
                    haptics.confirm()
                    it()
                }
            },
            hapticFeedbackEnabled = false,
            onClick = onClick,
        )
        .graphicsLayer { this.alpha = alpha }
}
