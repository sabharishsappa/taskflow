package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TelemetrySnapshotEntity
import com.example.model.DataProvenance
import com.example.model.Formatters
import com.example.model.StorageSnapshot
import com.example.system.PermissionHelper
import com.example.ui.components.BarSegmentSpec
import com.example.ui.components.DetailTopBar
import com.example.ui.components.DonutBreakdownChart
import com.example.ui.components.PermissionPromptCard
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedHorizontalBar
import com.example.ui.components.SparklineTrendChart
import com.example.ui.components.TelemetryCard
import com.example.ui.components.TransparencyNoticeCard
import com.example.ui.theme.LocalRamLensAccents
import com.example.ui.theme.MonoFontFamily

@Composable
fun StorageDetailScreen(
    storage: StorageSnapshot,
    history: List<TelemetrySnapshotEntity>,
    onSelectSafFolder: (Uri?) -> Unit,
    onClearSafFolder: () -> Unit,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    embedded: Boolean = false
) {
    val context = LocalContext.current
    val accents = LocalRamLensAccents.current
    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        onSelectSafFolder(uri)
    }

    val storageTrendGb = history.reversed().map {
        it.storageUsedBytes / (1024f * 1024f * 1024f)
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
                // Hero Internal Storage Distribution with Colorful Donut Chart
                item {
                    val barSegments = storage.categories.map { cat ->
                        val color = if (cat.colorIndex >= accents.segmentPalette.size) {
                            accents.systemSegment
                        } else {
                            accents.segmentPalette[cat.colorIndex]
                        }
                        BarSegmentSpec(
                            fraction = if (storage.totalBytes > 0L) {
                                cat.bytes.toFloat() / storage.totalBytes.toFloat()
                            } else 0f,
                            color = color
                        )
                    }

                    TelemetryCard {
                        SectionHeader("Internal Storage (StatFs)", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            DonutBreakdownChart(
                                segments = barSegments,
                                centerValue = Formatters.formatPercent(storage.utilizationPercent),
                                centerLabel = "USED",
                                size = 112.dp,
                                strokeWidth = 13.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${Formatters.formatBytes(storage.availableBytes)} free",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accents.thermalGood
                                )
                                Text(
                                    text = "Used: ${Formatters.formatBytes(storage.usedBytes)}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    color = accents.storage
                                )
                                Text(
                                    text = "Total: ${Formatters.formatBytes(storage.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        SegmentedHorizontalBar(segments = barSegments, height = 16.dp)
                        Spacer(modifier = Modifier.height(12.dp))

                        storage.categories.forEachIndexed { idx, cat ->
                            val color = if (cat.colorIndex >= accents.segmentPalette.size) {
                                accents.systemSegment
                            } else {
                                accents.segmentPalette[cat.colorIndex]
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (cat.detail.isNotBlank()) {
                                        Text(
                                            text = cat.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = Formatters.formatBytes(cat.bytes),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (idx < storage.categories.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                            }
                        }
                    }
                }

                // Storage Usage Trend
                item {
                    TelemetryCard {
                        SectionHeader("Used Storage Trend (GB)", DataProvenance.MEASURED)
                        Spacer(modifier = Modifier.height(10.dp))
                        SparklineTrendChart(
                            values = storageTrendGb,
                            lineColor = accents.storage,
                            height = 84.dp,
                            emptyMessage = "Recording local storage history..."
                        )
                    }
                }

                // Largest Applications (StorageStatsManager)
                item {
                    if (!storage.hasUsagePermission) {
                        PermissionPromptCard(
                            title = "Inspect Largest Installed Apps",
                            description = "Grant Android Usage Access to measure exact APK, data, and cache sizes for installed apps via Android's StorageStatsManager.",
                            buttonLabel = "Grant Usage Access",
                            onActionClick = { PermissionHelper.openUsageAccessSettings(context) },
                            testTag = "storage_usage_perm_button"
                        )
                    } else {
                        TelemetryCard {
                            SectionHeader("Largest Applications", DataProvenance.OS_STATS)
                            Spacer(modifier = Modifier.height(6.dp))
                            if (storage.largestApps.isEmpty()) {
                                Text(
                                    text = "No application storage statistics returned by StorageStatsManager.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                storage.largestApps.take(12).forEachIndexed { idx, app ->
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
                                                text = "App ${Formatters.formatBytes(app.appBytes)} · Data ${Formatters.formatBytes(app.dataBytes)} · Cache ${Formatters.formatBytes(app.cacheBytes)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = Formatters.formatBytes(app.totalBytes),
                                            fontFamily = MonoFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = accents.storage
                                        )
                                    }
                                    if (idx < minOf(11, storage.largestApps.lastIndex)) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                    }
                                }
                            }
                        }
                    }
                }

                // Scoped Storage / SAF Folder Inspector for Categories & Largest Files
                item {
                    TelemetryCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FOLDER INSPECTOR (SAF)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.sp
                            )
                            ProvenanceBadge(DataProvenance.MEASURED)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (storage.inspectedFolderLabel != null) {
                                "Inspecting user-selected folder: ${storage.inspectedFolderLabel} (Images, Videos, Audio, Documents, Downloads & Largest Files)."
                            } else {
                                "Select a folder (such as Downloads, DCIM, or Documents) using Android's zero-broad-permission Storage Access Framework to inspect file categories and largest files."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { folderLauncher.launch(null) },
                                modifier = Modifier.testTag("storage_select_folder_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (storage.inspectedFolderLabel == null) "Select Folder" else "Change Folder"
                                )
                            }
                            if (storage.inspectedFolderLabel != null) {
                                OutlinedButton(
                                    onClick = onClearSafFolder,
                                    modifier = Modifier.testTag("storage_clear_folder_button")
                                ) {
                                    Text("Clear")
                                }
                            }
                        }

                        if (storage.inspectedFiles.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "LARGEST FILES IN FOLDER",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            storage.inspectedFiles.take(10).forEachIndexed { idx, file ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = file.category,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = Formatters.formatBytes(file.sizeBytes),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (idx < minOf(9, storage.inspectedFiles.lastIndex)) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                }
                            }
                        }
                    }
                }

                item {
                    TransparencyNoticeCard(
                        title = "Scoped Storage & Privacy Boundary",
                        body = storage.scopedStorageNote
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
                    title = "Storage Intelligence",
                    subtitle = "${Formatters.formatBytes(storage.usedBytes)} / ${Formatters.formatBytes(storage.totalBytes)}",
                    onBack = onBack,
                    onRefresh = onRefresh
                )
            },
            content = content
        )
    }
}
