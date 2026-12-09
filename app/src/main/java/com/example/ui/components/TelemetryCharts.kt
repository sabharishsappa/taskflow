package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MonoFontFamily

@Composable
fun SparklineTrendChart(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 76.dp,
    minValue: Float? = null,
    maxValue: Float? = null,
    showGrid: Boolean = true,
    emptyMessage: String = "Collecting local samples..."
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    if (values.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val computedMin = minValue ?: (values.minOrNull() ?: 0f)
    val computedMax = (maxValue ?: (values.maxOrNull() ?: 100f)).let { mx ->
        if (mx - computedMin < 0.001f) computedMin + 1f else mx
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val h = size.height
        val padY = 6.dp.toPx()
        val usableH = (h - padY * 2f).coerceAtLeast(1f)

        if (showGrid) {
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = padY + usableH * frac
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }

        val stepX = w / (values.size - 1).coerceAtLeast(1)
        val linePath = Path()
        val fillPath = Path()

        values.forEachIndexed { idx, v ->
            val norm = ((v - computedMin) / (computedMax - computedMin)).coerceIn(0f, 1f)
            val x = idx * stepX
            val y = padY + usableH * (1f - norm)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            if (idx == values.lastIndex) {
                fillPath.lineTo(x, h)
                fillPath.close()
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.0f)),
                startY = 0f,
                endY = h
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val lastNorm = ((values.last() - computedMin) / (computedMax - computedMin)).coerceIn(0f, 1f)
        val lastPoint = Offset(w, padY + usableH * (1f - lastNorm))
        drawCircle(color = lineColor.copy(alpha = 0.25f), radius = 6.dp.toPx(), center = lastPoint)
        drawCircle(color = lineColor, radius = 3.dp.toPx(), center = lastPoint)
    }
}

@Composable
fun DualSeriesTrendChart(
    primaryValues: List<Float>,
    secondaryValues: List<Float>,
    primaryColor: Color,
    secondaryColor: Color,
    primaryLabel: String,
    secondaryLabel: String,
    modifier: Modifier = Modifier,
    height: Dp = 110.dp
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = primaryColor, label = primaryLabel)
            LegendDot(color = secondaryColor, label = secondaryLabel)
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (primaryValues.size < 2 && secondaryValues.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Recording local transfer rates...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }

        val combinedMax = maxOf(
            primaryValues.maxOrNull() ?: 1f,
            secondaryValues.maxOrNull() ?: 1f,
            1024f
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val w = size.width
            val h = size.height
            val padY = 6.dp.toPx()
            val usableH = (h - padY * 2f).coerceAtLeast(1f)

            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = padY + usableH * frac
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }

            fun drawSeries(series: List<Float>, color: Color) {
                if (series.size < 2) return
                val stepX = w / (series.size - 1).coerceAtLeast(1)
                val line = Path()
                val fill = Path()
                series.forEachIndexed { idx, v ->
                    val norm = (v / combinedMax).coerceIn(0f, 1f)
                    val x = idx * stepX
                    val y = padY + usableH * (1f - norm)
                    if (idx == 0) {
                        line.moveTo(x, y)
                        fill.moveTo(x, h)
                        fill.lineTo(x, y)
                    } else {
                        line.lineTo(x, y)
                        fill.lineTo(x, y)
                    }
                    if (idx == series.lastIndex) {
                        fill.lineTo(x, h)
                        fill.close()
                    }
                }
                drawPath(
                    path = fill,
                    brush = Brush.verticalGradient(
                        listOf(color.copy(alpha = 0.22f), Color.Transparent),
                        startY = 0f,
                        endY = h
                    )
                )
                drawPath(
                    path = line,
                    color = color,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            drawSeries(secondaryValues, secondaryColor)
            drawSeries(primaryValues, primaryColor)
        }
    }
}

data class BarSegmentSpec(
    val fraction: Float,
    val color: Color
)

@Composable
fun SegmentedHorizontalBar(
    segments: List<BarSegmentSpec>,
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
    ) {
        val w = size.width
        val h = size.height
        val radius = h / 2f

        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(radius, radius)
        )

        var cursorX = 0f
        val gap = 2.dp.toPx()
        val nonZero = segments.filter { it.fraction > 0.002f }
        nonZero.forEachIndexed { idx, seg ->
            val segWidth = (seg.fraction.coerceIn(0f, 1f) * w)
                .coerceAtMost((w - cursorX).coerceAtLeast(0f))
            if (segWidth > 0.5f) {
                val drawW = if (idx < nonZero.lastIndex) (segWidth - gap).coerceAtLeast(2f) else segWidth
                drawRect(
                    color = seg.color,
                    topLeft = Offset(cursorX, 0f),
                    size = Size(drawW, h)
                )
                cursorX += segWidth
            }
        }
    }
}

@Composable
fun LinearUtilizationBar(
    fraction: Float,
    fillColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val animatedFraction by androidx.compose.animation.core.animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 800),
        label = "bar_fraction"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedFraction)
                .fillMaxHeight()
                .clip(RoundedCornerShape(height / 2))
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(fillColor.copy(alpha = 0.75f), fillColor)
                    )
                )
        )
    }
}

@Composable
fun DailyVerticalBarChart(
    labels: List<String>,
    values: List<Float>,
    barColor: Color,
    valueFormatter: (Float) -> String,
    modifier: Modifier = Modifier,
    barHeight: Dp = 110.dp
) {
    val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        labels.forEachIndexed { idx, label ->
            val v = values.getOrElse(idx) { 0f }
            val frac = (v / maxVal).coerceIn(0.04f, 1f)
            val isLatest = idx == labels.lastIndex
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (v > 0f) valueFormatter(v) else "—",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .fillMaxHeight(frac)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(
                                if (isLatest) barColor else barColor.copy(alpha = 0.55f)
                            )
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Medium,
                    color = if (isLatest) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun LegendDot(color: Color, label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
