package com.sappa.annals.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.db.EntrySummary
import com.sappa.annals.data.db.ReminderEntity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.EntryCard
import com.sappa.annals.ui.components.SectionHeader
import com.sappa.annals.ui.components.TagPill
import com.sappa.annals.ui.components.relativeOrDate
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: MainViewModel) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val app = com.sappa.annals.ui.LocalActivity.current.application as com.sappa.annals.AnnalsApp
    val settings by vm.settings.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val accessed by vm.accessed.collectAsStateWithLifecycle()
    val pinned by vm.pinned.collectAsStateWithLifecycle()
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val reminders by vm.activeReminders.collectAsStateWithLifecycle()
    val tagCounts by vm.tagCounts.collectAsStateWithLifecycle()
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val tagMap by vm.tagMap.collectAsStateWithLifecycle()
    val count by vm.entryCount.collectAsStateWithLifecycle()
    val timeline by vm.timeline.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val now = System.currentTimeMillis()
    val upcoming = reminders.sortedBy { it.snoozedUntil ?: it.triggerAt }.take(4)
    val dueCount = reminders.count { (it.snoozedUntil ?: it.triggerAt) <= now }

    @Composable
    fun entry(e: EntrySummary) = EntryCard(
        e, e.categoryId?.let { catMap[it] }, e.tagIdList.mapNotNull { tagMap[it] },
        relativeOrDate(e.eventDate) { settings.dateStyle.format(it) }, onClick = { nav.entry(e.id) },
        modifier = Modifier.padding(bottom = 10.dp),
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = nav.openQuick,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("New entry") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 110.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()).uppercase(),
                            style = MaterialTheme.typography.labelMedium, color = LocalAnnalsColors.current.gold,
                        )
                        Text(today.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())), style = MaterialTheme.typography.displaySmall)
                        Text("${today.year} · ${count} ${if (count == 1) "entry" else "entries"} in your archive", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { nav.go("reminders") }) {
                        BadgedBox(badge = { if (dueCount > 0) Badge { Text("$dueCount") } }) {
                            Icon(if (dueCount > 0) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone, "Reminders")
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Surface(
                    onClick = { nav.search() },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text("Search entries, tags, documents…", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(16.dp))
                QuickAddCard(onQuick = nav.openQuick, onFull = { vm.newDraft { nav.editor(it) } })
            }

            if (timeline != null && timeline!!.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Outlined.AutoStories, "Your archive starts here",
                        "Record a doctor visit, a car service or an important decision. Attach the documents and tag it, so you can find the whole history years from now.",
                    ) {
                        OutlinedButton(onClick = { scope.launch { com.sappa.annals.data.repo.SampleData.insert(c.repo); com.sappa.annals.reminders.ReminderActions.rescheduleAll(app) } }) { Text("Explore with sample entries") }
                    }
                }
            }

            if (upcoming.isNotEmpty()) {
                item { SectionHeader("Upcoming reminders", action = "All", onAction = { nav.go("reminders") }) }
                items(upcoming, key = { "r" + it.id }) { r -> ReminderRow(r, settings.use24h) { r.entryId?.let { nav.entry(it) } ?: nav.go("reminders") } }
            }
            if (pinned.isNotEmpty()) {
                item { SectionHeader("Pinned") }
                items(pinned.take(5), key = { "p" + it.id }) { entry(it) }
            }
            if (drafts.isNotEmpty()) {
                item { SectionHeader("Drafts", action = "See all", onAction = { nav.go("list/drafts") }) }
                items(drafts.take(3), key = { "d" + it.id }) { e ->
                    EntryCard(e, e.categoryId?.let { catMap[it] }, emptyList(), "Edited " + relativeMillis(e.modifiedAt), onClick = { nav.editor(e.id) }, compact = true, modifier = Modifier.padding(bottom = 8.dp))
                }
            }
            val topTags = tagCounts.filter { it.entryCount > 0 }.sortedByDescending { it.entryCount }.take(10)
            if (topTags.isNotEmpty()) {
                item {
                    SectionHeader("Frequently used tags", action = "All tags", onAction = { nav.tab("tags") })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        topTags.forEach { t ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TagPill(t.toTag(), onClick = { nav.tag(t.id) })
                            }
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item { SectionHeader("Recently added", action = "Timeline", onAction = { nav.tab("timeline") }) }
                items(recent, key = { "n" + it.id }) { entry(it) }
            }
            val accessedOnly = accessed.filter { a -> recent.none { it.id == a.id } }.take(4)
            if (accessedOnly.isNotEmpty()) {
                item { SectionHeader("Recently viewed") }
                items(accessedOnly, key = { "a" + it.id }) { e ->
                    EntryCard(e, e.categoryId?.let { catMap[it] }, emptyList(), relativeOrDate(e.eventDate) { settings.dateStyle.format(it) }, onClick = { nav.entry(e.id) }, compact = true, modifier = Modifier.padding(bottom = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun QuickAddCard(onQuick: () -> Unit, onFull: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = colors.primary, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(colors.onPrimary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.EditNote, null, tint = colors.onPrimary)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Record an event", style = MaterialTheme.typography.titleLarge, color = colors.onPrimary)
                    Text("Capture it now, add documents any time", style = MaterialTheme.typography.bodySmall, color = colors.onPrimary.copy(alpha = 0.8f))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onQuick, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = colors.onPrimary, contentColor = colors.primary)) {
                    Icon(Icons.Outlined.Bolt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Quick entry")
                }
                FilledTonalButton(onClick = onFull, colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = colors.onPrimary.copy(alpha = 0.16f), contentColor = colors.onPrimary)) {
                    Text("Full entry")
                }
            }
        }
    }
}

@Composable
fun ReminderRow(r: ReminderEntity, use24h: Boolean, onClick: () -> Unit) {
    val due = r.snoozedUntil ?: r.triggerAt
    val overdue = due <= System.currentTimeMillis()
    val zdt = Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault())
    val dateLabel = relativeOrDate(zdt.toLocalDate().toEpochDay()) { it.format(DateTimeFormatter.ofPattern("d MMM yyyy")) }
    Surface(
        onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, if (overdue) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else LocalAnnalsColors.current.cardBorder),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(zdt.format(DateTimeFormatter.ofPattern("MMM")).uppercase(), style = MaterialTheme.typography.labelSmall, color = if (overdue) MaterialTheme.colorScheme.error else LocalAnnalsColors.current.gold)
                Text("${zdt.dayOfMonth}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(r.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text(
                    (if (overdue) "Due · " else "") + "$dateLabel · ${Dates.formatTime(zdt.hour * 60 + zdt.minute, use24h)}" +
                        (if (r.recurrence != "NONE") " · repeats" else ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

fun relativeMillis(ms: Long): String {
    val d = (System.currentTimeMillis() - ms) / 60_000
    return when {
        d < 1 -> "just now"
        d < 60 -> "$d min ago"
        d < 60 * 24 -> "${d / 60} h ago"
        d < 60 * 24 * 7 -> "${d / (60 * 24)} days ago"
        else -> Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("d MMM yyyy"))
    }
}
