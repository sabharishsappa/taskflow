package com.taskflow.app.ui.screens.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.Activity
import com.taskflow.app.domain.ActivityGroup
import com.taskflow.app.domain.CompletionFilter
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Grouping
import com.taskflow.app.ui.components.CompletionCheck
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors

/** Which activity the editor sheet shows: null = closed, id 0 = new activity. */
private const val NEW_ACTIVITY = 0L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    pendingTaskId: Long?,
    onPendingTaskConsumed: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editorId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { m ->
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(m.text, actionLabel = if (m.undo != null) "Undo" else null, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) m.undo?.invoke()
        }
    }
    // Opened from a reminder notification.
    LaunchedEffect(pendingTaskId) {
        if (pendingTaskId != null) { editorId = pendingTaskId; onPendingTaskConsumed() }
    }
    NotificationPermissionOnce()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editorId = NEW_ACTIVITY },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Rounded.Add, "Add activity") }
        },
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Activities", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            subtitle(state.filter.completion, state.visibleCount, state.pendingCount),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showFilters = true }) {
                        BadgedBox(badge = { if (state.filter.activeCount > 0) Badge { Text(state.filter.activeCount.toString()) } }) {
                            Icon(Icons.Rounded.FilterList, "Filters")
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More options") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Categories") }, onClick = { menu = false; onOpenCategories() })
                            DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; onOpenSettings() })
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Grouping.entries.forEachIndexed { i, g ->
                        SegmentedButton(
                            selected = state.grouping == g, onClick = { viewModel.setGrouping(g) },
                            shape = SegmentedButtonDefaults.itemShape(i, Grouping.entries.size),
                            icon = {},
                        ) { Text("By ${g.label.lowercase()}") }
                    }
                }
                if (!state.filter.isDefault) ActiveFilters(state, viewModel, onEdit = { showFilters = true })
                Spacer(Modifier.height(6.dp))
            }
        },
    ) { pad ->
        when {
            !state.loaded -> Box(Modifier.fillMaxSize().padding(pad))
            state.groups.isEmpty() -> Box(Modifier.fillMaxSize().padding(pad)) {
                if (state.filter.isDefault) {
                    EmptyState(Icons.Rounded.TaskAlt, "All caught up", "No pending activities. Tap + to add one.")
                } else {
                    EmptyState(Icons.Rounded.SearchOff, "Nothing matches", "Try a different filter.") {
                        FilledTonalButton(onClick = viewModel::clearFilters) { Text("Clear filters") }
                    }
                }
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
            ) {
                state.groups.forEach { group ->
                    item(key = "h-${group.key}", contentType = "header") { GroupHeader(group) }
                    items(group.items, key = { "${group.key}-${it.id}" }, contentType = { "row" }) { a ->
                        SwipeRow(
                            onDelete = { viewModel.delete(a) },
                        ) {
                            ActivityRow(
                                a, showCategories = state.grouping == Grouping.DATE || a.categories.size > 1,
                                onToggle = { viewModel.toggleComplete(a) },
                                onClick = { editorId = a.id },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilters) {
        FilterSheet(
            filter = state.filter, categories = state.categories,
            onChange = viewModel::setFilter, onClear = viewModel::clearFilters, onDismiss = { showFilters = false },
        )
    }
    editorId?.let { id ->
        val existing = if (id == NEW_ACTIVITY) null else activities.firstOrNull { it.id == id }
        if (id != NEW_ACTIVITY && existing == null) {
            // Deleted or not loaded yet; wait for data, close if it never appears.
            LaunchedEffect(id, activities) { if (activities.isNotEmpty()) editorId = null }
        } else {
            EditorSheet(
                existing = existing,
                categories = state.categories,
                viewModel = viewModel,
                onDismiss = { editorId = null },
            )
        }
    }
}

private fun subtitle(c: CompletionFilter, visible: Int, pending: Int): String = when (c) {
    CompletionFilter.PENDING -> if (visible == pending) plural(pending, "pending") else "$visible of $pending pending"
    CompletionFilter.COMPLETED -> plural(visible, "completed")
    CompletionFilter.ALL -> "$visible shown · $pending pending"
}

private fun plural(n: Int, word: String) = "$n $word"

@Composable
private fun NotificationPermissionOnce() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (!asked && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun ActiveFilters(state: com.taskflow.app.ui.state.MainUiState, viewModel: MainViewModel, onEdit: () -> Unit) {
    val f = state.filter
    val formats = LocalFormats.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (f.completion != CompletionFilter.PENDING) {
            FilterTag(f.completion.label, onClick = onEdit) { viewModel.setFilter(f.copy(completion = CompletionFilter.PENDING)) }
        }
        if (f.dateFrom != null || f.dateTo != null) {
            FilterTag(rangeLabel(f.dateFrom, f.dateTo) { formats.date(it) }, onClick = onEdit) { viewModel.setFilter(f.copy(dateFrom = null, dateTo = null)) }
        }
        state.categories.filter { it.id in f.categoryIds }.forEach { c ->
            FilterTag(c.name, color = c.color.asColor(), onClick = onEdit) { viewModel.setFilter(f.copy(categoryIds = f.categoryIds - c.id)) }
        }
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
        Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick).padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (color != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Icon(
            Icons.Rounded.Close, "Remove filter $text", tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(start = 2.dp).size(18.dp).clip(CircleShape).clickable(onClick = onRemove).padding(2.dp),
        )
    }
}

@Composable
private fun GroupHeader(group: ActivityGroup) {
    val color = if (group.overdue) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (group.color != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(group.color.asColor())); Spacer(Modifier.width(8.dp)) }
        Text(group.title.uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color)
        Spacer(Modifier.width(6.dp))
        Text(group.items.size.toString(), style = MaterialTheme.typography.labelMedium, color = color.copy(alpha = 0.7f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        if (v == SwipeToDismissBoxValue.EndToStart) onDelete()
        false // the row disappears from the list on its own; an undo brings it back fresh
    })
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        modifier = Modifier.padding(vertical = 3.dp),
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium).background(TaskflowColors.extended.danger.copy(alpha = 0.14f)).padding(end = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = TaskflowColors.extended.danger) }
        },
    ) { content() }
}

