package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TelemetrySnapshotEntity
import com.example.model.DataProvenance
import com.example.model.Formatters
import com.example.model.HealthInsights
import com.example.model.TipTarget
import com.example.ui.components.DeviceHealthHeroCard
import com.example.ui.components.SmartTipsCard
import com.example.ui.components.rememberUpdatedAgoText
import com.example.ui.SystemUiState
import com.example.ui.components.BarSegmentSpec
import com.example.ui.components.ColorfulStatChipCard
import com.example.ui.components.LinearUtilizationBar
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.RadialArcGauge
import com.example.ui.components.SegmentedHorizontalBar
import com.example.ui.components.SparklineTrendChart
import com.example.ui.components.TelemetryCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily

@Composable
fun DashboardScreen(
    uiState: SystemUiState,
    history: List<TelemetrySnapshotEntity>,
    onOpenRam: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenScreenTime: () -> Unit,
    onOpenCpuThermal: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenNotificationStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalRamLensAccents.current
    val chronological = remember(history) { history.reversed() }
    val ramTrend = remember(chronological) { chronological.takeLast(28).map { it.ramPercent } }
    val batteryTrend = remember(chronological) { chronological.takeLast(28).map { it.batteryPercent.toFloat() } }
    val networkTrend = remember(chronological) {
        chronological.takeLast(28).map { (it.downloadBytesPerSec + it.uploadBytesPerSec).toFloat() }
    }
    val avgRam = remember(ramTrend, uiState.ram.utilizationPercent) {
        if (ramTrend.isNotEmpty()) ramTrend.average().toFloat() else uiState.ram.utilizationPercent
    }
    val peakRam = remember(ramTrend, uiState.ram.utilizationPercent) {
        ramTrend.maxOrNull() ?: uiState.ram.utilizationPercent
    }

    val hasUsageAccess = uiState.permissionMatrix
        .firstOrNull { it.permissionKey == "PACKAGE_USAGE_STATS" }
        ?.isGranted ?: true
    val health = remember(uiState.ram, uiState.storage, uiState.battery, uiState.cpuThermal, hasUsageAccess) {
        HealthInsights.summarize(
            ram = uiState.ram,
            storage = uiState.storage,
            battery = uiState.battery,
            cpu = uiState.cpuThermal,
            hasUsageAccess = hasUsageAccess
        )
    }
    val updatedText = rememberUpdatedAgoText(uiState.lastUpdatedMillis)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Device health hero: one friendly score, greeting and live status
            item(key = "hero_health") {
                DeviceHealthHeroCard(
                    summary = health,
                    deviceName = listOf(uiState.deviceInfo.manufacturer, uiState.deviceInfo.model)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .replaceFirstChar { it.uppercase() }
                        .ifBlank { "Your device" },
                    updatedText = updatedText
                )
            }

            // Plain-language suggestions that link to the right screen
            item(key = "smart_tips") {
                SmartTipsCard(
                    tips = health.tips,
                    onTipClick = { tip ->
                        when (tip.target) {
                            TipTarget.RAM -> onOpenRam()
                            TipTarget.STORAGE -> onOpenStorage()
                            TipTarget.BATTERY -> onOpenBattery()
                            TipTarget.CPU_THERMAL -> onOpenCpuThermal()
                            TipTarget.SCREEN_TIME -> onOpenScreenTime()
                            TipTarget.NONE -> Unit
                        }
                    }
                )
            }

            item(key = "section_live") {
                Text(
                    text = "LIVE VITALS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }

            // Hero Colorful RAM Lens Card with Radial Arc Gauge + Segmented Bar
            item(key = "hero_ram") {
                val ram = uiState.ram
                val ramSegments = ram.appProcessSegments.map { seg ->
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

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onOpenRam)
                        .testTag("card_ram_overview"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, accents.ram.copy(alpha = 0.42f))
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        accents.ram.copy(alpha = 0.12f),
                                        accents.storage.copy(alpha = 0.06f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Memory,
                                    contentDescription = null,
                                    tint = accents.ram,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "RAM & Memory Pulse",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ProvenanceBadge(DataProvenance.MEASURED)
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            RadialArcGauge(
                                progress = (ram.utilizationPercent / 100f).coerceIn(0f, 1f),
                                primaryValue = Formatters.formatPercent(ram.utilizationPercent),
                                label = "RAM USED",
                                accentStart = accents.ram,
                                accentEnd = accents.storage,
                                size = 104.dp,
                                strokeWidth = 10.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${Formatters.formatBytes(ram.usedBytes)} / ${Formatters.formatBytes(ram.totalBytes)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accents.ram
                                )
                                Text(
                                    text = "${Formatters.formatBytes(ram.availableBytes)} free headroom",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accents.battery,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Avg ${Formatters.formatPercent(avgRam)}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Peak ${Formatters.formatPercent(peakRam)}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.sp,
                                        color = accents.thermalWarn
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        SegmentedHorizontalBar(segments = ramSegments, height = 12.dp)
                        Spacer(modifier = Modifier.height(10.dp))
                        SparklineTrendChart(
                            values = ramTrend,
                            lineColor = accents.ram,
                            height = 50.dp,
                            minValue = 0f,
                            maxValue = 100f,
                            showGrid = false,
                            emptyMessage = "Building live RAM trend..."
                        )
                    }
                }
            }

            // Quick Colorful Action Strip (Reports, Notification Studio, Widgets)
            item(key = "quick_extensions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickFeaturePill(
                        label = "Reports",
                        subtitle = "Daily / 7d",
                        icon = Icons.Outlined.Assessment,
                        accent = accents.storage,
                        onClick = onOpenReports,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_reports_pill")
                    )
                    QuickFeaturePill(
                        label = "Notify",
                        subtitle = "Shade Stats",
                        icon = Icons.Outlined.NotificationsActive,
                        accent = accents.battery,
                        onClick = onOpenNotificationStudio,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_notify_pill")
                    )
                    QuickFeaturePill(
                        label = "Widgets",
                        subtitle = "Home 2×2 / 4×2",
                        icon = Icons.Outlined.Widgets,
                        accent = accents.thermalWarn,
                        onClick = onOpenWidgets,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_widgets_pill")
                    )
                }
            }

            // Row 1: Battery + Storage
            item(key = "row_battery_storage") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val bat = uiState.battery
                    val batColor = when {
                        bat.percentage <= 15 -> accents.thermalAlert
                        bat.percentage <= 30 -> accents.thermalWarn
                        else -> accents.battery
                    }
                    DashboardMetricTile(
                        title = "Battery",
                        primaryValue = "${bat.percentage}%",
                        subtitle = "${bat.statusLabel} · ${Formatters.formatTemp(bat.temperatureCelsius)}",
                        icon = if (bat.isCharging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryStd,
                        accentColor = batColor,
                        progressFraction = bat.percentage / 100f,
                        sparklineValues = batteryTrend,
                        sparkMin = 0f,
                        sparkMax = 100f,
                        onClick = onOpenBattery,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_battery_overview")
                    )

                    val sto = uiState.storage
                    DashboardMetricTile(
                        title = "Storage",
                        primaryValue = Formatters.formatPercent(sto.utilizationPercent),
                        subtitle = "${Formatters.formatBytes(sto.availableBytes)} free",
                        icon = Icons.Outlined.Storage,
                        accentColor = accents.storage,
                        progressFraction = sto.utilizationPercent / 100f,
                        detailFooter = "${Formatters.formatBytes(sto.usedBytes)} / ${Formatters.formatBytes(sto.totalBytes)}",
                        onClick = onOpenStorage,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_storage_overview")
                    )
                }
            }

            // Row 2: Live Network + Screen Time
            item(key = "row_network_screentime") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val net = uiState.network
                    TelemetryCard(
                        onClick = onOpenNetwork,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_network_overview")
                    ) {
                        TileHeader(
                            title = "Network",
                            icon = Icons.Outlined.Speed,
                            accentColor = accents.networkDown
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "↓ ${Formatters.formatSpeed(net.downloadBytesPerSec)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = accents.networkDown,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "↑ ${Formatters.formatSpeed(net.uploadBytesPerSec)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = accents.networkUp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SparklineTrendChart(
                            values = networkTrend,
                            lineColor = accents.networkDown,
                            height = 34.dp,
                            showGrid = false,
                            emptyMessage = net.connectionType
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = net.connectionType,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val usage = uiState.todayScreenTime
                    TelemetryCard(
                        onClick = onOpenScreenTime,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_screentime_overview")
                    ) {
                        TileHeader(
                            title = "Screen Time",
                            icon = Icons.Outlined.Schedule,
                            accentColor = accents.segmentPalette[5]
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (usage.hasPermission) {
                            Text(
                                text = Formatters.formatDurationCompact(usage.totalScreenTimeMillis),
                                fontFamily = MonoFontFamily,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Today · ${usage.totalLaunches} launches",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            val topApp = usage.topApps.firstOrNull()
                            Text(
                                text = if (topApp != null) "Top: ${topApp.appName}" else "No foreground usage yet",
                                style = MaterialTheme.typography.labelMedium,
                                color = accents.segmentPalette[5],
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = "Access Needed",
                                style = MaterialTheme.typography.titleMedium,
                                color = accents.thermalWarn
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tap to authorize Android Usage Access for local screen time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3
                            )
                        }
                    }
                }
            }

            // CPU & Thermal Wide Analytical Card
            item(key = "card_cpu_thermal") {
                val cpu = uiState.cpuThermal
                val thermalColor = when {
                    cpu.thermalStatusCode >= 3 -> accents.thermalAlert
                    cpu.thermalStatusCode >= 1 -> accents.thermalWarn
                    else -> accents.thermalGood
                }
                TelemetryCard(
                    onClick = onOpenCpuThermal,
                    modifier = Modifier.testTag("card_cpu_overview")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeveloperBoard,
                                contentDescription = null,
                                tint = accents.thermalWarn,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "CPU & Thermal Status",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${cpu.socName} · ${cpu.coreCount} cores",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ColorfulStatChipCard(
                            label = "CPU Load",
                            value = cpu.cpuUtilizationPercent?.let { Formatters.formatPercent(it) } ?: "Restricted",
                            accentColor = accents.ram,
                            modifier = Modifier.weight(1f)
                        )
                        ColorfulStatChipCard(
                            label = "Thermal",
                            value = cpu.thermalStatusLabel,
                            accentColor = thermalColor,
                            modifier = Modifier.weight(1f)
                        )
                        ColorfulStatChipCard(
                            label = "Temp",
                            value = Formatters.formatTemp(uiState.battery.temperatureCelsius),
                            accentColor = accents.thermalWarn,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun QuickFeaturePill(
    label: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TileHeader(
    title: String,
    icon: ImageVector,
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun DashboardMetricTile(
    title: String,
    primaryValue: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    progressFraction: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sparklineValues: List<Float> = emptyList(),
    sparkMin: Float? = null,
    sparkMax: Float? = null,
    detailFooter: String? = null
) {
    TelemetryCard(
        onClick = onClick,
        modifier = modifier
    ) {
        TileHeader(title = title, icon = icon, accentColor = accentColor)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = primaryValue,
            fontFamily = MonoFontFamily,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(10.dp))
        LinearUtilizationBar(fraction = progressFraction, fillColor = accentColor, height = 7.dp)
        if (sparklineValues.size >= 2) {
            Spacer(modifier = Modifier.height(8.dp))
            SparklineTrendChart(
                values = sparklineValues,
                lineColor = accentColor,
                height = 28.dp,
                minValue = sparkMin,
                maxValue = sparkMax,
                showGrid = false
            )
        } else if (!detailFooter.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = detailFooter,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
