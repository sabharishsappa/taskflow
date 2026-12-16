package com.taskflow.app.ui.screens.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taskflow.app.data.repo.HabitDraft
import com.taskflow.app.domain.CategoryPalette
import com.taskflow.app.domain.Habit
import com.taskflow.app.domain.HabitSchedule
import com.taskflow.app.ui.components.ChoiceChip
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.PlainField
import com.taskflow.app.ui.components.TimePickerModal
import com.taskflow.app.ui.components.asColor
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private val EMOJIS = listOf("✅", "💧", "📖", "🚶", "🏋️", "🧘", "🥗", "😴", "💊", "🦷", "🧴", "✍️", "🎸", "💰", "📵", "🌱", "☀️", "🧹", "🙏", "🏃")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitEditorSheet(initial: Habit?, onDismiss: () -> Unit, onSave: (HabitDraft) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var icon by remember { mutableStateOf(initial?.icon ?: EMOJIS.first()) }
    var color by remember { mutableStateOf(initial?.color ?: CategoryPalette.colors.first()) }
    var mode by remember { mutableIntStateOf(when (initial?.schedule) { is HabitSchedule.Days -> 1; is HabitSchedule.TimesPerWeek -> 2; else -> 0 }) }
    var days by remember { mutableStateOf((initial?.schedule as? HabitSchedule.Days)?.days ?: HabitSchedule.WEEKDAYS) }
    var times by remember { mutableIntStateOf((initial?.schedule as? HabitSchedule.TimesPerWeek)?.times ?: 3) }
    var target by remember { mutableIntStateOf(initial?.target ?: 1) }
    var reminder by remember { mutableStateOf(initial?.reminderMinutes) }
    var pickTime by remember { mutableStateOf(false) }
    val formats = LocalFormats.current

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().imePadding()
        ) {
            Text(if (initial == null) "New habit" else "Edit habit", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(color.asColor().copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Text(icon, fontSize = 26.sp)
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) { PlainField(name, { name = it.take(60) }, "Habit name, e.g. Drink water") }
            }

            Label("Icon")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EMOJIS.forEach { e ->
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (e == icon) color.asColor().copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
                            .clickable { icon = e }.semantics { contentDescription = "Icon $e" },
                        contentAlignment = Alignment.Center,
                    ) { Text(e, fontSize = 20.sp) }
                }
            }

            Label("Colour")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CategoryPalette.colors.forEach { c ->
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(c.asColor()).clickable { color = c }
                            .then(if (c == color) Modifier.border(3.dp, MaterialTheme.colorScheme.surface, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { if (c == color) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                }
            }

            Label("How often")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoiceChip("Every day", mode == 0) { mode = 0 }
                ChoiceChip("Some days", mode == 1) { mode = 1 }
                ChoiceChip("Times a week", mode == 2) { mode = 2 }
            }
            Spacer(Modifier.height(10.dp))
            when (mode) {
                1 -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { d ->
                        val on = d in days
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                                .clickable { days = if (on && days.size > 1) days - d else days + d }
                                .semantics { contentDescription = d.getDisplayName(TextStyle.FULL, Locale.getDefault()) + if (on) ", on" else "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                d.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelLarge,
                                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                2 -> Stepper("$times times a week", times, 1, 7) { times = it }
            }

            Label("Daily goal")
            Stepper(if (target == 1) "Once a day" else "$target times a day", target, 1, 30) { target = it }

            Label("Reminder")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    reminder?.let { "Every scheduled day at ${formats.time(it)}" } ?: "No reminder",
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).clickable(enabled = reminder != null) { pickTime = true },
                    color = if (reminder != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Switch(reminder != null, { on -> if (on) pickTime = true else reminder = null })
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    val s = when (mode) { 1 -> HabitSchedule.Days(days); 2 -> HabitSchedule.TimesPerWeek(times); else -> HabitSchedule.Daily }
                    onSave(HabitDraft(name.trim(), icon, color, s, target, reminder))
                },
                enabled = name.isNotBlank(), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (initial == null) "Add habit" else "Save", fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (pickTime) {
        TimePickerModal(reminder ?: (8 * 60), formats.use24Hour, onDismiss = { pickTime = false }) { reminder = it; pickTime = false }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onChange((value - 1).coerceAtLeast(min)) }, enabled = value > min) { Icon(Icons.Rounded.Remove, "Less") }
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = { onChange((value + 1).coerceAtMost(max)) }, enabled = value < max) { Icon(Icons.Rounded.Add, "More") }
    }
}
