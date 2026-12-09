package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TelemetrySnapshotEntity
import com.example.model.BatterySnapshot
import com.example.model.DataProvenance
import com.example.model.Formatters
import com.example.model.ScreenTimeSnapshot
import com.example.ui.components.DetailTopBar
import com.example.ui.components.LinearUtilizationBar
import com.example.ui.components.MetricKeyValueRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SparklineTrendChart
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun BatteryDetailScreen(
    battery: BatterySnapshot,
    history: List<TelemetrySnapshotEntity>,
    todayUsage: ScreenTimeSnapshot,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    embedded: Boolean = false
) {
    val accents = LocalRamLensAccents.current
    val chronological = history.reversed()
    val pctSeries = chronological.map { it.batteryPercent.toFloat() }
    val tempSeries = chronological.map { it.batteryTempCelsius }

    val batAccent = when {
        battery.percentage <= 15 -> accents.thermalAlert
        battery.percentage <= 30 -> accents.thermalWarn
        else -> accents.battery
    }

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
                // Battery Hero Card
                item {
                    TelemetryCard {
                        SectionHeader("Charge & Power Telemetry", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = "${battery.percentage}%",
                                fontFamily = MonoFontFamily,
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Bold,
                                color = batAccent
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = battery.statusLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = batAccent
                                )
                                Text(
                                    text = battery.chargingSource,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearUtilizationBar(
                            fraction = battery.percentage / 100f,
                            fillColor = batAccent,
                            height = 12.dp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            BatteryStatTile("Temp", Formatters.formatTemp(battery.temperatureCelsius))
                            BatteryStatTile("Voltage", "${battery.voltageMv} mV")
                            BatteryStatTile(
                                "Power",
                                battery.powerWatts?.let { String.format(Locale.US, "%.2f W", it) } ?: "N/A"
                            )
                        }
                    }
                }

                // Electrical & Rate Details
                item {
                    TelemetryCard {
                        SectionHeader("Electrical Measurements", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(4.dp))
                        MetricKeyValueRow("Instantaneous Current", Formatters.formatSignedMa(battery.currentMa))
                        MetricKeyValueRow("Average Current", Formatters.formatSignedMa(battery.averageCurrentMa))
                        MetricKeyValueRow(
                            "Calculated Power (V × I)",
                            battery.powerWatts?.let { String.format(Locale.US, "%.2f W", it) } ?: "Unavailable"
                        )
                        MetricKeyValueRow(
                            "Charge Counter",
                            battery.chargeCounterMah?.let { String.format(Locale.US, "%.0f mAh", it) } ?: "Not Exposed"
                        )
                        MetricKeyValueRow(
                            "Est. Rate (Local History)",
                            battery.estimatedRatePercentPerHour?.let {
                                val sign = if (it >= 0f) "+" else ""
                                String.format(Locale.US, "%s%.1f%%/hr", sign, it)
                            } ?: "Needs ≥3m history"
                        )
                        MetricKeyValueRow("Chemistry", battery.technology)
                        MetricKeyValueRow("OS Health Flag", battery.osHealthLabel)
                        MetricKeyValueRow(
                            "Firmware Cycle Count",
                            battery.cycleCount?.toString() ?: "Not Exposed"
                        )
                    }
                }

                // Battery Level History Chart
                item {
                    TelemetryCard {
                        SectionHeader("Battery Percentage Trend", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(10.dp))
                        SparklineTrendChart(
                            values = pctSeries,
                            lineColor = batAccent,
                            height = 96.dp,
                            minValue = 0f,
                            maxValue = 100f,
                            emptyMessage = "Collecting local charge curve..."
                        )
                    }
                }

                // Battery Temperature History Chart
                item {
                    TelemetryCard {
                        SectionHeader("Battery Temperature Trend (°C)", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(10.dp))
                        SparklineTrendChart(
                            values = tempSeries,
                            lineColor = accents.thermalWarn,
                            height = 96.dp,
                            minValue = 15f,
                            maxValue = 50f,
                            emptyMessage = "Collecting local thermistor samples..."
                        )
                    }
                }

                // App-wise Active Screen Attribution (Honest OS limitation)
                item {
                    TelemetryCard {
                        SectionHeader("Foreground Activity Correlation", DataProvenance.OS_STATS)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Android restricts direct per-app mAh battery counters to system apps. Below are today's most active foreground apps from UsageStatsManager as an activity reference.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (!todayUsage.hasPermission) {
                            Text(
                                text = "Grant Usage Access in Screen Time or Control to view active foreground apps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = accents.thermalWarn
                            )
                        } else if (todayUsage.topApps.isEmpty()) {
                            Text(
                                text = "No foreground app sessions recorded yet today.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            todayUsage.topApps.take(6).forEachIndexed { idx, app ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = Formatters.formatDurationCompact(app.foregroundTimeMillis),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accents.ram
                                    )
                                }
                                if (idx < minOf(5, todayUsage.topApps.lastIndex)) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                }
                            }
                        }
                    }
                }

                item {
                    TransparencyNoticeCard(
                        title = "Battery Health Accuracy Disclosure",
                        body = battery.healthTransparencyNote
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
                    title = "Battery Analytics",
                    subtitle = "${battery.statusLabel} · ${battery.chargingSource}",
                    onBack = onBack,
                    onRefresh = onRefresh
                )
            },
            content = content
        )
    }
}

@Composable
private fun BatteryStatTile(label: String, value: String) {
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
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
