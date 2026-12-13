package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.ScheduledOccurrence
import com.example.domain.HabitStreakInfo
import com.example.ui.theme.CadenceExtendedColors
import com.example.ui.theme.LocalCadenceColors

fun statusColor(status: DisplayOccurrenceStatus, ext: CadenceExtendedColors): Color = when (status) {
    DisplayOccurrenceStatus.COMPLETED -> ext.completed
    DisplayOccurrenceStatus.OVERDUE, DisplayOccurrenceStatus.MISSED -> ext.overdue
    DisplayOccurrenceStatus.RESCHEDULED -> ext.rescheduled
    DisplayOccurrenceStatus.SKIPPED -> ext.skipped
    DisplayOccurrenceStatus.PENDING -> ext.pending
}

fun statusLabel(occ: ScheduledOccurrence): String = when {
    occ.displayStatus == DisplayOccurrenceStatus.COMPLETED && occ.wasRescheduled -> "Done · Moved"
    occ.displayStatus == DisplayOccurrenceStatus.COMPLETED -> "Done"
    occ.displayStatus == DisplayOccurrenceStatus.OVERDUE -> "Overdue"
    occ.displayStatus == DisplayOccurrenceStatus.MISSED -> "Missed"
    occ.displayStatus == DisplayOccurrenceStatus.RESCHEDULED -> "Moved"
    occ.displayStatus == DisplayOccurrenceStatus.SKIPPED -> "Skipped"
    else -> "Upcoming"
}

/**
 * Timeline entry: time label + rail node on the left, swipeable card on the right.
 * Swipe right completes (or undoes), swipe left skips (or undoes), tap opens details,
 * long-press also opens details.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineEntry(
    occurrence: ScheduledOccurrence,
    use24HourFormat: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    streakInfo: HabitStreakInfo?,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onOpen: () -> Unit,
    onStreakClick: () -> Unit,
    modifier: Modifier = Modifier,
    dateLabel: String? = null
) {
    val ext = LocalCadenceColors.current
    val isDone = occurrence.displayStatus == DisplayOccurrenceStatus.COMPLETED
    val isSkipped = occurrence.displayStatus == DisplayOccurrenceStatus.SKIPPED
    val isLate = occurrence.displayStatus == DisplayOccurrenceStatus.OVERDUE ||
        occurrence.displayStatus == DisplayOccurrenceStatus.MISSED
    val sColor = statusColor(occurrence.displayStatus, ext)
    val accent = ColorPalette.colorFromArgb(occurrence.colorArgb)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Time column
        val formatted = DateTimeUtil.formatTime(occurrence.effectiveHour, occurrence.effectiveMinute, use24HourFormat)
        val parts = formatted.split(" ")
        Column(
            modifier = Modifier
                .width(50.dp)
                .padding(top = 18.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = parts.first(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isLate) ext.overdue else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            if (parts.size > 1) {
                Text(
                    text = parts[1],
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (dateLabel != null) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        // Rail
        Box(
            modifier = Modifier
                .width(28.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxHeight()) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(22.dp)
                        .background(if (isFirst) Color.Transparent else MaterialTheme.colorScheme.outlineVariant)
                )
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (isDone) ext.completed else ext.card)
                        .then(
                            if (isDone) Modifier else Modifier.background(Color.Transparent)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isDone) 0.dp else 12.dp)
                            .clip(CircleShape)
                            .background(sColor.copy(alpha = 0.25f))
                    )
                    Box(
                        modifier = Modifier
                            .size(if (isDone) 0.dp else 6.dp)
                            .clip(CircleShape)
                            .background(sColor)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(if (isLast) Color.Transparent else MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }

        // Card
        SwipeableOccurrenceContainer(
            isCompleted = isDone,
            isSkipped = isSkipped,
            onComplete = onComplete,
            onSkip = onSkip,
            onUndo = onUndo,
            shape = RoundedCornerShape(22.dp),
            testTagPrefix = "swipe_timeline_card_${occurrence.activityId}",
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 5.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .combinedClickable(onClick = onOpen, onLongClick = onOpen)
                    .testTag("timeline_card_${occurrence.activityId}"),
                shape = RoundedCornerShape(22.dp),
                color = if (isDone || isSkipped) ext.cardMuted else ext.card,
                border = when {
                    isLate -> BorderStroke(1.5.dp, ext.overdue.copy(alpha = 0.5f))
                    ext.isDark -> BorderStroke(1.dp, ext.hairline)
                    else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
            ) {
                Row(
                    modifier = Modifier.padding(start = 0.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Accent spine
                    Box(
                        modifier = Modifier
                            .padding(vertical = 14.dp)
                            .width(4.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(if (isDone || isSkipped) accent.copy(alpha = 0.35f) else accent)
                    )
                    Spacer(Modifier.width(12.dp))
                    CategoryIconBadge(
                        iconKey = occurrence.iconKey,
                        colorArgb = occurrence.colorArgb,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp)
                    ) {
                        Text(
                            text = occurrence.activityName,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isDone || isSkipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = sColor.copy(alpha = 0.14f)) {
                                Text(
                                    text = statusLabel(occurrence),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = occurrence.categoryName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (streakInfo != null && streakInfo.isDailyRecurring) {
                        StreakFlame(streakInfo = streakInfo, onClick = onStreakClick)
                        Spacer(Modifier.width(4.dp))
                    }
                    CheckOrb(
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

/** Compact flame counter for daily streaks. */
@Composable
fun StreakFlame(streakInfo: HabitStreakInfo, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ext = LocalCadenceColors.current
    val active = streakInfo.currentStreak > 0
    Row(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .background(if (active) ext.flame.copy(alpha = 0.13f) else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag("streak_pill_${streakInfo.activityId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.LocalFireDepartment,
            contentDescription = "Streak",
            tint = if (active) ext.flame else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = "${streakInfo.currentStreak}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = if (active) ext.flame else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Big round check button. */
@Composable
fun CheckOrb(
    isCompleted: Boolean,
    isSkipped: Boolean,
    activityId: Long,
    onComplete: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 34.dp
) {
    val ext = LocalCadenceColors.current
    val haptic = LocalHapticFeedback.current
    val fill by animateColorAsState(
        when {
            isCompleted -> ext.completed
            isSkipped -> ext.skippedBg
            else -> Color.Transparent
        },
        label = "orbFill"
    )
    val scale by animateFloatAsState(
        if (isCompleted) 1f else 0.92f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "orbScale"
    )
    val label = if (isCompleted || isSkipped) "Undo" else "Complete"
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(role = Role.Checkbox) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (isCompleted || isSkipped) onUndo() else onComplete()
            }
            .semantics { contentDescription = label }
            .testTag(if (isCompleted || isSkipped) "undo_btn_$activityId" else "complete_btn_$activityId"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(size).scale(scale),
            shape = CircleShape,
            color = fill,
            border = if (isCompleted) null else BorderStroke(
                2.dp,
                if (isSkipped) ext.skipped.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
            )
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    isCompleted -> Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(size * 0.58f))
                    isSkipped -> Icon(Icons.Rounded.Replay, null, tint = ext.skipped, modifier = Modifier.size(size * 0.5f))
                }
            }
        }
    }
}

