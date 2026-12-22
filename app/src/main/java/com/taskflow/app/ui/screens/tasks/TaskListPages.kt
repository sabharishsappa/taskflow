package com.taskflow.app.ui.screens.tasks

import com.taskflow.app.ui.components.SelectRow
import com.taskflow.app.ui.components.Choice
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Grouping
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskLogic
import com.taskflow.app.domain.TaskQuery
import com.taskflow.app.domain.TaskView
import com.taskflow.app.ui.components.DeleteTaskDialog
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.rememberCompletionController
import com.taskflow.app.ui.components.taskGroups
import com.taskflow.app.ui.screens.categories.CategoryBadge
import com.taskflow.app.ui.state.MainViewModel

/** Tasks of one category, pending or completed, grouped by date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryTasksScreen(viewModel: MainViewModel, categoryId: Long, onBack: () -> Unit, onOpenTask: (Long) -> Unit, onAdd: () -> Unit) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val category = categories.firstOrNull { it.id == categoryId }
    var completed by rememberSaveable { mutableStateOf(false) }
    if (category == null) { LaunchedEffect(categories) { if (categories.isNotEmpty()) onBack() }; return }
    val view = if (completed) TaskView.COMPLETED else TaskView.ALL
    val items = TaskLogic.apply(tasks, TaskQuery(view = view, filter = TaskFilter(categoryIds = setOf(categoryId))))
    val groups = TaskLogic.group(items, Grouping.DATE, categories, view)
    ListPage(
        viewModel, groups = groups, onBack = onBack, onOpenTask = onOpenTask, onAdd = onAdd,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(category, 30.dp); Spacer(Modifier.width(12.dp)); Text(category.name, style = MaterialTheme.typography.titleLarge)
            }
        },
        header = {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface)) {
                SelectRow(Icons.Rounded.Inbox, "Show", listOf(Choice(false, "Pending tasks"), Choice(true, "Completed tasks")), completed, { completed = it })
            }
        },
        empty = { EmptyState(Icons.Rounded.Inbox, if (completed) "Nothing completed yet" else "No pending tasks", "Tasks in ${category.name} appear here.") },
    )
}

/** Archived tasks: hidden from every list and from reminders, kept for reference. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(viewModel: MainViewModel, onBack: () -> Unit, onOpenTask: (Long) -> Unit) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val items = TaskLogic.apply(tasks, TaskQuery(view = TaskView.ARCHIVED))
    val groups = TaskLogic.group(items, Grouping.NONE, categories, TaskView.ARCHIVED)
    ListPage(
        viewModel, groups, onBack, onOpenTask, onAdd = null,
        title = { Text("Archive", style = MaterialTheme.typography.titleLarge) },
        header = {
            Text(
                "Archived tasks are hidden from lists and send no reminders. Long-press a task to unarchive it.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
            )
        },
        empty = { EmptyState(Icons.Rounded.Archive, "Archive is empty", "Archive tasks you want to keep but not see every day.") },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListPage(
    viewModel: MainViewModel, groups: List<com.taskflow.app.domain.TaskGroup>, onBack: () -> Unit, onOpenTask: (Long) -> Unit, onAdd: (() -> Unit)?,
    title: @Composable () -> Unit, header: @Composable () -> Unit, empty: @Composable () -> Unit,
) {
    val controller = rememberCompletionController()
    var actionsFor by remember { mutableStateOf<TaskItem?>(null) }
    var deleting by remember { mutableStateOf<TaskItem?>(null) }
    fun requestDelete(t: TaskItem) { if (t.repeats && !t.completed) deleting = t else viewModel.delete(t) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = title,
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            if (onAdd != null) FloatingActionButton(
                onClick = onAdd, shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Rounded.Add, "Add task", Modifier.size(28.dp)) }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            header()
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp)) {
                if (groups.isEmpty()) item(key = "empty") { empty() }
                taskGroups(
                    groups, controller, showCategories = { true },
                    onComplete = { viewModel.complete(it) }, onOpen = { onOpenTask(it.id) },
                    onDelete = ::requestDelete, onLongPress = { actionsFor = it },
                    onToggleSubtask = { st, d -> viewModel.toggleSubtask(st.id, d) },
                )
            }
        }
    }
    actionsFor?.let { t -> TaskActionsSheet(t, viewModel, onDismiss = { actionsFor = null }, onOpen = { onOpenTask(t.id) }, onDelete = { requestDelete(t) }) }
    deleting?.let { t -> DeleteTaskDialog(t, onDismiss = { deleting = null }) { s -> deleting = null; viewModel.delete(t, s) } }
}

/** Two- or three-option switch used on secondary pages. */
@Composable
fun SimpleToggle(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)).padding(3.dp)
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * selected, label = "toggle")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface))
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).clickable { onSelect(i) }
                        .semantics { contentDescription = label + if (i == selected) ", selected" else "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (i == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
