package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalCadenceColors

/**
 * Wraps an activity occurrence card with horizontal swipe actions:
 * - Swipe Right (Start -> End): Complete (or Undo if already completed)
 * - Swipe Left (End -> Start): Skip (or Undo if already skipped)
 *
 * Returning false from confirmValueChange triggers the action immediately and
 * springs the card back cleanly to Settled without removing it abruptly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableOccurrenceContainer(
    isCompleted: Boolean,
    isSkipped: Boolean,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    testTagPrefix: String = "swipe_occurrence",
    content: @Composable RowScope.() -> Unit
) {
    val ext = LocalCadenceColors.current
    val haptic = LocalHapticFeedback.current

    val currentIsCompleted by rememberUpdatedState(isCompleted)
    val currentIsSkipped by rememberUpdatedState(isSkipped)
    val currentOnComplete by rememberUpdatedState(onComplete)
    val currentOnSkip by rememberUpdatedState(onSkip)
    val currentOnUndo by rememberUpdatedState(onUndo)

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            when (targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (currentIsCompleted) currentOnUndo() else currentOnComplete()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (currentIsSkipped) currentOnUndo() else currentOnSkip()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.32f }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier
            .clip(shape)
            .testTag(testTagPrefix),
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val isTriggered = dismissState.targetValue != SwipeToDismissBoxValue.Settled

            val targetBgColor = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (isCompleted) MaterialTheme.colorScheme.secondaryContainer
                    else ext.completedBg
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (isSkipped) MaterialTheme.colorScheme.secondaryContainer
                    else ext.skippedBg
                }
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }
            val targetAccentColor = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (isCompleted) MaterialTheme.colorScheme.onSecondaryContainer
                    else ext.completed
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (isSkipped) MaterialTheme.colorScheme.onSecondaryContainer
                    else ext.skipped
                }
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }

            val bgColor by animateColorAsState(
                targetValue = targetBgColor,
                label = "swipeBgColor"
            )
            val accentColor by animateColorAsState(
                targetValue = targetAccentColor,
                label = "swipeAccentColor"
            )
            val iconScale by animateFloatAsState(
                targetValue = if (isTriggered) 1.18f else 0.9f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "swipeIconScale"
            )

            if (direction == SwipeToDismissBoxValue.Settled) {
                Box(modifier = Modifier.fillMaxSize())
            } else {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = shape,
                    color = bgColor,
                    border = BorderStroke(
                        width = if (isTriggered) 1.5.dp else 1.dp,
                        color = accentColor.copy(alpha = if (isTriggered) 0.7f else 0.35f)
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) {
                            Alignment.CenterStart
                        } else {
                            Alignment.CenterEnd
                        }
                    ) {
                        if (direction == SwipeToDismissBoxValue.StartToEnd) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCompleted) Icons.Rounded.Replay else Icons.Rounded.CheckCircle,
                                    contentDescription = if (isCompleted) "Undo completion" else "Complete",
                                    tint = accentColor,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .scale(iconScale)
                                )
                                Text(
                                    text = if (isCompleted) "Undo" else "Complete",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isSkipped) "Undo" else "Skip",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor
                                )
                                Icon(
                                    imageVector = if (isSkipped) Icons.Rounded.Replay else Icons.Rounded.SkipNext,
                                    contentDescription = if (isSkipped) "Undo skip" else "Skip",
                                    tint = accentColor,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .scale(iconScale)
                                )
                            }
                        }
                    }
                }
            }
        },
        content = content
    )
}
