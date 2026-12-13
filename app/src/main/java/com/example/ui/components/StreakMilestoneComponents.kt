package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ColorPalette
import com.example.domain.HabitStreakInfo
import com.example.domain.MilestoneCelebrationEvent
import com.example.domain.StreakMilestone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val FlameAmber = Color(0xFFF59E0B)
private val FlameOrange = Color(0xFFEA580C)
private val GoldTrophy = Color(0xFFFBBF24)

/**
 * Compact inline streak counter pill displayed on daily recurring habit rows in the Timeline.
 */
@Composable
fun HabitStreakPill(
    streakInfo: HabitStreakInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = streakInfo.currentStreak > 0
    val hot = streakInfo.currentStreak >= 3
    val tint = when {
        hot -> FlameOrange
        active -> FlameAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    }
    val bgColor = when {
        hot -> FlameOrange.copy(alpha = 0.14f)
        active -> FlameAmber.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .clickable(onClick = onClick)
            .testTag("streak_pill_${streakInfo.activityId}"),
        shape = RoundedCornerShape(99.dp),
        color = bgColor,
        border = if (hot) BorderStroke(1.dp, FlameOrange.copy(alpha = 0.35f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = "${streakInfo.currentStreak} day streak",
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "${streakInfo.currentStreak}d",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = tint,
                maxLines = 1
            )
        }
    }
}

/**
 * Celebratory modal with animated Canvas confetti burst & spring trophy badge when a daily
 * recurring habit hits a streak milestone (3, 7, 14, 21, 30, 60, 100, or 365 days).
 */
