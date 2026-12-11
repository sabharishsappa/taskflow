package com.taskflow.app.ui.screens.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.Category
import com.taskflow.app.ui.components.CategoryIcons
import com.taskflow.app.ui.components.MenuRow
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors

@Composable
fun CategoriesScreen(viewModel: MainViewModel, onOpenCategory: (Long) -> Unit, bottomPadding: Dp, onBack: (() -> Unit)? = null) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Category?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    val counts = remember(tasks) {
        tasks.filter { !it.completed && !it.archived }.flatMap { t -> t.categories.map { it.id } }.groupingBy { it }.eachCount()
    }
    val uncategorised = tasks.count { !it.completed && !it.archived && it.categories.isEmpty() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 4.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.padding(end = 4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            }
            Column(Modifier.weight(1f)) {
                Text("Categories", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, lineHeight = 36.sp))
                Text("${categories.size} categories", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { creating = true }) { Icon(Icons.Rounded.Add, "New category") }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding + 96.dp),
        ) {
            item {
                TfCard(contentPadding = 0.dp) {
                    Column {
                        categories.forEachIndexed { i, c ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            CategoryRow(c, counts[c.id] ?: 0, onClick = { onOpenCategory(c.id) }, onEdit = { editing = c }, onDelete = { deleting = c })
                        }
                    }
                }
            }
            item {
                Text(
                    (if (uncategorised > 0) "$uncategorised pending tasks have no category. " else "") +
                        "Each category keeps its colour everywhere: task rows, filters, calendar dots and groups.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, top = 12.dp, end = 6.dp),
                )
            }
        }
    }

    if (creating || editing != null) {
        CategoryEditorDialog(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { name, color, icon ->
                val e = editing
                if (e == null) viewModel.createCategory(name, color, icon) else viewModel.updateCategory(e.id, name, color, icon)
                creating = false; editing = null
            },
        )
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${c.name}\"?") },
            text = { Text("Tasks are kept. They just lose this category.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteCategory(c.id); deleting = null }) { Text("Delete", color = TaskflowColors.extended.danger) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun CategoryBadge(c: Category, size: Dp = 36.dp) {
    val col = c.color.asColor()
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(col.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
        Icon(CategoryIcons.get(c.icon), null, tint = col, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
private fun CategoryRow(c: Category, pending: Int, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 14.dp, end = 0.dp, top = 8.dp, bottom = 8.dp)
            .semantics { contentDescription = "Category ${c.name}, $pending pending" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(c)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(if (pending == 0) "No pending tasks" else if (pending == 1) "1 pending" else "$pending pending",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Options for ${c.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(14.dp)) {
                MenuRow("Edit", leading = Icons.Rounded.Edit) { menu = false; onEdit() }
                MenuRow("Delete", leading = Icons.Rounded.DeleteOutline, color = TaskflowColors.extended.danger) { menu = false; onDelete() }
            }
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.padding(end = 10.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorDialog(initial: Category?, onDismiss: () -> Unit, onSave: (String, Long, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var color by remember { mutableStateOf(initial?.color ?: TaskflowColors.palette.first()) }
    var icon by remember { mutableStateOf(initial?.icon ?: "category") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New category" else "Edit category") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    name, { name = it.take(24) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(CategoryIcons.get(icon), null, tint = color.asColor()) },
                )
                Spacer(Modifier.height(16.dp))
                Text("Colour", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskflowColors.palette.forEach { c ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(c.asColor()).clickable { color = c }
                                .then(if (c == color) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .semantics { contentDescription = "Colour" + if (c == color) ", selected" else "" },
                            contentAlignment = Alignment.Center,
                        ) { if (c == color) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Icon", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoryIcons.all.forEach { (key, vector) ->
                        val on = key == icon
                        Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (on) color.asColor().copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .then(if (on) Modifier.border(1.5.dp, color.asColor(), RoundedCornerShape(10.dp)) else Modifier)
                                .clickable { icon = key }.semantics { contentDescription = "Icon $key" + if (on) ", selected" else "" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(vector, null, tint = if (on) color.asColor() else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim(), color, icon) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
