package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BootEventEntity
import com.example.data.local.TelemetrySnapshotEntity
import com.example.model.DataProvenance
import com.example.model.Formatters
import com.example.model.ScreenTimeSnapshot
import com.example.ui.SystemUiState
import com.example.ui.components.ColorfulStatChipCard
import com.example.ui.components.DailyVerticalBarChart
import com.example.ui.components.MetricKeyValueRow
import com.example.ui.components.RadialArcGauge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SparklineTrendChart
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents
import java.util.Locale

enum class ReportPeriod(val label: String, val windowHours: Long?) {
    DAILY("Daily (24h)", 24L),
    WEEKLY("Weekly (7d)", 168L),
    ALL("All Recorded", null)
}

@Composable
fun AnalyticsReportsScreen(
    uiState: SystemUiState,
    history: List<TelemetrySnapshotEntity>,
    bootHistory: List<BootEventEntity>,
    weeklyScreenTime: ScreenTimeSnapshot,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accents = LocalRamLensAccents.current
    var selectedPeriod by remember { mutableStateOf(ReportPeriod.WEEKLY) }

    val filteredSamples = remember(history, selectedPeriod) {
        val chrono = history.reversed()
        val windowH = selectedPeriod.windowHours
        if (windowH == null) chrono
        else {
            val cutoff = System.currentTimeMillis() - windowH * 3_600_000L
            chrono.filter { it.timestampMillis >= cutoff }
        }
    }

    val ramSeries = remember(filteredSamples) { filteredSamples.map { it.ramPercent } }
    val tempSeries = remember(filteredSamples) { filteredSamples.map { it.batteryTempCelsius } }
    val batterySeries = remember(filteredSamples) { filteredSamples.map { it.batteryPercent.toFloat() } }
    val netDownSeries = remember(filteredSamples) { filteredSamples.map { it.downloadBytesPerSec.toFloat() } }

    val avgRam = remember(ramSeries) {
        if (ramSeries.isNotEmpty()) ramSeries.average().toFloat() else uiState.ram.utilizationPercent
    }
    val peakRam = remember(ramSeries) {
        ramSeries.maxOrNull() ?: uiState.ram.utilizationPercent
    }
    val minRam = remember(ramSeries) {
        ramSeries.minOrNull() ?: uiState.ram.utilizationPercent
    }
    val avgTemp = remember(tempSeries) {
        if (tempSeries.isNotEmpty()) tempSeries.average().toFloat() else uiState.battery.temperatureCelsius
    }
    val peakTemp = remember(tempSeries) {
        tempSeries.maxOrNull() ?: uiState.battery.temperatureCelsius
    }
    val peakDownBps = remember(filteredSamples) {
        filteredSamples.maxOfOrNull { it.downloadBytesPerSec } ?: uiState.network.downloadBytesPerSec
    }
    val nominalThermalRatio = remember(filteredSamples) {
        if (filteredSamples.isEmpty()) {
            if (uiState.cpuThermal.thermalStatusCode == 0) 1f else 0.75f
        } else {
            filteredSamples.count { it.thermalStatus <= 1 }.toFloat() / filteredSamples.size.toFloat()
        }
    }
    val headroomScore = remember(avgRam, nominalThermalRatio) {
        val ramHeadroom = (100f - avgRam).coerceIn(0f, 100f) / 100f
        ((ramHeadroom * 0.55f) + (nominalThermalRatio * 0.45f)).coerceIn(0.1f, 1f)
    }

    fun buildExportText(): String = buildString {
        appendLine("DevicePulse — Offline System Intelligence Report (${selectedPeriod.label})")
        appendLine("Device: ${uiState.deviceInfo.manufacturer} ${uiState.deviceInfo.model} (${uiState.deviceInfo.androidVersion})")
        appendLine("Recorded Local Samples: ${filteredSamples.size}")
        appendLine()
        appendLine("MEMORY ANALYTICS")
        appendLine("• Current RAM: ${Formatters.formatPercent(uiState.ram.utilizationPercent)} (${Formatters.formatBytes(uiState.ram.usedBytes)} / ${Formatters.formatBytes(uiState.ram.totalBytes)})")
        appendLine("• Average / Peak / Min RAM: ${Formatters.formatPercent(avgRam)} / ${Formatters.formatPercent(peakRam)} / ${Formatters.formatPercent(minRam)}")
        appendLine()
        appendLine("BATTERY & THERMAL ANALYTICS")
        appendLine("• Battery: ${uiState.battery.percentage}% (${uiState.battery.statusLabel})")
        appendLine("• Avg / Peak Battery Temp: ${Formatters.formatTemp(avgTemp)} / ${Formatters.formatTemp(peakTemp)}")
        appendLine("• Thermal Stability (Nominal/Light): ${Formatters.formatPercent(nominalThermalRatio * 100f)}")
        appendLine()
        appendLine("STORAGE & NETWORK")
        appendLine("• Storage Used: ${Formatters.formatPercent(uiState.storage.utilizationPercent)} (${Formatters.formatBytes(uiState.storage.availableBytes)} free)")
        appendLine("• Peak Download Observed: ${Formatters.formatSpeed(peakDownBps)}")
        appendLine("• Boot Sessions Logged: ${bootHistory.size}")
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Period Switcher + Export
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = selectedPeriod == period,
                            onClick = { selectedPeriod = period },
                            label = { Text(period.label) },
                            modifier = Modifier.testTag("report_period_${period.name.lowercase()}")
                        )
                    }
                }
            }

            // Executive Health Gauges Card
            item {
                TelemetryCard {
                    SectionHeader(
                        title = "${selectedPeriod.label} Analytical Summary",
                        provenance = DataProvenance.ESTIMATED
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadialArcGauge(
                            progress = headroomScore,
                            primaryValue = "${(headroomScore * 100).toInt()}",
                            label = "HEADROOM",
                            accentStart = accents.ram,
                            accentEnd = accents.battery,
                            size = 108.dp
                        )
                        RadialArcGauge(
                            progress = (avgRam / 100f).coerceIn(0f, 1f),
                            primaryValue = Formatters.formatPercent(avgRam),
                            label = "AVG RAM",
                            accentStart = accents.storage,
                            accentEnd = accents.ram,
                            size = 108.dp
                        )
                        RadialArcGauge(
                            progress = nominalThermalRatio,
                            primaryValue = Formatters.formatPercent(nominalThermalRatio * 100f),
                            label = "THERMAL OK",
                            accentStart = accents.battery,
                            accentEnd = accents.thermalWarn,
                            size = 108.dp
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ColorfulStatChipCard(
                            label = "Peak RAM",
                            value = Formatters.formatPercent(peakRam),
                            subtitle = "Min ${Formatters.formatPercent(minRam)}",
                            accentColor = accents.ram,
                            modifier = Modifier.weight(1f)
                        )
                        ColorfulStatChipCard(
                            label = "Peak Temp",
                            value = Formatters.formatTemp(peakTemp),
                            subtitle = "Avg ${Formatters.formatTemp(avgTemp)}",
                            accentColor = accents.thermalWarn,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ColorfulStatChipCard(
                            label = "Peak Down",
                            value = Formatters.formatSpeed(peakDownBps),
                            subtitle = "${filteredSamples.size} local samples",
                            accentColor = accents.battery,
                            modifier = Modifier.weight(1f)
                        )
                        ColorfulStatChipCard(
                            label = "Reboots",
                            value = "${bootHistory.size}",
                            subtitle = "Uptime ${Formatters.formatDuration(uiState.deviceInfo.uptimeMillis)}",
                            accentColor = accents.storage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // RAM Trend Analysis
            item {
                TelemetryCard {
                    SectionHeader("Memory Pressure Curve (%)", DataProvenance.MEASURED)
                    Spacer(modifier = Modifier.height(10.dp))
                    SparklineTrendChart(
                        values = ramSeries,
                        lineColor = accents.ram,
                        height = 104.dp,
                        minValue = 0f,
                        maxValue = 100f,
                        emptyMessage = "Keep DevicePulse open or enable monitoring to build local daily/weekly curves."
                    )
                }
            }

            // Battery & Thermal Trend
            item {
                TelemetryCard {
                    SectionHeader("Battery & Thermal Report", DataProvenance.MEASURED)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Battery Level (%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = accents.battery
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SparklineTrendChart(
                        values = batterySeries,
                        lineColor = accents.battery,
                        height = 76.dp,
                        minValue = 0f,
                        maxValue = 100f
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Battery Thermistor (°C)",
                        style = MaterialTheme.typography.labelMedium,
                        color = accents.thermalWarn
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SparklineTrendChart(
                        values = tempSeries,
                        lineColor = accents.thermalWarn,
                        height = 76.dp,
                        minValue = 15f,
                        maxValue = 50f
                    )
                }
            }

            // Weekly Screen Time Bar Chart (when Usage Access is granted)
            if (weeklyScreenTime.hasPermission && weeklyScreenTime.dailyTrend.isNotEmpty()) {
                item {
                    TelemetryCard {
                        SectionHeader("Weekly Screen Time Distribution", DataProvenance.OS_STATS)
                        Spacer(modifier = Modifier.height(10.dp))
                        DailyVerticalBarChart(
                            labels = weeklyScreenTime.dailyTrend.map { it.label },
                            values = weeklyScreenTime.dailyTrend.map { it.totalMillis.toFloat() },
                            barColor = accents.storage,
                            valueFormatter = { ms -> Formatters.formatDurationCompact(ms.toLong()) }
                        )
                    }
                }
            }

            // Network Activity & Storage Snapshot Summary
            item {
                TelemetryCard {
                    SectionHeader("Throughput & Storage Snapshot", DataProvenance.MEASURED)
                    Spacer(modifier = Modifier.height(8.dp))
                    SparklineTrendChart(
                        values = netDownSeries,
                        lineColor = accents.networkDown,
                        height = 76.dp,
                        emptyMessage = "Recording local download activity..."
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MetricKeyValueRow("Storage Used", Formatters.formatBytes(uiState.storage.usedBytes))
                    MetricKeyValueRow("Storage Available", Formatters.formatBytes(uiState.storage.availableBytes))
                    MetricKeyValueRow(
                        "Boot RX + TX Total",
                        Formatters.formatBytes(
                            uiState.network.totalRxBytesSinceBoot + uiState.network.totalTxBytesSinceBoot,
                            2
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "DevicePulse ${selectedPeriod.label} Report")
                                putExtra(Intent.EXTRA_TEXT, buildExportText())
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Export Local Report"))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_local_report_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.IosShare,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Export Local Summary")
                    }
                }
            }

            item {
                TransparencyNoticeCard(
                    title = "Local-Only Analytical Engine",
                    body = "All daily and weekly statistics are aggregated strictly from your device's local Room telemetry log (${history.size} recent records retained up to 7 days) and Android UsageStatsManager. Headroom score combines measured free RAM ratio and nominal thermal intervals."
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
