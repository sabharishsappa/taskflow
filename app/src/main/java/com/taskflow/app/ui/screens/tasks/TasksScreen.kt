package com.taskflow.app.ui.screens.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.Grouping
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.SavedView
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskView
import com.taskflow.app.ui.components.DeleteTaskDialog
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.MenuRow
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.components.color
import com.taskflow.app.ui.components.rememberCompletionController
import com.taskflow.app.ui.components.taskGroups
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.state.TasksUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun TasksScreen(viewModel: MainViewModel, onOpenTask: (Long) -> Unit, bottomPadding: androidx.compose.ui.unit.Dp, onOpenMenu: () -> Unit = {}) {
    val state by viewModel.tasksState.collectAsStateWithLifecycle()
    val controller = rememberCompletionController()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<TaskItem?>(null) }
    var deleting by remember { mutableStateOf<TaskItem?>(null) }
    var saveViewDialog by remember { mutableStateOf(false) }
    var removeView by remember { mutableStateOf<SavedView?>(null) }
    val listState = rememberLazyListState()
    val q = state.query

    fun requestDelete(t: TaskItem) { if (t.repeats && !t.completed) deleting = t else viewModel.delete(t) }

    Column(Modifier.fillMaxSize()) {
        // ------------------------------------------------------------ header
        Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenMenu) { Icon(Icons.Rounded.Menu, "Menu") }
                Text(
                    title(state), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp, lineHeight = 34.sp),
                    maxLines = 1, modifier = Modifier.weight(1f).padding(start = 2.dp),
                )
                IconButton(onClick = { searching = !searching; if (!searching) viewModel.setSearch("") }) {
                    Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, if (searching) "Close search" else "Search")
                }
                SortMenu(state, viewModel, onSaveView = { saveViewDialog = true })
                FilterButton(q.filter.activeCount) { showFilters = true }
            }
            DateGroupingLine(state) { viewModel.toggleDateGrouping() }
            AnimatedVisibility(searching, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                SearchField(q.search, viewModel::setSearch)
            }
            if (q.view != TaskView.ALL || state.activeSavedView != null) {
                val name = state.savedViews.firstOrNull { it.id == state.activeSavedView }?.name ?: q.view.label
                ShowingBanner(name) { viewModel.setView(TaskView.ALL) }
            }
            CompactFilters(state, viewModel)
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
                val f = q.filter
                if (f.dateFrom != null || f.dateTo != null || f.statuses.isNotEmpty() || f.recurring != null || f.timings.isNotEmpty()) {
                    ActiveFilters(state, viewModel, onEdit = { showFilters = true })
                }
            }
            val scrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            HorizontalDivider(thickness = 0.5.dp, color = if (scrolled) MaterialTheme.colorScheme.outlineVariant else Color.Transparent)
        }

        // ------------------------------------------------------------ list
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("task_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomPadding + 96.dp),
        ) {
            if (state.loaded && state.groups.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    when {
                        !q.filter.isEmpty || q.search.isNotBlank() -> EmptyState(Icons.Rounded.SearchOff, "Nothing matches", "Try a different search or filter.") {
                            FilledTonalButton(onClick = viewModel::clearFilters) { Text("Clear all") }
                        }
                        q.view == TaskView.COMPLETED -> EmptyState(Icons.Rounded.WbSunny, "No completed tasks yet", "Finished tasks are kept here with the date you completed them.")
                        else -> EmptyState(Icons.Rounded.WbSunny, "You're all caught up", "Nothing here. Tap + to add a task.")
                    }
                }
            }
            taskGroups(
                state.groups, controller,
                showCategories = { q.grouping != Grouping.CATEGORY || it.items.any { t -> t.categories.size > 1 } },
                onComplete = { viewModel.complete(it) },
                onOpen = { onOpenTask(it.id) },
                onDelete = ::requestDelete,
                onLongPress = { actionsFor = it },
                onToggleSubtask = { st, d -> viewModel.toggleSubtask(st.id, d) },
            )
        }
    }

    if (showFilters) {
        FilterSheet(
            filter = q.filter, categories = state.categories,
            onChange = viewModel::setFilter, onClear = viewModel::clearFilters, onDismiss = { showFilters = false },
        )
    }
    actionsFor?.let { t ->
        TaskActionsSheet(t, viewModel, onDismiss = { actionsFor = null }, onOpen = { onOpenTask(t.id) }, onDelete = { requestDelete(t) })
    }
    deleting?.let { t ->
        DeleteTaskDialog(t, onDismiss = { deleting = null }) { scope -> deleting = null; viewModel.delete(t, scope) }
    }
    if (saveViewDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saveViewDialog = false },
            title = { Text("Save view") },
            text = {
                Column {
                    Text(
                        "Keeps the current list, search, filters, sort and grouping as a chip you can tap later.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(name, { name = it.take(40) }, singleLine = true, placeholder = { Text("Name, e.g. Work this week") })
                }
            },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { viewModel.saveCurrentView(name); saveViewDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { saveViewDialog = false }) { Text("Cancel") } },
        )
    }
    removeView?.let { v ->
        AlertDialog(
            onDismissRequest = { removeView = null },
            title = { Text("Remove \"${v.name}\"?") },
            text = { Text("Only the saved view is removed. Your tasks aren't affected.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteSavedView(v.id); removeView = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removeView = null }) { Text("Cancel") } },
        )
    }
}

private fun title(s: TasksUiState): String =
    s.savedViews.firstOrNull { it.id == s.activeSavedView }?.name ?: if (s.query.view == TaskView.ALL) "Tasks" else s.query.view.label

/** The date line doubles as the group switch: tap it to group the list by date or show it as one list. */
@Composable
private fun DateGroupingLine(state: TasksUiState, onToggle: () -> Unit) {
    val grouped = state.query.grouping == Grouping.DATE
    val label = when (state.query.grouping) { Grouping.DATE -> "Grouped by date"; Grouping.CATEGORY -> "Grouped by category"; Grouping.NONE -> "Ungrouped" }
    Row(
        Modifier.padding(start = 14.dp, end = 16.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Date, $label. Tap to " + if (grouped) "ungroup" else "group by date" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CalendarToday, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(summary(state), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp))
                .background(if (grouped) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (grouped) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore, null, modifier = Modifier.size(14.dp),
                tint = if (grouped) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(3.dp))
            Text(
                if (grouped) "Grouped" else "Ungrouped", style = MaterialTheme.typography.labelMedium,
                color = if (grouped) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ShowingBanner(name: String, onClose: () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Showing: $name", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Back to all tasks", modifier = Modifier.size(18.dp)) }
    }
}

/** Category, priority and schedule as compact multi-select dropdowns on one line. */
@Composable
private fun CompactFilters(state: TasksUiState, viewModel: MainViewModel) {
    val f = state.query.filter
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val cats = state.categories.filter { it.id in f.categoryIds }
        DropFilter(
            "Category", when { cats.isEmpty() -> null; cats.size == 1 -> cats.first().name; else -> "${cats.first().name} +${cats.size - 1}" },
            dot = cats.firstOrNull()?.color?.asColor(), onClear = viewModel::clearCategories,
        ) {
            state.categories.forEach { c ->
                CheckRow(c.name, c.id in f.categoryIds, state.categoryCounts[c.id], dot = c.color.asColor()) { viewModel.toggleCategory(c.id) }
            }
        }
        val pr = Priority.entries.sortedByDescending { it.rank }.filter { it in f.priorities }
        DropFilter(
            "Priority", when { pr.isEmpty() -> null; pr.size == 1 -> pr.first().label; else -> pr.joinToString(", ") { it.label } },
            onClear = viewModel::clearPriorities,
        ) {
            Priority.entries.sortedByDescending { it.rank }.forEach { p ->
                CheckRow(p.label, p in f.priorities, state.priorityCounts[p], flag = p.color() ?: MaterialTheme.colorScheme.onSurfaceVariant) { viewModel.togglePriority(p) }
            }
        }
        DropFilter(
            "Schedule", when (f.scheduled) { true -> "Scheduled"; false -> "Unscheduled"; null -> null },
            onClear = { viewModel.setScheduled(null) },
        ) {
            CheckRow("All", f.scheduled == null, state.scheduledCount + state.unscheduledCount, radio = true) { viewModel.setScheduled(null) }
            CheckRow("Scheduled", f.scheduled == true, state.scheduledCount, radio = true) { viewModel.setScheduled(true) }
            CheckRow("Unscheduled", f.scheduled == false, state.unscheduledCount, radio = true) { viewModel.setScheduled(false) }
        }
    }
}

@Composable
private fun DropFilter(
    label: String, value: String?, dot: Color? = null, onClear: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val active = value != null
    Box {
        Row(
            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                .background(if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface)
                .clickable { open = true }.padding(start = 14.dp, end = 8.dp)
                .semantics(mergeDescendants = true) { contentDescription = "$label filter" + (value?.let { ", $it" } ?: "") },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fg = if (active) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
            if (dot != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(6.dp)) }
            Text(value ?: label, style = MaterialTheme.typography.labelLarge, color = fg, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            Icon(Icons.Rounded.ExpandMore, null, tint = fg.copy(alpha = 0.7f), modifier = Modifier.padding(start = 2.dp).size(18.dp))
        }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp), modifier = Modifier.width(240.dp)) {
            content()
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onClear() }, enabled = active) { Text("Clear") }
                TextButton(onClick = { open = false }) { Text("Done") }
            }
        }
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, count: Int?, dot: Color? = null, flag: Color? = null, radio: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Option $text" + if (checked) ", selected" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = MaterialTheme.colorScheme.primary
        Box(
            Modifier.size(20.dp).clip(if (radio) CircleShape else RoundedCornerShape(6.dp))
                .background(if (checked) c else Color.Transparent)
                .then(if (checked) Modifier else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, if (radio) CircleShape else RoundedCornerShape(6.dp))),
            contentAlignment = Alignment.Center,
        ) { if (checked) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp)) }
        Spacer(Modifier.width(12.dp))
        if (dot != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(8.dp)) }
        if (flag != null) { Icon(Icons.Rounded.Flag, null, tint = flag, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (count != null && count > 0) Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Categories in one scrollable row. Several can be selected at once; "All" clears the selection. */
@Composable
private fun CategoryRow(state: TasksUiState, viewModel: MainViewModel) {
    val selected = state.query.filter.categoryIds
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectChip("All categories", null, selected.isEmpty(), onClick = viewModel::clearCategories)
        state.categories.forEach { c ->
            SelectChip(
                c.name, state.categoryCounts[c.id], c.id in selected, dot = c.color.asColor(),
                description = "Filter category ${c.name}",
            ) { viewModel.toggleCategory(c.id) }
        }
    }
}

/** Priorities in the second row, also multi-select. */
@Composable
private fun PriorityRow(state: TasksUiState, viewModel: MainViewModel) {
    val selected = state.query.filter.priorities
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectChip("All priorities", null, selected.isEmpty(), onClick = viewModel::clearPriorities)
        Priority.entries.sortedByDescending { it.rank }.forEach { p ->
            SelectChip(
                p.label, state.priorityCounts[p], p in selected, flag = p.color() ?: MaterialTheme.colorScheme.onSurfaceVariant,
                description = "Filter priority ${p.label}",
            ) { viewModel.togglePriority(p) }
        }
    }
}