/** Dense row for the compact checklist view. */
@Composable
fun CompactOccurrenceRow(
    occurrence: ScheduledOccurrence,
    use24HourFormat: Boolean,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCadenceColors.current
    val isDone = occurrence.displayStatus == DisplayOccurrenceStatus.COMPLETED
    val isSkipped = occurrence.displayStatus == DisplayOccurrenceStatus.SKIPPED
    val sColor = statusColor(occurrence.displayStatus, ext)
    SwipeableOccurrenceContainer(
        isCompleted = isDone,
        isSkipped = isSkipped,
        onComplete = onComplete,
        onSkip = onSkip,
        onUndo = onUndo,
        shape = RoundedCornerShape(16.dp),
        testTagPrefix = "swipe_compact_${occurrence.activityId}_${occurrence.originalDateEpochDay}",
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ext.card)
                .clickable(onClick = onOpen)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckOrb(
                isCompleted = isDone,
                isSkipped = isSkipped,
                activityId = occurrence.activityId,
                onComplete = onComplete,
                onUndo = onUndo,
                size = 26.dp
            )
            Dot(ColorPalette.colorFromArgb(occurrence.colorArgb), 8.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = occurrence.activityName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (isDone || isSkipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = DateTimeUtil.formatTime(occurrence.effectiveHour, occurrence.effectiveMinute, use24HourFormat),
                style = MaterialTheme.typography.labelMedium,
                color = if (occurrence.displayStatus == DisplayOccurrenceStatus.PENDING) MaterialTheme.colorScheme.onSurfaceVariant else sColor,
                modifier = Modifier.padding(end = 10.dp)
            )
        }
    }
}

