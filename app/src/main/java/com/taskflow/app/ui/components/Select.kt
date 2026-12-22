package com.taskflow.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One choice in a dropdown. [color] draws a dot, [icon] or [emoji] a leading mark. */
data class Choice<T>(val value: T, val label: String, val color: Color? = null, val icon: ImageVector? = null, val emoji: String? = null, val hint: String? = null)

/**
 * A settings-style row that opens a dropdown for a single choice: the current value sits on the right with an
 * up/down mark, and the menu shows a check next to the chosen item.
 */
@Composable
fun <T> SelectRow(
    icon: ImageVector?, label: String, choices: List<Choice<T>>, selected: T, onSelect: (T) -> Unit,
    modifier: Modifier = Modifier, subtitle: String? = null, enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val current = choices.firstOrNull { it.value == selected }
    Box(modifier) {
        FieldRow(icon, label, subtitle, current?.label ?: "None", current?.color, enabled, open, "$label: ${current?.label ?: "None"}") { open = true }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            choices.forEach { c ->
                ChoiceItem(c, c.value == selected, multi = false) { onSelect(c.value); open = false }
            }
        }
    }
}

/** Like [SelectRow], for picking several: each item has a tick box and the menu stays open until Done. */
@Composable
fun <T> MultiSelectRow(
    icon: ImageVector?, label: String, choices: List<Choice<T>>, selected: Set<T>, onToggle: (T) -> Unit,
    modifier: Modifier = Modifier, empty: String = "None", onClear: (() -> Unit)? = null,
    extra: (@Composable (close: () -> Unit) -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val picked = choices.filter { it.value in selected }
    val value = when {
        picked.isEmpty() -> empty
        picked.size <= 2 -> picked.joinToString(", ") { it.label }
        else -> "${picked.first().label} +${picked.size - 1}"
    }
    Box(modifier) {
        FieldRow(icon, label, null, value, picked.singleOrNull()?.color, true, open, "$label: $value") { open = true }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            choices.forEach { c -> ChoiceItem(c, c.value in selected, multi = true) { onToggle(c.value) } }
            extra?.invoke { open = false }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
            Row(Modifier.widthIn(min = 220.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                if (onClear != null && selected.isNotEmpty()) MenuAction("Clear") { onClear() } else Spacer(Modifier.width(1.dp))
                MenuAction("Done", strong = true) { open = false }
            }
        }
    }
}

/** The menu body on its own, for a dropdown opened from any anchor. */
@Composable
fun <T> ChoiceMenu(expanded: Boolean, onDismiss: () -> Unit, choices: List<Choice<T>>, selected: Set<T>, multi: Boolean, onPick: (T) -> Unit) {
    DropdownMenu(expanded, onDismiss, shape = RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        choices.forEach { c -> ChoiceItem(c, c.value in selected, multi) { onPick(c.value); if (!multi) onDismiss() } }
        if (multi) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
            Row(Modifier.widthIn(min = 220.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) { MenuAction("Done", strong = true, onClick = onDismiss) }
        }
    }
}

@Composable
private fun FieldRow(
    icon: ImageVector?, label: String, subtitle: String?, value: String, dot: Color?, enabled: Boolean, open: Boolean, desc: String, onClick: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = enabled, onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .semantics { contentDescription = desc; role = Role.DropdownList },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f).widthIn(min = 64.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (enabled) MaterialTheme.colorScheme.onSurface else muted)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = muted)
        }
        Row(
            Modifier.padding(start = 10.dp).clip(RoundedCornerShape(10.dp))
                .background(if (open) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).widthIn(max = 170.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dot != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(6.dp)) }
            Text(
                value, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Rounded.UnfoldMore, null, tint = muted, modifier = Modifier.padding(start = 2.dp).size(18.dp))
        }
    }
}

@Composable
private fun <T> ChoiceItem(c: Choice<T>, on: Boolean, multi: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.widthIn(min = 220.dp).heightIn(min = 46.dp).padding(horizontal = 6.dp).clip(RoundedCornerShape(10.dp))
            .background(if (on && !multi) accent.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp)
            .semantics { contentDescription = c.label + if (on) ", selected" else ""; selected = on; role = if (multi) Role.Checkbox else Role.RadioButton },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (multi) {
            Box(
                Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
                    .then(if (on) Modifier.background(accent) else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))),
                contentAlignment = Alignment.Center,
            ) { if (on) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp)) }
            Spacer(Modifier.width(12.dp))
        }
        when {
            c.emoji != null -> { Text(c.emoji); Spacer(Modifier.width(10.dp)) }
            c.icon != null -> { Icon(c.icon, null, tint = c.color ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp)) }
            c.color != null -> { Box(Modifier.size(10.dp).clip(CircleShape).background(c.color)); Spacer(Modifier.width(10.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(c.label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            if (c.hint != null) Text(c.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (on && !multi) Icon(Icons.Rounded.Check, null, tint = accent, modifier = Modifier.padding(start = 10.dp).size(18.dp))
    }
}

@Composable
fun MenuAction(text: String, strong: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Medium)
    }
}
