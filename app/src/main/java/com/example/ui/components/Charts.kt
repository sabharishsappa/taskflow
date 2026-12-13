package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.DateTimeUtil
import com.example.domain.DailyTrendPoint
import com.example.domain.HeatmapDayCell
import com.example.ui.theme.LocalCadenceColors

/** Rounded pill bars; the filled part is the completion rate of the bucket. */
@Composable
fun TrendBars(
    points: List<DailyTrendPoint>,
    onBarTap: (DailyTrendPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCadenceColors.current
    if (points.isEmpty()) {
        Text(
            "No history yet for this period.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        points.forEach { p ->
            val rate by animateFloatAsState(if (p.totalScheduled == 0) 0f else p.completionRate, tween(800), label = "bar")
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onBarTap(p) }
                    .testTag("bar_${p.epochDay}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    if (p.totalScheduled == 0) "–" else "${(p.completionRate * 100).toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (rate > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(rate)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.verticalGradient(listOf(ext.heroStart, ext.heroEnd)))
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    p.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** 12-week Monday-first heatmap: columns are weeks, rows are weekdays. */
@Composable
fun HeatmapGrid(
    cells: List<HeatmapDayCell>,
    onDayTap: (HeatmapDayCell) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCadenceColors.current
    val weeks = cells.chunked(7)
    val empty = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier = modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 4.dp
            val labelW = 20.dp
            val cols = weeks.size.coerceAtLeast(1)
            val cell = (maxWidth - labelW - gap * (cols - 1)) / cols
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Column(Modifier.width(labelW - gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                    (0..6).forEach { d ->
                        Box(Modifier.height(cell), contentAlignment = Alignment.CenterStart) {
                            if (d % 2 == 0) {
                                Text(DateTimeUtil.weekdaySingle(d), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                weeks.forEach { week ->
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        week.forEach { cellData ->
                            val color = when {
                                cellData.intensity < 0f -> empty.copy(alpha = 0.55f)
                                cellData.intensity == 0f -> lerp(empty, ext.overdue, 0.35f)
                                else -> lerp(lerp(empty, ext.completed, 0.25f), ext.completed, cellData.intensity)
                            }
                            Box(
                                modifier = Modifier
                                    .size(cell)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(color)
                                    .clickable(enabled = cellData.intensity >= 0f) { onDayTap(cellData) }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Less", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            listOf(0.2f, 0.45f, 0.7f, 1f).forEach { f ->
                Box(
                    Modifier
                        .padding(horizontal = 2.dp)
                        .size(12.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(lerp(lerp(empty, ext.completed, 0.25f), ext.completed, f))
                )
            }
            Spacer(Modifier.width(6.dp))
            Text("More", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(lerp(empty, ext.overdue, 0.35f)))
            Spacer(Modifier.width(6.dp))
            Text("All missed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

data class DonutSlice(val label: String, val value: Int, val color: Color)

/** Ring chart with a tappable legend. */
@Composable
fun DonutWithLegend(
    slices: List<DonutSlice>,
    onSliceTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val total = slices.sumOf { it.value }.coerceAtLeast(1)
    val anim by animateFloatAsState(1f, tween(900), label = "donut")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 22.dp.toPx()
                val inset = stroke / 2
                val arc = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                var start = -90f
                slices.filter { it.value > 0 }.forEach { s ->
                    val sweep = 360f * s.value / total * anim
                    drawArc(
                        color = s.color,
                        startAngle = start + 1.5f,
                        sweepAngle = (sweep - 3f).coerceAtLeast(0.5f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arc,
                        style = Stroke(stroke, cap = StrokeCap.Butt)
                    )
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${slices.sumOf { it.value }}", style = MaterialTheme.typography.headlineMedium)
                Text("records", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            slices.forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSliceTap(s.label) }
                        .padding(vertical = 7.dp, horizontal = 6.dp)
                        .testTag("donut_${s.label.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(s.color))
                    Spacer(Modifier.width(8.dp))
                    Text(s.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${s.value}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "  ${(s.value * 100 / total)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