@Composable
private fun SelectChip(
    label: String, count: Int?, selected: Boolean, dot: Color? = null, flag: Color? = null, description: String? = null, onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface
    val fg = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = (description ?: label) + if (selected) ", selected" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected && (dot != null || flag != null)) {
            Icon(Icons.Rounded.Check, null, tint = fg, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(5.dp))
        } else if (dot != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(7.dp))
        } else if (flag != null) {
            Icon(Icons.Rounded.Flag, null, tint = flag, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(5.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
        if (count != null && count > 0) {
            Spacer(Modifier.width(6.dp))
            Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.6f))
        }
    }
}

private fun summary(s: TasksUiState): String {
    val day = LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, d MMM"))
    val pending = s.counts[TaskView.ALL] ?: 0
    val overdue = s.counts[TaskView.OVERDUE] ?: 0
    return "$day · $pending pending" + if (overdue > 0) " · $overdue overdue" else ""
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Search titles, notes and subtasks", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("search"),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close, "Clear search", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp).clip(CircleShape).clickable { onChange("") }.padding(4.dp),
            )
        }
    }
}

@Composable
private fun SortMenu(state: TasksUiState, viewModel: MainViewModel, onSaveView: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort and views") }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(14.dp)) {
            Text(
                "Sort by", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            SortField.entries.forEach { s ->
                MenuRow(s.label, selected = state.query.sort == s) { viewModel.setSort(s); open = false }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text(
                "Group by", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Grouping.entries.forEach { g ->
                MenuRow(if (g == Grouping.NONE) "No groups" else g.label, selected = state.query.grouping == g) { viewModel.setGrouping(g); open = false }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuRow("Save current view…", leading = Icons.Rounded.BookmarkAdd) { open = false; onSaveView() }
        }
    }
}

@Composable
private fun FilterButton(active: Int, onClick: () -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick) {
            Icon(
                Icons.Rounded.Tune, if (active > 0) "Filters, $active active" else "Filters",
                tint = if (active > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (active > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = 10.dp).size(8.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

/** Compact segmented switch with a sliding indicator. */
@Composable
fun GroupingToggle(selected: Grouping, onSelect: (Grouping) -> Unit) {
    val options = Grouping.entries
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)).padding(3.dp)
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * options.indexOf(selected), spring(dampingRatio = 0.85f, stiffness = 700f), label = "toggle")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface))
        Row(Modifier.fillMaxSize()) {
            options.forEach { g ->
                val on = g == selected
                val label = if (g == Grouping.NONE) "No groups" else "By ${g.label.lowercase()}"
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).clickable { onSelect(g) }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveFilters(state: TasksUiState, viewModel: MainViewModel, onEdit: () -> Unit) {
    val f = state.query.filter
    val formats = LocalFormats.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (f.dateFrom != null || f.dateTo != null) {
            FilterTag(rangeLabel(f.dateFrom, f.dateTo) { formats.date(it) }, onClick = onEdit) { viewModel.setFilter(f.copy(dateFrom = null, dateTo = null)) }
        }
        f.statuses.forEach { s -> FilterTag(s.label, onClick = onEdit) { viewModel.setFilter(f.copy(statuses = f.statuses - s)) } }
        f.recurring?.let { r -> FilterTag(if (r) "Repeating" else "One-time", onClick = onEdit) { viewModel.setFilter(f.copy(recurring = null)) } }
        f.timings.forEach { t -> FilterTag(t.label, onClick = onEdit) { viewModel.setFilter(f.copy(timings = f.timings - t)) } }
        Text(
            "Clear all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = viewModel::clearFilters).padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

fun rangeLabel(from: Long?, to: Long?, fmt: (Long) -> String): String = when {
    from != null && to != null && from == to -> fmt(from)
    from != null && to != null -> "${fmt(from)} – ${fmt(to)}"
    from != null -> "From ${fmt(from)}"
    to != null -> "Until ${fmt(to)}"
    else -> "Any date"
}

@Composable
private fun FilterTag(text: String, color: Color? = null, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (color != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        Icon(
            Icons.Rounded.Close, "Remove filter $text", tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp).size(20.dp).clip(CircleShape).clickable(onClick = onRemove).padding(3.dp),
        )
    }
}
