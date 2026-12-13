package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferences
import com.example.data.model.AnalyticsTimeframe
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.ScheduledOccurrence
import com.example.domain.ActivityAnalyticsItem
import com.example.domain.AnalyticsSnapshot
import com.example.domain.CategoryAnalyticsItem
import com.example.domain.HabitStreakInfo
import com.example.ui.components.CadenceCard
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.CheckOrb
import com.example.ui.components.ChoiceChip
import com.example.ui.components.DonutSlice
import com.example.ui.components.DonutWithLegend
import com.example.ui.components.Eyebrow
import com.example.ui.components.HeatmapGrid
import com.example.ui.components.ProgressBar
import com.example.ui.components.ProgressRing
import com.example.ui.components.ScreenTitle
import com.example.ui.components.SegmentedPills
import com.example.ui.components.TrendBars
import com.example.ui.components.statusColor
import com.example.ui.components.statusLabel
import com.example.ui.theme.LocalCadenceColors
import com.example.ui.viewmodel.TimelineUiState

private data class DrillDown(val title: String, val subtitle: String, val records: List<ScheduledOccurrence>)

private enum class ScoreScope(val label: String) { CATEGORY("Categories"), EVENT("Routines") }

@Composable
private fun tierColor(score: Int, hasData: Boolean): Color {
    val ext = LocalCadenceColors.current
    if (!hasData) return ext.skipped
    return when {
        score >= 75 -> ext.completed
        score >= 55 -> ext.accent
        score >= 30 -> ext.pending
        else -> ext.overdue
    }
}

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
    val ext = LocalCadenceColors.current
    var drill by remember { mutableStateOf<DrillDown?>(null) }
    var scope by remember { mutableStateOf(ScoreScope.CATEGORY) }
    var eventCategory by remember { mutableStateOf<Long?>(null) }
    val completedRecords = remember(snapshot) {
        snapshot.allRecordsInTimeframe.filter { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("insights_list"),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "title") { ScreenTitle(eyebrow = "Performance", title = "Insights") }
            item(key = "timeframe") {
                SegmentedPills(
                    options = AnalyticsTimeframe.entries.toList(),
                    selected = snapshot.timeframe,
                    label = { it.label },
                    onSelect = onSelectTimeframe,
                    tagPrefix = "timeframe",
                    tag = { it.name.lowercase() },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Score hero
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(32.dp))
                        .background(ext.heroBrush)
                        .clickable {
                            drill = DrillDown(
                                "All records · ${snapshot.timeframe.label}",
                                "${snapshot.totalCompleted} completed · ${snapshot.totalMissed} missed · ${snapshot.totalSkipped} skipped",
                                snapshot.allRecordsInTimeframe
                            )
                        }
                        .testTag("insights_hero")
                ) {
                    Column(Modifier.padding(22.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProgressRing(
                                progress = snapshot.overallConsistencyPct / 100f,
                                modifier = Modifier.size(118.dp),
                                strokeWidth = 12.dp,
                                trackColor = Color.White.copy(alpha = 0.18f),
                                color = Color.White
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${snapshot.overallConsistencyPct}", style = MaterialTheme.typography.displaySmall, color = Color.White)
                                    Text("score", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                }
                            }
                            Spacer(Modifier.width(18.dp))
                            Column(Modifier.weight(1f)) {
                                Eyebrow("Consistency", color = Color.White.copy(alpha = 0.75f))
                                Text(
                                    com.example.domain.AnalyticsEngine.consistencyTierLabel(
                                        snapshot.overallConsistencyPct,
                                        snapshot.totalScheduled > 0
                                    ),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    "${snapshot.totalCompleted} of ${snapshot.totalScheduled} done in ${snapshot.timeframe.label.lowercase()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeroRate("Today", snapshot.dailyCompletionPct, Modifier.weight(1f))
                            HeroRate("Week", snapshot.weeklyCompletionPct, Modifier.weight(1f))
                            HeroRate("Month", snapshot.monthlyCompletionPct, Modifier.weight(1f))
                        }
                    }
                }
            }

            // Bento stats
            item(key = "bento") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BentoTile(Icons.Rounded.LocalFireDepartment, ext.flame, "${snapshot.currentStreak}d", "Current streak", Modifier.weight(1f)) {
                            drill = DrillDown("Completed history", "Current streak: ${snapshot.currentStreak} days", completedRecords)
                        }
                        BentoTile(Icons.Rounded.EmojiEvents, ext.accent, "${snapshot.longestStreak}d", "Best streak", Modifier.weight(1f)) {
                            drill = DrillDown("Completed history", "Longest streak: ${snapshot.longestStreak} days", completedRecords)
                        }
                    }
                    if (timelineState.hasAnyActivities) {
                        val pending = (timelineState.totalCount - timelineState.completedCount - timelineState.skippedCount).coerceAtLeast(0)
                        val title = DateTimeUtil.formatDateTitle(timelineState.selectedDateEpochDay, timelineState.todayEpochDay)
                        CadenceCard(
                            onClick = {
                                drill = DrillDown("$title schedule", "${timelineState.completedCount} completed · $pending pending", timelineState.allItemsForDay)
                            },
                            modifier = Modifier.testTag("daily_progress_card")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Eyebrow(title)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${timelineState.completedCount} done · $pending left · ${timelineState.overdueCount} overdue",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    ProgressBar(timelineState.completionPercent / 100f, Modifier.fillMaxWidth(), color = ext.completed, height = 8.dp)
                                }
                                Spacer(Modifier.width(16.dp))
                                Text("${timelineState.completionPercent}%", style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                    }
                }
            }

            // Habit streak carousel
            if (dailyHabitStreaks.isNotEmpty()) {
                item(key = "streaks_title") { SectionTitle("Daily streaks", "${dailyHabitStreaks.size} habits") }
                item(key = "streaks") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(dailyHabitStreaks, key = { it.activityId }) { s ->
                            StreakCard(s) { onHabitStreakClick(s) }
                        }
                    }
                }
            }

            // Trend
            item(key = "trend") {
                CadenceCard {
                    SectionTitle("Completion trend", "Tap a bar")
                    Spacer(Modifier.height(14.dp))
                    TrendBars(snapshot.trendPoints, onBarTap = { p ->
                        drill = DrillDown(
                            "Records · ${p.label}",
                            "${p.completed}/${p.totalScheduled} completed (${(p.completionRate * 100).toInt()}%)",
                            p.records
                        )
                    })
                }
            }

            // Heatmap
            item(key = "heatmap") {
                CadenceCard {
                    SectionTitle("Last 12 weeks", "Tap a day")
                    Spacer(Modifier.height(14.dp))
                    HeatmapGrid(snapshot.heatmapCells, onDayTap = { cell ->
                        drill = DrillDown(
                            DateTimeUtil.formatFullDate(cell.epochDay),
                            "${cell.completed} completed · ${cell.missed} missed · ${cell.skipped} skipped",
                            cell.records
                        )
                    })
                }
            }

            // Donut
            item(key = "donut") {
                CadenceCard {
                    SectionTitle("Outcome mix", snapshot.timeframe.label)
                    Spacer(Modifier.height(14.dp))
                    DonutWithLegend(
                        slices = listOf(
                            DonutSlice("Completed", snapshot.totalCompleted, ext.completed),
                            DonutSlice("Missed", snapshot.totalMissed, ext.overdue),
                            DonutSlice("Skipped", snapshot.totalSkipped, ext.skipped),
                            DonutSlice("Pending", snapshot.totalPending, ext.pending)
                        ),
                        onSliceTap = { label ->
                            val matching = when (label) {
                                "Completed" -> snapshot.allRecordsInTimeframe.filter { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
                                "Missed" -> snapshot.allRecordsInTimeframe.filter {
                                    it.displayStatus == DisplayOccurrenceStatus.MISSED || it.displayStatus == DisplayOccurrenceStatus.OVERDUE
                                }
                                "Skipped" -> snapshot.allRecordsInTimeframe.filter { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
                                else -> snapshot.allRecordsInTimeframe.filter {
                                    it.displayStatus == DisplayOccurrenceStatus.PENDING || it.displayStatus == DisplayOccurrenceStatus.RESCHEDULED
                                }
                            }
                            drill = DrillDown("$label activities", "${matching.size} records in ${snapshot.timeframe.label}", matching)
                        }
                    )
                }
            }

            // Highlights
            snapshot.mostConsistentActivity?.let { best ->
                item(key = "highlights") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HighlightTile(
                            tag = "Most consistent",
                            icon = Icons.Rounded.TrendingUp,
                            tint = ext.completed,
                            item = best,
                            modifier = Modifier.weight(1f)
                        ) {
                            drill = DrillDown(best.name, "${(best.completionRate * 100).toInt()}% consistency · ${best.currentStreak}d streak", best.records)
                        }
                        val worst = snapshot.leastConsistentActivity
                        if (worst != null && worst.activityId != best.activityId) {
                            HighlightTile(
                                tag = "Needs focus",
                                icon = Icons.Rounded.TrendingDown,
                                tint = ext.overdue,
                                item = worst,
                                modifier = Modifier.weight(1f)
                            ) {
                                drill = DrillDown(worst.name, "${(worst.completionRate * 100).toInt()}% consistency · ${worst.missed} missed", worst.records)
                            }
                        }
                    }
                }
            }

            // Consistency scores
            if (snapshot.categoryStats.isNotEmpty() || snapshot.activityStats.isNotEmpty()) {
                item(key = "scores_title") { SectionTitle("Consistency scores", "out of 100") }
                item(key = "scores_scope") {
                    SegmentedPills(
                        options = ScoreScope.entries.toList(),
                        selected = scope,
                        label = { it.label },
                        onSelect = { scope = it },
                        tagPrefix = "consistency_scope",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (scope == ScoreScope.CATEGORY) {
                    items(snapshot.categoryStats, key = { "cat_${it.categoryId}" }) { cat ->
                        val members = snapshot.activityStats.filter { it.categoryId == cat.categoryId }
                        CategoryScoreCard(
                            item = cat,
                            members = members,
                            onClick = {
                                drill = DrillDown(
                                    "${cat.name} (${cat.consistencyScore}/100)",
                                    "${cat.completed} completed · ${cat.missed} missed · ${cat.skipped} skipped",
                                    cat.records
                                )
                            },
                            onMemberClick = { ev ->
                                drill = DrillDown(
                                    "${ev.name} (${ev.consistencyScore}/100)",
                                    "${ev.categoryName} · ${ev.frequencySummary} · ${ev.completed}/${ev.totalScheduled} done",
                                    ev.records
                                )
                            }
                        )
                    }
                } else {
                    if (snapshot.categoryStats.size > 1) {
                        item(key = "ev_filter") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item { ChoiceChip("All", eventCategory == null, { eventCategory = null }) }
                                items(snapshot.categoryStats, key = { "evf_${it.categoryId}" }) { c ->
                                    ChoiceChip(c.name, eventCategory == c.categoryId, { eventCategory = c.categoryId })
                                }
                            }
                        }
                    }
                    val list = snapshot.activityStats.filter { eventCategory == null || it.categoryId == eventCategory }
                    if (list.isEmpty()) {
                        item(key = "ev_empty") {
                            Text(
                                "No routines in this category yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item(key = "ev_card") {
                        if (list.isNotEmpty()) {
                            CadenceCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                                list.forEach { ev ->
                                    EventScoreRow(ev) {
                                        drill = DrillDown(
                                            "${ev.name} (${ev.consistencyScore}/100)",
                                            "${ev.categoryName} · ${ev.frequencySummary} · Best streak ${ev.longestStreak}d",
                                            ev.records
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    drill?.let { d ->
        RecordsSheet(
            drill = d,
            use24 = preferences.use24HourFormat,
            onDismiss = { drill = null },
            onComplete = { onCompleteOccurrence(it); drill = null },
            onUndo = { onUndoOccurrence(it); drill = null }
        )
    }
}

@Composable
private fun SectionTitle(title: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeroRate(label: String, pct: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.15f))
            .padding(12.dp)
    ) {
        Text("$pct%", style = MaterialTheme.typography.titleLarge, color = Color.White)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
    }
}

@Composable
private fun BentoTile(
    icon: ImageVector,
    tint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    CadenceCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(18.dp)) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = tint) }
        Spacer(Modifier.height(14.dp))
        Text(value, style = MaterialTheme.typography.headlineLarge)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StreakCard(s: HabitStreakInfo, onClick: () -> Unit) {
    val ext = LocalCadenceColors.current
    val accent = ColorPalette.colorFromArgb(s.colorArgb)
    CadenceCard(
        modifier = Modifier.width(168.dp),
        onClick = onClick,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryIconBadge(s.iconKey, s.colorArgb, size = 36.dp, iconSize = 18.dp)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.LocalFireDepartment, null, tint = if (s.currentStreak > 0) ext.flame else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Text("${s.currentStreak}", style = MaterialTheme.typography.titleLarge, color = if (s.currentStreak > 0) ext.flame else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text(s.activityName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            s.nextMilestone?.let { "${s.daysRemainingToNext}d to ${it.shortTitle}" } ?: "All milestones",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(Modifier.height(8.dp))
        ProgressBar(s.progressToNextMilestone, Modifier.fillMaxWidth(), color = accent)
    }
}

@Composable
private fun HighlightTile(
    tag: String,
    icon: ImageVector,
    tint: Color,
    item: ActivityAnalyticsItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    CadenceCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Eyebrow(tag, color = tint)
        }
        Spacer(Modifier.height(10.dp))
        Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            "${(item.completionRate * 100).toInt()}% · ${item.categoryName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CategoryScoreCard(
    item: CategoryAnalyticsItem,
    members: List<ActivityAnalyticsItem>,
    onClick: () -> Unit,
    onMemberClick: (ActivityAnalyticsItem) -> Unit
) {
    val hasData = item.totalScheduled > 0
    val tc = tierColor(item.consistencyScore, hasData)
    CadenceCard(onClick = onClick, modifier = Modifier.testTag("category_score_${item.categoryId}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(
                progress = item.consistencyScore / 100f,
                modifier = Modifier.size(64.dp),
                strokeWidth = 7.dp,
                color = tc
            ) {
                Text(if (hasData) "${item.consistencyScore}" else "–", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryIconBadge(item.iconKey, item.colorArgb, size = 22.dp, iconSize = 13.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    "${item.consistencyTier} · ${item.completed}/${item.totalScheduled} done · ${item.eventCount} routines",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Week ${(item.weeklyRate * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Month ${(item.monthlyRate * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (members.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(members, key = { it.activityId }) { ev ->
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onMemberClick(ev) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(tierColor(ev.consistencyScore, ev.totalScheduled > 0)))
                            Spacer(Modifier.width(6.dp))
                            Text("${ev.name} ${ev.consistencyScore}", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventScoreRow(ev: ActivityAnalyticsItem, onClick: () -> Unit) {
    val hasData = ev.totalScheduled > 0
    val tc = tierColor(ev.consistencyScore, hasData)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("event_score_${ev.activityId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(ev.iconKey, ev.colorArgb, size = 40.dp, iconSize = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ev.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${ev.frequencySummary} · ${ev.consistencyTier} · 🔥${ev.currentStreak}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(6.dp))
            ProgressBar(ev.consistencyScore / 100f, Modifier.fillMaxWidth(), color = tc)
        }
        Spacer(Modifier.width(14.dp))
        Text(if (hasData) "${ev.consistencyScore}" else "–", style = MaterialTheme.typography.headlineSmall, color = tc, fontWeight = FontWeight.ExtraBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordsSheet(
    drill: DrillDown,
    use24: Boolean,
    onDismiss: () -> Unit,
    onComplete: (ScheduledOccurrence) -> Unit,
    onUndo: (ScheduledOccurrence) -> Unit
) {
    val ext = LocalCadenceColors.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sorted = remember(drill) { drill.records.sortedByDescending { it.effectiveTimestampMillis } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .testTag("records_sheet")
        ) {
            Text(drill.title, style = MaterialTheme.typography.headlineSmall)
            Text(drill.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            if (sorted.isEmpty()) {
                Text(
                    "No records here.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sorted, key = { it.uniqueKey }) { r ->
                        val c = statusColor(r.displayStatus, ext)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIconBadge(r.iconKey, r.colorArgb, size = 38.dp, iconSize = 19.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.activityName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${DateTimeUtil.formatShortDate(r.effectiveDateEpochDay)} · ${DateTimeUtil.formatTime(r.effectiveHour, r.effectiveMinute, use24)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(statusLabel(r), style = MaterialTheme.typography.labelMedium, color = c, fontWeight = FontWeight.Bold)
                            val done = r.displayStatus == DisplayOccurrenceStatus.COMPLETED
                            val skipped = r.displayStatus == DisplayOccurrenceStatus.SKIPPED
                            CheckOrb(
                                isCompleted = done,
                                isSkipped = skipped,
                                activityId = r.activityId,
                                onComplete = { onComplete(r) },
                                onUndo = { onUndo(r) },
                                size = 28.dp
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
