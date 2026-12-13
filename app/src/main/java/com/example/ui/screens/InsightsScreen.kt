package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.UserPreferences
import com.example.data.model.AnalyticsTimeframe
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.ScheduledOccurrence
import com.example.domain.ActivityAnalyticsItem
import com.example.domain.AnalyticsSnapshot
import com.example.domain.HabitStreakInfo
import com.example.ui.components.CalendarHeatmapCard
import com.example.ui.components.CategoryConsistencyCard
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.ConsistencyScope
import com.example.ui.components.ConsistencyScoresHeader
import com.example.ui.components.ConsistencySubHeader
import com.example.ui.components.DailyHabitStreaksCard
import com.example.ui.components.DistributionDonutCard
import com.example.ui.components.EventCategoryFilterStrip
import com.example.ui.components.EventConsistencyCard
import com.example.ui.components.PerformanceTrendBarChart
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalCadenceColors
import com.example.ui.viewmodel.TimelineUiState

private data class DrillDownPayload(
    val title: String,
    val subtitle: String,
    val records: List<ScheduledOccurrence>
)

@Composable
fun InsightsScreen(
    snapshot: AnalyticsSnapshot,
    timelineState: TimelineUiState,
    preferences: UserPreferences,
    dailyHabitStreaks: List<HabitStreakInfo>,
    onSelectTimeframe: (AnalyticsTimeframe) -> Unit,
    onCompleteOccurrence: (ScheduledOccurrence) -> Unit,
    onUndoOccurrence: (ScheduledOccurrence) -> Unit,
    onHabitStreakClick: (HabitStreakInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    var drillDown by remember { mutableStateOf<DrillDownPayload?>(null) }
    var consistencyScope by remember { mutableStateOf(ConsistencyScope.ALL) }
    var selectedEventCategoryId by remember { mutableStateOf<Long?>(null) }

    val eventsByCategory = remember(snapshot.activityStats) {
        snapshot.activityStats.groupBy { it.categoryId }
    }
    val filteredEventStats = remember(snapshot.activityStats, selectedEventCategoryId) {
        if (selectedEventCategoryId == null) snapshot.activityStats
        else snapshot.activityStats.filter { it.categoryId == selectedEventCategoryId }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header & Timeframe Selector
            item(key = "insights_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Insights,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "PERFORMANCE ANALYTICS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Insights & Consistency",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnalyticsTimeframe.entries.forEach { tf ->
                            FilterChip(
                                selected = snapshot.timeframe == tf,
                                onClick = { onSelectTimeframe(tf) },
                                label = { Text(tf.label, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("timeframe_${tf.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Daily Progress Summary Card (completed, pending & overdue counts)
            if (timelineState.hasAnyActivities) {
                item(key = "daily_progress_summary") {
                    val dayTitle = DateTimeUtil.formatDateTitle(
                        timelineState.selectedDateEpochDay,
                        timelineState.todayEpochDay
                    )
                    val pendingCount = (timelineState.totalCount - timelineState.completedCount - timelineState.skippedCount)
                        .coerceAtLeast(0)
                    DailyProgressSummaryCard(
                        timelineState = timelineState,
                        dayTitle = dayTitle,
                        pendingCount = pendingCount,
                        onClick = {
                            drillDown = DrillDownPayload(
                                title = "$dayTitle Schedule",
                                subtitle = "${timelineState.completedCount} completed · $pendingCount pending",
                                records = timelineState.allItemsForDay
                            )
                        }
                    )
                }
            }

            // Overall Consistency Hero Card + Daily/Weekly/Monthly Strip
            item(key = "overall_hero") {
                OverallPerformanceHero(
                    snapshot = snapshot,
                    onTapAllRecords = {
                        drillDown = DrillDownPayload(
                            title = "All Scheduled Records (${snapshot.timeframe.label})",
                            subtitle = "${snapshot.totalCompleted} completed · ${snapshot.totalMissed} missed · ${snapshot.totalSkipped} skipped",
                            records = snapshot.allRecordsInTimeframe
                        )
                    }
                )
            }

            // Category-wise & Event-wise Consistency Scores
            if (snapshot.categoryStats.isNotEmpty() || snapshot.activityStats.isNotEmpty()) {
                item(key = "consistency_scores_header") {
                    ConsistencyScoresHeader(
                        selectedScope = consistencyScope,
                        timeframeLabel = snapshot.timeframe.label,
                        onSelectScope = { consistencyScope = it }
                    )
                }

                // Category-wise Consistency Scores (Fitness, Medication, Hair Care, Personal Care, etc.)
                if ((consistencyScope == ConsistencyScope.ALL || consistencyScope == ConsistencyScope.CATEGORY) &&
                    snapshot.categoryStats.isNotEmpty()
                ) {
                    item(key = "consistency_category_subheader") {
                        ConsistencySubHeader(
                            title = "Category-wise Consistency",
                            countLabel = "${snapshot.categoryStats.size} categories",
                            isCategory = true
                        )
                    }

                    items(snapshot.categoryStats, key = { "cat_score_${it.categoryId}" }) { cat ->
                        CategoryConsistencyCard(
                            item = cat,
                            memberEvents = eventsByCategory[cat.categoryId].orEmpty(),
                            onClick = {
                                drillDown = DrillDownPayload(
                                    title = "${cat.name} Consistency (${cat.consistencyScore}/100)",
                                    subtitle = "${cat.completed} completed · ${cat.missed} missed · ${cat.skipped} skipped",
                                    records = cat.records
                                )
                            },
                            onEventChipClick = { ev ->
                                drillDown = DrillDownPayload(
                                    title = "${ev.name} (${ev.consistencyScore}/100)",
                                    subtitle = "${ev.categoryName} · ${ev.frequencySummary} · ${ev.completed}/${ev.totalScheduled} done",
                                    records = ev.records
                                )
                            }
                        )
                    }
                }

                // Event-wise Consistency Scores (Morning Brisk Walk, Weekly Cycling, Daily Multivitamin, etc.)
                if ((consistencyScope == ConsistencyScope.ALL || consistencyScope == ConsistencyScope.EVENT) &&
                    snapshot.activityStats.isNotEmpty()
                ) {
                    item(key = "consistency_event_subheader") {
                        ConsistencySubHeader(
                            title = "Event-wise Consistency",
                            countLabel = "${filteredEventStats.size} ${if (filteredEventStats.size == 1) "event" else "events"}",
                            isCategory = false
                        )
                    }

                    if (snapshot.categoryStats.size > 1) {
                        item(key = "consistency_event_filter_strip") {
                            EventCategoryFilterStrip(
                                categories = snapshot.categoryStats,
                                selectedCategoryId = selectedEventCategoryId,
                                onSelectCategory = { selectedEventCategoryId = it }
                            )
                        }
                    }

                    if (filteredEventStats.isEmpty()) {
                        item(key = "consistency_event_empty_filter") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = "No events scheduled in this category yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredEventStats, key = { "event_score_${it.activityId}" }) { act ->
                            EventConsistencyCard(
                                item = act,
                                onClick = {
                                    drillDown = DrillDownPayload(
                                        title = "${act.name} (${act.consistencyScore}/100)",
                                        subtitle = "${act.categoryName} · ${act.frequencySummary} · Best streak ${act.longestStreak}d",
                                        records = act.records
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Streaks & Totals Grid (tappable to drill down)
            item(key = "streaks_and_counts") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricMiniCard(
                        label = "Current Streak",
                        value = "${snapshot.currentStreak}d",
                        icon = Icons.Rounded.LocalFireDepartment,
                        tint = Color(0xFFD97706),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            drillDown = DrillDownPayload(
                                title = "Completed History",
                                subtitle = "Current streak: ${snapshot.currentStreak} days",
                                records = snapshot.allRecordsInTimeframe.filter {
                                    it.displayStatus == DisplayOccurrenceStatus.COMPLETED
                                }
                            )
                        }
                    )
                    MetricMiniCard(
                        label = "Longest Streak",
                        value = "${snapshot.longestStreak}d",
                        icon = Icons.Rounded.EmojiEvents,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            drillDown = DrillDownPayload(
                                title = "Completed History",
                                subtitle = "Longest streak: ${snapshot.longestStreak} days",
                                records = snapshot.allRecordsInTimeframe.filter {
                                    it.displayStatus == DisplayOccurrenceStatus.COMPLETED
                                }
                            )
                        }
                    )
                }
            }

            // Daily Recurring Habit Streaks & Milestones Showcase
            if (dailyHabitStreaks.isNotEmpty()) {
                item(key = "daily_habit_streaks_card") {
                    DailyHabitStreaksCard(
                        streaks = dailyHabitStreaks,
                        onHabitStreakClick = onHabitStreakClick
                    )
                }
            }

            // Performance Trend Chart (tappable bars)
            item(key = "trend_chart") {
                PerformanceTrendBarChart(
                    points = snapshot.trendPoints,
                    onBarTap = { point ->
                        drillDown = DrillDownPayload(
                            title = "Records · ${point.label}",
                            subtitle = "${point.completed}/${point.totalScheduled} completed (${(point.completionRate * 100).toInt()}%)",
                            records = point.records
                        )
                    }
                )
            }

            // 12-week Calendar Heatmap (tappable day cells)
            item(key = "heatmap") {
                CalendarHeatmapCard(
                    cells = snapshot.heatmapCells,
                    onDayTap = { cell ->
                        drillDown = DrillDownPayload(
                            title = DateTimeUtil.formatFullDate(cell.epochDay),
                            subtitle = "${cell.completed} completed · ${cell.missed} missed · ${cell.skipped} skipped",
                            records = cell.records
                        )
                    }
                )
            }

            // Completion Distribution Donut Chart (tappable segments)
            item(key = "donut") {
                DistributionDonutCard(
                    completed = snapshot.totalCompleted,
                    skipped = snapshot.totalSkipped,
                    missed = snapshot.totalMissed,
                    pending = snapshot.totalPending,
                    onSegmentTap = { segmentLabel ->
                        val matching = when (segmentLabel) {
                            "Completed" -> snapshot.allRecordsInTimeframe.filter {
                                it.displayStatus == DisplayOccurrenceStatus.COMPLETED
                            }
                            "Missed" -> snapshot.allRecordsInTimeframe.filter {
                                it.displayStatus == DisplayOccurrenceStatus.MISSED ||
                                    it.displayStatus == DisplayOccurrenceStatus.OVERDUE
                            }
                            "Skipped" -> snapshot.allRecordsInTimeframe.filter {
                                it.displayStatus == DisplayOccurrenceStatus.SKIPPED
                            }
                            else -> snapshot.allRecordsInTimeframe.filter {
                                it.displayStatus == DisplayOccurrenceStatus.PENDING ||
                                    it.displayStatus == DisplayOccurrenceStatus.RESCHEDULED
                            }
                        }
                        drillDown = DrillDownPayload(
                            title = "$segmentLabel Activities",
                            subtitle = "${matching.size} records in ${snapshot.timeframe.label}",
                            records = matching
                        )
                    }
                )
            }

            // Most & Least Consistent Highlights
            if (snapshot.mostConsistentActivity != null) {
                item(key = "highlights") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val best = snapshot.mostConsistentActivity
                        ConsistencyHighlightCard(
                            tag = "Most Consistent",
                            item = best,
                            positive = true,
                            onClick = {
                                drillDown = DrillDownPayload(
                                    title = best.name,
                                    subtitle = "${(best.completionRate * 100).toInt()}% consistency · ${best.currentStreak}d streak",
                                    records = best.records
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        val worst = snapshot.leastConsistentActivity
                        if (worst != null && worst.activityId != best.activityId) {
                            ConsistencyHighlightCard(
                                tag = "Needs Focus",
                                item = worst,
                                positive = false,
                                onClick = {
                                    drillDown = DrillDownPayload(
                                        title = worst.name,
                                        subtitle = "${(worst.completionRate * 100).toInt()}% consistency · ${worst.missed} missed",
                                        records = worst.records
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    // Drill-down Records Dialog
    drillDown?.let { payload ->
        RecordsDrillDownDialog(
            title = payload.title,
            subtitle = payload.subtitle,
            records = payload.records,
            use24HourFormat = preferences.use24HourFormat,
            onDismiss = { drillDown = null },
            onComplete = {
                onCompleteOccurrence(it)
                drillDown = null
            },
            onUndo = {
                onUndoOccurrence(it)
                drillDown = null
            }
        )
    }
}

@Composable
private fun OverallPerformanceHero(
    snapshot: AnalyticsSnapshot,
    onTapAllRecords: () -> Unit
) {
    val ext = LocalCadenceColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(ext.heroStart, ext.heroEnd)))
            .clickable(onClick = onTapAllRecords)
            .padding(20.dp)
            .testTag("insights_hero_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Overall Consistency",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                        text = "${snapshot.overallConsistencyPct}%",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${snapshot.totalCompleted} / ${snapshot.totalScheduled}",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color(0xFFFBBF24)
                    )
                    Text(
                        text = "completed · tap to inspect",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }

            // Daily / Weekly / Monthly comparison strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RatePill("Daily", snapshot.dailyCompletionPct, Modifier.weight(1f))
                RatePill("Weekly", snapshot.weeklyCompletionPct, Modifier.weight(1f))
                RatePill("Monthly", snapshot.monthlyCompletionPct, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RatePill(label: String, pct: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.14f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun MetricMiniCard(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Column {
                Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ConsistencyHighlightCard(
    tag: String,
    item: ActivityAnalyticsItem,
    positive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCadenceColors.current
    val badgeColor = if (positive) ext.completed else ext.overdue
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (positive) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${(item.completionRate * 100).toInt()}% · ${item.completed}/${item.totalScheduled}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RecordsDrillDownDialog(
    title: String,
    subtitle: String,
    records: List<ScheduledOccurrence>,
    use24HourFormat: Boolean,
    onDismiss: () -> Unit,
    onComplete: (ScheduledOccurrence) -> Unit,
    onUndo: (ScheduledOccurrence) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 32.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (records.isEmpty()) {
                    Text(
                        text = "No matching activity records.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(records, key = { it.uniqueKey }) { rec ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryIconBadge(
                                        iconKey = rec.iconKey,
                                        colorArgb = rec.colorArgb,
                                        size = 36.dp,
                                        iconSize = 18.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rec.activityName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${DateTimeUtil.formatShortDate(rec.effectiveDateEpochDay)} · ${
                                                DateTimeUtil.formatTime(rec.effectiveHour, rec.effectiveMinute, use24HourFormat)
                                            }",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        StatusPill(status = rec.displayStatus, wasRescheduled = rec.wasRescheduled)
                                        if (rec.displayStatus == DisplayOccurrenceStatus.COMPLETED ||
                                            rec.displayStatus == DisplayOccurrenceStatus.SKIPPED
                                        ) {
                                            TextButton(onClick = { onUndo(rec) }) {
                                                Text("Undo", style = MaterialTheme.typography.labelSmall)
                                            }
                                        } else {
                                            TextButton(onClick = { onComplete(rec) }) {
                                                Text("Mark Done", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyProgressSummaryCard(
    timelineState: TimelineUiState,
    dayTitle: String,
    pendingCount: Int,
    onClick: () -> Unit
) {
    val ext = LocalCadenceColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = (timelineState.completionPercent / 100f).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
        label = "insightsDailyProgress"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("insights_daily_progress_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$dayTitle PROGRESS".uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    if (timelineState.overdueCount > 0) {
                        Surface(
                            color = ext.overdue.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text(
                                text = "${timelineState.overdueCount} overdue",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.overdue,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "${timelineState.completedCount} completed · $pendingCount pending",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = when {
                        timelineState.totalCount == 0 -> "Rest day — nothing scheduled"
                        timelineState.completionPercent == 100 -> "Every scheduled activity accomplished!"
                        else -> "${timelineState.completedCount} of ${timelineState.totalCount} total scheduled · Tap for details"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center
            ) {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                val progressColor = MaterialTheme.colorScheme.primary
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke
                    )
                    drawArc(
                        color = progressColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        style = stroke
                    )
                }
                Text(
                    text = "${timelineState.completionPercent}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
