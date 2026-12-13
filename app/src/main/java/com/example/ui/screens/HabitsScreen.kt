package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.domain.HabitStreakInfo
import com.example.domain.ScheduleEngine
import com.example.ui.components.CadenceCard
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.ChoiceChip
import com.example.ui.components.RoundIconButton
import com.example.ui.components.ScreenTitle
import com.example.ui.components.StreakFlame
import com.example.ui.components.contentOn
import com.example.ui.theme.LocalCadenceColors

@Composable
fun HabitsScreen(
    activities: List<ActivityEntity>,
    categories: List<CategoryEntity>,
    streaks: Map<Long, HabitStreakInfo>,
    use24HourFormat: Boolean,
    onCreateNew: () -> Unit,
    onEditActivity: (ActivityEntity) -> Unit,
    onStatusChange: (ActivityEntity, ActivityStatus) -> Unit,
    onDeletePermanently: (ActivityEntity) -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (CategoryEntity) -> Unit,
    onStreakClick: (HabitStreakInfo) -> Unit,
    onLoadStarterRoutine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCadenceColors.current
    var statusFilter by remember { mutableStateOf<ActivityStatus?>(null) }
    var query by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<ActivityEntity?>(null) }

    val filtered = remember(activities, statusFilter, query) {
        activities.filter {
            (statusFilter == null || ActivityStatus.fromName(it.status) == statusFilter) &&
                (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true))
        }
    }
    val byCategory = remember(filtered, categories) {
        val order = categories.sortedBy { it.sortOrder }
        val grouped = filtered.groupBy { it.categoryId }
        val known = order.mapNotNull { cat -> grouped[cat.id]?.let { cat to it } }
        val orphans = grouped.filterKeys { id -> order.none { it.id == id } }.values.flatten()
        known to orphans
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("habits_list"),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "title") {
                ScreenTitle(eyebrow = "Your library", title = "Routines") {
                    RoundIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Add routine",
                        onClick = onCreateNew,
                        container = ext.accent,
                        tint = contentOn(ext.accent),
                        modifier = Modifier.testTag("habits_add")
                    )
                }
            }

            item(key = "stats") {
                val active = activities.count { ActivityStatus.fromName(it.status) == ActivityStatus.ACTIVE }
                val paused = activities.count { ActivityStatus.fromName(it.status) == ActivityStatus.PAUSED }
                val stopped = activities.count { ActivityStatus.fromName(it.status) == ActivityStatus.DISCONTINUED }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CountTile("$active", "Active", ext.completed, Modifier.weight(1f))
                    CountTile("$paused", "Paused", ext.pending, Modifier.weight(1f))
                    CountTile("$stopped", "Ended", ext.skipped, Modifier.weight(1f))
                }
            }

            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search routines") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = ext.card,
                        focusedContainerColor = ext.card,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = ext.accent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("habits_search")
                )
            }

            item(key = "filters") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("All", statusFilter == null, { statusFilter = null })
                    ActivityStatus.entries.forEach { st ->
                        ChoiceChip(
                            text = if (st == ActivityStatus.DISCONTINUED) "Ended" else st.label,
                            selected = statusFilter == st,
                            onClick = { statusFilter = st }
                        )
                    }
                }
            }

            if (activities.isEmpty()) {
                item(key = "empty") {
                    CadenceCard(contentPadding = PaddingValues(26.dp)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No routines yet", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Create your first one, or load a ready-made starter pack across four categories.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChoiceChip("Create routine", true, onCreateNew)
                                ChoiceChip("Starter pack", false, onLoadStarterRoutine)
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                item(key = "none") {
                    Text(
                        "No routines match this view.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            val (groups, orphans) = byCategory
            groups.forEach { (cat, list) ->
                item(key = "cat_${cat.id}") {
                    CategoryHeader(cat, list.size, onEdit = { onEditCategory(cat) })
                }
                item(key = "cat_items_${cat.id}") {
                    CadenceCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                        list.forEachIndexed { i, act ->
                            HabitRow(
                                activity = act,
                                categoryName = cat.name,
                                streak = streaks[act.id],
                                use24 = use24HourFormat,
                                onEdit = { onEditActivity(act) },
                                onStatusChange = { onStatusChange(act, it) },
                                onDelete = { confirmDelete = act },
                                onStreakClick = onStreakClick
                            )
                            if (i != list.lastIndex) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 72.dp)
                                        .height(1.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                )
                            }
                        }
                    }
                }
            }
            if (orphans.isNotEmpty()) {
                item(key = "orphans") {
                    CadenceCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                        orphans.forEach { act ->
                            HabitRow(act, "General", streaks[act.id], use24HourFormat, { onEditActivity(act) }, { onStatusChange(act, it) }, { confirmDelete = act }, onStreakClick)
                        }
                    }
                }
            }

            item(key = "add_category") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onAddCategory)
                        .testTag("habits_add_category"),
                    shape = RoundedCornerShape(20.dp),
                    color = ext.accentSoft
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Rounded.Add, null, tint = ext.accent)
                        Spacer(Modifier.width(6.dp))
                        Text("New category", style = MaterialTheme.typography.titleSmall, color = ext.accent)
                    }
                }
            }
            item(key = "footnote") {
                Text(
                    "Ended routines keep their history in Insights. Delete removes a routine and its records for good.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
        }
    }

    confirmDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text("Deleting permanently removes its past records from analytics. Choose \"Discontinue\" instead if you want to keep its completion history.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePermanently(target)
                        confirmDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun CountTile(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    CadenceCard(modifier = modifier, contentPadding = PaddingValues(16.dp)) {
        Text(value, style = MaterialTheme.typography.headlineLarge, color = color)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CategoryHeader(cat: CategoryEntity, count: Int, onEdit: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(ColorPalette.colorFromArgb(cat.colorArgb))
        )
        Spacer(Modifier.width(10.dp))
        Text(cat.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Text("$count", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = onEdit) {
            Icon(Icons.Rounded.Edit, contentDescription = "Edit ${cat.name}", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HabitRow(
    activity: ActivityEntity,
    categoryName: String,
    streak: HabitStreakInfo?,
    use24: Boolean,
    onEdit: () -> Unit,
    onStatusChange: (ActivityStatus) -> Unit,
    onDelete: () -> Unit,
    onStreakClick: (HabitStreakInfo) -> Unit
) {
    val ext = LocalCadenceColors.current
    val st = ActivityStatus.fromName(activity.status)
    var menu by remember { mutableStateOf(false) }
    val time = if (activity.isFlexibleTime) "Anytime" else DateTimeUtil.formatTime(activity.scheduledHour, activity.scheduledMinute, use24)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
            .testTag("habit_row_${activity.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            CategoryIconBadge(activity.iconKey, activity.colorArgb, size = 44.dp, iconSize = 22.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                activity.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (st == ActivityStatus.ACTIVE) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "${ScheduleEngine.formatFrequencySummary(activity)} · $time",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (st != ActivityStatus.ACTIVE) {
                Spacer(Modifier.height(4.dp))
                val c = if (st == ActivityStatus.PAUSED) ext.pending else ext.skipped
                Surface(shape = CircleShape, color = c.copy(alpha = 0.14f)) {
                    Text(
                        if (st == ActivityStatus.PAUSED) "Paused" else "Discontinued",
                        style = MaterialTheme.typography.labelSmall,
                        color = c,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
        if (streak != null && streak.isDailyRecurring && st == ActivityStatus.ACTIVE) {
            StreakFlame(streakInfo = streak, onClick = { onStreakClick(streak) })
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.testTag("habit_menu_${activity.id}")) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Options for ${activity.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Edit") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = { menu = false; onEdit() }
                )
                if (st == ActivityStatus.ACTIVE) {
                    DropdownMenuItem(
                        text = { Text("Pause") },
                        leadingIcon = { Icon(Icons.Rounded.PauseCircleOutline, null) },
                        onClick = { menu = false; onStatusChange(ActivityStatus.PAUSED) }
                    )
                    DropdownMenuItem(
                        text = { Text("Discontinue") },
                        leadingIcon = { Icon(Icons.Rounded.StopCircle, null) },
                        onClick = { menu = false; onStatusChange(ActivityStatus.DISCONTINUED) }
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Resume") },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                        onClick = { menu = false; onStatusChange(ActivityStatus.ACTIVE) }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Delete permanently", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { menu = false; onDelete() }
                )
            }
        }
    }
}
