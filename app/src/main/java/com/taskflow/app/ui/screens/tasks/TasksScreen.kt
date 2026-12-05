package com.taskflow.app.ui.screens.tasks

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.ViewKanban
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TaskViewMode
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.TaskCard
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.Spacing
import com.taskflow.app.ui.theme.TaskflowColors

@Composable
fun TasksScreen(viewModel: MainViewModel, onOpenTask: (Long) -> Unit) {
    val tasks by viewModel.visibleTasks.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val subtasks by viewModel.subtasksByParent.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val savedViews by viewModel.savedViews.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // Title + view switcher
        Row(Modifier.fillMaxWidth().padding(start = Spacing.screen, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tasks", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${tasks.size} ${if (tasks.size == 1) "task" else "tasks"}${if (!filter.isEmpty) " · filtered" else ""}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ViewSwitcher(viewMode) { viewModel.setViewMode(it) }
        }
        Spacer(Modifier.height(12.dp))
        // Search + filter + sort
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.screen), verticalAlignment = Alignment.CenterVertically) {
            SearchField(filter.query, { viewModel.setQuery(it) }, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            ToolbarButton(Icons.Rounded.FilterList, "Filters", badge = filter.activeCount) { showFilters = true }
            Box {
                ToolbarButton(Icons.AutoMirrored.Rounded.Sort, "Sort") { sortMenu = true }
                DropdownMenu(sortMenu, onDismissRequest = { sortMenu = false }) {
                    Text("Sort by", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    SortField.entries.forEach { f ->
                        DropdownMenuItem(
                            text = { Text(f.label) },
                            onClick = { viewModel.setSort(sort.copy(field = f)); sortMenu = false },
                            trailingIcon = { if (sort.field == f) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Ascending") }, leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                        onClick = { viewModel.setSort(sort.copy(ascending = true)); sortMenu = false },
                        trailingIcon = { if (sort.ascending) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) },
                    )
                    DropdownMenuItem(
                        text = { Text("Descending") }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                        onClick = { viewModel.setSort(sort.copy(ascending = false)); sortMenu = false },
                        trailingIcon = { if (!sort.ascending) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) },
                    )
                }
            }
        }
        // Saved views + active filter summary
        if (savedViews.isNotEmpty() || !filter.isEmpty) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.screen),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (filter.activeCount > 0) {
                    SmallChip("Clear filters", selected = false, icon = Icons.Rounded.Close) { viewModel.clearFilters() }
                }
                savedViews.forEach { v ->
                    SmallChip(v.name, selected = v.filter == filter.copy(query = v.filter.query) && filter.activeCount > 0, icon = Icons.Rounded.Bookmark) {
                        viewModel.setFilter(v.filter)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        AnimatedContent(viewMode, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "view", modifier = Modifier.weight(1f)) { mode ->
            if (tasks.isEmpty()) {
                EmptyState(
                    Icons.Rounded.SearchOff,
                    if (filter.isEmpty) "No tasks yet" else "No matching tasks",
                    if (filter.isEmpty) "Create a task with the + button." else "Try a different search or clear your filters.",
                    action = if (!filter.isEmpty) ({ TextButton(onClick = { viewModel.clearFilters(); viewModel.setQuery("") }) { Text("Clear all filters") } }) else null,
                )
            } else when (mode) {
                TaskViewMode.LIST -> TaskList(tasks, subtasks, viewModel, onOpenTask)
                TaskViewMode.BOARD -> KanbanBoard(tasks, onOpenTask, onToggle = { viewModel.toggleComplete(it) }, onMove = { t, s -> viewModel.setStatus(t, s) })
                TaskViewMode.TIMELINE -> TimelineView(tasks, onOpenTask, onToggle = { viewModel.toggleComplete(it) })
            }
        }
    }

    if (showFilters) {
        FilterSheet(
            initial = filter,
            categories = categories,
            savedViews = savedViews,
            onApply = { viewModel.setFilter(it) },
            onSaveView = { name, f -> viewModel.setFilter(f); viewModel.saveCurrentView(name) },
            onDeleteView = { viewModel.deleteView(it) },
            onDismiss = { showFilters = false },
        )
    }
}

@Composable
private fun TaskList(tasks: List<TaskItem>, subtasks: Map<Long, List<TaskItem>>, viewModel: MainViewModel, onOpenTask: (Long) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(setOf<Long>()) }
    LazyColumn(
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 96.dp, top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tasks, key = { it.id }) { task ->
            SwipeableTask(
                task = task,
                onComplete = { viewModel.toggleComplete(task) },
                onDelete = { viewModel.delete(task) },
                modifier = Modifier.animateItem(),
            ) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    TaskCard(
                        task = task,
                        onClick = { onOpenTask(task.id) },
                        onToggleComplete = { viewModel.toggleComplete(task) },
                        subtasks = subtasks[task.id].orEmpty(),
                        expanded = task.id in expanded,
                        onExpandToggle = { expanded = if (task.id in expanded) expanded - task.id else expanded + task.id },
                        onToggleSubtask = { viewModel.toggleComplete(it) },
                        onSubtaskClick = { onOpenTask(it.id) },
                        onLongClick = { menu = true },
                    )
                    TaskQuickMenu(menu, onDismiss = { menu = false }, task = task, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun TaskQuickMenu(expanded: Boolean, onDismiss: () -> Unit, task: TaskItem, viewModel: MainViewModel) {
    DropdownMenu(expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text(if (task.isCompleted) "Mark as not completed" else "Complete") }, leadingIcon = { Icon(Icons.Rounded.Done, null) },
            onClick = { viewModel.toggleComplete(task); onDismiss() })
        DropdownMenuItem(text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { viewModel.duplicate(task); onDismiss() })
        DropdownMenuItem(text = { Text("Archive") }, leadingIcon = { Icon(Icons.Rounded.Archive, null) }, onClick = { viewModel.setArchived(task, true); onDismiss() })
        DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { viewModel.delete(task); onDismiss() })
    }
}

