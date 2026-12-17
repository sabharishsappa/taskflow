package com.sappa.annals.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.data.db.TagWithCount
import com.sappa.annals.data.repo.Palette
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.ConfirmDialog
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.asColor
import com.sappa.annals.ui.theme.LocalAnnalsColors
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TagsScreen(vm: MainViewModel) {
    val nav = LocalNav.current
    val tags by vm.tagCounts.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var byUsage by rememberSaveable { mutableStateOf(true) }
    var selected by rememberSaveable { mutableStateOf(setOf<String>()) }
    var editing by remember { mutableStateOf<TagWithCount?>(null) }
    var coloring by remember { mutableStateOf<TagWithCount?>(null) }
    var deleting by remember { mutableStateOf<TagWithCount?>(null) }
    var creating by remember { mutableStateOf(false) }
    val shown = tags.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        .let { l -> if (byUsage) l.sortedWith(compareByDescending<TagWithCount> { it.entryCount }.thenBy { it.name.lowercase() }) else l.sortedBy { it.name.lowercase() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (selected.isEmpty()) Text("Tags", style = MaterialTheme.typography.headlineSmall)
                    else Text("${selected.size} selected", style = MaterialTheme.typography.titleLarge)
                },
                navigationIcon = { if (selected.isNotEmpty()) IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Outlined.Close, "Clear selection") } },
                actions = {
                    if (selected.isNotEmpty()) {
                        TextButton(onClick = { nav.search(tagId = selected.joinToString(",")) }) {
                            Icon(Icons.Outlined.FilterList, null); Spacer(Modifier.width(4.dp)); Text("Show entries")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            if (selected.isEmpty()) ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("New tag") })
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp)) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Find a tag") }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true,
                    shape = RoundedCornerShape(50),
                )
                Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = byUsage, onClick = { byUsage = true }, label = { Text("Most used") })
                    FilterChip(selected = !byUsage, onClick = { byUsage = false }, label = { Text("A–Z") })
                }
                if (tags.isNotEmpty()) Text(
                    "Tap a tag to open its full history. Long-press to select several and filter by all of them.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (tags.isEmpty()) item { EmptyState(Icons.Outlined.Sell, "No tags yet", "Tags like Doctor, Vehicle or Insurance connect related events across years. Add them while writing an entry, or create one here.") }
            items(shown, key = { it.id }) { t ->
                val isSel = t.id in selected
                var menu by remember { mutableStateOf(false) }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, if (isSel) MaterialTheme.colorScheme.primary else LocalAnnalsColors.current.cardBorder),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(MaterialTheme.shapes.medium).combinedClickable(
                        onClick = { if (selected.isNotEmpty()) { selected = if (isSel) selected - t.id else selected + t.id } else { nav.tag(t.id) } },
                        onLongClick = { selected = if (isSel) selected - t.id else selected + t.id },
                    ),
                ) {
                    Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(t.color.asColor().copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                            if (isSel) Icon(Icons.Outlined.Check, null, tint = t.color.asColor())
                            else Box(Modifier.size(12.dp).clip(CircleShape).background(t.color.asColor()))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${t.entryCount} ${if (t.entryCount == 1) "entry" else "entries"}" +
                                    (t.lastUsed?.let { " · last " + settings.dateStyle.format(LocalDate.ofEpochDay(it)) } ?: ""),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("${t.entryCount}", style = MaterialTheme.typography.titleLarge, color = t.color.asColor(), modifier = Modifier.padding(horizontal = 8.dp))
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Tag options") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; editing = t })
                                DropdownMenuItem(text = { Text("Change colour") }, leadingIcon = { Icon(Icons.Outlined.Palette, null) }, onClick = { menu = false; coloring = t })
                                DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { menu = false; deleting = t })
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        var name by remember(editing) { mutableStateOf(editing?.name ?: "") }
        val existing = tags.firstOrNull { it.normName == com.sappa.annals.data.repo.JournalRepository.normalize(name) && it.id != editing?.id }
        AlertDialog(
            onDismissRequest = { creating = false; editing = null },
            title = { Text(if (editing != null) "Rename tag" else "New tag") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
                    if (existing != null) Text(
                        if (editing != null) "“${existing.name}” already exists. Saving will merge the two tags." else "“${existing.name}” already exists.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && !(editing == null && existing != null), onClick = {
                    val e = editing
                    vm.launch { if (e != null) vm.c.repo.renameTag(e.id, name) else vm.c.repo.getOrCreateTag(name) }
                    creating = false; editing = null
                }) { Text(if (editing != null && existing != null) "Merge" else "Save") }
            },
            dismissButton = { TextButton(onClick = { creating = false; editing = null }) { Text("Cancel") } },
        )
    }
    coloring?.let { t -> ColorPickerDialog(t.color, onPick = { c -> vm.launch { vm.c.repo.setTagColor(t.id, c) } }, onDismiss = { coloring = null }) }
    deleting?.let { t ->
        ConfirmDialog(
            "Delete “${t.name}”?", "The tag is removed from ${t.entryCount} entries. The entries themselves are kept.", "Delete",
            onConfirm = { vm.launch { vm.c.repo.deleteTag(t.id) } }, onDismiss = { deleting = null }, destructive = true,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(current: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose colour") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Palette.tagColors.forEach { c ->
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(Color(c.toInt()))
                            .then(if (c == current) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable { onPick(c); onDismiss() },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
