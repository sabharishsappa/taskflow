package com.sappa.annals.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.db.AttachmentEntity
import com.sappa.annals.data.db.EntryEntity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.AttachmentThumb
import com.sappa.annals.ui.components.CategoryBadge
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.RichTextView
import com.sappa.annals.ui.components.asColor
import com.sappa.annals.ui.theme.LocalAnnalsColors
import java.time.LocalDate

/** A tag's complete, consolidated history: every entry, its description and its documents. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagHistoryScreen(vm: MainViewModel, tagId: String) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val tag by remember(tagId) { c.repo.tags.observe(tagId) }.collectAsState(null)
    val entries by remember(tagId) { c.repo.entries.forTag(tagId) }.collectAsState(null)
    val atts by remember(tagId) { c.repo.attachments.observeForTag(tagId) }.collectAsState(emptyList())
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    val attByEntry = remember(atts) { atts.groupBy { it.entryId } }
    val list = entries.orEmpty().filter { !it.isArchived || true }.let { if (newestFirst) it else it.reversed() }
    val color = tag?.color?.asColor() ?: MaterialTheme.colorScheme.primary

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tag?.name ?: "Tag", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { newestFirst = !newestFirst }) { Icon(Icons.Outlined.SwapVert, "Change order") }
                    IconButton(onClick = { nav.search(tagId = tagId) }) { Icon(Icons.Outlined.FilterList, "Filter these entries") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
            item {
                val dates = entries.orEmpty().map { it.eventDate }
                Surface(shape = MaterialTheme.shapes.large, color = color.copy(alpha = if (LocalAnnalsColors.current.isDark) 0.18f else 0.09f), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                            Spacer(Modifier.width(8.dp))
                            Text("Complete history", style = MaterialTheme.typography.labelLarge, color = color)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(tag?.name ?: "", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            Stat("${dates.size}", "entries")
                            Stat("${atts.size}", "documents")
                            if (dates.isNotEmpty()) Stat("${LocalDate.ofEpochDay(dates.min()).year}–${LocalDate.ofEpochDay(dates.max()).year}", "span")
                        }
                        if (dates.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "First ${settings.dateStyle.format(LocalDate.ofEpochDay(dates.min()))} · latest ${settings.dateStyle.format(LocalDate.ofEpochDay(dates.max()))}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (entries != null && list.isEmpty()) item { EmptyState(Icons.Outlined.Sell, "Nothing here yet", "Entries tagged ${tag?.name ?: ""} will collect here as one timeline.") }
            var lastYear = -1
            list.forEach { e ->
                val y = LocalDate.ofEpochDay(e.eventDate).year
                if (y != lastYear) {
                    lastYear = y
                    item(key = "y$y") { Text("$y", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 4.dp)) }
                }
                item(key = e.id) {
                    HistoryCard(e, catMap[e.categoryId ?: ""], attByEntry[e.id].orEmpty(), settings.dateStyle.format(LocalDate.ofEpochDay(e.eventDate)) + (e.eventTime?.let { " · " + Dates.formatTime(it, settings.use24h) } ?: ""), color)
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HistoryCard(e: EntryEntity, category: com.sappa.annals.data.db.CategoryEntity?, atts: List<AttachmentEntity>, dateText: String, color: androidx.compose.ui.graphics.Color) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    var expanded by rememberSaveable(e.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Box(Modifier.width(16.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.width(2.dp).fillMaxHeight().background(LocalAnnalsColors.current.timelineLine))
            Box(Modifier.padding(top = 20.dp).size(10.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(8.dp))
        Card(
            onClick = { nav.entry(e.id) },
            modifier = Modifier.weight(1f).padding(bottom = 10.dp).animateContentSize(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(category, 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title.ifBlank { "Untitled entry" }, style = MaterialTheme.typography.titleMedium)
                        Text(listOfNotNull(dateText, category?.name).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (e.isSensitive) {
                    Spacer(Modifier.height(8.dp))
                    Text("Sensitive entry — open to view", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (e.body.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.then(if (expanded) Modifier else Modifier.heightIn(max = 132.dp))) { RichTextView(e.body) }
                    if (e.body.length > 220 || e.body.count { it == '\n' } > 4) {
                        TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) { Text(if (expanded) "Show less" else "Show more") }
                    }
                }
                val fields = com.sappa.annals.data.repo.JournalRepository.parseFields(e.fieldsJson)
                if (fields.isNotEmpty() && !e.isSensitive) {
                    Spacer(Modifier.height(6.dp))
                    fields.forEach { f ->
                        Row { Text("${f.label}: ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(f.value, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                if (atts.isNotEmpty() && !e.isSensitive) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        atts.forEach { a -> AttachmentThumb(c.repo.store, a, 64.dp) { nav.viewer(a.id) } }
                    }
                }
            }
        }
    }
}
