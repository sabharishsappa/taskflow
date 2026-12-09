package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TelemetrySnapshotEntity
import com.example.model.DataProvenance
import com.example.model.Formatters
import com.example.model.RamSnapshot
import com.example.ui.components.BarSegmentSpec
import com.example.ui.components.DetailTopBar
import com.example.ui.components.MetricKeyValueRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedHorizontalBar
import com.example.ui.components.SparklineTrendChart
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily

@Composable
fun RamDetailScreen(
    ram: RamSnapshot,
    history: List<TelemetrySnapshotEntity>,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    embedded: Boolean = false
) {
    val accents = LocalRamLensAccents.current
    val chronological = history.reversed()
    val ramHistoryPct = chronological.map { it.ramPercent }

    val content: @Composable (PaddingValues) -> Unit = { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero Utilization & Segmented Bar
                item {
                    val segments = ram.appProcessSegments.map { seg ->
                        val color = if (seg.isSystemOrKernel) {
                            accents.systemSegment
                        } else {
                            accents.segmentPalette[seg.colorIndex % accents.segmentPalette.size]
                        }
                        BarSegmentSpec(
                            fraction = if (ram.totalBytes > 0L) seg.bytes.toFloat() / ram.totalBytes.toFloat() else 0f,
                            color = color
                        )
                    }

                    TelemetryCard {
                        SectionHeader("Live Memory Allocation", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = Formatters.formatPercent(ram.utilizationPercent),
                                fontFamily = MonoFontFamily,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = accents.ram
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (ram.lowMemory) "LOW MEMORY PRESSURE" else "NOMINAL PRESSURE",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (ram.lowMemory) accents.thermalAlert else accents.thermalGood
                                )
                                Text(
                                    text = "Threshold: ${Formatters.formatBytes(ram.lowMemoryThresholdBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        SegmentedHorizontalBar(segments = segments, height = 16.dp)
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            RamStatColumn("Total RAM", Formatters.formatBytes(ram.totalBytes))
                            RamStatColumn("Used RAM", Formatters.formatBytes(ram.usedBytes))
                            RamStatColumn("Available", Formatters.formatBytes(ram.availableBytes))
                        }
                    }
                }

                // Memory Utilization History
                item {
                    TelemetryCard {
                        SectionHeader("Utilization History (Local)", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(10.dp))
                        SparklineTrendChart(
                            values = ramHistoryPct,
                            lineColor = accents.ram,
                            height = 110.dp,
                            minValue = 0f,
                            maxValue = 100f,
                            emptyMessage = "Samples are recorded locally every 15 seconds."
                        )
                        if (ramHistoryPct.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Min: ${Formatters.formatPercent(ramHistoryPct.minOrNull() ?: 0f)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${ramHistoryPct.size} local samples",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Peak: ${Formatters.formatPercent(ramHistoryPct.maxOrNull() ?: 0f)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Segmented Consumers List
                item {
                    TelemetryCard {
                        SectionHeader("Memory Consumers (PSS & System)", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(8.dp))
                        ram.appProcessSegments.forEachIndexed { idx, seg ->
                            val dotColor = if (seg.isSystemOrKernel) {
                                accents.systemSegment
                            } else {
                                accents.segmentPalette[seg.colorIndex % accents.segmentPalette.size]
                            }
                            val pct = if (ram.totalBytes > 0L) {
                                (seg.bytes.toFloat() / ram.totalBytes.toFloat()) * 100f
                            } else 0f

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = seg.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!seg.packageName.isNullOrBlank()) {
                                        Text(
                                            text = seg.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = Formatters.formatBytes(seg.bytes),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = String.format("%.1f%%", pct),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (idx < ram.appProcessSegments.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                        }
                    }
                }

                // Kernel /proc/meminfo breakdown
                item {
                    TelemetryCard {
                        val hasProcMem = ram.cachedBytes != null || ram.swapTotalBytes != null
                        SectionHeader(
                            title = "Kernel Memory Breakdown (/proc/meminfo)",
                            provenance = if (hasProcMem) DataProvenance.MEASURED else DataProvenance.RESTRICTED
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        MetricKeyValueRow(
                            label = "Page Cache",
                            value = ram.cachedBytes?.let { Formatters.formatBytes(it) } ?: "Restricted"
                        )
                        MetricKeyValueRow(
                            label = "Kernel Buffers",
                            value = ram.buffersBytes?.let { Formatters.formatBytes(it) } ?: "Restricted"
                        )
                        MetricKeyValueRow(
                            label = "Kernel Slab",
                            value = ram.kernelSlabBytes?.let { Formatters.formatBytes(it) } ?: "Restricted"
                        )
                        MetricKeyValueRow(
                            label = "Swap Used / Total",
                            value = if (ram.swapTotalBytes != null && ram.swapUsedBytes != null) {
                                "${Formatters.formatBytes(ram.swapUsedBytes)} / ${Formatters.formatBytes(ram.swapTotalBytes)}"
                            } else {
                                "Not Active / Restricted"
                            }
                        )
                    }
                }

                // Transparency note
                item {
                    TransparencyNoticeCard(
                        title = "Android Process Memory Isolation",
                        body = ram.processVisibilityNote
                    )
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (embedded) {
        content(PaddingValues(0.dp))
    } else {
        Scaffold(
            topBar = {
                DetailTopBar(
                    title = "RAM & Memory",
                    subtitle = "${Formatters.formatBytes(ram.usedBytes)} of ${Formatters.formatBytes(ram.totalBytes)}",
                    onBack = onBack,
                    onRefresh = onRefresh
                )
            },
            content = content
        )
    }
}

@Composable
private fun RamStatColumn(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
