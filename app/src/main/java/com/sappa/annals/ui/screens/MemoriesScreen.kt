package com.sappa.annals.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.AnnalsApp
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.data.db.EntrySummary
import com.sappa.annals.reminders.Memories
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.EntryCard
import com.sappa.annals.ui.components.LabeledSwitchRow
import com.sappa.annals.ui.components.TimePickerDialog
import com.sappa.annals.ui.components.asColor
import com.sappa.annals.ui.components.categoryIcon
import com.sappa.annals.ui.theme.LocalAnnalsColors
import java.time.LocalDate

/** Horizontal "On this day" strip shown at the top of the timeline. */
@Composable
fun OnThisDayStrip(items: List<EntrySummary>, catMap: Map<String, CategoryEntity>, onOpen: (String) -> Unit, onAll: () -> Unit) {
    val gold = LocalAnnalsColors.current.gold
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp), tint = gold)
            Spacer(Modifier.width(8.dp))
            Text("On this day", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onAll) { Text("See all") }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
            items(items, key = { "mem" + it.id }) { e ->
                val cat = e.categoryId?.let { catMap[it] }
                Surface(
                    onClick = { onOpen(e.id) }, shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder),
                    modifier = Modifier.width(220.dp),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(Memories.label(Memories.yearsAgo(e)).uppercase(), style = MaterialTheme.typography.labelSmall, color = gold)
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background((cat?.color?.asColor() ?: MaterialTheme.colorScheme.outline).copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                                Icon(categoryIcon(cat?.icon), null, Modifier.size(16.dp), tint = cat?.color?.asColor() ?: MaterialTheme.colorScheme.outline)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (e.isSensitive) "Private entry" else e.title.ifBlank { "Untitled entry" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(LocalDate.ofEpochDay(e.eventDate).year.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun MemoriesScreen(vm: MainViewModel) {
    val nav = LocalNav.current
    val app = LocalActivity.current.application as AnnalsApp
    val settings by vm.settings.collectAsStateWithLifecycle()
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val tagMap by vm.tagMap.collectAsStateWithLifecycle()
    var day by remember { mutableStateOf(LocalDate.now()) }
    var pickTime by remember { mutableStateOf(false) }
    val items by produceState<List<EntrySummary>?>(null, day) { value = Memories.forDay(app, day) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    SubScaffold("On this day") { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { day = day.minusDays(1) }) { Text("‹ Previous day") }
                    Text(com.sappa.annals.core.time.DateStyle.LONG.format(day).substringBeforeLast(' '), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    TextButton(onClick = { day = day.plusDays(1) }) { Text("Next day ›") }
                }
                if (day != LocalDate.now()) TextButton(onClick = { day = LocalDate.now() }) { Text("Back to today") }
                Spacer(Modifier.height(8.dp))
            }
            val list = items
            when {
                list == null -> {}
                list.isEmpty() -> item {
                    EmptyState(Icons.Outlined.History, "No memories for this date", "Entries you recorded on this day in earlier years will appear here.")
                }
                else -> list.groupBy { day.year - LocalDate.ofEpochDay(it.eventDate).year }.forEach { (years, group) ->
                    item(key = "h$years") {
                        Text(Memories.label(years).uppercase(), style = MaterialTheme.typography.labelMedium, color = LocalAnnalsColors.current.gold, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
                    }
                    items(group, key = { it.id }) { e ->
                        EntryCard(
                            e, e.categoryId?.let { catMap[it] }, e.tagIdList.mapNotNull { tagMap[it] },
                            settings.dateStyle.format(LocalDate.ofEpochDay(e.eventDate)), onClick = { nav.entry(e.id) },
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(24.dp))
                LabeledSwitchRow(
                    "Daily notification",
                    "On days with memories, get one quiet notification at ${Dates.formatTime(settings.memoriesTime, settings.use24h)}. The text hides private entries.",
                    settings.memoriesEnabled,
                    { on ->
                        if (on && Build.VERSION.SDK_INT >= 33) perm.launch(Manifest.permission.POST_NOTIFICATIONS)
                        vm.launch { app.container.settings.setMemories(on); Memories.apply(app) }
                    },
                )
                if (settings.memoriesEnabled) TextButton(onClick = { pickTime = true }) { Text("Change time") }
            }
        }
    }
    if (pickTime) TimePickerDialog(settings.memoriesTime, settings.use24h, { t -> vm.launch { app.container.settings.setMemoriesTime(t); Memories.apply(app) } }, { pickTime = false })
}
