package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.BootEventEntity
import com.example.model.DataProvenance
import com.example.model.DeviceInfoSnapshot
import com.example.model.Formatters
import com.example.ui.components.MetricKeyValueRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun SystemInfoScreen(
    deviceInfo: DeviceInfoSnapshot,
    bootHistory: List<BootEventEntity>,
    modifier: Modifier = Modifier
) {
    val accents = LocalRamLensAccents.current
    var showAllSensors by remember { mutableStateOf(false) }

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
            // Precision Hardware Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_lens_header_1796802695984),
                        contentDescription = stringResource(R.string.cd_header_art),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xEE0B0E14),
                                        Color(0xB80B0E14),
                                        Color(0x400B0E14)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "DEVICE IDENTITY",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accents.ram,
                            letterSpacing = 1.2.sp
                        )
                        Column {
                            Text(
                                text = "${deviceInfo.manufacturer} ${deviceInfo.model}".trim(),
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${deviceInfo.androidVersion} (API ${deviceInfo.apiLevel}) · Patch ${deviceInfo.securityPatch}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }

            // Hardware & Build Specs
            item {
                TelemetryCard {
                    SectionHeader("Hardware & OS Specifications", DataProvenance.MEASURED)
                    Spacer(modifier = Modifier.height(4.dp))
                    MetricKeyValueRow("Manufacturer", deviceInfo.manufacturer)
                    MetricKeyValueRow("Model / Codename", "${deviceInfo.model} (${deviceInfo.deviceCode})")
                    MetricKeyValueRow("Processor (SoC)", deviceInfo.socInfo)
                    MetricKeyValueRow("Installed RAM", Formatters.formatBytes(deviceInfo.ramCapacityBytes))
                    MetricKeyValueRow("Android Release", "${deviceInfo.androidVersion} (API ${deviceInfo.apiLevel})")
                    MetricKeyValueRow("Security Patch", deviceInfo.securityPatch)
                    MetricKeyValueRow("Build ID", deviceInfo.buildId)
                    MetricKeyValueRow("Kernel", deviceInfo.kernelVersion)
                    MetricKeyValueRow("Battery Chemistry", deviceInfo.batteryTech)
                }
            }

            // Display & Connectivity Diagnostics
            item {
                TelemetryCard {
                    SectionHeader("Display & Wireless Radios", DataProvenance.MEASURED)
                    Spacer(modifier = Modifier.height(4.dp))
                    MetricKeyValueRow("Display Resolution", deviceInfo.displayResolution)
                    MetricKeyValueRow("Pixel Density", "${deviceInfo.displayDensityDpi} dpi")
                    MetricKeyValueRow(
                        "Refresh Rate",
                        String.format(Locale.US, "%.0f Hz", deviceInfo.refreshRateHz)
                    )
                    MetricKeyValueRow(
                        "Screen Brightness",
                        deviceInfo.brightnessPercent?.let { "$it%" } ?: "Unavailable"
                    )
                    MetricKeyValueRow("Wi-Fi Radio", deviceInfo.wifiStateLabel)
                    MetricKeyValueRow("Bluetooth Radio", deviceInfo.bluetoothStateLabel)
                }
            }

            // Uptime & Local Reboot History
            item {
                TelemetryCard {
                    SectionHeader("Device Uptime & Reboot Log", DataProvenance.MEASURED)
                    Spacer(modifier = Modifier.height(4.dp))
                    MetricKeyValueRow("Elapsed Uptime", Formatters.formatDuration(deviceInfo.uptimeMillis))
                    MetricKeyValueRow("Awake Time (No Deep Sleep)", Formatters.formatDuration(deviceInfo.awakeMillis))
                    MetricKeyValueRow("Current Boot Time", Formatters.formatDateTime(deviceInfo.bootTimestampMillis))

                    if (bootHistory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "LOCAL REBOOT HISTORY (${bootHistory.size} RECORDED)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        bootHistory.take(6).forEachIndexed { idx, boot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = Formatters.formatDateTime(boot.bootTimestampMillis),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = boot.androidVersion,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idx < minOf(5, bootHistory.lastIndex)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                            }
                        }
                    }
                }
            }

            // Hardware Sensor Inventory
            item {
                val visibleSensors = if (showAllSensors) deviceInfo.sensors else deviceInfo.sensors.take(8)
                TelemetryCard {
                    SectionHeader(
                        title = "Hardware Sensors (${deviceInfo.sensors.size})",
                        provenance = DataProvenance.MEASURED
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    visibleSensors.forEachIndexed { idx, sensor ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sensor.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${sensor.typeLabel} · ${sensor.vendor}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.2f mA", sensor.powerMa),
                                fontFamily = MonoFontFamily,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < visibleSensors.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        }
                    }
                    if (deviceInfo.sensors.size > 8) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = { showAllSensors = !showAllSensors },
                            modifier = Modifier.testTag("toggle_all_sensors_button")
                        ) {
                            Text(
                                if (showAllSensors) "Show fewer sensors"
                                else "View all ${deviceInfo.sensors.size} sensors"
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
