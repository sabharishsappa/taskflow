package com.taskflow.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.taskflow.app.ui.state.CategoryCount
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun WeeklyBarChart(data: List<Pair<LocalDate, Int>>, modifier: Modifier = Modifier) {
    val max = (data.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val anim = remember { Animatable(0f) }
    LaunchedEffect(data) { anim.snapTo(0f); anim.animateTo(1f, tween(700)) }
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val today = LocalDate.now()
    Column(modifier.semantics { contentDescription = "Tasks completed per day over the last 7 days" }) {
        Row(Modifier.fillMaxWidth()) {
            data.forEach { (_, count) ->
                Text(
                    if (count > 0) count.toString() else "", Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val slot = size.width / data.size
            val barW = (slot * 0.42f).coerceAtMost(28.dp.toPx())
            data.forEachIndexed { i, (day, count) ->
                val x = slot * i + (slot - barW) / 2
                drawRoundRect(track, Offset(x, 0f), Size(barW, size.height), CornerRadius(barW / 2.6f))
                val h = size.height * (count.toFloat() / max) * anim.value
                if (h > 0f) {
                    drawRoundRect(
                        if (day == today) primary else primary.copy(alpha = 0.55f),
                        Offset(x, size.height - h), Size(barW, h), CornerRadius(barW / 2.6f),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            data.forEach { (day, _) ->
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3), Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (day == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (day == today) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun CategoryDistribution(items: List<CategoryCount>, modifier: Modifier = Modifier, onClick: (CategoryCount) -> Unit = {}) {
    val total = items.sumOf { it.count }.coerceAtLeast(1)
    val fallback = MaterialTheme.colorScheme.outline
    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEach { c ->
                Box(Modifier.weight(c.count.toFloat()).height(10.dp).background(c.category?.color?.asColor() ?: fallback))
            }
        }
        Spacer(Modifier.height(14.dp))
        items.take(6).forEach { c ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorDot(c.category?.color?.asColor() ?: fallback, 8.dp)
                Spacer(Modifier.width(10.dp))
                Text(c.category?.name ?: "Uncategorized", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${c.count}", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                Text(
                    "${(c.count * 100f / total).toInt()}%", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(36.dp), textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Suppress("unused")
private fun Color.mute() = copy(alpha = 0.5f)
