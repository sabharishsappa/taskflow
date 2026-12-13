package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.FrequencyType
import com.example.data.model.IconCatalog
import com.example.domain.ScheduleEngine
import com.example.ui.components.CadenceCard
import com.example.ui.components.ChoiceChip
import com.example.ui.components.Eyebrow
import com.example.ui.components.RoundIconButton
import com.example.ui.components.SegmentedPills
import com.example.ui.components.contentOn
import com.example.ui.components.epochDayToUtcPickerMillis
import com.example.ui.components.utcPickerMillisToEpochDay
import com.example.ui.theme.LocalCadenceColors

private val reminderOffsetChoices = listOf(
    0 to "At time",
    5 to "5 min",
    10 to "10 min",
    15 to "15 min",
    30 to "30 min",
    60 to "1 hour"
)

private val presetIntervals = listOf(2, 3, 4, 5, 6, 7, 10, 14, 21, 30, 45, 60, 90)

/** Full-screen editor for creating or editing a routine. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActivityEditorScreen(
    initialActivity: ActivityEntity?,
    categories: List<CategoryEntity>,
    use24HourFormat: Boolean,
    defaultReminderOffsetMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (ActivityEntity) -> Unit,
    onQuickAddCategory: () -> Unit
) {
    val ext = LocalCadenceColors.current
    val isEdit = initialActivity != null
    val today = remember { DateTimeUtil.todayEpochDay() }
    val firstCat = categories.firstOrNull()

    var name by remember(initialActivity) { mutableStateOf(initialActivity?.name ?: "") }
    var notes by remember(initialActivity) { mutableStateOf(initialActivity?.notes ?: "") }
    var categoryId by remember(initialActivity) { mutableLongStateOf(initialActivity?.categoryId ?: firstCat?.id ?: 0L) }
    var iconKey by remember(initialActivity) { mutableStateOf(initialActivity?.iconKey ?: firstCat?.iconKey ?: "fitness") }
    var colorArgb by remember(initialActivity) { mutableLongStateOf(initialActivity?.colorArgb ?: firstCat?.colorArgb ?: ColorPalette.swatches.first()) }
    var frequency by remember(initialActivity) { mutableStateOf(initialActivity?.let { FrequencyType.fromName(it.frequencyType) } ?: FrequencyType.DAILY) }
    var weekdaysMask by remember(initialActivity) { mutableIntStateOf(initialActivity?.weekdaysMask ?: 0b1111111) }
    var intervalDays by remember(initialActivity) { mutableIntStateOf(initialActivity?.intervalDays ?: 3) }
    var dayOfMonth by remember(initialActivity) { mutableIntStateOf(initialActivity?.dayOfMonth ?: DateTimeUtil.civilFromDays(today).day) }
    var flexible by remember(initialActivity) { mutableStateOf(initialActivity?.isFlexibleTime ?: false) }
    var hour by remember(initialActivity) { mutableIntStateOf(initialActivity?.scheduledHour ?: 8) }
    var minute by remember(initialActivity) { mutableIntStateOf(initialActivity?.scheduledMinute ?: 0) }
    var startDay by remember(initialActivity) { mutableLongStateOf(initialActivity?.startDateEpochDay ?: today) }
    var hasEnd by remember(initialActivity) { mutableStateOf(initialActivity?.endDateEpochDay != null) }
    var endDay by remember(initialActivity) { mutableLongStateOf(initialActivity?.endDateEpochDay ?: (today + 30L)) }
    var reminderEnabled by remember(initialActivity) { mutableStateOf(initialActivity?.reminderEnabled ?: true) }
    var offsets by remember(initialActivity) {
        mutableStateOf(
            if (initialActivity != null) ScheduleEngine.parseReminderOffsets(initialActivity.reminderOffsetsCsv).toSet()
            else setOf(defaultReminderOffsetMinutes)
        )
    }
    var status by remember(initialActivity) { mutableStateOf(initialActivity?.let { ActivityStatus.fromName(it.status) } ?: ActivityStatus.ACTIVE) }
    var nameError by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var showStart by remember { mutableStateOf(false) }
    var showEnd by remember { mutableStateOf(false) }

    val accent = ColorPalette.colorFromArgb(colorArgb)
    val accentText = contentOn(accent)

    fun save() {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            nameError = true
            return
        }
        val effectiveCat = categoryId.takeIf { it > 0L } ?: categories.firstOrNull()?.id ?: 1L
        onSave(
            ActivityEntity(
                id = initialActivity?.id ?: 0L,
                name = trimmed,
                notes = notes.trim(),
                categoryId = effectiveCat,
                iconKey = iconKey,
                colorArgb = colorArgb,
                frequencyType = frequency.name,
                weekdaysMask = weekdaysMask,
                intervalDays = intervalDays.coerceAtLeast(1),
                dayOfMonth = dayOfMonth.coerceIn(1, 31),
                isFlexibleTime = flexible,
                scheduledHour = if (flexible) null else hour,
                scheduledMinute = if (flexible) null else minute,
                startDateEpochDay = startDay,
                endDateEpochDay = if (hasEnd) maxOf(startDay, endDay) else null,
                discontinuedAtEpochDay = if (status == ActivityStatus.DISCONTINUED) initialActivity?.discontinuedAtEpochDay ?: today else null,
                reminderEnabled = reminderEnabled,
                reminderOffsetsCsv = offsets.sorted().joinToString(","),
                status = status.name,
                createdAtMillis = initialActivity?.createdAtMillis ?: System.currentTimeMillis()
            )
        )
    }

    BackHandler(onBack = onDismiss)

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("activity_editor"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                // Top bar
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundIconButton(Icons.Rounded.Close, "Close", onDismiss, modifier = Modifier.testTag("editor_close"))
                    Spacer(Modifier.width(14.dp))
                    Text(
                        if (isEdit) "Edit routine" else "New routine",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f)
                    )
                }

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Live preview
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(30.dp))
                            .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.7f))))
                    ) {
                        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(accentText.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(IconCatalog.resolve(iconKey), null, tint = accentText, modifier = Modifier.size(30.dp))
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    categories.firstOrNull { it.id == categoryId }?.name?.uppercase() ?: "ROUTINE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentText.copy(alpha = 0.8f),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    name.ifBlank { "Untitled routine" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = accentText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    previewSummary(frequency, weekdaysMask, intervalDays, dayOfMonth, flexible, hour, minute, use24HourFormat, startDay),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accentText.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    EditorSection("Basics") {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.accent,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; if (nameError) nameError = false },
                            label = { Text("Name") },
                            placeholder = { Text("Morning walk, Vitamin D, Hair oil…") },
                            isError = nameError,
                            supportingText = if (nameError) {
                                { Text("Please enter a name") }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("activity_name_input")
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notes (optional)") },
                            placeholder = { Text("Dosage, duration or cues") },
                            maxLines = 3,
                            shape = RoundedCornerShape(18.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    EditorSection("Category") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            categories.forEach { cat ->
                                val c = ColorPalette.colorFromArgb(cat.colorArgb)
                                ChoiceChip(
                                    text = cat.name,
                                    selected = cat.id == categoryId,
                                    onClick = {
                                        categoryId = cat.id
                                        if (!isEdit) {
                                            iconKey = cat.iconKey
                                            colorArgb = cat.colorArgb
                                        }
                                    },
                                    accent = c,
                                    leading = {
                                        Icon(
                                            IconCatalog.resolve(cat.iconKey),
                                            null,
                                            tint = if (cat.id == categoryId) contentOn(c) else c,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("editor_category_${cat.id}")
                                )
                            }
                            ChoiceChip(
                                text = "New",
                                selected = false,
                                onClick = onQuickAddCategory,
                                leading = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp), tint = ext.accent) },
                                modifier = Modifier.testTag("editor_new_category")
                            )
                        }
                    }

                    EditorSection("Icon & colour") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(IconCatalog.allIcons, key = { it.key }) { opt ->
                                val sel = opt.key == iconKey
                                Column(
                                    Modifier
                                        .width(66.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (sel) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow)
                                        .then(if (sel) Modifier.border(2.dp, accent, RoundedCornerShape(18.dp)) else Modifier)
                                        .clickable { iconKey = opt.key }
                                        .padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(opt.icon, opt.label, tint = if (sel) accent else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text(opt.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ColorPalette.swatches.forEach { sw ->
                                val c = ColorPalette.colorFromArgb(sw)
                                val sel = sw == colorArgb
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                        .clickable { colorArgb = sw },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (sel) Icon(Icons.Rounded.Check, null, tint = contentOn(c), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    EditorSection("Repeat") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FrequencyType.entries.forEach { f ->
                                ChoiceChip(
                                    text = f.label,
                                    selected = frequency == f,
                                    onClick = {
                                        frequency = f
                                        if (f == FrequencyType.WEEKLY) {
                                            val first = (0..6).firstOrNull { (weekdaysMask and (1 shl it)) != 0 } ?: 0
                                            weekdaysMask = 1 shl first
                                        } else if (f == FrequencyType.SELECTED_WEEKDAYS && weekdaysMask == 0) {
                                            weekdaysMask = 0b0011111
                                        }
                                    },
                                    modifier = Modifier.testTag("editor_freq_${f.name.lowercase()}")
                                )
                            }
                        }
                        when (frequency) {
                            FrequencyType.WEEKLY -> {
                                Text("On which day?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                WeekdayCircles(mask = weekdaysMask, accent = ext.accent) { idx -> weekdaysMask = 1 shl idx }
                            }
                            FrequencyType.SELECTED_WEEKDAYS -> {
                                Text(DateTimeUtil.formatWeekdaysMask(weekdaysMask), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                WeekdayCircles(mask = weekdaysMask, accent = ext.accent) { idx ->
                                    val next = weekdaysMask xor (1 shl idx)
                                    if (next != 0) weekdaysMask = next
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ChoiceChip("Mon–Fri", weekdaysMask == 0b0011111, { weekdaysMask = 0b0011111 })
                                    ChoiceChip("Weekends", weekdaysMask == 0b1100000, { weekdaysMask = 0b1100000 })
                                    ChoiceChip("Every day", weekdaysMask == 0b1111111, { weekdaysMask = 0b1111111 })
                                }
                            }
                            FrequencyType.MONTHLY -> {
                                Stepper(
                                    label = "Day $dayOfMonth of every month",
                                    onMinus = { if (dayOfMonth > 1) dayOfMonth-- },
                                    onPlus = { if (dayOfMonth < 31) dayOfMonth++ }
                                )
                                if (dayOfMonth > 28) {
                                    Text(
                                        "Shorter months use their last day.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            FrequencyType.CUSTOM_INTERVAL -> {
                                Stepper(
                                    label = if (intervalDays == 1) "Every day" else "Every $intervalDays days",
                                    onMinus = { if (intervalDays > 1) intervalDays-- },
                                    onPlus = { if (intervalDays < 365) intervalDays++ }
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(presetIntervals) { d ->
                                        ChoiceChip("${d}d", intervalDays == d, { intervalDays = d })
                                    }
                                }
                            }
                            FrequencyType.ALTERNATE_DAYS -> Text(
                                "Every other day, counted from the start date.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FrequencyType.DAILY -> Unit
                        }
                    }

                    EditorSection("Time") {
                        SegmentedPills(
                            options = listOf(false, true),
                            selected = flexible,
                            label = { if (it) "Anytime" else "At a set time" },
                            onSelect = { flexible = it },
                            tagPrefix = "editor_timing",
                            tag = { if (it) "flexible" else "scheduled" },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!flexible) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable { showTime = true }
                                    .testTag("editor_time_button"),
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Schedule, null, tint = ext.accent)
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        DateTimeUtil.formatTime(hour, minute, use24HourFormat),
                                        style = MaterialTheme.typography.headlineMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("Change", style = MaterialTheme.typography.labelLarge, color = ext.accent)
                                }
                            }
                        }
                    }

                    EditorSection("Dates") {
                        DateRow("Starts", DateTimeUtil.formatFullDate(startDay)) { showStart = true }
                        Text("Ends", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("Never", !hasEnd, { hasEnd = false })
                            listOf(7L, 30L, 90L).forEach { d ->
                                ChoiceChip("$d days", hasEnd && endDay == startDay + d, { hasEnd = true; endDay = startDay + d })
                            }
                            ChoiceChip(
                                if (hasEnd && endDay !in listOf(startDay + 7, startDay + 30, startDay + 90)) DateTimeUtil.formatShortDate(endDay) else "Pick date",
                                hasEnd && endDay !in listOf(startDay + 7, startDay + 30, startDay + 90),
                                { hasEnd = true; showEnd = true },
                                leading = { Icon(Icons.Rounded.CalendarMonth, null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        if (hasEnd) {
                            Text(
                                "Last day: ${DateTimeUtil.formatFullDate(maxOf(startDay, endDay))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    EditorSection("Reminders") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Remind me", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (flexible) "Anytime routines get one reminder for the day" else "Choose one or more alerts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = reminderEnabled,
                                onCheckedChange = { reminderEnabled = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = ext.accent, checkedThumbColor = contentOn(ext.accent)),
                                modifier = Modifier.testTag("editor_reminder_switch")
                            )
                        }
                        if (reminderEnabled && !flexible) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                reminderOffsetChoices.forEach { (m, label) ->
                                    val checked = m in offsets
                                    ChoiceChip(
                                        text = if (m == 0) label else "$label before",
                                        selected = checked,
                                        onClick = {
                                            offsets = if (checked) {
                                                val next = offsets - m
                                                if (next.isEmpty()) offsets else next
                                            } else offsets + m
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (isEdit) {
                        EditorSection("Status") {
                            SegmentedPills(
                                options = ActivityStatus.entries.toList(),
                                selected = status,
                                label = { it.label },
                                onSelect = { status = it },
                                tagPrefix = "editor_status",
                                tag = { it.name.lowercase() },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                when (status) {
                                    ActivityStatus.ACTIVE -> "Shows on your timeline and sends reminders."
                                    ActivityStatus.PAUSED -> "Hidden from future days until you resume it."
                                    ActivityStatus.DISCONTINUED -> "Stops from today but keeps all history."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // Sticky save bar
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 17.dp))
                    }
                    Surface(
                        modifier = Modifier
                            .weight(2f)
                            .clip(CircleShape)
                            .clickable { save() }
                            .testTag("save_activity_button"),
                        shape = CircleShape,
                        color = ext.accent
                    ) {
                        Text(
                            if (isEdit) "Save changes" else "Create routine",
                            style = MaterialTheme.typography.titleSmall,
                            color = contentOn(ext.accent),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 17.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTime) {
        val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = use24HourFormat)
        AlertDialog(
            onDismissRequest = { showTime = false },
            title = { Text("Scheduled time") },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state = state) } },
            confirmButton = {
                FilledTonalButton(onClick = {
                    hour = state.hour
                    minute = state.minute
                    showTime = false
                }) { Text("Set time") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancel") } }
        )
    }
    if (showStart) {
        val state = rememberDatePickerState(initialSelectedDateMillis = epochDayToUtcPickerMillis(startDay))
        DatePickerDialog(
            onDismissRequest = { showStart = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { startDay = utcPickerMillisToEpochDay(it) }
                    showStart = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showStart = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }
    if (showEnd) {
        val state = rememberDatePickerState(initialSelectedDateMillis = epochDayToUtcPickerMillis(endDay))
        DatePickerDialog(
            onDismissRequest = { showEnd = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { endDay = utcPickerMillisToEpochDay(it) }
                    showEnd = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showEnd = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }
}

private fun previewSummary(
    f: FrequencyType,
    mask: Int,
    interval: Int,
    dom: Int,
    flexible: Boolean,
    hour: Int,
    minute: Int,
    use24: Boolean,
    startDay: Long
): String {
    val freq = when (f) {
        FrequencyType.DAILY -> "Daily"
        FrequencyType.SELECTED_WEEKDAYS -> DateTimeUtil.formatWeekdaysMask(mask)
        FrequencyType.ALTERNATE_DAYS -> "Every 2 days"
        FrequencyType.WEEKLY -> {
            val d = (0..6).firstOrNull { (mask and (1 shl it)) != 0 } ?: DateTimeUtil.dayOfWeekFromEpochDay(startDay)
            "Weekly · ${DateTimeUtil.weekdayShort(d)}"
        }
        FrequencyType.MONTHLY -> "Monthly · Day $dom"
        FrequencyType.CUSTOM_INTERVAL -> if (interval == 1) "Daily" else "Every $interval days"
    }
    val time = if (flexible) "Anytime" else DateTimeUtil.formatTime(hour, minute, use24)
    return "$freq · $time"
}

@Composable
private fun EditorSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    CadenceCard {
        Eyebrow(title)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun WeekdayCircles(mask: Int, accent: Color, onToggle: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        (0..6).forEach { i ->
            val on = (mask and (1 shl i)) != 0
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (on) accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { onToggle(i) }
                    .testTag("weekday_$i"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    DateTimeUtil.weekdaySingle(i),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (on) contentOn(accent) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Stepper(label: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoundIconButton(Icons.Rounded.Remove, "Decrease", onMinus, size = 40.dp)
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        RoundIconButton(Icons.Rounded.Add, "Increase", onPlus, size = 40.dp)
    }
}

@Composable
private fun DateRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.CalendarMonth, null, tint = LocalCadenceColors.current.accent)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}
