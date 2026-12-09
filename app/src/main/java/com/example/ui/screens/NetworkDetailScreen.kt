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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TelemetrySnapshotEntity
import com.example.model.DataProvenance
import com.example.model.Formatters
import com.example.model.NetworkSnapshot
import com.example.system.PermissionHelper
import com.example.ui.components.DetailTopBar
import com.example.ui.components.DualSeriesTrendChart
import com.example.ui.components.MetricKeyValueRow
import com.example.ui.components.PermissionPromptCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily

@Composable
fun NetworkDetailScreen(
    network: NetworkSnapshot,
    history: List<TelemetrySnapshotEntity>,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    embedded: Boolean = false
) {
    val context = LocalContext.current
    val accents = LocalRamLensAccents.current
    val chronological = history.reversed()
    val rxSeries = chronological.takeLast(40).map { it.downloadBytesPerSec.toFloat() }
    val txSeries = chronological.takeLast(40).map { it.uploadBytesPerSec.toFloat() }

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
                // Live Transfer Speed Hero
                item {
                    TelemetryCard {
                        SectionHeader("Live Interface Throughput", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "DOWNLOAD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "↓ ${Formatters.formatSpeed(network.downloadBytesPerSec)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accents.networkDown
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "UPLOAD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "↑ ${Formatters.formatSpeed(network.uploadBytesPerSec)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accents.networkUp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        DualSeriesTrendChart(
                            primaryValues = rxSeries,
                            secondaryValues = txSeries,
                            primaryColor = accents.networkDown,
                            secondaryColor = accents.networkUp,
                            primaryLabel = "Download (RX)",
                            secondaryLabel = "Upload (TX)",
                            height = 110.dp
                        )
                    }
                }

                // Connection & Cumulative Traffic
                item {
                    TelemetryCard {
                        SectionHeader("Connection & Counters Since Boot", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(4.dp))
                        MetricKeyValueRow("Active Transport", network.connectionType)
                        MetricKeyValueRow("Metered Network", if (network.isMetered) "Yes" else "No")
                        MetricKeyValueRow(
                            "Total Received (All)",
                            Formatters.formatBytes(network.totalRxBytesSinceBoot, 2)
                        )
                        MetricKeyValueRow(
                            "Total Transmitted (All)",
                            Formatters.formatBytes(network.totalTxBytesSinceBoot, 2)
                        )
                        MetricKeyValueRow(
                            "Mobile Data (RX + TX)",
                            Formatters.formatBytes(
                                network.mobileRxBytesSinceBoot + network.mobileTxBytesSinceBoot,
                                2
                            )
                        )
                        network.wifiLinkSpeedMbps?.let {
                            MetricKeyValueRow("Wi-Fi Link Speed", "$it Mbps")
                        }
                        network.wifiFrequencyMhz?.let {
                            MetricKeyValueRow("Wi-Fi Band", "${it} MHz")
                        }
                        network.wifiRssiDbm?.let {
                            MetricKeyValueRow("Wi-Fi Signal (RSSI)", "$it dBm")
                        }
                        network.osLinkDownstreamKbps?.let {
                            MetricKeyValueRow("OS Cap Estimate (Down)", "${it / 1000} Mbps")
                        }
                    }
                }

                // Per-App Data Usage (7-Day NetworkStatsManager)
                item {
                    if (!network.hasUsagePermission) {
                        PermissionPromptCard(
                            title = "Unlock Per-App Data Usage",
                            description = "Grant Android Usage Access to inspect 7-day Wi-Fi and cellular totals per app via NetworkStatsManager — processed 100% locally.",
                            buttonLabel = "Open Usage Access Settings",
                            onActionClick = { PermissionHelper.openUsageAccessSettings(context) },
                            testTag = "network_usage_perm_button"
                        )
                    } else {
                        TelemetryCard {
                            SectionHeader("Top App Data Usage (Last 7 Days)", DataProvenance.OS_STATS)
                            Spacer(modifier = Modifier.height(6.dp))
                            if (network.perAppUsage.isEmpty()) {
                                Text(
                                    text = "No per-app network buckets reported by NetworkStatsManager for this 7-day window.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                network.perAppUsage.take(12).forEachIndexed { idx, app ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = app.appName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Wi-Fi ${Formatters.formatBytes(app.wifiBytes)} · Mobile ${Formatters.formatBytes(app.mobileBytes)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = Formatters.formatBytes(app.totalBytes),
                                            fontFamily = MonoFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = accents.networkDown
                                        )
                                    }
                                    if (idx < minOf(11, network.perAppUsage.lastIndex)) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                    }
                                }
                            }
                        }
                    }
                }

                // Offline Speed Test Policy Card
                item {
                    TransparencyNoticeCard(
                        title = "External Speed Test Disabled (Strict Offline Mode)",
                        body = "Live download/upload speeds above are measured locally from Android kernel TrafficStats counters without transmitting any packets. Active internet speed tests require connecting to external servers, so they are disabled and DevicePulse declares zero INTERNET permission.",
                        icon = Icons.Outlined.CloudOff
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
                    title = "Network Monitor",
                    subtitle = "${network.connectionType} · Local Traffic Counters",
                    onBack = onBack,
                    onRefresh = onRefresh
                )
            },
            content = content
        )
    }
}
