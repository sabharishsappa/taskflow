package com.taskflow.app.ui.screens.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.Activity
import com.taskflow.app.domain.ActivityGroup
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.CompletionFilter
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Grouping
import com.taskflow.app.ui.components.CompletionCheck
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.state.MainUiState
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Which activity the editor sheet shows: null = closed, id 0 = new activity. */
private const val NEW_ACTIVITY = 0L

/** How long a just-ticked row stays visible so the check animation can be seen. */
private const val COMPLETE_DELAY_MS = 420L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var editorId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val completing = remember { mutableStateMapOf<Long, Boolean>() }
    val listState = rememberLazyListState()

    fun haptic() {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK)
    }
    fun complete(a: Activity) {
        if (a.completed) { viewModel.toggleComplete(a); return }
        if (completing.containsKey(a.id)) return
        haptic()
        completing[a.id] = true
        scope.launch {
            delay(COMPLETE_DELAY_MS)
            viewModel.toggleComplete(a)
            delay(800)
            completing.remove(a.id)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { m ->
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(m.text, actionLabel = if (m.undo != null) "Undo" else null, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) m.undo?.invoke()
        }
    }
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
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 1.dp),
            ) { Icon(Icons.Rounded.Add, "Add activity", Modifier.size(28.dp)) }
        },
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Activities", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, lineHeight = 36.sp))
                        Text(summary(state), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilterButton(state.filter.activeCount) { showFilters = true }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, "More options") }
                        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(14.dp)) {
                            DropdownMenuItem(text = { Text("Categories") }, onClick = { menu = false; onOpenCategories() })
                            DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; onOpenSettings() })
                        }
                    }
                }
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)) {
                    GroupingToggle(state.grouping) { viewModel.setGrouping(it) }
                    if (!state.filter.isDefault) ActiveFilters(state, viewModel, onEdit = { showFilters = true })
                }
                // Hairline appears once the list scrolls under the header.
                val scrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
                HorizontalDivider(thickness = 0.5.dp, color = if (scrolled) MaterialTheme.colorScheme.outlineVariant else Color.Transparent)
            }
        },
    ) { pad ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
        ) {
            if (state.loaded && state.groups.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    if (state.filter.isDefault) {
                        EmptyState(Icons.Rounded.WbSunny, "You're all caught up", "Nothing pending. Tap + to add an activity.")
                    } else {
                        EmptyState(Icons.Rounded.SearchOff, "Nothing matches", "Try a different filter.") {
                            FilledTonalButton(onClick = viewModel::clearFilters) { Text("Clear filters") }
                        }
                    }
                }
            }
            state.groups.forEach { group ->
                stickyHeader(key = "h-${group.key}", contentType = "header") { GroupHeader(group) }
                itemsIndexed(group.items, key = { _, a -> "${group.key}-${a.id}" }, contentType = { _, _ -> "row" }) { i, a ->
                    val shape = rowShape(i, group.items.size)
                    Column(Modifier.animateItem()) {
                        SwipeRow(shape, completed = a.completed, onComplete = { complete(a) }, onDelete = { viewModel.delete(a) }) {
                            ActivityRow(
                                a,
                                checked = a.completed || completing.containsKey(a.id),
                                showCategories = state.grouping == Grouping.DATE || a.categories.size > 1,
                                shape = shape,
                                onToggle = { complete(a) },
                                onClick = { editorId = a.id },
                            )
                        }
                        if (i < group.items.lastIndex) {
                            HorizontalDivider(
                                Modifier.background(MaterialTheme.colorScheme.surface).padding(start = 50.dp),
                                thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                }
                item(key = "s-${group.key}", contentType = "spacer") { Spacer(Modifier.height(18.dp)) }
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
            LaunchedEffect(id, activities) { if (activities.isNotEmpty()) editorId = null }
        } else {
            EditorSheet(existing = existing, categories = state.categories, viewModel = viewModel, onDismiss = { editorId = null })
        }
    }
}

private fun summary(s: MainUiState): String {
    val day = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))
    val count = when (s.filter.completion) {
        CompletionFilter.PENDING -> if (s.visibleCount == s.pendingCount) "${s.pendingCount} pending" else "${s.visibleCount} of ${s.pendingCount} pending"
        CompletionFilter.COMPLETED -> "${s.visibleCount} completed"
        CompletionFilter.ALL -> "${s.visibleCount} shown"
    }
    return "$day · $count"
}

