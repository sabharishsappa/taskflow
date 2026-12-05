package com.taskflow.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.taskflow.app.ui.components.CompactTaskRow
import com.taskflow.app.ui.components.EmptyState
import com.taskflow.app.ui.components.TfCard
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(viewModel: MainViewModel, onBack: () -> Unit, onOpenTask: (Long) -> Unit) {
    val archived by viewModel.archivedTasks.collectAsStateWithLifecycle()
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Archived tasks") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        if (archived.isEmpty()) {
            EmptyState(Icons.Rounded.Inventory2, "No archived tasks", "Archive tasks you want out of the way without deleting them.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(archived, key = { it.id }) { t ->
                    TfCard(contentPadding = 2.dp, modifier = Modifier.animateItem()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { CompactTaskRow(t, onClick = { onOpenTask(t.id) }, onToggle = { viewModel.toggleComplete(t) }) }
                            IconButton(onClick = { viewModel.setArchived(t, false) }) { Icon(Icons.Rounded.Unarchive, "Restore", tint = MaterialTheme.colorScheme.primary) }
                            IconButton(onClick = { viewModel.delete(t) }, modifier = Modifier.padding(end = 4.dp)) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }
}
