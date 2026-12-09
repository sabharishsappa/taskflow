package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.NotificationLayoutStyle
import com.example.data.local.UserPreferences
import com.example.model.Formatters
import com.example.ui.SystemUiState
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily

@Composable
fun RadialArcGauge(
    progress: Float,
    primaryValue: String,
    label: String,
    accentStart: Color,
    accentEnd: Color,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    strokeWidth: Dp = 10.dp
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 900),
        label = "gauge_progress"
    )
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            val startAngle = 135f
            val sweepTotal = 270f

            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            val clamped = animatedProgress
            if (clamped > 0.005f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(accentStart, accentEnd, accentStart)
                    ),
                    startAngle = startAngle,
                    sweepAngle = sweepTotal * clamped,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = primaryValue,
                fontFamily = MonoFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DonutBreakdownChart(
    segments: List<BarSegmentSpec>,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
    strokeWidth: Dp = 14.dp
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx)
            )

            var currentAngle = -90f
            val active = segments.filter { it.fraction > 0.004f }
            val gapDeg = if (active.size > 1) 2.5f else 0f
            active.forEach { seg ->
                val sweep = (seg.fraction.coerceIn(0f, 1f) * 360f - gapDeg).coerceAtLeast(1.5f)
                drawArc(
                    color = seg.color,
                    startAngle = currentAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                )
                currentAngle += seg.fraction.coerceIn(0f, 1f) * 360f
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerValue,
                fontFamily = MonoFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ColorfulStatChipCard(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label.uppercase(),
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = MonoFontFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun LiveNotificationPreviewCard(
    uiState: SystemUiState,
    preferences: UserPreferences,
    modifier: Modifier = Modifier
) {
    val accents = LocalRamLensAccents.current
    val compactParts = mutableListOf<String>()
    val expandedLines = mutableListOf<String>()

    if (preferences.notifShowRam) {
        val pct = Formatters.formatPercent(uiState.ram.utilizationPercent)
        compactParts.add("RAM $pct")
        val detail = if (preferences.notifShowRamDetails) {
            " (${Formatters.formatBytes(uiState.ram.usedBytes)} / ${Formatters.formatBytes(uiState.ram.totalBytes)})"
        } else ""
        expandedLines.add("RAM: $pct$detail")
    }
    if (preferences.notifShowBattery) {
        val tempSuffix = if (preferences.notifShowBatteryTemp) {
            " · ${Formatters.formatTemp(uiState.battery.temperatureCelsius)}"
        } else ""
        compactParts.add("Bat ${uiState.battery.percentage}%$tempSuffix")
        expandedLines.add(
            "Battery: ${uiState.battery.percentage}% · ${uiState.battery.statusLabel}$tempSuffix · ${uiState.battery.voltageMv} mV"
        )
    } else if (preferences.notifShowBatteryTemp) {
        val temp = Formatters.formatTemp(uiState.battery.temperatureCelsius)
        compactParts.add(temp)
        expandedLines.add("Battery Temp: $temp")
    }
    if (preferences.notifShowNetwork) {
        val down = Formatters.formatSpeed(uiState.network.downloadBytesPerSec)
        val up = Formatters.formatSpeed(uiState.network.uploadBytesPerSec)
        compactParts.add("↓$down")
        expandedLines.add("Network (${uiState.network.connectionType}): ↓ $down · ↑ $up")
    }
    if (preferences.notifShowCpu) {
        val cpuText = uiState.cpuThermal.cpuUtilizationPercent?.let { Formatters.formatPercent(it) }
            ?: uiState.cpuThermal.thermalStatusLabel
        compactParts.add("CPU $cpuText")
        expandedLines.add(
            "CPU & Thermal: ${uiState.cpuThermal.cpuUtilizationPercent?.let { Formatters.formatPercent(it) } ?: "OS Restricted"} · ${uiState.cpuThermal.thermalStatusLabel}"
        )
    }
    if (preferences.notifShowStorage) {
        val free = Formatters.formatBytes(uiState.storage.availableBytes)
        compactParts.add("Free $free")
        expandedLines.add(
            "Storage: ${Formatters.formatPercent(uiState.storage.utilizationPercent)} used · $free free"
        )
    }
    if (preferences.notifShowScreenTime) {
        val st = if (uiState.todayScreenTime.hasPermission) {
            Formatters.formatDurationCompact(uiState.todayScreenTime.totalScreenTimeMillis)
        } else "Usage Access Needed"
        compactParts.add("Screen $st")
        expandedLines.add("Screen Time Today: $st")
    }

    if (compactParts.isEmpty()) {
        val pct = Formatters.formatPercent(uiState.ram.utilizationPercent)
        compactParts.add("RAM $pct")
        expandedLines.add("RAM: $pct")
    }

    val summaryLine = compactParts.joinToString(" · ")

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, accents.ram.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(accents.ram.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = accents.ram,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "DevicePulse · now",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = preferences.notificationLayoutStyle.label.uppercase(),
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = accents.ram
                )
            }

            if (preferences.notificationLayoutStyle == NotificationLayoutStyle.COMPACT) {
                Text(
                    text = summaryLine,
                    fontFamily = MonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Offline local monitor · ${preferences.refreshIntervalSeconds}s cadence",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "DevicePulse Live Telemetry",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                expandedLines.forEach { line ->
                    Text(
                        text = line,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "STOP MONITOR",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = accents.thermalAlert
                )
            }
        }
    }
}
