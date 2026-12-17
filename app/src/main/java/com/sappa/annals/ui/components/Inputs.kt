package com.sappa.annals.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.data.db.TagEntity
import com.sappa.annals.data.repo.JournalRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Tag entry with live suggestions from existing tags. Matching is case-insensitive and
 * normalised, so typing "doctor" re-uses an existing "Doctor" tag instead of duplicating it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagInput(
    allTags: List<TagEntity>,
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf("") }
    val selectedNorm = selected.map { JournalRepository.normalize(it) }.toSet()
    val q = JournalRepository.normalize(text)
    val suggestions = remember(q, allTags, selectedNorm) {
        allTags.filter { it.normName !in selectedNorm && (q.isEmpty() || it.normName.contains(q)) }
            .sortedWith(compareBy({ !it.normName.startsWith(q) }, { it.name.lowercase() }))
            .take(if (q.isEmpty()) 10 else 8)
    }
    fun commit(value: String) {
        val clean = value.trim().trim(',').trim()
        if (clean.isEmpty()) return
        val norm = JournalRepository.normalize(clean)
        if (norm in selectedNorm) { text = ""; return }
        // Prefer the existing tag's spelling.
        val existing = allTags.firstOrNull { it.normName == norm }
        onChange(selected + (existing?.name ?: clean))
        text = ""
    }
    Column(modifier) {
        if (selected.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                selected.forEach { name ->
                    val tag = allTags.firstOrNull { it.normName == JournalRepository.normalize(name) }
                    InputChip(
                        selected = true,
                        onClick = { onChange(selected - name) },
                        label = { Text(name) },
                        leadingIcon = {
                            androidx.compose.foundation.layout.Box(
                                Modifier.size(8.dp).clip(CircleShape).background(tag?.color?.asColor() ?: MaterialTheme.colorScheme.primary),
                            )
                        },
                        trailingIcon = { Icon(Icons.Outlined.Close, "Remove", Modifier.size(16.dp)) },
                        colors = InputChipDefaults.inputChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        OutlinedTextField(
            value = text,
            onValueChange = { v -> if (v.endsWith(",")) commit(v) else text = v },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Add tags, e.g. Doctor, Blood Test") },
            leadingIcon = { Icon(Icons.Outlined.Sell, null) },
            trailingIcon = { if (text.isNotBlank()) TextButton(onClick = { commit(text) }) { Text("Add") } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit(text) }),
            shape = MaterialTheme.shapes.medium,
        )
        if (suggestions.isNotEmpty() || (q.isNotEmpty() && allTags.none { it.normName == q })) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (q.isNotEmpty() && allTags.none { it.normName == q }) {
                    SuggestionChip(onClick = { commit(text) }, label = { Text("Create “${text.trim()}”") }, icon = { Icon(Icons.Outlined.Add, null, Modifier.size(16.dp)) })
                }
                suggestions.forEach { t -> SuggestionChip(onClick = { commit(t.name) }, label = { Text(t.name) }) }
            }
        }
    }
}

@Composable
fun CategoryChips(categories: List<CategoryEntity>, selectedId: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { c ->
            val sel = c.id == selectedId
            FilterChip(
                selected = sel,
                onClick = { onSelect(if (sel) null else c.id) },
                label = { Text(c.name) },
                leadingIcon = { Icon(categoryIcon(c.icon), null, Modifier.size(18.dp), tint = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else c.color.asColor()) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerSheet(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDay() * 86_400_000L)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state = state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(initialMinutes: Int?, is24h: Boolean, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val now = java.time.LocalTime.now()
    val state = rememberTimePickerState(
        initialHour = initialMinutes?.div(60) ?: now.hour,
        initialMinute = initialMinutes?.rem(60) ?: now.minute,
        is24Hour = is24h,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = { TimePicker(state = state) },
    )
}

@Composable
fun LabeledSwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
