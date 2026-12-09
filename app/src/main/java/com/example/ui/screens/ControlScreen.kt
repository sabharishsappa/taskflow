package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppThemeMode
import com.example.data.local.NotificationLayoutStyle
import com.example.data.local.UserPreferences
import com.example.model.PermissionMatrixItem
import com.example.system.PermissionHelper
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily

@Composable
fun ControlScreen(
    preferences: UserPreferences,
    permissionMatrix: List<PermissionMatrixItem>,
    localSnapshotCount: Int,
    onToggleNotification: (Boolean) -> Unit,
    onSelectNotificationStyle: (NotificationLayoutStyle) -> Unit,
    onToggleNotificationMetric: (String, Boolean) -> Unit,
    onSelectRefreshInterval: (Int) -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onClearHistory: () -> Unit,
    onRefreshPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accents = LocalRamLensAccents.current

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        if (granted) {
            onToggleNotification(true)
        }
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
            item {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(
                        text = "Control & Privacy",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Persistent notification, polling cadence, and permission matrix",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Persistent System Notification Configurator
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
                                    text = "Persistent Telemetry Notification",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Optional low-overhead status bar monitor",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = preferences.persistentNotificationEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !PermissionHelper.hasNotificationPermission(context)
                                ) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onToggleNotification(enable)
                                }
                            },
                            modifier = Modifier.testTag("switch_persistent_notification")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "NOTIFICATION LAYOUT",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NotificationLayoutStyle.entries.forEach { style ->
                            FilterChip(
                                selected = preferences.notificationLayoutStyle == style,
                                onClick = { onSelectNotificationStyle(style) },
                                label = { Text(style.label) },
                                modifier = Modifier.testTag("notif_style_${style.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "VISIBLE METRICS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    MetricToggleRow("RAM Utilization", preferences.notifShowRam, "notif_ram") {
                        onToggleNotificationMetric("ram", it)
                    }
                    MetricToggleRow("Battery & Temperature", preferences.notifShowBattery, "notif_bat") {
                        onToggleNotificationMetric("battery", it)
                    }
                    MetricToggleRow("Live Network Speed", preferences.notifShowNetwork, "notif_net") {
                        onToggleNotificationMetric("network", it)
                    }
                    MetricToggleRow("CPU & Thermal Status", preferences.notifShowCpu, "notif_cpu") {
                        onToggleNotificationMetric("cpu", it)
                    }
                    MetricToggleRow("Storage Free / Used", preferences.notifShowStorage, "notif_sto") {
                        onToggleNotificationMetric("storage", it)
                    }
                }
            }

            // Refresh Interval & Appearance
            item {
                TelemetryCard {
                    SectionHeader("Sampling Cadence & Theme")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "LIVE REFRESH INTERVAL",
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
                                modifier = Modifier.testTag("interval_${sec}s")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "APPEARANCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Strict Offline Privacy Guarantee
            item {
                TelemetryCard(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = accents.thermalGood,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Offline-First Privacy Architecture",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "DevicePulse declares NO android.permission.INTERNET in its manifest. Zero cloud endpoints, zero analytics SDKs, zero advertising libraries, and zero background data transmission. All telemetry snapshots remain strictly inside your device's private SQLite database.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$localSnapshotCount local samples stored",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onClearHistory,
                            modifier = Modifier.testTag("clear_local_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear History")
                        }
                    }
                }
            }

            // Permission & Privacy Matrix
            item {
                TelemetryCard {
                    SectionHeader("Permissions & Access Matrix")
                    Spacer(modifier = Modifier.height(6.dp))
                    permissionMatrix.forEachIndexed { idx, item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (item.isGranted) accents.thermalGood.copy(alpha = 0.14f)
                                            else accents.thermalWarn.copy(alpha = 0.14f)
                                        )
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.isGranted) Icons.Outlined.CheckCircle
                                        else Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = if (item.isGranted) accents.thermalGood else accents.thermalWarn,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (item.isGranted) "GRANTED" else "NOT GRANTED",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (item.isGranted) accents.thermalGood else accents.thermalWarn
                                    )
                                }
                            }
                            Text(
                                text = item.modulesAffected,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = accents.ram
                            )
                            Text(
                                text = item.purpose,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!item.isGranted && item.permissionKey == "PACKAGE_USAGE_STATS") {
                                TextButton(
                                    onClick = { PermissionHelper.openUsageAccessSettings(context) },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.testTag("matrix_grant_usage_button")
                                ) {
                                    Text("Open Android Usage Access Settings →")
                                }
                            } else if (!item.isGranted && item.permissionKey == "POST_NOTIFICATIONS" &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                            ) {
                                TextButton(
                                    onClick = {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.testTag("matrix_grant_notif_button")
                                ) {
                                    Text("Request Notification Permission →")
                                }
                            }
                        }
                        if (idx < permissionMatrix.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MetricToggleRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
