package com.sappa.annals.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddAlert
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.text.RichText
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.repo.JournalRepository
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.LocalSnackbar
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.AttachmentRow
import com.sappa.annals.ui.components.CategoryBadge
import com.sappa.annals.ui.components.ConfirmDialog
import com.sappa.annals.ui.components.InfoBanner
import com.sappa.annals.ui.components.RichTextView
import com.sappa.annals.ui.components.TagPill
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EntryDetailScreen(vm: MainViewModel, id: String) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val activity = LocalActivity.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val entry by remember(id) { c.repo.entries.observe(id) }.collectAsState(null)
    val tags by remember(id) { c.repo.tags.observeForEntry(id) }.collectAsState(emptyList())
    val atts by remember(id) { c.repo.attachments.observeForEntry(id) }.collectAsState(emptyList())
    val rems by remember(id) { c.repo.reminders.observeForEntry(id) }.collectAsState(emptyList())
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmPurge by remember { mutableStateOf(false) }
    var revealed by rememberSaveable(id) { mutableStateOf(false) }
    var pinPrompt by remember { mutableStateOf(false) }
    var showStamps by remember { mutableStateOf(false) }

    LaunchedEffect(id) { c.repo.touch(id) }

    val e = entry
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                actions = {
                    if (e != null && e.deletedAt == null) {
                        IconButton(onClick = { vm.launch { c.repo.update(id) { it.copy(isFavorite = !it.isFavorite) } } }) {
                            Icon(if (e.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder, "Favourite", tint = if (e.isFavorite) LocalAnnalsColors.current.gold else MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(onClick = {
                            scope.launch {
                                c.repo.duplicate(id)?.let { nav.editor(it) }
                                snackbar.showSnackbar("Copy created. Edit it and it saves automatically.")
                            }
                        }) { Icon(Icons.Outlined.ContentCopy, "Copy entry") }
                        IconButton(onClick = { nav.editor(id) }) { Icon(Icons.Outlined.Edit, "Edit") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text(if (e.isPinned) "Unpin" else "Pin to top") }, leadingIcon = { Icon(Icons.Outlined.PushPin, null) }, onClick = {
                                    menu = false; vm.launch { c.repo.update(id) { it.copy(isPinned = !it.isPinned) } }
                                })
                                DropdownMenuItem(text = { Text("Remind me every year") }, leadingIcon = { Icon(Icons.Outlined.Cake, null) }, onClick = {
                                    menu = false
                                    scope.launch {
                                        val r = com.sappa.annals.reminders.Anniversary.create(c, e)
                                        snackbar.showSnackbar("Yearly reminder set for " + java.text.SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(r.triggerAt)))
                                    }
                                })
                                DropdownMenuItem(text = { Text("Add reminder") }, leadingIcon = { Icon(Icons.Outlined.AddAlert, null) }, onClick = { menu = false; nav.go("reminders?entry=$id") })
                                DropdownMenuItem(text = { Text("Copy entry") }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) }, onClick = {
                                    menu = false
                                    scope.launch { c.repo.duplicate(id)?.let { nav.editor(it) } }
                                })
                                DropdownMenuItem(text = { Text("Timestamps") }, leadingIcon = { Icon(Icons.Outlined.Schedule, null) }, onClick = { menu = false; showStamps = true })
                                DropdownMenuItem(text = { Text("Export…") }, leadingIcon = { Icon(Icons.Outlined.IosShare, null) }, onClick = { menu = false; nav.go("export?entry=$id") })
                                DropdownMenuItem(text = { Text(if (e.isSensitive) "Unmark sensitive" else "Mark as sensitive") }, leadingIcon = { Icon(if (e.isSensitive) Icons.Outlined.LockOpen else Icons.Outlined.Lock, null) }, onClick = {
                                    menu = false; vm.launch { c.repo.update(id) { it.copy(isSensitive = !it.isSensitive) } }
                                })
                                DropdownMenuItem(text = { Text(if (e.isArchived) "Unarchive" else "Archive") }, leadingIcon = { Icon(if (e.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null) }, onClick = {
                                    menu = false
                                    vm.launch { c.repo.update(id) { it.copy(isArchived = !it.isArchived, isPinned = false) } }
                                    scope.launch { snackbar.showSnackbar(if (e.isArchived) "Moved back to the timeline" else "Archived. Find it in Settings › Archive") }
                                })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = { menu = false; confirmDelete = true })
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        if (e == null) return@Scaffold
        val needsGate = e.isSensitive && !revealed
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
            if (e.deletedAt != null) {
                InfoBanner(Icons.Outlined.Delete, "This entry is in Recently deleted and will be removed permanently after ${settings.trashDays} days.", tone = MaterialTheme.colorScheme.errorContainer)
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.launch { c.repo.restoreFromTrash(listOf(id)) } }) { Icon(Icons.Outlined.Restore, null); Spacer(Modifier.width(6.dp)); Text("Restore") }
                    OutlinedButton(onClick = { confirmPurge = true }) { Icon(Icons.Outlined.DeleteForever, null); Spacer(Modifier.width(6.dp)); Text("Delete forever") }
                }
            }
            if (e.isArchived) InfoBanner(Icons.Outlined.Archive, "Archived: hidden from the timeline and home, still searchable when you include archived entries.", Modifier.padding(bottom = 8.dp))
            if (e.isDraft) InfoBanner(Icons.Outlined.Edit, "Draft. Open the editor and tap Save to finish it.", Modifier.padding(bottom = 8.dp), tone = MaterialTheme.colorScheme.tertiaryContainer)

            val cat = e.categoryId?.let { catMap[it] }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                CategoryBadge(cat, 28.dp)
                Spacer(Modifier.width(8.dp))
                Text(cat?.name ?: "Uncategorised", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Text(e.title.ifBlank { "Untitled entry" }, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            val date = LocalDate.ofEpochDay(e.eventDate)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(com.sappa.annals.core.time.DateStyle.LONG.format(date), style = MaterialTheme.typography.bodyMedium, color = LocalAnnalsColors.current.gold)
                e.eventTime?.let {
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Outlined.Schedule, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(3.dp))
                    Text(Dates.formatTime(it, settings.use24h), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (e.location.isNotBlank() || e.latitude != null) {
                Spacer(Modifier.height(10.dp))
                com.sappa.annals.ui.components.LocationCard(e.location, e.latitude, e.longitude)
            }
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { t -> TagPill(t, onClick = { nav.tag(t.id) }) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 18.dp), color = LocalAnnalsColors.current.cardBorder)

            if (needsGate) {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text("Sensitive entry", style = MaterialTheme.typography.titleMedium)
                        Text("Description, notes and ${atts.size} attachment(s) are hidden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            when {
                                settings.biometricEnabled && activity.biometricAvailable() -> activity.authenticate("Show sensitive entry", { revealed = true }, { if (c.lock.hasCredential()) pinPrompt = true })
                                c.lock.hasCredential() -> { pinPrompt = true }
                                else -> { revealed = true }
                            }
                        }) { Text("Show") }
                    }
                }
            } else {
                if (e.body.isNotBlank()) {
                    RichTextView(e.body, onToggleCheck = { line -> vm.launch { c.repo.save(e.copy(body = RichText.toggleCheck(e.body, line)), tags.map { it.id }) } })
                } else {
                    Text("No description", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val fields = JournalRepository.parseFields(e.fieldsJson)
                if (fields.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            fields.forEachIndexed { i, f ->
                                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = LocalAnnalsColors.current.cardBorder)
                                Row {
                                    Text(f.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
                                    Text(f.value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
                                }
                            }
                        }
                    }
                }
                if (e.notes.isNotBlank()) {
                    Spacer(Modifier.height(18.dp))
                    Text("NOTES", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(e.notes, style = MaterialTheme.typography.bodyMedium)
                }
                if (atts.isNotEmpty()) {
                    Spacer(Modifier.height(22.dp))
                    Text("ATTACHMENTS · ${atts.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        atts.forEach { a -> AttachmentRow(c.repo.store, a, onClick = { nav.viewer(a.id) }) }
                    }
                }
            }
            if (rems.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                Text("REMINDERS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                rems.forEach { r ->
                    if (r.status == "ACTIVE") ReminderRow(r, settings.use24h) { nav.go("reminders?entry=$id") }
                    else Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Notifications, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text("${r.title} · ${r.status.lowercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showStamps && e != null) {
        val fmt = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showStamps = false },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { showStamps = false }) { Text("Close") } },
            icon = { Icon(Icons.Outlined.Schedule, null) },
            title = { Text("Timestamps") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Meta("Created", fmt.format(Date(e.createdAt)))
                    Meta("Last modified", fmt.format(Date(e.modifiedAt)))
                    e.accessedAt?.let { Meta("Last opened", fmt.format(Date(it))) }
                    Meta("Entry ID", e.id.take(8).uppercase() + "…" + e.id.takeLast(4).uppercase())
                }
            },
        )
    }

    if (confirmDelete) ConfirmDialog(
        "Delete this entry?", "It moves to Recently deleted for ${settings.trashDays} days, with its attachments, and can be restored until then.", "Delete",
        onConfirm = {
            vm.launch { c.repo.moveToTrash(listOf(id)) }
            nav.back()
            scope.launch {
                val r = snackbar.showSnackbar("Entry moved to Recently deleted", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
                if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) c.repo.restoreFromTrash(listOf(id))
            }
        },
        onDismiss = { confirmDelete = false }, destructive = true,
    )
    if (confirmPurge) ConfirmDialog(
        "Delete forever?", "This entry and any attachments used only by it are erased from this device. This cannot be undone.", "Delete forever",
        onConfirm = { vm.launch { c.repo.deletePermanently(listOf(id)) }; nav.back() }, onDismiss = { confirmPurge = false }, destructive = true,
    )
    if (pinPrompt) {
        var pin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pinPrompt = false },
            title = { Text("Confirm it's you") },
            text = {
                OutlinedTextField(
                    pin, { pin = it; err = false }, singleLine = true, isError = err,
                    label = { Text(if (c.lock.credentialIsNumeric()) "App PIN" else "App password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = if (c.lock.credentialIsNumeric()) KeyboardType.NumberPassword else KeyboardType.Password),
                    supportingText = { if (err) Text("Incorrect") },
                )
            },
            confirmButton = { TextButton(onClick = { if (c.lock.verify(pin.toCharArray())) { revealed = true; pinPrompt = false } else { err = true } }) { Text("Show") } },
            dismissButton = { TextButton(onClick = { pinPrompt = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Meta(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
        Text(value, style = MaterialTheme.typography.labelMedium)
    }
}

@Suppress("unused")
private fun millisToDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
