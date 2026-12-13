package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.FrequencyType
import com.example.data.model.IconCatalog
import com.example.domain.ScheduleEngine
import com.example.ui.components.epochDayToUtcPickerMillis
import com.example.ui.components.utcPickerMillisToEpochDay

private val fullWeekdayNames = listOf(
    "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
)

private val reminderOffsetChoices = listOf(
    0 to "At time",
    5 to "5m before",
    15 to "15m before",
    30 to "30m before",
    60 to "1h before"
)

private val presetCustomIntervals = listOf(1, 2, 3, 4, 5, 6, 7, 10, 14, 21, 30, 45, 60, 90)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityEditorDialog(
    initialActivity: ActivityEntity?,
    categories: List<CategoryEntity>,
    use24HourFormat: Boolean,
    defaultReminderOffsetMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (ActivityEntity) -> Unit,
    onQuickAddCategory: () -> Unit
) {
    val isEdit = initialActivity != null
    val today = remember { DateTimeUtil.todayEpochDay() }
    val firstCat = categories.firstOrNull()

    var name by remember(initialActivity) { mutableStateOf(initialActivity?.name ?: "") }
    var notes by remember(initialActivity) { mutableStateOf(initialActivity?.notes ?: "") }
    var selectedCategoryId by remember(initialActivity, categories) {
        mutableLongStateOf(initialActivity?.categoryId ?: firstCat?.id ?: 0L)
    }
    var selectedIconKey by remember(initialActivity) {
        mutableStateOf(initialActivity?.iconKey ?: firstCat?.iconKey ?: "fitness")
    }
    var selectedColorArgb by remember(initialActivity) {
        mutableLongStateOf(initialActivity?.colorArgb ?: firstCat?.colorArgb ?: ColorPalette.swatches.first())
    }
    var frequencyType by remember(initialActivity) {
        mutableStateOf(
            initialActivity?.let { FrequencyType.fromName(it.frequencyType) } ?: FrequencyType.DAILY
        )
    }
    var weekdaysMask by remember(initialActivity) {
        mutableIntStateOf(initialActivity?.weekdaysMask ?: 0b1111111)
    }
    var intervalDays by remember(initialActivity) {
        mutableIntStateOf(initialActivity?.intervalDays ?: 3)
    }
    var dayOfMonth by remember(initialActivity) {
        mutableIntStateOf(initialActivity?.dayOfMonth ?: DateTimeUtil.civilFromDays(today).day)
    }
    var isFlexibleTime by remember(initialActivity) {
        mutableStateOf(initialActivity?.isFlexibleTime ?: false)
    }
    var scheduledHour by remember(initialActivity) {
        mutableIntStateOf(initialActivity?.scheduledHour ?: 8)
    }
    var scheduledMinute by remember(initialActivity) {
        mutableIntStateOf(initialActivity?.scheduledMinute ?: 0)
    }
    var startDateEpochDay by remember(initialActivity) {
        mutableLongStateOf(initialActivity?.startDateEpochDay ?: today)
    }
    var hasEndDate by remember(initialActivity) {
        mutableStateOf(initialActivity?.endDateEpochDay != null)
    }
    var endDateEpochDay by remember(initialActivity) {
        mutableLongStateOf(initialActivity?.endDateEpochDay ?: (today + 30L))
    }
    var reminderEnabled by remember(initialActivity) {
        mutableStateOf(initialActivity?.reminderEnabled ?: true)
    }
    var reminderOffsets by remember(initialActivity) {
        mutableStateOf(
            if (initialActivity != null) {
                ScheduleEngine.parseReminderOffsets(initialActivity.reminderOffsetsCsv).toSet()
            } else {
                setOf(defaultReminderOffsetMinutes)
            }
        )
    }
    var status by remember(initialActivity) {
        mutableStateOf(initialActivity?.let { ActivityStatus.fromName(it.status) } ?: ActivityStatus.ACTIVE)
    }
    var nameError by remember { mutableStateOf(false) }

    var showTimePicker by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    var showCategoryMenu by remember { mutableStateOf(false) }
    var showIconMenu by remember { mutableStateOf(false) }
    var showColorMenu by remember { mutableStateOf(false) }
    var showFrequencyMenu by remember { mutableStateOf(false) }
    var showWeekdayMenu by remember { mutableStateOf(false) }
    var showMonthDayMenu by remember { mutableStateOf(false) }
    var showIntervalMenu by remember { mutableStateOf(false) }
    var showTimingMenu by remember { mutableStateOf(false) }
    var showEndDateMenu by remember { mutableStateOf(false) }
    var showReminderMenu by remember { mutableStateOf(false) }
    var showStatusMenu by remember { mutableStateOf(false) }

    val selectedCategory = categories.firstOrNull { it.id == selectedCategoryId } ?: firstCat
    val selectedIconOption = IconCatalog.allIcons.firstOrNull { it.key == selectedIconKey }
        ?: IconCatalog.allIcons.first()
    val selectedAccent = ColorPalette.colorFromArgb(selectedColorArgb)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 14.dp, vertical = 18.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isEdit) "Edit Activity" else "New Activity",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Activity Name & Notes
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            if (nameError) nameError = false
                        },
                        label = { Text("Activity name") },
                        placeholder = { Text("e.g., Morning Walk, Vitamin D, Hair Oil") },
                        isError = nameError,
                        supportingText = if (nameError) {
                            { Text("Please enter an activity name") }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activity_name_input")
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        placeholder = { Text("Dosage, duration, or routine cues") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Group 1: Category, Icon, Accent Colour
                    EditorOptionGroup(title = "Category & Style") {
                        // Category dropdown
                        EditorDropdownRow(
                            label = "Category",
                            valueText = selectedCategory?.name ?: "Select",
                            expanded = showCategoryMenu,
                            onExpandedChange = { showCategoryMenu = it },
                            dropdownTag = "editor_category_dropdown",
                            leadingPreview = {
                                if (selectedCategory != null) {
                                    Icon(
                                        imageVector = IconCatalog.resolve(selectedCategory.iconKey),
                                        contentDescription = null,
                                        tint = ColorPalette.colorFromArgb(selectedCategory.colorArgb),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        ) {
                            categories.forEach { cat ->
                                val isSelected = cat.id == selectedCategoryId
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = cat.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = IconCatalog.resolve(cat.iconKey),
                                            contentDescription = null,
                                            tint = ColorPalette.colorFromArgb(cat.colorArgb),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        { SelectedCheckIcon() }
                                    } else null,
                                    onClick = {
                                        selectedCategoryId = cat.id
                                        if (!isEdit) {
                                            selectedIconKey = cat.iconKey
                                            selectedColorArgb = cat.colorArgb
                                        }
                                        showCategoryMenu = false
                                    }
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "New Category",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showCategoryMenu = false
                                    onQuickAddCategory()
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        // Icon dropdown
                        EditorDropdownRow(
                            label = "Icon",
                            valueText = selectedIconOption.label,
                            expanded = showIconMenu,
                            onExpandedChange = { showIconMenu = it },
                            dropdownTag = "editor_icon_dropdown",
                            leadingPreview = {
                                Icon(
                                    imageVector = selectedIconOption.icon,
                                    contentDescription = null,
                                    tint = selectedAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        ) {
                            IconCatalog.allIcons.forEach { option ->
                                val isSelected = option.key == selectedIconKey
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = option.icon,
                                            contentDescription = null,
                                            tint = if (isSelected) selectedAccent
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        { SelectedCheckIcon() }
                                    } else null,
                                    onClick = {
                                        selectedIconKey = option.key
                                        showIconMenu = false
                                    }
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        // Accent Colour dropdown
                        EditorDropdownRow(
                            label = "Accent colour",
                            valueText = swatchDisplayName(selectedColorArgb),
                            expanded = showColorMenu,
                            onExpandedChange = { showColorMenu = it },
                            dropdownTag = "editor_color_dropdown",
                            leadingPreview = {
                                ColorSwatchDot(color = selectedAccent, size = 16.dp)
                            }
                        ) {
                            ColorPalette.swatches.forEach { swatch ->
                                val isSelected = swatch == selectedColorArgb
                                val swatchColor = ColorPalette.colorFromArgb(swatch)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = swatchDisplayName(swatch),
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        ColorSwatchDot(color = swatchColor, size = 18.dp)
                                    },
                                    trailingIcon = if (isSelected) {
                                        { SelectedCheckIcon() }
                                    } else null,
                                    onClick = {
                                        selectedColorArgb = swatch
                                        showColorMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Group 2: Schedule, Timing, Dates, Reminders, Status
                    EditorOptionGroup(title = "Schedule & Reminders") {
                        // Frequency dropdown
                        EditorDropdownRow(
                            label = "Frequency",
                            valueText = frequencyType.label,
                            expanded = showFrequencyMenu,
                            onExpandedChange = { showFrequencyMenu = it },
                            dropdownTag = "editor_frequency_dropdown"
                        ) {
                            FrequencyType.entries.forEach { freq ->
                                val isSelected = frequencyType == freq
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = freq.label,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        { SelectedCheckIcon() }
                                    } else null,
                                    onClick = {
                                        frequencyType = freq
                                        if (freq == FrequencyType.WEEKLY) {
                                            val firstBit = (0..6).firstOrNull { (weekdaysMask and (1 shl it)) != 0 } ?: 0
                                            weekdaysMask = 1 shl firstBit
                                        } else if (freq == FrequencyType.SELECTED_WEEKDAYS && weekdaysMask == 0) {
                                            weekdaysMask = 0b0011111
                                        }
                                        showFrequencyMenu = false
                                    }
                                )
                            }
                        }

                        // Contextual frequency sub-dropdown
                        when (frequencyType) {
                            FrequencyType.WEEKLY -> {
                                val activeDayIdx = (0..6).firstOrNull { (weekdaysMask and (1 shl it)) != 0 } ?: 0
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                EditorDropdownRow(
                                    label = "Day of week",
                                    valueText = fullWeekdayNames[activeDayIdx],
                                    expanded = showWeekdayMenu,
                                    onExpandedChange = { showWeekdayMenu = it },
                                    dropdownTag = "editor_weekly_day_dropdown"
                                ) {
                                    fullWeekdayNames.forEachIndexed { idx, dayName ->
                                        val isSelected = idx == activeDayIdx
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = dayName,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = if (isSelected) {
                                                { SelectedCheckIcon() }
                                            } else null,
                                            onClick = {
                                                weekdaysMask = 1 shl idx
                                                showWeekdayMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            FrequencyType.SELECTED_WEEKDAYS -> {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                EditorDropdownRow(
                                    label = "Repeat days",
                                    valueText = DateTimeUtil.formatWeekdaysMask(weekdaysMask),
                                    expanded = showWeekdayMenu,
                                    onExpandedChange = { showWeekdayMenu = it },
                                    dropdownTag = "editor_weekdays_dropdown"
                                ) {
                                    fullWeekdayNames.forEachIndexed { idx, dayName ->
                                        val isOn = (weekdaysMask and (1 shl idx)) != 0
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = dayName,
                                                    fontWeight = if (isOn) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isOn) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = if (isOn) {
                                                { SelectedCheckIcon() }
                                            } else null,
                                            onClick = {
                                                val toggled = weekdaysMask xor (1 shl idx)
                                                if (toggled != 0) {
                                                    weekdaysMask = toggled
                                                }
                                            }
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Done",
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        onClick = { showWeekdayMenu = false }
                                    )
                                }
                            }

                            FrequencyType.MONTHLY -> {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                EditorDropdownRow(
                                    label = "Day of month",
                                    valueText = "Day $dayOfMonth",
                                    expanded = showMonthDayMenu,
                                    onExpandedChange = { showMonthDayMenu = it },
                                    dropdownTag = "editor_month_day_dropdown"
                                ) {
                                    (1..31).forEach { day ->
                                        val isSelected = day == dayOfMonth
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Day $day",
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = if (isSelected) {
                                                { SelectedCheckIcon() }
                                            } else null,
                                            onClick = {
                                                dayOfMonth = day
                                                showMonthDayMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            FrequencyType.CUSTOM_INTERVAL -> {
                                val intervalOptions = remember(intervalDays) {
                                    (presetCustomIntervals + intervalDays).distinct().sorted()
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                EditorDropdownRow(
                                    label = "Repeat interval",
                                    valueText = if (intervalDays == 1) "Every day" else "Every $intervalDays days",
                                    expanded = showIntervalMenu,
                                    onExpandedChange = { showIntervalMenu = it },
                                    dropdownTag = "editor_interval_dropdown"
                                ) {
                                    intervalOptions.forEach { days ->
                                        val isSelected = days == intervalDays
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (days == 1) "Every day" else "Every $days days",
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = if (isSelected) {
                                                { SelectedCheckIcon() }
                                            } else null,
                                            onClick = {
                                                intervalDays = days
                                                showIntervalMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            else -> Unit
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        // Timing Mode dropdown
                        EditorDropdownRow(
                            label = "Timing",
                            valueText = if (isFlexibleTime) "Flexible" else "Scheduled",
                            expanded = showTimingMenu,
                            onExpandedChange = { showTimingMenu = it },
                            dropdownTag = "editor_timing_dropdown"
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Scheduled time",
                                        fontWeight = if (!isFlexibleTime) FontWeight.Bold else FontWeight.Normal,
                                        color = if (!isFlexibleTime) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = if (!isFlexibleTime) {
                                    { SelectedCheckIcon() }
                                } else null,
                                onClick = {
                                    isFlexibleTime = false
                                    showTimingMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Flexible (Anytime)",
                                        fontWeight = if (isFlexibleTime) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isFlexibleTime) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = if (isFlexibleTime) {
                                    { SelectedCheckIcon() }
                                } else null,
                                onClick = {
                                    isFlexibleTime = true
                                    showTimingMenu = false
                                }
                            )
                        }

                        // Scheduled time picker row
                        if (!isFlexibleTime) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            EditorPickerRow(
                                label = "Time",
                                valueText = DateTimeUtil.formatTime(scheduledHour, scheduledMinute, use24HourFormat),
                                buttonTag = "editor_time_picker_button",
                                onClick = { showTimePicker = true },
                                leadingPreview = {
                                    Icon(
                                        imageVector = Icons.Rounded.AccessTime,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        // Start Date picker row
                        EditorPickerRow(
                            label = "Start date",
                            valueText = DateTimeUtil.formatShortDate(startDateEpochDay),
                            buttonTag = "editor_start_date_button",
                            onClick = { showStartDatePicker = true },
                            leadingPreview = {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        // End Date dropdown
                        EditorDropdownRow(
                            label = "End date",
                            valueText = if (hasEndDate) DateTimeUtil.formatShortDate(endDateEpochDay) else "No end date",
                            expanded = showEndDateMenu,
                            onExpandedChange = { showEndDateMenu = it },
                            dropdownTag = "editor_end_date_dropdown",
                            leadingPreview = if (hasEndDate) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "No end date",
                                        fontWeight = if (!hasEndDate) FontWeight.Bold else FontWeight.Normal,
                                        color = if (!hasEndDate) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.EventBusy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (!hasEndDate) {
                                    { SelectedCheckIcon() }
                                } else null,
                                onClick = {
                                    hasEndDate = false
                                    showEndDateMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (hasEndDate) {
                                            "Pick date (${DateTimeUtil.formatShortDate(endDateEpochDay)})"
                                        } else {
                                            "Pick custom date..."
                                        },
                                        fontWeight = if (hasEndDate) FontWeight.Bold else FontWeight.Normal,
                                        color = if (hasEndDate) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (hasEndDate) {
                                    { SelectedCheckIcon() }
                                } else null,
                                onClick = {
                                    hasEndDate = true
                                    showEndDateMenu = false
                                    showEndDatePicker = true
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            listOf(7L to "7 days from start", 30L to "30 days from start", 90L to "90 days from start")
                                .forEach { (daysAhead, presetLabel) ->
                                    DropdownMenuItem(
                                        text = { Text(presetLabel) },
                                        onClick = {
                                            hasEndDate = true
                                            endDateEpochDay = startDateEpochDay + daysAhead
                                            showEndDateMenu = false
                                        }
                                    )
                                }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        // Reminders dropdown
                        val reminderSummary = formatReminderSummary(
                            enabled = reminderEnabled,
                            isFlexibleTime = isFlexibleTime,
                            offsets = reminderOffsets
                        )
                        EditorDropdownRow(
                            label = "Reminders",
                            valueText = reminderSummary,
                            expanded = showReminderMenu,
                            onExpandedChange = { showReminderMenu = it },
                            dropdownTag = "editor_reminder_dropdown",
                            leadingPreview = {
                                Icon(
                                    imageVector = if (reminderEnabled) Icons.Rounded.NotificationsActive
                                    else Icons.Rounded.NotificationsOff,
                                    contentDescription = null,
                                    tint = if (reminderEnabled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Off",
                                        fontWeight = if (!reminderEnabled) FontWeight.Bold else FontWeight.Normal,
                                        color = if (!reminderEnabled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (!reminderEnabled) {
                                    { SelectedCheckIcon() }
                                } else null,
                                onClick = {
                                    reminderEnabled = false
                                    showReminderMenu = false
                                }
                            )

                            if (isFlexibleTime) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "On (Flexible)",
                                            fontWeight = if (reminderEnabled) FontWeight.Bold else FontWeight.Normal,
                                            color = if (reminderEnabled) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (reminderEnabled) {
                                        { SelectedCheckIcon() }
                                    } else null,
                                    onClick = {
                                        reminderEnabled = true
                                        showReminderMenu = false
                                    }
                                )
                            } else {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                reminderOffsetChoices.forEach { (minutes, optionLabel) ->
                                    val checked = reminderEnabled && minutes in reminderOffsets
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = optionLabel,
                                                fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
                                                color = if (checked) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        trailingIcon = if (checked) {
                                            { SelectedCheckIcon() }
                                        } else null,
                                        onClick = {
                                            if (!reminderEnabled) {
                                                reminderEnabled = true
                                                reminderOffsets = setOf(minutes)
                                            } else if (minutes in reminderOffsets) {
                                                val next = reminderOffsets - minutes
                                                if (next.isEmpty()) {
                                                    reminderEnabled = false
                                                } else {
                                                    reminderOffsets = next
                                                }
                                            } else {
                                                reminderOffsets = reminderOffsets + minutes
                                            }
                                        }
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Done",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = { showReminderMenu = false }
                                )
                            }
                        }

                        // Status dropdown when editing
                        if (isEdit) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            EditorDropdownRow(
                                label = "Status",
                                valueText = status.label,
                                expanded = showStatusMenu,
                                onExpandedChange = { showStatusMenu = it },
                                dropdownTag = "editor_status_dropdown"
                            ) {
                                ActivityStatus.entries.forEach { st ->
                                    val isSelected = status == st
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = st.label,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        trailingIcon = if (isSelected) {
                                            { SelectedCheckIcon() }
                                        } else null,
                                        onClick = {
                                            status = st
                                            showStatusMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }

                // Bottom Save / Cancel Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            val trimmed = name.trim()
                            if (trimmed.isEmpty()) {
                                nameError = true
                                return@Button
                            }
                            val effectiveCatId = selectedCategoryId.takeIf { it > 0L }
                                ?: categories.firstOrNull()?.id
                                ?: 1L
                            val finalEndDate = if (hasEndDate) {
                                maxOf(startDateEpochDay, endDateEpochDay)
                            } else null

                            val entity = ActivityEntity(
                                id = initialActivity?.id ?: 0L,
                                name = trimmed,
                                notes = notes.trim(),
                                categoryId = effectiveCatId,
                                iconKey = selectedIconKey,
                                colorArgb = selectedColorArgb,
                                frequencyType = frequencyType.name,
                                weekdaysMask = weekdaysMask,
                                intervalDays = intervalDays.coerceAtLeast(1),
                                dayOfMonth = dayOfMonth.coerceIn(1, 31),
                                isFlexibleTime = isFlexibleTime,
                                scheduledHour = if (isFlexibleTime) null else scheduledHour,
                                scheduledMinute = if (isFlexibleTime) null else scheduledMinute,
                                startDateEpochDay = startDateEpochDay,
                                endDateEpochDay = finalEndDate,
                                discontinuedAtEpochDay = if (status == ActivityStatus.DISCONTINUED) {
                                    initialActivity?.discontinuedAtEpochDay ?: today
                                } else null,
                                reminderEnabled = reminderEnabled,
                                reminderOffsetsCsv = reminderOffsets.sorted().joinToString(","),
                                status = status.name,
                                createdAtMillis = initialActivity?.createdAtMillis ?: System.currentTimeMillis()
                            )
                            onSave(entity)
                        },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("save_activity_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (isEdit) "Save Changes" else "Create Activity")
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = scheduledHour,
            initialMinute = scheduledMinute,
            is24Hour = use24HourFormat
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Scheduled Time") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                FilledTonalButton(onClick = {
                    scheduledHour = state.hour
                    scheduledMinute = state.minute
                    showTimePicker = false
                }) { Text("Set Time") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }

    if (showStartDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = epochDayToUtcPickerMillis(startDateEpochDay))
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { startDateEpochDay = utcPickerMillisToEpochDay(it) }
                    showStartDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("Cancel") }
            }
        ) { DatePicker(state = state) }
    }

    if (showEndDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = epochDayToUtcPickerMillis(endDateEpochDay))
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { endDateEpochDay = utcPickerMillisToEpochDay(it) }
                    showEndDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("Cancel") }
            }
        ) { DatePicker(state = state) }
    }
}

@Composable
internal fun EditorOptionGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
internal fun EditorDropdownRow(
    label: String,
    valueText: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    dropdownTag: String,
    leadingPreview: (@Composable () -> Unit)? = null,
    menuContent: @Composable ColumnScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable { onExpandedChange(true) }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(dropdownTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = 10.dp)
        )

        Box {
            DropdownValuePill(
                valueText = valueText,
                contentDescription = "Select $label",
                leadingPreview = leadingPreview
            )

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                modifier = Modifier.heightIn(max = 320.dp),
                content = menuContent
            )
        }
    }
}

@Composable
private fun EditorPickerRow(
    label: String,
    valueText: String,
    buttonTag: String,
    onClick: () -> Unit,
    leadingPreview: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(buttonTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = 10.dp)
        )
        DropdownValuePill(
            valueText = valueText,
            contentDescription = "Choose $label",
            leadingPreview = leadingPreview
        )
    }
}

@Composable
private fun DropdownValuePill(
    valueText: String,
    contentDescription: String,
    leadingPreview: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 210.dp)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingPreview != null) {
                leadingPreview()
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
internal fun SelectedCheckIcon() {
    Icon(
        imageVector = Icons.Rounded.Check,
        contentDescription = "Selected",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp)
    )
}

@Composable
internal fun ColorSwatchDot(
    color: Color,
    size: Dp = 18.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .border(
                width = 1.dp,
                color = if (color.luminance() > 0.7f) {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                } else {
                    Color.White.copy(alpha = 0.45f)
                },
                shape = CircleShape
            )
    )
}

internal fun swatchDisplayName(argb: Long): String = when (argb) {
    0xFF0F766E -> "Deep Teal"
    0xFF10B981 -> "Emerald"
    0xFF3B82F6 -> "Royal Cobalt"
    0xFFF59E0B -> "Warm Amber"
    0xFFEC4899 -> "Rose Orchid"
    0xFF6366F1 -> "Indigo"
    0xFF8B5CF6 -> "Violet"
    0xFFF97316 -> "Tangerine"
    0xFFEF4444 -> "Crimson"
    0xFF06B6D4 -> "Cyan"
    0xFF84CC16 -> "Lime"
    0xFF64748B -> "Slate"
    0xFF545863 -> "Charcoal"
    0xFF00E8FC -> "Electric Aqua"
    0xFFF96E46 -> "Burnt Peach"
    0xFFF9C846 -> "Tuscan Sun"
    0xFFFFE3E3 -> "Soft Blush"
    else -> "Custom"
}

private fun formatReminderSummary(
    enabled: Boolean,
    isFlexibleTime: Boolean,
    offsets: Set<Int>
): String {
    if (!enabled) return "Off"
    if (isFlexibleTime) return "On (Flexible)"
    val sorted = offsets.sorted()
    if (sorted.isEmpty()) return "At time"
    if (sorted.size == 1) {
        return reminderOffsetChoices.firstOrNull { it.first == sorted.first() }?.second
            ?: "${sorted.first()}m before"
    }
    if (sorted.size == 2) {
        return sorted.joinToString(", ") { min ->
            when (min) {
                0 -> "At time"
                60 -> "1h"
                else -> "${min}m"
            }
        }
    }
    return "${sorted.size} alerts"
}