@Composable
fun ActivityRow(a: Activity, showCategories: Boolean, onToggle: () -> Unit, onClick: () -> Unit) {
    val formats = LocalFormats.current
    val overdue = DateUtils.isOverdue(a)
    val danger = TaskflowColors.extended.danger
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .then(if (overdue) Modifier.background(danger.copy(alpha = 0.06f)) else Modifier)
            .padding(start = 2.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
            .semantics { contentDescription = "Activity ${a.title}" + if (overdue) ", overdue" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompletionCheck(checked = a.completed, onToggle = onToggle, color = if (overdue) danger else MaterialTheme.colorScheme.primary, size = 22.dp)
        Spacer(Modifier.width(2.dp))
        Column(Modifier.weight(1f).alpha(if (a.completed) 0.55f else 1f)) {
            Text(
                a.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textDecoration = if (a.completed) TextDecoration.LineThrough else null,
            )
            val due = formats.due(a.dueDate, a.dueTime)
            val hasMeta = due != null || a.reminderAt != null || a.repeats || (showCategories && a.categories.isNotEmpty())
            if (hasMeta) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (due != null) {
                        Text(
                            if (overdue) "Overdue · $due" else due, style = MaterialTheme.typography.labelMedium,
                            color = if (overdue) danger else muted, fontWeight = if (overdue) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                        )
                    }
                    if (a.reminderAt != null && !a.completed) {
                        val past = a.reminderAt <= System.currentTimeMillis()
                        Icon(
                            Icons.Rounded.NotificationsNone, if (past) "Reminder passed" else "Reminder set",
                            tint = if (past) muted.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = if (due != null) 6.dp else 0.dp).size(14.dp),
                        )
                    }
                    if (a.repeats) Icon(Icons.Rounded.Repeat, "Repeats", tint = muted, modifier = Modifier.padding(start = 4.dp).size(14.dp))
                    if (showCategories && a.categories.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        CategoryChips(a, Modifier.weight(1f, fill = false))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChips(a: Activity, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        a.categories.forEach { c ->
            val col = c.color.asColor()
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).background(col.copy(alpha = 0.13f)).padding(horizontal = 6.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(col))
                Spacer(Modifier.width(4.dp))
                Text(c.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}