@Composable
fun MilestoneCelebrationDialog(
    event: MilestoneCelebrationEvent,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val accent = ColorPalette.colorFromArgb(event.colorArgb)
    val badgeScale = remember { Animatable(0.45f) }
    val confettiProgress = remember { Animatable(0f) }

    LaunchedEffect(event) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }
    LaunchedEffect(event) {
        confettiProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2200, easing = LinearEasing)
        )
    }

    val particles = remember(event.activityId, event.streakDays) {
        val colors = listOf(
            GoldTrophy,
            FlameOrange,
            accent,
            Color(0xFF00E8FC),
            Color(0xFF10B981),
            Color(0xFFEC4899)
        )
        List(38) { idx ->
            val angle = (idx * 137.508f) * (PI / 180.0)
            val speed = 0.28f + ((idx * 19) % 10) * 0.065f
            ConfettiParticle(
                angleRad = angle.toFloat(),
                speed = speed,
                sizeDp = 5f + (idx % 4) * 2.2f,
                spinSpeed = if (idx % 2 == 0) 260f else -240f,
                color = colors[idx % colors.size],
                isCircle = idx % 3 == 0
            )
        }
    }

    val nextMilestone = remember(event.streakDays) {
        StreakMilestone.nextAfter(event.streakDays)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("milestone_celebration_dialog"),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                border = BorderStroke(1.5.dp, FlameAmber.copy(alpha = 0.45f))
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Animated confetti burst layer behind the medallion
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                    ) {
                        val t = confettiProgress.value
                        val originX = size.width * 0.5f
                        val originY = size.height * 0.42f
                        val maxRadius = minOf(size.width, size.height) * 0.62f
                        val alpha = (1f - ((t - 0.68f).coerceAtLeast(0f) / 0.32f)).coerceIn(0f, 1f)

                        particles.forEach { p ->
                            val ease = FastOutSlowInEasing.transform(t.coerceAtMost(0.85f) / 0.85f)
                            val dist = maxRadius * p.speed * ease * 1.45f
                            val gravityDrop = t * t * size.height * 0.28f
                            val px = originX + cos(p.angleRad) * dist
                            val py = originY + sin(p.angleRad) * dist + gravityDrop
                            val pxSize = p.sizeDp.dp.toPx()

                            if (p.isCircle) {
                                drawCircle(
                                    color = p.color.copy(alpha = alpha),
                                    radius = pxSize * 0.5f,
                                    center = Offset(px, py)
                                )
                            } else {
                                rotate(degrees = p.spinSpeed * t, pivot = Offset(px, py)) {
                                    drawRect(
                                        color = p.color.copy(alpha = alpha),
                                        topLeft = Offset(px - pxSize * 0.5f, py - pxSize * 0.3f),
                                        size = Size(pxSize, pxSize * 0.6f)
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top Eyebrow Pill
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = FlameAmber.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = FlameOrange,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (event.isNewPersonalBest) {
                                        "MILESTONE · NEW BEST!"
                                    } else {
                                        "STREAK MILESTONE!"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FlameOrange
                                )
                            }
                        }

                        // Spring-Animated Medallion
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .scale(badgeScale.value),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(104.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                GoldTrophy.copy(alpha = 0.35f),
                                                FlameOrange.copy(alpha = 0.05f)
                                            )
                                        )
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(FlameAmber, FlameOrange)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Text(
                                        text = "${event.streakDays}d",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Text(
                            text = event.milestone.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        // Habit badge chip
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CategoryIconBadge(
                                    iconKey = event.iconKey,
                                    colorArgb = event.colorArgb,
                                    size = 22.dp,
                                    iconSize = 13.dp
                                )
                                Text(
                                    text = "${event.activityName} · ${event.categoryName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Text(
                            text = event.milestone.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        if (nextMilestone != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Next milestone",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${nextMilestone.title} (${nextMilestone.days}d)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .testTag("milestone_celebration_dismiss"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = "Keep the Streak Going!",
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Detail modal opened when tapping any daily habit's streak pill or streak row,
 * displaying current streak, personal best, progress to next milestone, and all 8 milestone badges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitMilestonesDetailDialog(
    streakInfo: HabitStreakInfo,
    onDismiss: () -> Unit
) {
    val accent = ColorPalette.colorFromArgb(streakInfo.colorArgb)
    val animatedProgress by animateFloatAsState(
        targetValue = streakInfo.progressToNextMilestone,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
        label = "milestoneProgress"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 28.dp)
                .testTag("habit_milestones_detail_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CategoryIconBadge(
                            iconKey = streakInfo.iconKey,
                            colorArgb = streakInfo.colorArgb,
                            size = 42.dp,
                            iconSize = 20.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = streakInfo.activityName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${streakInfo.categoryName} · Daily Habit",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                // Current vs Best Streak Stats
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = FlameOrange.copy(alpha = 0.12f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = FlameOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${streakInfo.currentStreak} days",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = FlameOrange
                                )
                            }
                            Text(
                                text = if (streakInfo.completedToday) "Active · Done today" else "Current Streak",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${streakInfo.longestStreak} days",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Best Streak",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Next Milestone Progress
                streakInfo.nextMilestone?.let { next ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Next: ${next.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${streakInfo.currentStreak}/${next.days}d",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                                color = accent,
                                trackColor = accent.copy(alpha = 0.16f),
                                strokeCap = StrokeCap.Round
                            )
                            Text(
                                text = "${streakInfo.daysRemainingToNext} more ${if (streakInfo.daysRemainingToNext == 1) "day" else "days"} to unlock ${next.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "Milestones (${streakInfo.achievedMilestones.size}/${StreakMilestone.entries.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StreakMilestone.entries.forEach { milestone ->
                                val unlocked = streakInfo.longestStreak >= milestone.days
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (unlocked) {
                                        FlameAmber.copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (unlocked) FlameAmber.copy(alpha = 0.5f)
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (unlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = if (unlocked) FlameOrange
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = milestone.shortTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (unlocked) FontWeight.Bold else FontWeight.Normal,
                                            color = if (unlocked) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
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
}

/**
 * Insights showcase card listing all daily recurring habits with their streak counters,
 * next milestone progress bar, and earned milestone count.
 */
@Composable
fun DailyHabitStreaksCard(
    streaks: List<HabitStreakInfo>,
    onHabitStreakClick: (HabitStreakInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    if (streaks.isEmpty()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("insights_daily_streaks_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = FlameOrange,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Daily Habit Streaks",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap any habit to view milestone badges",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val totalBadges = streaks.sumOf { it.achievedMilestones.size }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = FlameAmber.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = FlameOrange,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$totalBadges",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = FlameOrange
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                streaks.forEach { info ->
                    val accent = ColorPalette.colorFromArgb(info.colorArgb)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onHabitStreakClick(info) }
                            .testTag("insights_habit_streak_${info.activityId}"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(
                                    iconKey = info.iconKey,
                                    colorArgb = info.colorArgb,
                                    size = 36.dp,
                                    iconSize = 18.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = info.activityName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("Best ${info.longestStreak}d")
                                            if (info.achievedMilestones.isNotEmpty()) {
                                                append(" · ${info.achievedMilestones.size} ${if (info.achievedMilestones.size == 1) "milestone" else "milestones"}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HabitStreakPill(
                                    streakInfo = info,
                                    onClick = { onHabitStreakClick(info) }
                                )
                            }

                            info.nextMilestone?.let { next ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LinearProgressIndicator(
                                        progress = { info.progressToNextMilestone },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(99.dp)),
                                        color = accent,
                                        trackColor = accent.copy(alpha = 0.15f),
                                        strokeCap = StrokeCap.Round
                                    )
                                    Text(
                                        text = "${info.currentStreak}/${next.days}d · ${next.shortTitle}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

private data class ConfettiParticle(
    val angleRad: Float,
    val speed: Float,
    val sizeDp: Float,
    val spinSpeed: Float,
    val color: Color,
    val isCircle: Boolean
)
