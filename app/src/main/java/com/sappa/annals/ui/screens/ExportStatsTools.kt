package com.sappa.annals.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.query.EntryFilter
import com.sappa.annals.core.query.EntryQuery
import com.sappa.annals.export.formatSize
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.LocalSnackbar
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.EntryCard
import com.sappa.annals.ui.components.StatTile
import com.sappa.annals.ui.components.asColor
import com.sappa.annals.ui.components.relativeOrDate
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class ExportKind(val label: String, val ext: String) {
    PDF("PDF document", "pdf"), XLSX("Excel workbook", "xlsx"), CSV("CSV spreadsheet", "csv"),
    ZIP("Entries with attachments (ZIP)", "zip"), ATTACHMENTS("All attachments in folders (ZIP)", "zip"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportScreen(vm: MainViewModel, entryId: String) {
    val c = LocalContainer.current
    val activity = LocalActivity.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tags by vm.tagCounts.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val single = entryId.isNotBlank()
    val entryTitle by produceState<String?>(null, entryId) { value = if (single) c.repo.entries.get(entryId)?.title else null }
    var scopeAll by remember { mutableStateOf(true) }
    var year by remember { mutableStateOf<Int?>(null) }
    var tagId by remember { mutableStateOf<String?>(null) }
    var catId by remember { mutableStateOf<String?>(null) }
    var acknowledged by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<ExportKind?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    suspend fun ids(): List<String>? {
        if (single) return listOf(entryId)
        if (scopeAll && year == null && tagId == null && catId == null) return null
        val q = EntryQuery.build(EntryFilter(year = year, tagIds = setOfNotNull(tagId), categoryIds = setOfNotNull(catId), includeDrafts = true), limit = 100_000)
        return c.repo.entries.summaries(androidx.sqlite.db.SimpleSQLiteQuery(q.sql, q.args.toTypedArray())).map { it.id }
    }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val kind = pending
        pending = null
        if (uri == null || kind == null) return@rememberLauncherForActivityResult
        busy = true; result = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    c.repo.store.clearTemp(60 * 60_000L)
                    c.exporter.open(uri).use { out ->
                        val style = settings.dateStyle
                        when (kind) {
                            ExportKind.ATTACHMENTS -> c.exporter.allAttachments(out, style)
                            else -> {
                                val rows = c.exporter.rows(ids())
                                when (kind) {
                                    ExportKind.PDF -> c.exporter.pdf(rows, out, style)
                                    ExportKind.XLSX -> c.exporter.xlsx(rows, out, style)
                                    ExportKind.CSV -> c.exporter.csv(rows, out, style)
                                    ExportKind.ZIP -> c.exporter.entriesWithAttachments(rows, out, style)
                                    ExportKind.ATTACHMENTS -> {}
                                }
                            }
                        }
                    }
                }
            }.onSuccess { result = true to "Exported ${kind.label}" }.onFailure { result = false to "Export failed: ${it.message}" }
            busy = false
            result?.let { snackbar.showSnackbar(it.second) }
        }
    }

    fun start(kind: ExportKind) {
        pending = kind
        val base = if (single) (entryTitle ?: "Entry").take(40) else "Annals-export"
        create.launch(com.sappa.annals.data.files.AttachmentStore.safeFileName("$base-${LocalDate.now()}.${kind.ext}"))
    }

    SubScaffold("Export") { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(8.dp))
                        Text("Exports are not encrypted", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "PDF, Excel, CSV and ZIP exports are readable by anyone who gets the file. Use Backup & restore for an encrypted copy. Store exports somewhere safe and delete them when no longer needed.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(acknowledged, { acknowledged = it })
                        Text("I understand", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
            if (single) {
                ExportGroup("This entry: ${entryTitle ?: ""}")
                ExportButton(Icons.Outlined.PictureAsPdf, "Entry as PDF", "Formatted page with photos", acknowledged && !busy) { start(ExportKind.PDF) }
                ExportButton(Icons.Outlined.FolderZip, "Entry with attachments", "ZIP: PDF + original files", acknowledged && !busy) { start(ExportKind.ZIP) }
            } else {
                ExportGroup("Which entries")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(scopeAll && year == null && tagId == null && catId == null, { scopeAll = true; year = null; tagId = null; catId = null }, label = { Text("All entries") })
                    val y = LocalDate.now().year
                    (y downTo y - 4).forEach { yr -> FilterChip(year == yr, { year = if (year == yr) null else yr }, label = { Text("$yr") }) }
                }
                Spacer(Modifier.height(8.dp))
                Text("Tag", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.filter { it.entryCount > 0 }.take(24).forEach { t -> FilterChip(tagId == t.id, { tagId = if (tagId == t.id) null else t.id }, label = { Text(t.name) }) }
                }
                Spacer(Modifier.height(8.dp))
                Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { ct -> FilterChip(catId == ct.id, { catId = if (catId == ct.id) null else ct.id }, label = { Text(ct.name) }) }
                }
                ExportGroup("Format")
                ExportButton(Icons.Outlined.PictureAsPdf, "PDF", "Readable report with descriptions and photos", acknowledged && !busy) { start(ExportKind.PDF) }
                ExportButton(Icons.Outlined.GridOn, "Excel (.xlsx)", "One row per entry, opens in Excel or Sheets", acknowledged && !busy) { start(ExportKind.XLSX) }
                ExportButton(Icons.Outlined.TableChart, "CSV", "Plain spreadsheet text (UTF-8)", acknowledged && !busy) { start(ExportKind.CSV) }
                ExportButton(Icons.Outlined.FolderZip, "Entries with attachments", "ZIP: a folder per entry with its PDF and files", acknowledged && !busy) { start(ExportKind.ZIP) }
                ExportGroup("Attachments")
                ExportButton(Icons.Outlined.AttachFile, "All attachments", "ZIP organised as Year / Date Title / files", acknowledged && !busy) { start(ExportKind.ATTACHMENTS) }
            }
            if (busy) { Spacer(Modifier.height(12.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Exporting…", style = MaterialTheme.typography.labelMedium) }
            result?.let { (ok, msg) ->
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp)); Text(msg, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ExportGroup(title: String) {
    Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 22.dp, bottom = 8.dp))
}

@Composable
private fun ExportButton(icon: ImageVector, title: String, subtitle: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun StatsScreen(vm: MainViewModel) {
    val c = LocalContainer.current
    val byYear by remember { c.repo.entries.countsByYear() }.collectAsState(emptyList())
    val byCat by remember { c.repo.entries.countsByCategory() }.collectAsState(emptyList())
    val tags by vm.tagCounts.collectAsStateWithLifecycle()
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val total by vm.entryCount.collectAsStateWithLifecycle()
    val attCount by remember { c.repo.attachments.observeCount() }.collectAsState(0)
    val logical by remember { c.repo.attachments.observeLogicalBytes() }.collectAsState(0L)
    val stored by remember { c.repo.attachments.observeStoredBytes() }.collectAsState(0L)
    val byMime by remember { c.repo.attachments.countsByMime() }.collectAsState(emptyList())
    val disk by produceState(0L, stored) { value = withContext(Dispatchers.IO) { c.repo.store.diskUsage() } }
    SubScaffold("Statistics & storage") { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Entries", "$total", Modifier.weight(1f))
                StatTile("Tags", "${tags.size}", Modifier.weight(1f), Icons.Outlined.Sell)
                StatTile("Files", "$attCount", Modifier.weight(1f), Icons.Outlined.AttachFile)
            }
            ExportGroup("Entries by year")
            BarList(byYear.map { "${it.year}" to it.count }, MaterialTheme.colorScheme.primary)
            ExportGroup("Entries by category")
            BarList(byCat.map { (it.key?.let { k -> catMap[k]?.name } ?: "Uncategorised") to it.count }, LocalAnnalsColors.current.gold, colors = byCat.map { it.key?.let { k -> catMap[k]?.color?.asColor() } })
            ExportGroup("Top tags")
            BarList(tags.sortedByDescending { it.entryCount }.take(12).map { it.name to it.entryCount }, MaterialTheme.colorScheme.tertiary, colors = tags.sortedByDescending { it.entryCount }.take(12).map { it.color.asColor() })
            ExportGroup("Attachment storage")
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row { Icon(Icons.Outlined.Storage, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text("Used on this phone: ${formatSize(disk)}", style = MaterialTheme.typography.titleSmall) }
                    Text("Attached in entries: ${formatSize(logical)} across $attCount files", style = MaterialTheme.typography.bodySmall)
                    Text("Unique files stored: ${formatSize(stored)}" + if (logical > stored) " (saved ${formatSize(logical - stored)} by storing duplicates once)" else "", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(color = LocalAnnalsColors.current.cardBorder)
                    byMime.take(8).forEach { m -> Text("${m.key ?: "other"} · ${m.count}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun BarList(rows: List<Pair<String, Int>>, color: androidx.compose.ui.graphics.Color, colors: List<androidx.compose.ui.graphics.Color?> = emptyList()) {
    if (rows.isEmpty()) { Text("No data yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val max = rows.maxOf { it.second }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { i, (label, n) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(120.dp), maxLines = 1)
                Box(Modifier.weight(1f).height(14.dp).clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(n.toFloat() / max).clip(MaterialTheme.shapes.extraSmall).background(colors.getOrNull(i) ?: color))
                }
                Text("$n", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(40.dp).padding(start = 8.dp))
            }
        }
    }
}

@Composable
fun DataToolsScreen(vm: MainViewModel) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val tagMap by vm.tagMap.collectAsStateWithLifecycle()
    val dupes by remember { c.repo.entries.duplicates() }.collectAsState(emptyList())
    var running by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<List<Pair<Boolean, String>>?>(null) }

    SubScaffold("Data integrity & duplicates") { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text("Checks the encrypted database structure, decrypts every stored file to confirm its checksum, rebuilds the search index if needed and removes unreferenced files.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Button(enabled = !running, onClick = {
                running = true; report = null
                scope.launch {
                    report = withContext(Dispatchers.IO) { runIntegrityCheck(c) }
                    running = false
                }
            }) { Icon(Icons.Outlined.HealthAndSafety, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Run integrity check") }
            if (running) { Spacer(Modifier.height(10.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
            report?.forEach { (ok, msg) ->
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                    Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, Modifier.size(18.dp), tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp)); Text(msg, style = MaterialTheme.typography.bodySmall)
                }
            }
            ExportGroup("Possible duplicates")
            if (dupes.isEmpty()) EmptyState(Icons.Outlined.ContentCopy, "No duplicates found", "Entries with the same title on the same date are listed here.")
            dupes.forEach { e ->
                EntryCard(e, e.categoryId?.let { catMap[it] }, e.tagIdList.mapNotNull { tagMap[it] }, relativeOrDate(e.eventDate) { settings.dateStyle.format(it) },
                    onClick = { nav.entry(e.id) }, compact = true, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
    }
}

private suspend fun runIntegrityCheck(c: com.sappa.annals.AppContainer): List<Pair<Boolean, String>> {
    val out = ArrayList<Pair<Boolean, String>>()
    val db = c.db.openHelper.writableDatabase
    val integrity = db.query("PRAGMA integrity_check").use { cur -> if (cur.moveToFirst()) cur.getString(0) else "unknown" }
    out += (integrity == "ok") to "Database structure: $integrity"
    val fk = db.query("PRAGMA foreign_key_check").use { it.count }
    out += (fk == 0) to if (fk == 0) "Links between entries, tags and files: consistent" else "$fk broken links found"
    val blobs = c.repo.attachments.allBlobs()
    var bad = 0; var missing = 0
    blobs.forEach { b -> if (!c.repo.store.exists(b.hash)) missing++ else if (!c.repo.store.verify(b.hash)) bad++ }
    out += (bad == 0 && missing == 0) to "Files: ${blobs.size} checked, $bad corrupted, $missing missing"
    if (!c.repo.searchIndexHealthy()) { c.repo.reindexAll(); out += true to "Search index was out of date and has been rebuilt" }
    else out += true to "Search index: up to date"
    val before = c.repo.store.allStoredHashes().size
    c.repo.collectGarbage()
    val removed = before - c.repo.store.allStoredHashes().size
    out += true to if (removed > 0) "Removed $removed unreferenced files" else "No unreferenced files"
    blobs.forEach { c.repo.store.ensureThumbnail(it.hash, it.mime) }
    return out
}
