package com.sappa.sable.ui.keypad

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.Label

private val KeyShape = RoundedCornerShape(10.dp)
private val Gap = 8.dp

/** The lower half of the phone: the call keys around the direction key, and the twelve number keys. */
@Composable
fun Keys(onKey: (Key) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Gap)) {
        Row(Modifier.fillMaxWidth().weight(1.45f), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            PhoneKey(stringResource(R.string.key_call), { onKey(Key.Call) }, Modifier.weight(1f).fillMaxHeight()) {
                PixelGlyph(PixelIcons.Phone, KeypadColors.Green, 30.dp)
            }
            DirectionKey(onKey, Modifier.weight(1.5f).fillMaxHeight())
            PhoneKey(stringResource(R.string.key_end), { onKey(Key.End) }, Modifier.weight(1f).fillMaxHeight()) {
                PixelGlyph(PixelIcons.Cross, KeypadColors.Red, 30.dp)
            }
        }
        for (row in listOf("123", "456", "789", "*0#")) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                for (char in row) NumberKey(char, onKey, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun NumberKey(char: Char, onKey: (Key) -> Unit, modifier: Modifier) {
    val letters = if (char == '0') "+" else Spelling.lettersOn(char)
    val name = when (char) {
        '*' -> stringResource(R.string.key_star)
        '#' -> stringResource(R.string.key_hash)
        else -> char.toString()
    }
    PhoneKey(
        description = name,
        onClick = { onKey(Key.Digit(char)) },
        modifier = modifier,
        longLabel = when (char) {
            '0' -> stringResource(R.string.key_plus)
            in '1'..'9' -> stringResource(R.string.key_hold)
            else -> null
        },
        onLongClick = { onKey(Key.HoldDigit(char)) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The digit has the same place on every key, whether or not there are letters next to it.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Label(char.toString(), style = Sable.type.body.copy(fontSize = fixed(27.dp), lineHeight = fixed(30.dp)))
            }
            Spacer(Modifier.width(9.dp))
            Box(Modifier.weight(1.15f), contentAlignment = Alignment.CenterStart) {
                Label(
                    text = letters,
                    style = Sable.type.body.copy(fontSize = fixed(13.dp), lineHeight = fixed(16.dp)),
                    color = KeypadColors.KeyLetters,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Up, down, left and right around a middle key, all parts of one oval. */
@Composable
private fun DirectionKey(onKey: (Key) -> Unit, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(50)).background(KeypadColors.Direction)) {
        val side = Modifier.weight(1f).fillMaxHeight()
        DirectionPart(stringResource(R.string.key_left), 270f, side) { onKey(Key.Left) }
        Column(Modifier.weight(1.7f).fillMaxHeight()) {
            DirectionPart(stringResource(R.string.key_up), 0f, Modifier.weight(1f).fillMaxWidth()) { onKey(Key.Up) }
            PhoneKey(
                description = stringResource(R.string.key_ok),
                onClick = { onKey(Key.Ok) },
                modifier = Modifier.weight(1.2f).fillMaxWidth(),
                color = KeypadColors.Body,
                shape = RoundedCornerShape(50),
            ) {
                Label(
                    text = stringResource(R.string.key_ok),
                    style = Sable.type.body.copy(fontSize = fixed(16.dp), lineHeight = fixed(18.dp)),
                )
            }
            DirectionPart(stringResource(R.string.key_down), 180f, Modifier.weight(1f).fillMaxWidth()) { onKey(Key.Down) }
        }
        DirectionPart(stringResource(R.string.key_right), 90f, side) { onKey(Key.Right) }
    }
}

@Composable
private fun DirectionPart(description: String, turn: Float, modifier: Modifier, onClick: () -> Unit) {
    PhoneKey(description, onClick, modifier, color = KeypadColors.Direction, shape = RoundedCornerShape(0.dp)) {
        Spacer(
            Modifier.size(12.dp, 7.dp).graphicsLayer { rotationZ = turn }.drawBehind {
                val arrow = Path().apply {
                    moveTo(size.width / 2, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(arrow, KeypadColors.Body)
            },
        )
    }
}

@Composable
private fun PhoneKey(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = KeypadColors.Key,
    shape: RoundedCornerShape = KeyShape,
    longLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val haptics = Sable.haptics
    // A real key is felt when it goes down, not when it comes back up.
    LaunchedEffect(pressed) { if (pressed) haptics.tick() }
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (pressed || focused) KeypadColors.pressed(color) else color)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onLongClickLabel = longLabel,
                onLongClick = onLongClick,
                hapticFeedbackEnabled = false,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Text on a key follows the key's size and not the phone's text size, like print on a real one. */
@Composable
private fun fixed(size: Dp): TextUnit = with(LocalDensity.current) { size.toSp() }
