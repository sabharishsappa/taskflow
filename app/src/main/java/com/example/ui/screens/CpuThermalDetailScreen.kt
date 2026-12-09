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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CpuThermalSnapshot
import com.example.model.DataProvenance
import com.example.model.Formatters
import com.example.ui.components.DetailTopBar
import com.example.ui.components.LinearUtilizationBar
import com.example.ui.components.MetricKeyValueRow
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun CpuThermalDetailScreen(
    cpu: CpuThermalSnapshot,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    embedded: Boolean = false
) {
    val accents = LocalRamLensAccents.current
    val thermalColor = when {
        cpu.thermalStatusCode >= 3 -> accents.thermalAlert
        cpu.thermalStatusCode >= 1 -> accents.thermalWarn
        else -> accents.thermalGood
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
                // Processor Identity & Load
                item {
                    TelemetryCard {
                        SectionHeader(
                            title = "Processor Architecture",
                            provenance = if (cpu.cpuUtilizationPercent != null) DataProvenance.MEASURED else DataProvenance.OS_STATS
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        MetricKeyValueRow("SoC / Hardware", cpu.socName)
                        MetricKeyValueRow("Architecture", cpu.architecture)
                        MetricKeyValueRow("Supported ABIs", cpu.supportedAbis)
                        MetricKeyValueRow("Logical CPU Cores", cpu.coreCount.toString())
                        MetricKeyValueRow(
                            label = "CPU Utilization",
                            value = cpu.cpuUtilizationPercent?.let { Formatters.formatPercent(it) }
                                ?: "OS Restricted",
                            valueColor = if (cpu.cpuUtilizationPercent != null) accents.ram
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Per-Core Frequency Grid
                item {
                    TelemetryCard {
                        SectionHeader(
                            title = "Per-Core Clock Frequencies",
                            provenance = if (cpu.coresFrequencyRestricted) DataProvenance.RESTRICTED else DataProvenance.MEASURED
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (cpu.coresFrequencyRestricted) {
                            Text(
                                text = "Android SELinux policies on this device block third-party reads of /sys/devices/system/cpu/cpu*/cpufreq/. DevicePulse displays this restriction honestly instead of simulating clock speeds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val rows = cpu.cores.chunked(2)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows.forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { core ->
                                            val frac = if (core.currentFreqKhz != null && core.maxFreqKhz != null && core.maxFreqKhz > 0L) {
                                                (core.currentFreqKhz.toFloat() / core.maxFreqKhz.toFloat()).coerceIn(0f, 1f)
                                            } else 0f
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                                    .padding(10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "CPU ${core.coreIndex}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = Formatters.formatFreqKhz(core.currentFreqKhz),
                                                        fontFamily = MonoFontFamily,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = accents.ram
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                LinearUtilizationBar(
                                                    fraction = frac,
                                                    fillColor = accents.ram,
                                                    height = 5.dp
                                                )
                                                if (core.minFreqKhz != null && core.maxFreqKhz != null) {
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = "${Formatters.formatFreqKhz(core.minFreqKhz)} – ${Formatters.formatFreqKhz(core.maxFreqKhz)}",
                                                        fontFamily = MonoFontFamily,
                                                        fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Thermal Status & Headroom
                item {
                    TelemetryCard {
                        SectionHeader("Android Thermal Framework", DataProvenance.OS_STATS)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = cpu.thermalStatusLabel,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = thermalColor
                                )
                                Text(
                                    text = "PowerManager Thermal API (Code ${cpu.thermalStatusCode})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (cpu.thermalHeadroom != null) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = String.format(Locale.US, "%.0f%%", (cpu.thermalHeadroom * 100f).coerceIn(0f, 150f)),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = thermalColor
                                    )
                                    Text(
                                        text = "10s Thermal Headroom",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearUtilizationBar(
                            fraction = (cpu.thermalStatusCode / 6f).coerceIn(0.08f, 1f),
                            fillColor = thermalColor,
                            height = 8.dp
                        )
                    }
                }

                // Available Temperature Sensors
                item {
                    TelemetryCard {
                        SectionHeader("Temperature Sensors & Thermal Zones")
                        Spacer(modifier = Modifier.height(6.dp))
                        cpu.temperatureReadings.forEachIndexed { idx, reading ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = reading.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    ProvenanceBadge(reading.provenance)
                                }
                                Text(
                                    text = reading.valueText,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (reading.provenance == DataProvenance.RESTRICTED) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        accents.thermalWarn
                                    }
                                )
                            }
                            if (idx < cpu.temperatureReadings.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                            }
                        }
                    }
                }

                item {
                    TransparencyNoticeCard(
                        title = "Kernel Access Transparency",
                        body = cpu.cpuUtilizationNote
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
                    title = "CPU & Thermals",
                    subtitle = "${cpu.socName} · ${cpu.coreCount} Cores",
                    onBack = onBack,
                    onRefresh = onRefresh
                )
            },
            content = content
        )
    }
}