/**
 * Details sheet for a single occurrence with every action: complete/undo, skip,
 * snooze, reschedule, edit routine and streak details.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OccurrenceDetailsSheet(
    occurrence: ScheduledOccurrence,
    use24HourFormat: Boolean,
    streakInfo: HabitStreakInfo?,
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onSnooze: (Int) -> Unit,
    onReschedule: () -> Unit,
    onEdit: () -> Unit,
    onStreakClick: () -> Unit
) {
    val ext = LocalCadenceColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDone = occurrence.displayStatus == DisplayOccurrenceStatus.COMPLETED
    val isSkipped = occurrence.displayStatus == DisplayOccurrenceStatus.SKIPPED
    val sColor = statusColor(occurrence.displayStatus, ext)
    val accent = ColorPalette.colorFromArgb(occurrence.colorArgb)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 22.dp, end = 22.dp, bottom = 20.dp)
                .testTag("occurrence_details_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryIconBadge(occurrence.iconKey, occurrence.colorArgb, size = 56.dp, iconSize = 28.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Eyebrow(occurrence.categoryName, color = accent)
                    Text(
                        occurrence.activityName,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoTag(Icons.Rounded.Schedule, DateTimeUtil.formatTime(occurrence.effectiveHour, occurrence.effectiveMinute, use24HourFormat))
                InfoTag(Icons.Rounded.Repeat, occurrence.frequencySummary)
                Surface(shape = CircleShape, color = sColor.copy(alpha = 0.14f)) {
                    Text(
                        statusLabel(occurrence),
                        style = MaterialTheme.typography.labelMedium,
                        color = sColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
            Text(
                text = DateTimeUtil.formatDateTitle(occurrence.effectiveDateEpochDay) +
                    if (occurrence.wasRescheduled) " · moved from ${DateTimeUtil.formatShortDate(occurrence.originalDateEpochDay)}" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (occurrence.activityNotes.isNotBlank()) {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Text(
                        occurrence.activityNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    )
                }
            }

            // Primary action
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { if (isDone || isSkipped) onUndo() else onComplete(); onDismiss() }
                    .testTag("sheet_primary_action"),
                shape = RoundedCornerShape(20.dp),
                color = if (isDone || isSkipped) MaterialTheme.colorScheme.surfaceContainerHigh else ext.completed
            ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isDone || isSkipped) Icons.Rounded.Replay else Icons.Rounded.TaskAlt,
                        null,
                        tint = if (isDone || isSkipped) MaterialTheme.colorScheme.onSurface else Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isDone) "Mark as not done" else if (isSkipped) "Restore to pending" else "Mark complete",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isDone || isSkipped) MaterialTheme.colorScheme.onSurface else Color.White
                    )
                }
            }

            if (!isDone && !isSkipped) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SheetAction(Icons.Rounded.Snooze, "+15 min", Modifier.weight(1f)) { onSnooze(15); onDismiss() }
                    SheetAction(Icons.Rounded.Snooze, "+1 hour", Modifier.weight(1f)) { onSnooze(60); onDismiss() }
                    SheetAction(Icons.Rounded.SkipNext, "Skip", Modifier.weight(1f)) { onSkip(); onDismiss() }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetAction(Icons.Rounded.EventRepeat, "Reschedule", Modifier.weight(1f), tag = "sheet_reschedule") { onReschedule() }
                SheetAction(Icons.Rounded.Edit, "Edit routine", Modifier.weight(1f), tag = "sheet_edit") { onEdit() }
            }
            if (streakInfo != null && streakInfo.isDailyRecurring) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onStreakClick() },
                    shape = RoundedCornerShape(20.dp),
                    color = ext.flame.copy(alpha = 0.12f)
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocalFireDepartment, null, tint = ext.flame, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${streakInfo.currentStreak}-day streak", style = MaterialTheme.typography.titleMedium)
                            Text(
                                streakInfo.nextMilestone?.let { "${streakInfo.daysRemainingToNext} days to ${it.title}" }
                                    ?: "Every milestone unlocked",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("Best ${streakInfo.longestStreak}d", style = MaterialTheme.typography.labelLarge, color = ext.flame)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Tip: swipe a card right to complete, left to skip.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InfoTag(icon: ImageVector, text: String) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(5.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, tint = LocalCadenceColors.current.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
