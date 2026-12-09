package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DataProvenance
import com.example.model.Formatters
import com.example.model.ScreenTimeSnapshot
import com.example.model.UsageDateFilter
import com.example.system.PermissionHelper
import com.example.ui.components.DailyVerticalBarChart
import com.example.ui.components.LinearUtilizationBar
import com.example.ui.components.PermissionPromptCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTimeScreen(
    snapshot: ScreenTimeSnapshot,
    onSelectFilter: (UsageDateFilter, Long?, Long?) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accents = LocalRamLensAccents.current
    var showDateRangePicker by remember { mutableStateOf(false) }

    if (showDateRangePicker) {
        val pickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = pickerState.selectedStartDateMillis
                        val end = pickerState.selectedEndDateMillis?.plus(86_399_000L)
                        if (start != null) {
                            onSelectFilter(UsageDateFilter.CUSTOM, start, end ?: (start + 86_399_000L))
                        }
                        showDateRangePicker = false
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                modifier = Modifier.height(420.dp)
            )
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
            // Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Screen Time & Usage",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Local Android UsageStatsManager analytics",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("usage_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh)
                        )
                    }
                }
            }

            // Permission Check
            if (!snapshot.hasPermission) {
                item {
                    PermissionPromptCard(
                        title = "Authorize Usage Access",
                        description = "DevicePulse reads Android's local UsageStatsManager to show daily screen time, launch frequency, screen unlocks, and 7-day trends. All calculations remain strictly on-device.",
                        buttonLabel = "Open Usage Access Settings",
                        onActionClick = { PermissionHelper.openUsageAccessSettings(context) },
                        testTag = "screentime_grant_usage_button"
                    )
                }
            } else {
                // Date Filter Chips
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UsageDateFilter.entries.forEach { filter ->
                            val selected = snapshot.filter == filter
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (filter == UsageDateFilter.CUSTOM) {
                                        showDateRangePicker = true
                                    } else {
                                        onSelectFilter(filter, null, null)
                                    }
                                },
                                label = {
                                    val labelText = if (filter == UsageDateFilter.CUSTOM && selected &&
                                        snapshot.customStartMillis != null && snapshot.customEndMillis != null
                                    ) {
                                        "${Formatters.formatShortDate(snapshot.customStartMillis)} – ${Formatters.formatShortDate(snapshot.customEndMillis)}"
                                    } else {
                                        filter.label
                                    }
                                    Text(labelText)
                                },
                                leadingIcon = if (filter == UsageDateFilter.CUSTOM) {
                                    {
                                        Icon(
                                            imageVector = Icons.Outlined.DateRange,
                                            contentDescription = null
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                // Summary Hero Card
                item {
                    TelemetryCard {
                        SectionHeader("Screen Time Summary", DataProvenance.OS_STATS)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = Formatters.formatDurationCompact(snapshot.totalScreenTimeMillis),
                            fontFamily = MonoFontFamily,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = accents.ram
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            UsageStatColumn("App Launches", snapshot.totalLaunches.toString())
                            UsageStatColumn(
                                "Screen Unlocks",
                                snapshot.screenUnlockCount?.toString() ?: "Not in Window"
                            )
                            UsageStatColumn("Active Apps", snapshot.topApps.size.toString())
                        }
                    }
                }

                // 7-Day Trend Bar Chart
                item {
                    TelemetryCard {
                        SectionHeader("7-Day Usage Trend", DataProvenance.OS_STATS)
                        Spacer(modifier = Modifier.height(12.dp))
                        DailyVerticalBarChart(
                            labels = snapshot.dailyTrend.map { it.label },
                            values = snapshot.dailyTrend.map { it.totalMillis.toFloat() },
                            barColor = accents.ram,
                            valueFormatter = { ms -> Formatters.formatDurationCompact(ms.toLong()) }
                        )
                    }
                }

                // Ranked App Usage List
                item {
                    TelemetryCard {
                        SectionHeader("Application Breakdown", DataProvenance.OS_STATS)
                        Spacer(modifier = Modifier.height(6.dp))
                        if (snapshot.topApps.isEmpty()) {
                            Text(
                                text = "No foreground application usage recorded by Android for this period.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val topMax = snapshot.topApps.first().foregroundTimeMillis.coerceAtLeast(1L)
                            snapshot.topApps.forEachIndexed { idx, app ->
                                val barColor = accents.segmentPalette[idx % accents.segmentPalette.size]
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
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
                                                text = if (app.launchCount > 0) {
                                                    "${app.launchCount} launches"
                                                } else {
                                                    app.packageName
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = Formatters.formatDurationCompact(app.foregroundTimeMillis),
                                            fontFamily = MonoFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = barColor
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    LinearUtilizationBar(
                                        fraction = app.foregroundTimeMillis.toFloat() / topMax.toFloat(),
                                        fillColor = barColor,
                                        height = 5.dp
                                    )
                                }
                                if (idx < snapshot.topApps.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                }
                            }
                        }
                    }
                }
            }

            item {
                TransparencyNoticeCard(
                    title = "UsageStatsManager Accuracy Note",
                    body = "Android retains detailed event logs (used for launch counts and screen unlocks) for roughly 7–10 days, while daily summary buckets cover 30+ days. UsageStatsManager measures screen activity only — never RAM consumption."
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun UsageStatColumn(label: String, value: String) {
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
