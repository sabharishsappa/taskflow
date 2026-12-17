package com.sappa.annals.ui.screens

import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.db.EntrySummary
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.EntryCard
import com.sappa.annals.ui.components.asColor
import com.sappa.annals.ui.theme.LocalAnnalsColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private sealed interface TRow {
    data class Year(val year: Int, val count: Int) : TRow
    data class Month(val year: Int, val month: Int, val count: Int) : TRow
    data class Item(val e: EntrySummary, val firstOfDay: Boolean) : TRow
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TimelineScreen(vm: MainViewModel, fullscreen: Boolean, onFullscreen: (Boolean) -> Unit) {
    val nav = LocalNav.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val all by vm.timeline.collectAsStateWithLifecycle()
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val tagMap by vm.tagMap.collectAsStateWithLifecycle()
    var collapsed by rememberSaveable { mutableStateOf(setOf<String>()) }
    val newestFirst = settings.timelineNewestFirst
    val compact = settings.timelineCompact
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val list = all
    val memApp = com.sappa.annals.ui.LocalActivity.current.application as com.sappa.annals.AnnalsApp
    val memories by produceState(emptyList<EntrySummary>(), list?.size, list?.firstOrNull()?.modifiedAt) {
        value = runCatching { com.sappa.annals.reminders.Memories.forDay(memApp) }.getOrDefault(emptyList())
    }
    val rows = remember(list, newestFirst, collapsed) {
        val src = if (newestFirst) list.orEmpty() else list.orEmpty().reversed()
        val out = ArrayList<TRow>()
        src.groupBy { LocalDate.ofEpochDay(it.eventDate).year }.forEach { (year, yearItems) ->
            out += TRow.Year(year, yearItems.size)
            if ("$year" in collapsed) return@forEach
            yearItems.groupBy { LocalDate.ofEpochDay(it.eventDate).monthValue }.forEach { (month, monthItems) ->
                out += TRow.Month(year, month, monthItems.size)
                if ("$year-$month" in collapsed) return@forEach
                var lastDay = Long.MIN_VALUE
                monthItems.forEach { e -> out += TRow.Item(e, e.eventDate != lastDay); lastDay = e.eventDate }
            }
        }
        out
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Timeline", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = { nav.search() }) { Icon(Icons.Outlined.Search, "Search and filter") }
                    IconButton(onClick = { nav.go("reminders") }) { Icon(Icons.Outlined.NotificationsNone, "Reminders") }
                    IconButton(onClick = { vm.launch { vm.c.settings.setNewestFirst(!newestFirst) } }) { Icon(Icons.Outlined.SwapVert, if (newestFirst) "Oldest first" else "Newest first") }
                    IconButton(onClick = { vm.launch { vm.c.settings.setCompact(!compact) } }) { Icon(if (compact) Icons.Outlined.ViewAgenda else Icons.Outlined.ViewStream, "Toggle list density") }
                    IconButton(onClick = {
                        val years = list.orEmpty().map { LocalDate.ofEpochDay(it.eventDate).year }.distinct()
                        collapsed = if (collapsed.isEmpty()) years.map { "$it" }.toSet() else emptySet()
                    }) { Icon(if (collapsed.isEmpty()) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore, "Expand or collapse all") }
                    IconButton(onClick = { onFullscreen(!fullscreen) }) { Icon(if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, "Full screen") }
                },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
        },
        floatingActionButton = {
            if (!fullscreen) Box {
                var menu by remember { mutableStateOf(false) }
                ExtendedFloatingActionButton(
                    onClick = { menu = true },
                    icon = { Icon(Icons.Outlined.Add, null) },
                    text = { Text("New entry") },
                )
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Quick entry") }, leadingIcon = { Icon(Icons.Outlined.Bolt, null) }, onClick = { menu = false; nav.openQuick() })
                    DropdownMenuItem(text = { Text("Full entry") }, leadingIcon = { Icon(Icons.Outlined.EditNote, null) }, onClick = { menu = false; vm.newDraft { nav.editor(it) } })
                }
            }
        },
    ) { pad ->
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> {
                val c = com.sappa.annals.ui.LocalContainer.current
                val app = com.sappa.annals.ui.LocalActivity.current.application as com.sappa.annals.AnnalsApp
                val scope = rememberCoroutineScope()
                EmptyState(
                    Icons.Outlined.Timeline, "Your archive starts here",
                    "Record a doctor visit, a car service or an important decision. Attach the documents and tag it, so you can find the whole history years from now.",
                    Modifier.padding(pad),
                ) {
                    OutlinedButton(onClick = { scope.launch { com.sappa.annals.data.repo.SampleData.insert(c.repo); com.sappa.annals.reminders.ReminderActions.rescheduleAll(app) } }) { Text("Explore with sample entries") }
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                if (memories.isNotEmpty() && !fullscreen) item(key = "memories") {
                    com.sappa.annals.ui.screens.OnThisDayStrip(memories, catMap, onOpen = { nav.entry(it) }, onAll = { nav.go("memories") })
                }
                items(rows, key = { r ->
                    when (r) {
                        is TRow.Year -> "y${r.year}"
                        is TRow.Month -> "m${r.year}-${r.month}"
                        is TRow.Item -> r.e.id
                    }
                }, contentType = { it.javaClass.simpleName }) { r ->
                    when (r) {
                        is TRow.Year -> YearHeader(r.year, r.count, "${r.year}" in collapsed) {
                            collapsed = if ("${r.year}" in collapsed) collapsed - "${r.year}" else collapsed + "${r.year}"
                        }
                        is TRow.Month -> MonthHeader(r.year, r.month, r.count, "${r.year}-${r.month}" in collapsed) {
                            val k = "${r.year}-${r.month}"
                            collapsed = if (k in collapsed) collapsed - k else collapsed + k
                        }
                        is TRow.Item -> TimelineItem(
                            r.e, r.firstOfDay, compact,
                            dateLabel = LocalDate.ofEpochDay(r.e.eventDate).let { d -> "${d.dayOfMonth}" },
                            weekday = LocalDate.ofEpochDay(r.e.eventDate).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
                            card = {
                                EntryCard(
                                    r.e, r.e.categoryId?.let { catMap[it] }, r.e.tagIdList.mapNotNull { tagMap[it] },
                                    settings.dateStyle.format(LocalDate.ofEpochDay(r.e.eventDate)), onClick = { nav.entry(r.e.id) }, compact = compact,
                                    timeText = r.e.eventTime?.let { Dates.formatTime(it, settings.use24h) },
                                )
                            },
                            dotColor = r.e.categoryId?.let { catMap[it]?.color?.asColor() } ?: MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YearHeader(year: Int, count: Int, collapsed: Boolean, onToggle: () -> Unit) {
    val rot by animateFloatAsState(if (collapsed) -90f else 0f, label = "yr")
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onToggle).padding(top = 18.dp, bottom = 6.dp, start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$year", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
        Text("$count ${if (count == 1) "entry" else "entries"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Outlined.ExpandMore, if (collapsed) "Expand" else "Collapse", Modifier.rotate(rot))
    }
}

@Composable
private fun MonthHeader(year: Int, month: Int, count: Int, collapsed: Boolean, onToggle: () -> Unit) {
    val rot by animateFloatAsState(if (collapsed) -90f else 0f, label = "mo")
    val name = java.time.Month.of(month).getDisplayName(TextStyle.FULL, Locale.getDefault())
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onToggle).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name.uppercase(), style = MaterialTheme.typography.labelLarge, color = LocalAnnalsColors.current.gold, modifier = Modifier.weight(1f))
        Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp).rotate(rot), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TimelineItem(
    e: EntrySummary, firstOfDay: Boolean, compact: Boolean, dateLabel: String, weekday: String,
    card: @Composable () -> Unit, dotColor: androidx.compose.ui.graphics.Color,
) {
    val line = LocalAnnalsColors.current.timelineLine
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (firstOfDay) {
                Text(weekday, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                Text(dateLabel, style = MaterialTheme.typography.titleLarge)
            }
        }
        Box(Modifier.width(18.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.width(2.dp).fillMaxHeight().background(line))
            Box(Modifier.padding(top = if (compact) 18.dp else 22.dp).size(10.dp).clip(CircleShape).background(dotColor))
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f).padding(vertical = 5.dp)) { card() }
    }
}
