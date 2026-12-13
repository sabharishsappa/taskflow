package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CalendarViewDay
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferences
import com.example.data.model.DateTimeUtil
import com.example.data.model.ScheduledOccurrence
import com.example.data.model.TimelineFilter
import com.example.data.model.TimelineViewMode
import com.example.domain.HabitStreakInfo
import com.example.ui.components.DateWiseTimelineView
import com.example.ui.components.epochDayToUtcPickerMillis
import com.example.ui.components.utcPickerMillisToEpochDay
import com.example.ui.viewmodel.TimelineUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    timelineState: TimelineUiState,
    preferences: UserPreferences,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onSelectToday: () -> Unit,
    onSelectDate: (Long) -> Unit,
    onSelectFilter: (TimelineFilter) -> Unit,
    onSelectViewMode: (TimelineViewMode) -> Unit,
    onExpandDateWiseHorizon: () -> Unit,
    onToggleIncludePastDays: () -> Unit,
    onComplete: (ScheduledOccurrence) -> Unit,
    onSkip: (ScheduledOccurrence) -> Unit,
    onUndo: (ScheduledOccurrence) -> Unit,
    onActivityClick: (ScheduledOccurrence) -> Unit,
    onCreateActivityClick: () -> Unit,
    onManageActivitiesClick: () -> Unit,
    onLoadStarterRoutine: () -> Unit,
    onStreakClick: (HabitStreakInfo) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val isDayMode = timelineState.viewMode == TimelineViewMode.DAY

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            UnifiedTimelineHeader(
                timelineState = timelineState,
                onSelectToday = onSelectToday,
                onOpenDatePicker = { showDatePicker = true },
                onSelectFilter = onSelectFilter,
                onSelectViewMode = onSelectViewMode,
                onManageActivitiesClick = onManageActivitiesClick
            )

            if (isDayMode) {
                WeekDateRibbon(
                    selectedDateEpochDay = timelineState.selectedDateEpochDay,
                    todayEpochDay = timelineState.todayEpochDay,
                    onPreviousDay = onPreviousDay,
                    onNextDay = onNextDay,
                    onSelectDate = onSelectDate
                )
            }
        }

        if (isDayMode) {
            TodayTimelineScreen(
                uiState = timelineState,
                preferences = preferences,
                onPreviousDay = onPreviousDay,
                onNextDay = onNextDay,
                onSelectToday = onSelectToday,
                onSelectDate = onSelectDate,
                onSelectFilter = onSelectFilter,
                onComplete = onComplete,
                onSkip = onSkip,
                onUndo = onUndo,
                onActivityClick = onActivityClick,
                onCreateActivityClick = onCreateActivityClick,
                onManageActivitiesClick = onManageActivitiesClick,
                onLoadStarterRoutine = onLoadStarterRoutine,
                onStreakClick = onStreakClick,
                showHeader = false,
                showDateRibbon = false,
                modifier = Modifier.weight(1f)
            )
        } else {
            DateWiseTimelineView(
                uiState = timelineState,
                preferences = preferences,
                onSelectFilter = onSelectFilter,
                onComplete = onComplete,
                onSkip = onSkip,
                onUndo = onUndo,
                onActivityClick = onActivityClick,
                onStreakClick = onStreakClick,
                onCreateActivityClick = onCreateActivityClick,
                onLoadStarterRoutine = onLoadStarterRoutine,
                onToggleIncludePastDays = onToggleIncludePastDays,
                onExpandHorizon = onExpandDateWiseHorizon,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showDatePicker && isDayMode) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = epochDayToUtcPickerMillis(timelineState.selectedDateEpochDay)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        onSelectDate(utcPickerMillisToEpochDay(millis))
                    }
                    showDatePicker = false
                }) { Text("Go to Date") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun UnifiedTimelineHeader(
    timelineState: TimelineUiState,
    onSelectToday: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onSelectFilter: (TimelineFilter) -> Unit,
    onSelectViewMode: (TimelineViewMode) -> Unit,
    onManageActivitiesClick: () -> Unit
) {
    var showFilterMenu by remember { mutableStateOf(false) }
    var showViewModeMenu by remember { mutableStateOf(false) }
    val isDayMode = timelineState.viewMode == TimelineViewMode.DAY

    val activeViewIcon = when (timelineState.viewMode) {
        TimelineViewMode.DAY -> Icons.Rounded.CalendarViewDay
        TimelineViewMode.DATE_WISE_LIST -> Icons.Rounded.ViewAgenda
        TimelineViewMode.COMPACT_LIST -> Icons.Rounded.FormatListBulleted
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .then(
                    if (isDayMode) Modifier.clickable(onClick = onOpenDatePicker)
                    else Modifier.clickable { showViewModeMenu = true }
                )
                .padding(end = 8.dp, top = 2.dp, bottom = 2.dp)
                .testTag("date_picker_chip")
        ) {
            Text(
                text = if (isDayMode) "CADENCE" else "CADENCE · ${timelineState.viewMode.label.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isDayMode) {
                        DateTimeUtil.formatDateTitle(
                            timelineState.selectedDateEpochDay,
                            timelineState.todayEpochDay
                        )
                    } else {
                        "Timeline"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (isDayMode) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = "Choose date",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isDayMode && timelineState.selectedDateEpochDay != timelineState.todayEpochDay) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onSelectToday)
                        .testTag("jump_today_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Today",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }

            // Multiple View Switcher Icon (Day View / Date-wise List / Compact List)
            Box {
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showViewModeMenu = true }
                        .testTag("timeline_view_mode_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = activeViewIcon,
                            contentDescription = "Switch timeline view",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showViewModeMenu,
                    onDismissRequest = { showViewModeMenu = false }
                ) {
                    TimelineViewMode.entries.forEach { mode ->
                        val selected = timelineState.viewMode == mode
                        val modeIcon = when (mode) {
                            TimelineViewMode.DAY -> Icons.Rounded.CalendarViewDay
                            TimelineViewMode.DATE_WISE_LIST -> Icons.Rounded.ViewAgenda
                            TimelineViewMode.COMPACT_LIST -> Icons.Rounded.FormatListBulleted
                        }
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            text = {
                                Column {
                                    Text(
                                        text = mode.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                onSelectViewMode(mode)
                                showViewModeMenu = false
                            },
                            modifier = Modifier.testTag("timeline_view_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            if (timelineState.hasAnyActivities) {
                val isFiltered = timelineState.filter != TimelineFilter.ALL
                Box {
                    Surface(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showFilterMenu = true }
                            .testTag("timeline_filter_icon_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isFiltered) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isFiltered) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "Filter activities",
                                tint = if (isFiltered) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                            if (isFiltered) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 6.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showFilterMenu,
                        onDismissRequest = { showFilterMenu = false }
                    ) {
                        TimelineFilter.entries.forEach { filter ->
                            val selected = timelineState.filter == filter
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = filter.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    onSelectFilter(filter)
                                    showFilterMenu = false
                                },
                                modifier = Modifier.testTag("timeline_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onManageActivitiesClick)
                    .testTag("manage_activities_button"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Routines",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
