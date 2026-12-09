package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.NotificationLayoutStyle
import com.example.data.local.UserPreferences
import com.example.system.PermissionHelper
import com.example.ui.SystemUiState
import com.example.ui.components.LiveNotificationPreviewCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents

private data class NotifStatOption(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val enabled: Boolean,
    val accent: Color
)

@Composable
fun NotificationStudioScreen(
    uiState: SystemUiState,
    preferences: UserPreferences,
    onToggleNotification: (Boolean) -> Unit,
    onSelectLayoutStyle: (NotificationLayoutStyle) -> Unit,
    onToggleMetric: (String, Boolean) -> Unit,
    onSelectRefreshInterval: (Int) -> Unit,
    onRefreshPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accents = LocalRamLensAccents.current

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        if (granted) onToggleNotification(true)
    }

    val statOptions = listOf(
        NotifStatOption("ram", "RAM %", "Live memory usage %", Icons.Outlined.Memory, preferences.notifShowRam, accents.ram),
        NotifStatOption("ram_details", "RAM Used / Total", "Exact GB breakdown", Icons.Outlined.Memory, preferences.notifShowRamDetails, accents.ram),
        NotifStatOption("battery", "Battery Level", "Charge % & status", Icons.Outlined.BatteryStd, preferences.notifShowBattery, accents.battery),
        NotifStatOption("battery_temp", "Battery Temp", "Thermistor °C reading", Icons.Outlined.Thermostat, preferences.notifShowBatteryTemp, accents.thermalWarn),
        NotifStatOption("network", "Network Speed", "Live ↓ / ↑ KB/s", Icons.Outlined.Speed, preferences.notifShowNetwork, accents.networkDown),
        NotifStatOption("cpu", "CPU & Thermal", "Thermal state & load", Icons.Outlined.DeveloperBoard, preferences.notifShowCpu, accents.thermalAlert),
        NotifStatOption("storage", "Storage Free", "Internal free GB", Icons.Outlined.Storage, preferences.notifShowStorage, accents.storage),
        NotifStatOption("screen_time", "Screen Time", "Today's usage duration", Icons.Outlined.Schedule, preferences.notifShowScreenTime, accents.segmentPalette[5])
    )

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
            // Live Notification Shade Preview Card
            item {
                TelemetryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = accents.ram,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Live Notification Monitor",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (preferences.persistentNotificationEnabled) {
                                        "Active in your Android status bar"
                                    } else {
                                        "Off — zero background service running"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (preferences.persistentNotificationEnabled) accents.thermalGood
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = preferences.persistentNotificationEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !PermissionHelper.hasNotificationPermission(context)
                                ) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onToggleNotification(enable)
                                }
                            },
                            modifier = Modifier.testTag("notif_studio_master_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "LIVE SHADE PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LiveNotificationPreviewCard(
                        uiState = uiState,
                        preferences = preferences
                    )
                }
            }

            // Simple Visual Statistics Picker
            item {
                TelemetryCard {
                    SectionHeader("Choose Visible Notification Data")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap any statistic tile below to immediately add or remove it from your notification area.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val rows = statOptions.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { opt ->
                                    NotifSelectableTile(
                                        option = opt,
                                        onClick = { onToggleMetric(opt.key, !opt.enabled) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("notif_pick_${opt.key}")
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Layout & Battery-Safe Cadence
            item {
                TelemetryCard {
                    SectionHeader("Layout Style & Update Cadence")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "NOTIFICATION DENSITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NotificationLayoutStyle.entries.forEach { style ->
                            FilterChip(
                                selected = preferences.notificationLayoutStyle == style,
                                onClick = { onSelectLayoutStyle(style) },
                                label = { Text(style.label) },
                                modifier = Modifier.testTag("studio_style_${style.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "REFRESH INTERVAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 5, 10, 30).forEach { sec ->
                            FilterChip(
                                selected = preferences.refreshIntervalSeconds == sec,
                                onClick = { onSelectRefreshInterval(sec) },
                                label = { Text("${sec}s") },
                                modifier = Modifier.testTag("studio_interval_${sec}s")
                            )
                        }
                    }
                }
            }

            item {
                TransparencyNoticeCard(
                    title = "Low-Memory & Battery-Conscious Design",
                    body = "Selecting a 5s–10s refresh interval keeps CPU wake overhead minimal while still delivering live updates. Tap 'Stop Monitor' directly inside the notification shade anytime to terminate the foreground service instantly."
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun NotifSelectableTile(
    option: NotifStatOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (option.enabled) {
        option.accent.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }
    val borderColor = if (option.enabled) {
        option.accent.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }

    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    tint = if (option.enabled) option.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Icon(
                    imageVector = if (option.enabled) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (option.enabled) option.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = option.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = option.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
