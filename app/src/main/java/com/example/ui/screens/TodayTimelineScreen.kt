package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.UserPreferences
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.ScheduledOccurrence
import com.example.data.model.TimelineFilter
import com.example.domain.HabitStreakInfo
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyCadenceCard
import com.example.ui.components.HabitStreakPill
import com.example.ui.components.StatusPill
import com.example.ui.components.SwipeableOccurrenceContainer
import com.example.ui.components.epochDayToUtcPickerMillis
import com.example.ui.components.utcPickerMillisToEpochDay
import com.example.ui.theme.LocalCadenceColors
import com.example.ui.viewmodel.TimelineUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayTimelineScreen(
    uiState: TimelineUiState,
    preferences: UserPreferences,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onSelectToday: () -> Unit,
    onSelectDate: (Long) -> Unit,
    onSelectFilter: (TimelineFilter) -> Unit,
    onComplete: (ScheduledOccurrence) -> Unit,
    onSkip: (ScheduledOccurrence) -> Unit,
    onUndo: (ScheduledOccurrence) -> Unit,
    onActivityClick: (ScheduledOccurrence) -> Unit,
    onCreateActivityClick: () -> Unit,
    onManageActivitiesClick: () -> Unit,
    onLoadStarterRoutine: () -> Unit,
    onStreakClick: (HabitStreakInfo) -> Unit = {},
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    showDateRibbon: Boolean = true
) {
    var showDatePicker by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = if (showHeader) 10.dp else 4.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Header Row (hidden when embedded in unified TimelineScreen)
            if (showHeader) {
                item(key = "header") {
                    TimelineHeader(
                        uiState = uiState,
                        onSelectToday = onSelectToday,
                        onOpenDatePicker = { showDatePicker = true },
                        onManageActivitiesClick = onManageActivitiesClick
                    )
                }
            }

            // 5-day horizontal date ribbon with previous/next day controls
            if (showDateRibbon) {
                item(key = "week_ribbon") {
                    WeekDateRibbon(
                        selectedDateEpochDay = uiState.selectedDateEpochDay,
                        todayEpochDay = uiState.todayEpochDay,
                        onPreviousDay = onPreviousDay,
                        onNextDay = onNextDay,
                        onSelectDate = onSelectDate
                    )
                }
            }

            // Empty states or Timeline Items
            if (!uiState.hasAnyActivities) {
                item(key = "first_run_empty") {
                    EmptyCadenceCard(
                        title = "Craft Your Daily Rhythm",
                        subtitle = "Schedule fitness, medications, hair care, skincare, or custom habits with smart reminders and effortless tracking.",
                        primaryLabel = "Create First Activity",
                        onPrimaryClick = onCreateActivityClick,
                        secondaryLabel = "Load Starter Routine",
                        onSecondaryClick = onLoadStarterRoutine
                    )
                }
            } else if (uiState.filteredItems.isEmpty()) {
                item(key = "day_empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (uiState.filter == TimelineFilter.ALL) {
                                    "No activities scheduled for this day"
                                } else {
                                    "No ${uiState.filter.label.lowercase()} activities"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (uiState.filter == TimelineFilter.ALL) {
                                    "Tap + to add a routine or browse another day."
                                } else {
                                    "Use the top filter icon to switch back to All."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uiState.filter != TimelineFilter.ALL) {
                                Spacer(modifier = Modifier.height(10.dp))
                                TextButton(onClick = { onSelectFilter(TimelineFilter.ALL) }) {
                                    Text("Show All")
                                }
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = uiState.filteredItems,
                    key = { _, item -> item.uniqueKey }
                ) { index, item ->
                    val streakInfo = uiState.dailyStreaks[item.activityId]
                    TimelineOccurrenceRow(
                        occurrence = item,
                        use24HourFormat = preferences.use24HourFormat,
                        isLast = index == uiState.filteredItems.lastIndex,
                        streakInfo = streakInfo,
                        onStreakClick = { streakInfo?.let(onStreakClick) },
                        onComplete = { onComplete(item) },
                        onSkip = { onSkip(item) },
                        onUndo = { onUndo(item) },
                        onClick = { onActivityClick(item) }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = epochDayToUtcPickerMillis(uiState.selectedDateEpochDay)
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
private fun TimelineHeader(
    uiState: TimelineUiState,
    onSelectToday: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onManageActivitiesClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenDatePicker)
                .padding(end = 8.dp, top = 2.dp, bottom = 2.dp)
                .testTag("date_picker_chip")
        ) {
            Text(
                text = "CADENCE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = DateTimeUtil.formatDateTitle(uiState.selectedDateEpochDay, uiState.todayEpochDay),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Icon(
                    imageVector = Icons.Rounded.CalendarToday,
                    contentDescription = "Choose date",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.selectedDateEpochDay != uiState.todayEpochDay) {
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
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
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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

@Composable
fun WeekDateRibbon(
    selectedDateEpochDay: Long,
    todayEpochDay: Long,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onSelectDate: (Long) -> Unit
) {
    val days = remember(selectedDateEpochDay) {
        (-2L..2L).map { selectedDateEpochDay + it }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onPreviousDay,
            modifier = Modifier
                .size(36.dp)
                .testTag("previous_day_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.cd_previous_day),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        days.forEach { day ->
            val isSelected = day == selectedDateEpochDay
            val isToday = day == todayEpochDay
            val civil = DateTimeUtil.civilFromDays(day)
            val dow = DateTimeUtil.weekdayShort(DateTimeUtil.dayOfWeekFromEpochDay(day))

            val containerColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface,
                label = "dayBg"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
                label = "dayFg"
            )

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectDate(day) },
                shape = RoundedCornerShape(16.dp),
                color = containerColor,
                border = if (isSelected) null else BorderStroke(
                    1.dp,
                    if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = dow,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) textColor.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = civil.day.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = textColor,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isToday && isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> MaterialTheme.colorScheme.primary
                                    else -> Color.Transparent
                                }
                            )
                    )
                }
            }
        }

        IconButton(
            onClick = onNextDay,
            modifier = Modifier
                .size(36.dp)
                .testTag("next_day_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.cd_next_day),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TimelineOccurrenceRow(
    occurrence: ScheduledOccurrence,
    use24HourFormat: Boolean,
    isLast: Boolean,
    onComplete: () -> Unit,
    onSkip: () -> Unit = {},
    onUndo: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    streakInfo: HabitStreakInfo? = null,
    onStreakClick: () -> Unit = {},
    dateSubLabel: String? = null,
    subtitleStatusOverride: String? = null
) {
    val ext = LocalCadenceColors.current
    val isDone = occurrence.displayStatus == DisplayOccurrenceStatus.COMPLETED
    val isSkipped = occurrence.displayStatus == DisplayOccurrenceStatus.SKIPPED
    val isOverdueOrMissed = occurrence.displayStatus == DisplayOccurrenceStatus.OVERDUE ||
        occurrence.displayStatus == DisplayOccurrenceStatus.MISSED

    val statusColor = when (occurrence.displayStatus) {
        DisplayOccurrenceStatus.COMPLETED -> ext.completed
        DisplayOccurrenceStatus.OVERDUE, DisplayOccurrenceStatus.MISSED -> ext.overdue
        DisplayOccurrenceStatus.RESCHEDULED -> ext.rescheduled
        DisplayOccurrenceStatus.SKIPPED -> ext.skipped
        DisplayOccurrenceStatus.PENDING -> ext.pending
    }
    val statusText = subtitleStatusOverride ?: when {
        occurrence.displayStatus == DisplayOccurrenceStatus.COMPLETED && occurrence.wasRescheduled -> "Done · Moved"
        occurrence.displayStatus == DisplayOccurrenceStatus.COMPLETED -> "Done"
        occurrence.displayStatus == DisplayOccurrenceStatus.OVERDUE -> "Overdue"
        occurrence.displayStatus == DisplayOccurrenceStatus.MISSED -> "Missed"
        occurrence.displayStatus == DisplayOccurrenceStatus.RESCHEDULED -> "Moved"
        occurrence.displayStatus == DisplayOccurrenceStatus.SKIPPED -> "Skipped"
        else -> "Pending"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact Left Time Column
        Column(
            modifier = Modifier
                .width(50.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val formattedTime = DateTimeUtil.formatTime(
                occurrence.effectiveHour,
                occurrence.effectiveMinute,
                use24HourFormat
            )
            val timeParts = formattedTime.split(" ")
            val primaryTime = timeParts.firstOrNull() ?: formattedTime
            val amPmPeriod = timeParts.getOrNull(1)
            val timeColor = if (isOverdueOrMissed) ext.overdue else MaterialTheme.colorScheme.onSurfaceVariant

            Text(
                text = primaryTime,
                style = MaterialTheme.typography.labelSmall,
                color = timeColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            if (amPmPeriod != null) {
                Text(
                    text = amPmPeriod,
                    style = MaterialTheme.typography.labelSmall,
                    color = timeColor.copy(alpha = 0.78f),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            if (dateSubLabel != null) {
                Text(
                    text = dateSubLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Compact Single-Row Activity Card with Swipe Right (Complete) / Swipe Left (Skip)
        SwipeableOccurrenceContainer(
            isCompleted = isDone,
            isSkipped = isSkipped,
            onComplete = onComplete,
            onSkip = onSkip,
            onUndo = onUndo,
            shape = RoundedCornerShape(16.dp),
            testTagPrefix = "swipe_timeline_card_${occurrence.activityId}",
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClick)
                    .testTag("timeline_card_${occurrence.activityId}"),
                shape = RoundedCornerShape(16.dp),
                color = if (isDone || isSkipped) {
                    MaterialTheme.colorScheme.surfaceContainerLow
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = if (isOverdueOrMissed) 1.5.dp else 1.dp,
                    color = when {
                        isOverdueOrMissed -> ext.overdue.copy(alpha = 0.45f)
                        occurrence.displayStatus == DisplayOccurrenceStatus.RESCHEDULED -> ext.rescheduled.copy(alpha = 0.4f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                shadowElevation = if (isDone || isSkipped) 0.dp else 0.5.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryIconBadge(
                        iconKey = occurrence.iconKey,
                        colorArgb = occurrence.colorArgb,
                        size = 34.dp,
                        iconSize = 17.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = occurrence.activityName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDone || isSkipped) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = occurrence.categoryName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))

                    if (streakInfo != null && streakInfo.isDailyRecurring) {
                        HabitStreakPill(
                            streakInfo = streakInfo,
                            onClick = onStreakClick
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    // Check box: empty until completed, filled with colored tick when done
                    OccurrenceCheckButton(
                        isCompleted = isDone,
                        isSkipped = isSkipped,
                        activityId = occurrence.activityId,
                        onComplete = onComplete,
                        onUndo = onUndo
                    )
                }
            }
        }
    }
}

@Composable
fun OccurrenceCheckButton(
    isCompleted: Boolean,
    isSkipped: Boolean,
    activityId: Long,
    onComplete: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCadenceColors.current
    val fillColor by animateColorAsState(
        targetValue = if (isCompleted) ext.completed else Color.Transparent,
        label = "check_fill_color"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isCompleted -> ext.completed
            isSkipped -> ext.skipped.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.72f)
        },
        label = "check_border_color"
    )
    val checkIconTint = if (ext.isDark) Color(0xFF052E16) else Color.White
    val actionLabel = if (isCompleted || isSkipped) {
        stringResource(R.string.action_undo)
    } else {
        stringResource(R.string.action_complete)
    }
    val tag = if (isCompleted || isSkipped) {
        "undo_btn_$activityId"
    } else {
        "complete_btn_$activityId"
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                role = Role.Checkbox,
                onClick = if (isCompleted || isSkipped) onUndo else onComplete
            )
            .semantics { contentDescription = actionLabel }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(30.dp),
            shape = RoundedCornerShape(9.dp),
            color = fillColor,
            border = if (isCompleted) {
                null
            } else {
                BorderStroke(width = if (isSkipped) 1.5.dp else 2.dp, color = borderColor)
            }
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = checkIconTint,
                        modifier = Modifier.size(19.dp)
                    )
                } else if (isSkipped) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = null,
                        tint = ext.skipped,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CompactIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun QuickActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
