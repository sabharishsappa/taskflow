package com.sappa.annals.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.time.Dates
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.EntryCard
import com.sappa.annals.ui.theme.LocalAnnalsColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(vm: MainViewModel) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val tagMap by vm.tagMap.collectAsStateWithLifecycle()
    var monthEpoch by rememberSaveable { mutableStateOf(YearMonth.now().let { it.year * 12 + it.monthValue - 1 }) }
    val month = YearMonth.of(monthEpoch / 12, monthEpoch % 12 + 1)
    var selected by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val first = month.atDay(1)
    val last = month.atEndOfMonth()
    val counts by remember(monthEpoch) { c.repo.entries.dayCounts(first.toEpochDay(), last.toEpochDay()) }.collectAsState(emptyList())
    val countMap = counts.associate { it.eventDate to it.count }
    val dayEntries by remember(selected) { c.repo.entries.onDay(selected) }.collectAsState(emptyList())
    val today = LocalDate.now()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calendar", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    TextButton(onClick = {
                        val n = YearMonth.now(); monthEpoch = n.year * 12 + n.monthValue - 1; selected = today.toEpochDay()
                    }) { Text("Today") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { monthEpoch-- }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous month") }
                            AnimatedContent(month, transitionSpec = { fadeIn() togetherWith fadeOut() }, modifier = Modifier.weight(1f), label = "month") { m ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                    Text(m.month.getDisplayName(TextStyle.FULL, Locale.getDefault()), style = MaterialTheme.typography.titleLarge)
                                    Text("${m.year} · ${counts.sumOf { it.count }} entries", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { monthEpoch++ }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next month") }
                        }
                        Spacer(Modifier.height(8.dp))
                        val dows = (0..6).map { DayOfWeek.MONDAY.plus(it.toLong()) }
                        Row(Modifier.fillMaxWidth()) {
                            dows.forEach { d ->
                                Text(d.getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        val lead = (first.dayOfWeek.value - 1)
                        val cells = lead + month.lengthOfMonth()
                        val rows = (cells + 6) / 7
                        for (r in 0 until rows) {
                            Row(Modifier.fillMaxWidth()) {
                                for (col in 0 until 7) {
                                    val dayNum = r * 7 + col - lead + 1
                                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                                        if (dayNum in 1..month.lengthOfMonth()) {
                                            val date = month.atDay(dayNum)
                                            val ed = date.toEpochDay()
                                            val n = countMap[ed] ?: 0
                                            val isSel = ed == selected
                                            val isToday = date == today
                                            Column(
                                                Modifier.fillMaxSize().clip(CircleShape)
                                                    .background(if (isSel) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                                                    .then(if (isToday && !isSel) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                                    .clickable { selected = ed },
                                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                                            ) {
                                                Text(
                                                    "$dayNum", style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (n > 0 || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    repeat(n.coerceAtMost(3)) {
                                                        Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSel) MaterialTheme.colorScheme.onPrimary else LocalAnnalsColors.current.gold))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                val sel = LocalDate.ofEpochDay(selected)
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(settings.dateStyle.format(sel), style = MaterialTheme.typography.titleLarge)
                        Text(Dates.relative(selected).ifEmpty { sel.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { vm.newDraft(date = sel) { nav.editor(it) } }) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add")
                    }
                }
            }
            if (dayEntries.isEmpty()) item {
                Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.EventNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text("Nothing recorded on this day", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(dayEntries, key = { it.id }) { e ->
                EntryCard(
                    e, e.categoryId?.let { catMap[it] }, e.tagIdList.mapNotNull { tagMap[it] },
                    e.eventTime?.let { Dates.formatTime(it, settings.use24h) } ?: "All day", onClick = { nav.entry(e.id) },
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
        }
    }
}
