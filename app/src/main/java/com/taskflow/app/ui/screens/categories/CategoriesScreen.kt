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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.ui.components.CategoryBadge
import com.taskflow.app.ui.components.CategoryIcons
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.components.ThinProgress
import com.taskflow.app.ui.components.asColor
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.Spacing
import com.taskflow.app.ui.theme.TaskflowColors

private data class CategorySummary(val category: Category, val active: Int, val done: Int, val overdue: Int, val total: Int)

@Composable
fun CategoriesScreen(viewModel: MainViewModel, onOpenCategory: (Long) -> Unit) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val tasks by viewModel.allTasks.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Category?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Category?>(null) }

    val summaries = remember(categories, tasks) {
        val top = tasks.filter { it.parentId == null && !it.archived && it.status != TaskStatus.CANCELLED }
        categories.map { c ->
            val mine = top.filter { it.category?.id == c.id }
            CategorySummary(
                c, active = mine.count { !it.status.isClosed }, done = mine.count { it.status == TaskStatus.COMPLETED },
                overdue = mine.count { DateUtils.isOverdue(it) }, total = mine.size,
            )
        }
    }
    val uncategorized = remember(tasks) { tasks.count { it.parentId == null && !it.archived && it.category == null && !it.status.isClosed } }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Categories", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "${categories.size} categories · ${summaries.sumOf { it.active }} active tasks" + if (uncategorized > 0) " · $uncategorized uncategorized" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(onClick = { creating = true }) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("New")
                }
            }
            Spacer(Modifier.height(6.dp))
            }
        }
        items(summaries, key = { it.category.id }) { s ->
            var menu by remember { mutableStateOf(false) }
            TfCard(onClick = { onOpenCategory(s.category.id) }, modifier = Modifier.animateItem(), contentPadding = 14.dp) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryBadge(s.category, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.category.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                buildString {
                                    append("${s.active} active · ${s.done} done")
                                    if (s.overdue > 0) append(" · ${s.overdue} overdue")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (s.overdue > 0) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Category options", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; editing = s.category })
                                DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; deleting = s.category })
                            }
                        }
                    }
                    if (s.total > 0) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ThinProgress(s.done.toFloat() / s.total, Modifier.weight(1f), color = s.category.color.asColor())
                            Spacer(Modifier.width(10.dp))
                            Text("${(s.done * 100 / s.total)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        CategoryEditorDialog(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { name, color, icon ->
                val e = editing
                if (e == null) viewModel.createCategory(name, color, icon) else viewModel.updateCategory(e.copy(name = name, color = color, icon = icon))
                creating = false; editing = null
            },
        )
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${c.name}\"?") },
            text = { Text("Tasks in this category are kept and become uncategorized.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteCategory(c); deleting = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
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
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(Category(0, name, color, icon, 0), size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(name, { name = it.take(24) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                Text("Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskflowColors.palette.forEach { c ->
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(c.asColor()).clickable { color = c }
                                .then(if (c == color) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) { if (c == color) Icon(Icons.Rounded.Check, "Selected", tint = Color.White, modifier = Modifier.size(16.dp)) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Icon", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoryIcons.all.forEach { (key, vector) ->
                        val sel = key == icon
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (sel) color.asColor().copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { icon = key },
                            contentAlignment = Alignment.Center,
                        ) { Icon(vector, key, tint = if (sel) color.asColor() else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim(), color, icon) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