private fun rowShape(index: Int, size: Int): Shape {
    val r = 16.dp
    return when {
        size == 1 -> RoundedCornerShape(r)
        index == 0 -> RoundedCornerShape(topStart = r, topEnd = r)
        index == size - 1 -> RoundedCornerShape(bottomStart = r, bottomEnd = r)
        else -> RoundedCornerShape(0.dp)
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

/** Compact two-option switch with a sliding indicator. */
@Composable
private fun GroupingToggle(selected: Grouping, onSelect: (Grouping) -> Unit) {
    val options = Grouping.entries
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)).padding(3.dp)
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * options.indexOf(selected), spring(dampingRatio = 0.85f, stiffness = 700f), label = "toggle")
        Box(
            Modifier.offset(x = x).width(w).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
        )
        Row(Modifier.fillMaxSize()) {
            options.forEach { g ->
                val on = g == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).clickable { onSelect(g) }
                        .semantics { contentDescription = "By ${g.label.lowercase()}" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "By ${g.label.lowercase()}", style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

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
private fun ActiveFilters(state: MainUiState, viewModel: MainViewModel, onEdit: () -> Unit) {
    val f = state.filter
    val formats = LocalFormats.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp),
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

@Composable
private fun GroupHeader(group: ActivityGroup) {
    val color = if (group.overdue) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (group.color != null) { Box(Modifier.size(9.dp).clip(CircleShape).background(group.color.asColor())); Spacer(Modifier.width(8.dp)) }
        Text(group.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = color)
        Spacer(Modifier.width(6.dp))
        Text(group.items.size.toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(shape: Shape, completed: Boolean, onComplete: () -> Unit, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        positionalThreshold = { it * 0.35f },
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                SwipeToDismissBoxValue.StartToEnd -> onComplete()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false // the list removes the row itself; returning false lets it spring back if it stays
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = !completed,
        backgroundContent = {
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val c = if (toEnd) TaskflowColors.extended.success else TaskflowColors.extended.danger
            Box(
                Modifier.fillMaxSize().clip(shape).background(c).padding(horizontal = 22.dp),
                contentAlignment = if (toEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(if (toEnd) Icons.Rounded.Check else Icons.Rounded.DeleteOutline, if (toEnd) "Complete" else "Delete", tint = Color.White)
            }
        },
    ) { content() }
}

@Composable
fun ActivityRow(a: Activity, checked: Boolean, showCategories: Boolean, shape: Shape, onToggle: () -> Unit, onClick: () -> Unit) {
    val formats = LocalFormats.current
    val overdue = !checked && DateUtils.isOverdue(a)
    val danger = TaskflowColors.extended.danger
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val categoryColor = a.categories.firstOrNull()?.color?.asColor()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp)
            .semantics { contentDescription = "Activity ${a.title}" + if (overdue) ", overdue" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompletionCheck(
            checked = checked, onToggle = onToggle, size = 22.dp,
            color = when { overdue -> danger; categoryColor != null -> categoryColor; else -> MaterialTheme.colorScheme.primary },
        )
        Column(Modifier.weight(1f).alpha(if (a.completed) 0.55f else 1f)) {
            Text(
                a.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textDecoration = if (checked) TextDecoration.LineThrough else null,
                color = if (checked) muted else MaterialTheme.colorScheme.onSurface,
            )
            val due = formats.due(a.dueDate, a.dueTime)
            val cats = if (showCategories) a.categories else emptyList()
            val reminderAhead = a.reminderAt != null && !a.completed && a.reminderAt > System.currentTimeMillis()
            if (due != null || reminderAhead || a.repeats || cats.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (due != null) {
                        Text(
                            if (overdue) "Overdue · $due" else due, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            color = if (overdue) danger else muted, fontWeight = if (overdue) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                    if (reminderAhead) Icon(Icons.Rounded.NotificationsNone, "Reminder set", tint = muted, modifier = Modifier.padding(start = 6.dp).size(13.dp))
                    if (a.repeats) Icon(Icons.Rounded.Repeat, "Repeats", tint = muted, modifier = Modifier.padding(start = 5.dp).size(13.dp))
                    if (cats.isNotEmpty()) {
                        if (due != null || a.repeats || reminderAhead) Spacer(Modifier.width(10.dp))
                        CategoryMarks(cats.take(2), extra = cats.size - 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryMarks(cats: List<Category>, extra: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cats.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(c.color.asColor()))
                Spacer(Modifier.width(4.dp))
                Text(c.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (extra > 0) Text("+$extra", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
