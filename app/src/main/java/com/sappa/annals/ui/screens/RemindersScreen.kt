package com.sappa.annals.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.AnnalsApp
import com.sappa.annals.core.time.Dates
import com.sappa.annals.core.time.Recurrence
import com.sappa.annals.data.db.ReminderEntity
import com.sappa.annals.data.repo.JournalRepository
import com.sappa.annals.reminders.ReminderActions
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.DatePickerSheet
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.InfoBanner
import com.sappa.annals.ui.components.TimePickerDialog
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(vm: MainViewModel, linkEntryId: String) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val activity = LocalActivity.current
    val app = activity.application as AnnalsApp
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val active by vm.activeReminders.collectAsStateWithLifecycle()
    val done by remember { c.repo.reminders.observeDone() }.collectAsState(emptyList())
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<ReminderEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }
    val linkedTitle by androidx.compose.runtime.produceState<String?>(null, linkEntryId) { value = if (linkEntryId.isBlank()) null else c.repo.entries.get(linkEntryId)?.title }

    LaunchedEffect(linkEntryId) { if (linkEntryId.isNotBlank()) creating = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reminders") },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("New reminder") }) },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Upcoming · ${active.size}") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Completed") })
            }
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                if (!notifGranted) item {
                    InfoBanner(Icons.Outlined.NotificationsOff, "Notifications are off, so reminders can't alert you. Tap to allow.", Modifier.padding(bottom = 10.dp))
                    TextButton(onClick = { if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
                }
                if (notifGranted && !c.reminders.canScheduleExact()) item {
                    InfoBanner(Icons.Outlined.AlarmOn, "Exact alarms are off, so reminders may arrive a few minutes late.", Modifier.padding(bottom = 6.dp))
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= 31) runCatching { activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${activity.packageName}"))) }
                    }) { Text("Allow exact alarms") }
                }
                val list = if (tab == 0) active else done
                if (list.isEmpty()) item {
                    EmptyState(Icons.Outlined.AlarmOn, if (tab == 0) "No upcoming reminders" else "Nothing completed yet", "Set reminders for insurance renewals, servicing, medical follow-ups and document expiry. They work fully offline.")
                }
                items(list, key = { it.id }) { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            ReminderRow(r, settings.use24h) { noteIdOfReminder(r)?.let { nav.go("note/$it") } ?: r.entryId?.let { nav.entry(it) } ?: run { editing = r } }
                        }
                        var m by remember(r.id) { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { m = true }) { Icon(Icons.Outlined.MoreVert, "Reminder options") }
                            DropdownMenu(m, { m = false }) {
                                if (r.status == "ACTIVE") {
                                    DropdownMenuItem(text = { Text("Mark completed") }, leadingIcon = { Icon(Icons.Outlined.Check, null) }, onClick = { m = false; scope.launch { ReminderActions.complete(app, r.id) } })
                                    if (Recurrence.of(r.recurrence) != Recurrence.NONE) DropdownMenuItem(text = { Text("Done for this time") }, onClick = { m = false; scope.launch { ReminderActions.done(app, r.id) } })
                                    DropdownMenuItem(text = { Text("Snooze 1 hour") }, leadingIcon = { Icon(Icons.Outlined.Snooze, null) }, onClick = { m = false; scope.launch { ReminderActions.snooze(app, r.id, 60) } })
                                    DropdownMenuItem(text = { Text("Snooze 1 day") }, onClick = { m = false; scope.launch { ReminderActions.snooze(app, r.id, 24 * 60) } })
                                    DropdownMenuItem(text = { Text("Dismiss") }, onClick = { m = false; scope.launch { ReminderActions.dismiss(app, r.id) } })
                                } else {
                                    DropdownMenuItem(text = { Text("Reactivate") }, onClick = {
                                        m = false
                                        scope.launch {
                                            val upd = r.copy(status = "ACTIVE", completedAt = null, lastFiredAt = null, triggerAt = maxOf(r.triggerAt, System.currentTimeMillis() + 3_600_000))
                                            c.repo.saveReminder(upd); c.reminders.schedule(upd)
                                        }
                                    })
                                }
                                DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { m = false; editing = r })
                                DropdownMenuItem(text = { Text(if (r.entryId != null) "Open linked entry" else "Create journal entry") }, leadingIcon = { Icon(Icons.Outlined.EditNote, null) }, onClick = {
                                    m = false
                                    val eid = r.entryId
                                    if (eid != null) nav.entry(eid) else scope.launch {
                                        val id = c.repo.newDraft(title = r.title, body = r.note)
                                        c.repo.saveReminder(r.copy(entryId = id))
                                        nav.editor(id)
                                    }
                                })
                                DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = {
                                    m = false; scope.launch { c.reminders.cancel(r.id); c.reminders.clearNotification(r.id); c.repo.deleteReminder(r.id) }
                                })
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (creating || editing != null) {
        ReminderEditor(
            initial = editing,
            linkEntryId = editing?.entryId ?: linkEntryId.takeIf { it.isNotBlank() },
            linkTitle = linkedTitle,
            use24h = settings.use24h,
            onDismiss = { creating = false; editing = null },
            onSave = { r ->
                scope.launch {
                    c.repo.saveReminder(r); c.reminders.schedule(r)
                    if (!notifGranted && Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                creating = false; editing = null
            },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ReminderEditor(
    initial: ReminderEntity?, linkEntryId: String?, linkTitle: String?, use24h: Boolean,
    onDismiss: () -> Unit, onSave: (ReminderEntity) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val start = initial?.let { Instant.ofEpochMilli(it.triggerAt).atZone(zone) }
    var title by remember { mutableStateOf(initial?.title ?: linkTitle?.let { "Follow up: $it" } ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var date by remember { mutableStateOf(start?.toLocalDate() ?: LocalDate.now().plusDays(1)) }
    var minutes by remember { mutableIntStateOf(start?.let { it.hour * 60 + it.minute } ?: (9 * 60)) }
    var rec by remember { mutableStateOf(Recurrence.of(initial?.recurrence)) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New reminder" else "Edit reminder") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { pickDate = true }, label = { Text(com.sappa.annals.core.time.DateStyle.MEDIUM.format(date)) })
                    AssistChip(onClick = { pickTime = true }, label = { Text(Dates.formatTime(minutes, use24h)) })
                }
                Spacer(Modifier.height(10.dp))
                Text("Repeat", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Recurrence.entries.forEach { r -> FilterChip(rec == r, { rec = r }, label = { Text(r.label) }) }
                }
                if (linkTitle != null || initial?.entryId != null) {
                    Spacer(Modifier.height(10.dp))
                    Text("Linked to: ${linkTitle ?: "journal entry"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                val at = date.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli()
                onSave(
                    (initial ?: ReminderEntity(id = JournalRepository.newId(), title = "", triggerAt = at, createdAt = System.currentTimeMillis())).copy(
                        title = title.trim(), note = note.trim(), triggerAt = at, recurrence = rec.name, entryId = linkEntryId,
                        status = "ACTIVE", snoozedUntil = null, lastFiredAt = null, completedAt = null,
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (pickDate) DatePickerSheet(date, { date = it }, { pickDate = false })
    if (pickTime) TimePickerDialog(minutes, use24h, { minutes = it }, { pickTime = false })
}
