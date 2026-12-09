package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DeviceHealthSummary
import com.example.model.HealthTip
import com.example.model.TipSeverity
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import java.util.Calendar

fun greetingForNow(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }
}

@Composable
fun scoreColor(score: Int): Color {
    val accents = LocalRamLensAccents.current
    return when {
        score >= 85 -> accents.thermalGood
        score >= 70 -> accents.ram
        score >= 50 -> accents.thermalWarn
        else -> accents.thermalAlert
    }
}

/** Small pulsing dot used to show that values are live. */
@Composable
fun LivePulseDot(color: Color, modifier: Modifier = Modifier, size: Int = 8) {
    val transition = rememberInfiniteTransition(label = "live_dot")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "live_dot_alpha"
    )
    Box(modifier = modifier.size((size * 2).dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size((size * 2).dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.22f * pulse))
        )
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.55f + 0.45f * pulse))
        )
    }
}

/** "Updated 3s ago" text that ticks on its own. */
@Composable
fun rememberUpdatedAgoText(lastUpdatedMillis: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    if (lastUpdatedMillis <= 0L) return "Reading sensors…"
    val sec = ((now - lastUpdatedMillis) / 1000L).coerceAtLeast(0L)
    return when {
        sec < 3 -> "Live · just now"
        sec < 60 -> "Live · updated ${sec}s ago"
        else -> "Updated ${sec / 60}m ago"
    }
}

@Composable
fun DeviceHealthHeroCard(
    summary: DeviceHealthSummary,
    deviceName: String,
    updatedText: String,
    modifier: Modifier = Modifier
) {
    val accents = LocalRamLensAccents.current
    val color = scoreColor(summary.score)
    val shape = RoundedCornerShape(26.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_device_health"),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(accents.brandStart.copy(alpha = 0.7f), accents.brandEnd.copy(alpha = 0.5f), Color.Transparent))
        )
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            accents.brandStart.copy(alpha = if (accents.isDark) 0.22f else 0.14f),
                            accents.brandEnd.copy(alpha = if (accents.isDark) 0.16f else 0.10f),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(900f, 900f)
                    )
                )
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LivePulseDot(color = accents.thermalGood, size = 6)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = updatedText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${greetingForNow()} 👋",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = deviceName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                HealthScoreRing(score = summary.score, color = color)
                Spacer(Modifier.width(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(color.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = summary.label.uppercase(),
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = color
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = summary.headline,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Health score from memory, storage, battery and temperature.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SubScorePill("Memory", summary.memoryScore, Modifier.weight(1f))
                SubScorePill("Storage", summary.storageScore, Modifier.weight(1f))
                SubScorePill("Battery", summary.batteryScore, Modifier.weight(1f))
                SubScorePill("Temp", summary.thermalScore, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HealthScoreRing(score: Int, color: Color) {
    val accents = LocalRamLensAccents.current
    val animated by animateFloatAsState(
        targetValue = score / 100f,
        animationSpec = tween(1200),
        label = "health_ring"
    )
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Box(modifier = Modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(112.dp)) {
            val stroke = 11.dp.toPx()
            val inset = stroke / 2f
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(track, -90f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
            if (animated > 0.004f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(accents.brandStart, color, accents.brandEnd, accents.brandStart)),
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arc,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = (animated * 100).toInt().toString(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "of 100",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SubScorePill(label: String, score: Int, modifier: Modifier = Modifier) {
    val color = scoreColor(score)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = score.toString(),
            fontFamily = MonoFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Spacer(Modifier.height(4.dp))
        LinearUtilizationBar(fraction = score / 100f, fillColor = color, height = 3.dp)
    }
}

@Composable
fun SmartTipsCard(
    tips: List<HealthTip>,
    onTipClick: (HealthTip) -> Unit,
    modifier: Modifier = Modifier
) {
    TelemetryCard(modifier = modifier.testTag("card_smart_tips")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Lightbulb,
                contentDescription = null,
                tint = LocalRamLensAccents.current.thermalWarn,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Smart suggestions", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(6.dp))
        tips.take(4).forEachIndexed { index, tip ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            }
            TipRow(tip = tip, onClick = { onTipClick(tip) })
        }
    }
}

@Composable
private fun TipRow(tip: HealthTip, onClick: () -> Unit) {
    val (icon, color) = tipVisual(tip.severity)
    val isTappable = tip.target != com.example.model.TipTarget.NONE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (isTappable) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(tip.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                tip.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isTappable) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun tipVisual(severity: TipSeverity): Pair<ImageVector, Color> {
    val accents = LocalRamLensAccents.current
    return when (severity) {
        TipSeverity.CRITICAL -> Icons.Outlined.ErrorOutline to accents.thermalAlert
        TipSeverity.WARNING -> Icons.Outlined.WarningAmber to accents.thermalWarn
        TipSeverity.INFO -> Icons.Outlined.Lightbulb to accents.ram
        TipSeverity.GOOD -> Icons.Outlined.CheckCircle to accents.thermalGood
    }
}
