package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferences
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.ScheduledOccurrence
import com.example.data.model.TimelineFilter
import com.example.data.model.TimelineViewMode
import com.example.domain.HabitStreakInfo
import com.example.ui.screens.OccurrenceCheckButton
import com.example.ui.screens.TimelineOccurrenceRow
import com.example.ui.theme.LocalCadenceColors
import com.example.ui.viewmodel.DateWiseTimelineSection
import com.example.ui.viewmodel.TimelineUiState

@Composable
fun DateWiseTimelineView(
    uiState: TimelineUiState,
    preferences: UserPreferences,
    onSelectFilter: (TimelineFilter) -> Unit,
    onComplete: (ScheduledOccurrence) -> Unit,
    onSkip: (ScheduledOccurrence) -> Unit,
    onUndo: (ScheduledOccurrence) -> Unit,
    onActivityClick: (ScheduledOccurrence) -> Unit,
    onStreakClick: (HabitStreakInfo) -> Unit,
    onCreateActivityClick: () -> Unit,
    onLoadStarterRoutine: () -> Unit,
    onToggleIncludePastDays: () -> Unit,
    onExpandHorizon: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCompact = uiState.viewMode == TimelineViewMode.COMPACT_LIST

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("date_wise_timeline_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 7.dp else 9.dp)
        ) {
            if (!uiState.hasAnyActivities) {
                item(key = "date_wise_first_run_empty") {
                    EmptyCadenceCard(
                        title = "Craft Your Daily Rhythm",
                        subtitle = "Schedule fitness, medications, hair care, skincare, or custom habits with smart reminders and effortless tracking.",
                        primaryLabel = "Create First Activity",
                        onPrimaryClick = onCreateActivityClick,
                        secondaryLabel = "Load Starter Routine",
                        onSecondaryClick = onLoadStarterRoutine
                    )
                }
            } else {
                // Subtle range control row (Past 7d toggle + visible date range caption)
                item(key = "date_wise_range_bar") {
                    val endDateLabel = DateTimeUtil.formatShortDate(
                        uiState.todayEpochDay + uiState.dateWiseHorizonDays.toLong()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (uiState.includePastDaysInList) {
                                "Past 7 days – $endDateLabel"
                            } else {
                                "Today – $endDateLabel"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilterChip(
                            selected = uiState.includePastDaysInList,
                            onClick = onToggleIncludePastDays,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text("Past 7d", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("date_wise_toggle_past")
                        )
                    }
                }

                if (uiState.dateWiseSections.isEmpty()) {
                    item(key = "date_wise_empty_filtered") {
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
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (uiState.filter == TimelineFilter.ALL) {
                                        "No scheduled activities in this range"
                                    } else {
                                        "No ${uiState.filter.label.lowercase()} activities"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (uiState.filter != TimelineFilter.ALL) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    TextButton(onClick = { onSelectFilter(TimelineFilter.ALL) }) {
                                        Text("Show All")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    uiState.dateWiseSections.forEach { section ->
                        item(key = "date_header_${section.epochDay}") {
                            DateSectionHeader(
                                section = section,
                                todayEpochDay = uiState.todayEpochDay
                            )
                        }

                        if (section.items.isEmpty()) {
                            item(key = "date_empty_${section.epochDay}") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = "No events scheduled for this day",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = section.items,
                                key = { _, item -> "dw_${item.uniqueKey}" }
                            ) { idx, item ->
                                val streakInfo = uiState.dailyStreaks[item.activityId]
                                if (isCompact) {
                                    CompactDateWiseRow(
                                        occurrence = item,
                                        use24HourFormat = preferences.use24HourFormat,
                                        streakInfo = streakInfo,
                                        onStreakClick = { streakInfo?.let(onStreakClick) },
                                        onComplete = { onComplete(item) },
                                        onSkip = { onSkip(item) },
                                        onUndo = { onUndo(item) },
                                        onClick = { onActivityClick(item) }
                                    )
                                } else {
                                    TimelineOccurrenceRow(
                                        occurrence = item,
                                        use24HourFormat = preferences.use24HourFormat,
                                        isLast = idx == section.items.lastIndex,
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
                }

                // Expand future days smoothly
                if (uiState.dateWiseHorizonDays < 90) {
                    item(key = "date_wise_load_more") {
                        FilledTonalButton(
                            onClick = onExpandHorizon,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .testTag("date_wise_load_more_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Load 14 More Days")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateSectionHeader(
    section: DateWiseTimelineSection,
    todayEpochDay: Long
) {
    val isToday = section.epochDay == todayEpochDay
    val isPast = section.epochDay < todayEpochDay
    val primaryTitle = DateTimeUtil.formatDateTitle(section.epochDay, todayEpochDay)
    val fullDate = DateTimeUtil.formatFullDate(section.epochDay)
    val showSubtitle = primaryTitle != fullDate &&
        (isToday || section.epochDay == todayEpochDay + 1L || section.epochDay == todayEpochDay - 1L)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp)
            .testTag("date_section_${section.epochDay}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (isToday) 9.dp else 7.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isToday -> MaterialTheme.colorScheme.primary
                            isPast -> MaterialTheme.colorScheme.outline
                            else -> MaterialTheme.colorScheme.secondary
                        }
                    )
            )
            Text(
                text = if (showSubtitle) primaryTitle else fullDate,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isToday) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onBackground
            )
            if (showSubtitle) {
                Text(
                    text = fullDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (section.totalCount > 0) {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = if (isToday) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                }
            ) {
                Text(
                    text = "${section.completedCount}/${section.totalCount}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactDateWiseRow(
    occurrence: ScheduledOccurrence,
    use24HourFormat: Boolean,
    streakInfo: HabitStreakInfo?,
    onStreakClick: () -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onClick: () -> Unit
) {
    val ext = LocalCadenceColors.current
    val accent = ColorPalette.colorFromArgb(occurrence.colorArgb)
    val isDone = occurrence.displayStatus == DisplayOccurrenceStatus.COMPLETED
    val isSkipped = occurrence.displayStatus == DisplayOccurrenceStatus.SKIPPED
    val isOverdueOrMissed = occurrence.displayStatus == DisplayOccurrenceStatus.OVERDUE ||
        occurrence.displayStatus == DisplayOccurrenceStatus.MISSED

    SwipeableOccurrenceContainer(
        isCompleted = isDone,
        isSkipped = isSkipped,
        onComplete = onComplete,
        onSkip = onSkip,
        onUndo = onUndo,
        shape = RoundedCornerShape(14.dp),
        testTagPrefix = "swipe_compact_card_${occurrence.activityId}",
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .testTag("compact_card_${occurrence.activityId}"),
            shape = RoundedCornerShape(14.dp),
            color = if (isDone || isSkipped) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                width = if (isOverdueOrMissed) 1.5.dp else 1.dp,
                color = if (isOverdueOrMissed) ext.overdue.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (isDone) ext.completed else accent)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = occurrence.activityName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDone || isSkipped) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${
                            DateTimeUtil.formatTime(
                                occurrence.effectiveHour,
                                occurrence.effectiveMinute,
                                use24HourFormat
                            )
                        } · ${occurrence.categoryName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOverdueOrMissed) ext.overdue
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (streakInfo != null && streakInfo.isDailyRecurring) {
                    HabitStreakPill(
                        streakInfo = streakInfo,
                        onClick = onStreakClick
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }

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
