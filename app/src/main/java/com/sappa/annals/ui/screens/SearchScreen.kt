package com.sappa.annals.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.sqlite.db.SimpleSQLiteQuery
import com.sappa.annals.core.query.EntryFilter
import com.sappa.annals.core.query.EntryQuery
import com.sappa.annals.data.db.EntrySummary
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.DatePickerSheet
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.EntryCard
import com.sappa.annals.ui.components.LabeledSwitchRow
import com.sappa.annals.ui.components.TagPill
import com.sappa.annals.ui.components.relativeOrDate
import kotlinx.coroutines.delay
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(vm: MainViewModel, initialTags: String, initialCategory: String) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val tagMap by vm.tagMap.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var filter by remember {
        mutableStateOf(
            EntryFilter(
                tagIds = initialTags.split(',').filter { it.isNotBlank() }.toSet(),
                categoryIds = setOfNotNull(initialCategory.takeIf { it.isNotBlank() }),
            ),
        )
    }
    var results by remember { mutableStateOf<List<EntrySummary>?>(null) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val terms = remember(filter.text) { EntryQuery.terms(filter.text) }

    LaunchedEffect(Unit) { if (initialTags.isBlank() && initialCategory.isBlank()) runCatching { delay(200); focus.requestFocus() } }
    LaunchedEffect(filter) {
        delay(180)
        val q = EntryQuery.build(filter)
        results = runCatching { c.repo.entries.summaries(SimpleSQLiteQuery(q.sql, q.args.toTypedArray())) }.getOrDefault(emptyList())
    }

    Scaffold { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                OutlinedTextField(
                    value = filter.text, onValueChange = { filter = filter.copy(text = it) },
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    placeholder = { Text("Titles, descriptions, tags, files, 2023…") }, singleLine = true,
                    shape = RoundedCornerShape(50),
                    trailingIcon = { if (filter.text.isNotEmpty()) IconButton(onClick = { filter = filter.copy(text = "") }) { Icon(Icons.Outlined.Close, "Clear") } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = {}),
                )
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = { showFilters = true }) {
                    BadgedBox(badge = { if (filter.activeFilterCount > 0) Badge { Text("${filter.activeFilterCount}") } }) { Icon(Icons.Outlined.Tune, "Filters") }
                }
            }
            // Active filters, removable at a glance.
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (filter.fromEpochDay != null || filter.toEpochDay != null) InputChip(true, { filter = filter.copy(fromEpochDay = null, toEpochDay = null) }, label = {
                    Text("${filter.fromEpochDay?.let { settings.dateStyle.format(LocalDate.ofEpochDay(it)) } ?: "…"} – ${filter.toEpochDay?.let { settings.dateStyle.format(LocalDate.ofEpochDay(it)) } ?: "…"}")
                }, trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) })
                filter.year?.let { y -> InputChip(true, { filter = filter.copy(year = null, month = null) }, label = { Text(if (filter.month != null) "${java.time.Month.of(filter.month!!).name.lowercase().replaceFirstChar { it.uppercase() }} $y" else "$y") }, trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) }) }
                filter.categoryIds.forEach { id -> catMap[id]?.let { cat -> InputChip(true, { filter = filter.copy(categoryIds = filter.categoryIds - id) }, label = { Text(cat.name) }, trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) }) } }
                filter.tagIds.forEach { id -> tagMap[id]?.let { t -> InputChip(true, { filter = filter.copy(tagIds = filter.tagIds - id) }, label = { Text("#" + t.name) }, trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) }) } }
                if (filter.tagIds.size > 1) AssistChip(onClick = { filter = filter.copy(matchAllTags = !filter.matchAllTags) }, label = { Text(if (filter.matchAllTags) "Match all tags" else "Match any tag") })
                if (filter.withAttachments) InputChip(true, { filter = filter.copy(withAttachments = false) }, label = { Text("With attachments") }, trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) })
                if (filter.modifiedSinceMillis != null) InputChip(true, { filter = filter.copy(modifiedSinceMillis = null) }, label = { Text("Recently modified") }, trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) })
                if (filter.favoritesOnly) InputChip(true, { filter = filter.copy(favoritesOnly = false) }, label = { Text("Favourites") }, trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) })
                if (filter.includeArchived) InputChip(true, { filter = filter.copy(includeArchived = false) }, label = { Text("Including archived") }, trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) })
                if (filter.activeFilterCount == 0) {
                    AssistChip(onClick = { filter = filter.copy(withAttachments = true) }, label = { Text("Has attachments") })
                    AssistChip(onClick = { filter = filter.copy(modifiedSinceMillis = System.currentTimeMillis() - 30L * 86_400_000) }, label = { Text("Modified in last 30 days") })
                    AssistChip(onClick = { filter = filter.copy(year = LocalDate.now().year) }, label = { Text("This year") })
                    AssistChip(onClick = { filter = filter.copy(favoritesOnly = true) }, label = { Text("Favourites") })
                }
            }
            HorizontalDivider()
            val r = results
            when {
                r == null -> {}
                filter.isEmpty && !filter.includeArchived -> RecentTagsHint(vm) { id -> filter = filter.copy(tagIds = setOf(id)) }
                r.isEmpty() -> EmptyState(Icons.Outlined.SearchOff, "No matches", "Try fewer words, a different spelling, or remove a filter.")
                else -> LazyColumn(contentPadding = PaddingValues(16.dp)) {
                    item {
                        Text("${r.size}${if (r.size >= 2000) "+" else ""} ${if (r.size == 1) "result" else "results"}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 10.dp))
                    }
                    items(r, key = { it.id }) { e ->
                        EntryCard(
                            e, e.categoryId?.let { catMap[it] }, e.tagIdList.mapNotNull { tagMap[it] },
                            relativeOrDate(e.eventDate) { settings.dateStyle.format(it) }, onClick = { nav.entry(e.id) },
                            highlightTerms = terms, modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                }
            }
        }
    }

    if (showFilters) FilterSheet(vm, filter, onApply = { filter = it }, onDismiss = { showFilters = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentTagsHint(vm: MainViewModel, onTag: (String) -> Unit) {
    val tags by vm.tagCounts.collectAsStateWithLifecycle()
    Column(Modifier.padding(20.dp)) {
        Text("Browse by tag", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.sortedByDescending { it.entryCount }.take(20).forEach { t -> TagPill(t.toTag(), onClick = { onTag(t.id) }) }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Search looks through titles, descriptions, notes, custom fields, tags, categories, attachment names, locations and dates (try “2023”, “March” or “2023-03”).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(vm: MainViewModel, initial: EntryFilter, onApply: (EntryFilter) -> Unit, onDismiss: () -> Unit) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val tags by vm.tagCounts.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var f by remember { mutableStateOf(initial) }
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }
    val thisYear = LocalDate.now().year
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { f = EntryFilter(text = f.text) }) { Text("Reset") }
            }
            Label("Date range")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickFrom = true }) { Text(f.fromEpochDay?.let { "From " + settings.dateStyle.format(LocalDate.ofEpochDay(it)) } ?: "From…") }
                OutlinedButton(onClick = { pickTo = true }) { Text(f.toEpochDay?.let { "To " + settings.dateStyle.format(LocalDate.ofEpochDay(it)) } ?: "To…") }
            }
            Label("Year")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (thisYear downTo thisYear - 15).forEach { y -> FilterChip(f.year == y, { f = if (f.year == y) f.copy(year = null, month = null) else f.copy(year = y) }, label = { Text("$y") }) }
            }
            if (f.year != null) {
                Label("Month")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..12).forEach { m ->
                        FilterChip(f.month == m, { f = f.copy(month = if (f.month == m) null else m) }, label = { Text(java.time.Month.of(m).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())) })
                    }
                }
            }
            Label("Category")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { cat ->
                    val sel = cat.id in f.categoryIds
                    FilterChip(sel, { f = f.copy(categoryIds = if (sel) f.categoryIds - cat.id else f.categoryIds + cat.id) }, label = { Text(cat.name) })
                }
            }
            Label("Tags")
            if (f.tagIds.size > 1) {
                SingleChoiceSegmentedButtonRow(Modifier.padding(bottom = 8.dp)) {
                    SegmentedButton(f.matchAllTags, { f = f.copy(matchAllTags = true) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("All selected") }
                    SegmentedButton(!f.matchAllTags, { f = f.copy(matchAllTags = false) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Any selected") }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { t ->
                    val sel = t.id in f.tagIds
                    FilterChip(sel, { f = f.copy(tagIds = if (sel) f.tagIds - t.id else f.tagIds + t.id) }, label = { Text("${t.name} · ${t.entryCount}") })
                }
            }
            Spacer(Modifier.height(8.dp))
            LabeledSwitchRow("Only entries with attachments", null, f.withAttachments, { f = f.copy(withAttachments = it) })
            LabeledSwitchRow("Recently modified (30 days)", "Sorted by last change", f.modifiedSinceMillis != null, { f = f.copy(modifiedSinceMillis = if (it) System.currentTimeMillis() - 30L * 86_400_000 else null) })
            LabeledSwitchRow("Favourites only", null, f.favoritesOnly, { f = f.copy(favoritesOnly = it) })
            LabeledSwitchRow("Include archived entries", null, f.includeArchived, { f = f.copy(includeArchived = it) })
            Label("Order")
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(f.newestFirst, { f = f.copy(newestFirst = true) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Newest first") }
                SegmentedButton(!f.newestFirst, { f = f.copy(newestFirst = false) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Oldest first") }
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = { onApply(f); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("Show results") }
        }
    }
    if (pickFrom) DatePickerSheet(f.fromEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now().minusYears(1), { f = f.copy(fromEpochDay = it.toEpochDay()) }, { pickFrom = false })
    if (pickTo) DatePickerSheet(f.toEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now(), { f = f.copy(toEpochDay = it.toEpochDay()) }, { pickTo = false })
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}
