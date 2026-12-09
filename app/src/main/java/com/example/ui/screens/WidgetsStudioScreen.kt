package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Formatters
import com.example.ui.SystemUiState
import com.example.ui.components.LinearUtilizationBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily
import com.example.widget.RamLensCompactWidgetProvider
import com.example.widget.RamLensDashboardWidgetProvider
import com.example.widget.WidgetPinHelper

@Composable
fun WidgetsStudioScreen(
    uiState: SystemUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accents = LocalRamLensAccents.current

    fun pinWidget(isDashboard: Boolean) {
        val provider = if (isDashboard) {
            RamLensDashboardWidgetProvider::class.java
        } else {
            RamLensCompactWidgetProvider::class.java
        }
        val launched = WidgetPinHelper.requestPinWidget(context, provider)
        if (!launched) {
            Toast.makeText(
                context,
                "Long-press your Home Screen → Widgets → DevicePulse to add.",
                Toast.LENGTH_LONG
            ).show()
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
            // Header Card
            item {
                TelemetryCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Widgets,
                            contentDescription = null,
                            tint = accents.ram,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Home Screen Widgets",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Zero-background-RAM native Android RemoteViews widgets",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            WidgetPinHelper.updateAllActiveWidgets(context)
                            Toast.makeText(context, "Synced active DevicePulse widgets", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("widgets_sync_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync All Placed Widgets Now")
                    }
                }
            }

            // Widget 1: Compact 2x2 RAM & Battery Widget
            item {
                TelemetryCard {
                    SectionHeader("Compact RAM & Battery (2×2)")
                    Spacer(modifier = Modifier.height(10.dp))

                    // Live Authentic Preview
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF121722),
                        border = BorderStroke(1.dp, Color(0xFF28344A))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "DEVICEPULSE",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF1E293B))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "↻ Sync",
                                        fontSize = 10.sp,
                                        color = Color(0xFFCBD5E1)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = Formatters.formatPercent(uiState.ram.utilizationPercent),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${Formatters.formatBytes(uiState.ram.usedBytes)} / ${Formatters.formatBytes(uiState.ram.totalBytes)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8),
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearUtilizationBar(
                                fraction = uiState.ram.utilizationPercent / 100f,
                                fillColor = Color(0xFF38BDF8),
                                height = 7.dp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Bat ${uiState.battery.percentage}% · ${Formatters.formatTemp(uiState.battery.temperatureCelsius)} · ${Formatters.formatBytes(uiState.storage.availableBytes)} free",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = Color(0xFF34D399)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { pinWidget(isDashboard = false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_compact_widget_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddToHomeScreen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Compact Widget to Home Screen")
                    }
                }
            }

            // Widget 2: Expanded 4x2 System Pulse Dashboard Widget
            item {
                TelemetryCard {
                    SectionHeader("System Pulse Dashboard (4×2)")
                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF121722),
                        border = BorderStroke(1.dp, Color(0xFF28344A))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "DEVICEPULSE · SYSTEM PULSE",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8)
                                )
                                Text(
                                    text = "100% Offline",
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WidgetPreviewPill(
                                    label = "RAM",
                                    value = Formatters.formatPercent(uiState.ram.utilizationPercent),
                                    sub = Formatters.formatBytes(uiState.ram.usedBytes),
                                    valueColor = Color(0xFF38BDF8),
                                    modifier = Modifier.weight(1f)
                                )
                                WidgetPreviewPill(
                                    label = "BATTERY",
                                    value = "${uiState.battery.percentage}%",
                                    sub = Formatters.formatTemp(uiState.battery.temperatureCelsius),
                                    valueColor = Color(0xFF34D399),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WidgetPreviewPill(
                                    label = "STORAGE",
                                    value = Formatters.formatPercent(uiState.storage.utilizationPercent),
                                    sub = "${Formatters.formatBytes(uiState.storage.availableBytes)} free",
                                    valueColor = Color(0xFFA78BFA),
                                    modifier = Modifier.weight(1f)
                                )
                                WidgetPreviewPill(
                                    label = "THERMAL",
                                    value = uiState.cpuThermal.thermalStatusLabel,
                                    sub = uiState.network.connectionType,
                                    valueColor = Color(0xFFFBBF24),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { pinWidget(isDashboard = true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_dashboard_widget_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddToHomeScreen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add 4×2 System Pulse Widget")
                    }
                }
            }

            item {
                TransparencyNoticeCard(
                    title = "Ultra-Low RAM Widget Architecture",
                    body = "DevicePulse widgets use native Android RemoteViews rather than persistent background services. They consume virtually zero resident RAM when idle and refresh on demand with a single tap on the widget's ↻ icon."
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun WidgetPreviewPill(
    label: String,
    value: String,
    sub: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1E293B))
            .padding(10.dp)
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF94A3B8)
        )
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
        Text(
            text = sub,
            fontSize = 10.sp,
            color = Color(0xFFCBD5E1)
        )
    }
}