@Composable
private fun SwipeableTask(
    task: TaskItem,
    onComplete: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> { onComplete(); false }
                SwipeToDismissBoxValue.EndToStart -> { onDelete(); true }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
        positionalThreshold = { it * 0.35f },
    )
    val success = TaskflowColors.extended.success
    val danger = TaskflowColors.extended.danger
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            val dir = state.dismissDirection
            val color = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> success
                SwipeToDismissBoxValue.EndToStart -> danger
                else -> Color.Transparent
            }
            Box(
                Modifier.fillMaxSize().clip(MaterialTheme.shapes.large).background(color.copy(alpha = 0.15f)).padding(horizontal = 20.dp),
                contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd) Icon(Icons.Rounded.Done, if (task.isCompleted) "Reopen" else "Complete", tint = success)
                else if (dir == SwipeToDismissBoxValue.EndToStart) Icon(Icons.Rounded.Delete, "Delete", tint = danger)
            }
        },
    ) { content() }
}

@Composable
private fun ViewSwitcher(current: TaskViewMode, onSelect: (TaskViewMode) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(3.dp),
    ) {
        listOf(
            TaskViewMode.LIST to Icons.AutoMirrored.Rounded.ViewList,
            TaskViewMode.BOARD to Icons.Rounded.ViewKanban,
            TaskViewMode.TIMELINE to Icons.Rounded.Timeline,
        ).forEach { (mode, icon) ->
            val selected = mode == current
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onSelect(mode) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, "${mode.label} view", tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "Search tasks") {
    val focus = LocalFocusManager.current
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close, "Clear search", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).clip(RoundedCornerShape(10.dp)).clickable { onChange("") },
            )
        }
    }
}

@Composable
fun ToolbarButton(icon: ImageVector, description: String, badge: Int = 0, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        if (badge > 0) {
            BadgedBox(badge = { Badge(containerColor = MaterialTheme.colorScheme.primary) { Text(badge.toString()) } }) {
                Icon(icon, description, tint = MaterialTheme.colorScheme.primary)
            }
        } else Icon(icon, description, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SmallChip(text: String, selected: Boolean, icon: ImageVector? = null, color: Color? = null, onClick: () -> Unit) {
    val accent = color ?: MaterialTheme.colorScheme.primary
    Row(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Suppress("unused")
private fun TaskFilter.hasClosedStatuses() = statuses.any { it == TaskStatus.COMPLETED || it == TaskStatus.CANCELLED }
