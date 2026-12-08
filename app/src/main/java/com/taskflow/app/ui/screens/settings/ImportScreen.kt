package com.taskflow.app.ui.screens.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.RecurrenceEngine
import com.taskflow.app.excel.DuplicateMode
import com.taskflow.app.excel.ImportRow
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.theme.TaskflowColors
import com.taskflow.app.ui.state.MainViewModel

/** Shows what an Excel file contains, and what's wrong with it, before anything is saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    val preview by viewModel.importPreview.collectAsStateWithLifecycle()
    val p = preview
    if (p == null) { LaunchedEffect(Unit) { onClose() }; return }
    var mode by rememberSaveable { mutableStateOf(DuplicateMode.UPDATE) }
    val formats = LocalFormats.current
    fun cancel() { viewModel.cancelImport(); onClose() }
    BackHandler { cancel() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Import preview") },
                navigationIcon = { IconButton(onClick = ::cancel) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Cancel import") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Box(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(16.dp)) {
                val n = p.valid.size - if (mode == DuplicateMode.SKIP) p.duplicates else 0
                Button(
                    onClick = { viewModel.runImport(mode, onClose) }, enabled = n > 0, shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_import"),
                ) { Text(if (n == 1) "Import 1 task" else "Import $n tasks", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TfCard(Modifier.fillMaxWidth()) {
                    Column {
                        Stat(Icons.Rounded.CheckCircle, TaskflowColors.extended.success, "${p.valid.size} rows ready to import")
                        if (p.withWarnings > 0) Stat(Icons.Rounded.WarningAmber, TaskflowColors.extended.warning, "${p.withWarnings} with values fixed or left empty")
                        if (p.invalid.isNotEmpty()) Stat(Icons.Rounded.ErrorOutline, TaskflowColors.extended.danger, "${p.invalid.size} rows can't be imported")
                        if (p.newCategories.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("New categories: " + p.newCategories.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (p.duplicates > 0) item {
                TfCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(
                            "${p.duplicates} rows match tasks already in Taskflow (same ID)", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        DuplicateMode.entries.forEach { m ->
                            Row(
                                Modifier.fillMaxWidth().clickable { mode = m }.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(mode == m, onClick = { mode = m })
                                Column {
                                    Text(m.label, style = MaterialTheme.typography.bodyLarge)
                                    Text(m.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            item {
                Text("Rows", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            }
            val shown = (p.invalid + p.valid.filter { it.warnings.isNotEmpty() } + p.valid.filter { it.warnings.isEmpty() }).take(300)
            item {
                TfCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                    Column {
                        shown.forEachIndexed { i, r ->
                            if (i > 0) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            RowItem(r, duplicate = r.id != null && r.id.lowercase() in p.existingIds, due = r.dueDate?.let { formats.date(it, relative = false) })
                        }
                    }
                }
            }
            if (p.rows.size > 300) item {
                Text("Showing the first 300 rows.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Stat(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, text: String) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RowItem(r: ImportRow, duplicate: Boolean, due: String?) {
    val danger = TaskflowColors.extended.danger
    val warn = TaskflowColors.extended.warning
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Row ${r.rowNumber}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp))
            Text(
                r.title.ifBlank { "(no title)" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (r.rule.repeats) Icon(Icons.Rounded.Repeat, "Repeats", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (duplicate) Text(
                "Exists", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        val details = listOfNotNull(
            due, r.priority.label.takeIf { r.priority.rank != 1 }, r.status.label,
            r.categories.takeIf { it.isNotEmpty() }?.joinToString(", "),
            r.rule.takeIf { it.repeats }?.let { RecurrenceEngine.describe(it) },
            r.subtasks.takeIf { it.isNotEmpty() }?.let { "${it.size} subtasks" },
        )
        Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 56.dp))
        r.errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = danger, modifier = Modifier.padding(start = 56.dp)) }
        r.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = warn, modifier = Modifier.padding(start = 56.dp)) }
    }
}
