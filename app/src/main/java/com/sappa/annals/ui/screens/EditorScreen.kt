package com.sappa.annals.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.text.RichText
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.db.AttachmentEntity
import com.sappa.annals.data.db.EntryEntity
import com.sappa.annals.data.repo.CustomField
import com.sappa.annals.data.repo.JournalRepository
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.LocalSnackbar
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.AttachmentRow
import com.sappa.annals.ui.components.CategoryChips
import com.sappa.annals.ui.components.DatePickerSheet
import com.sappa.annals.ui.components.LabeledSwitchRow
import com.sappa.annals.ui.components.RichTextView
import com.sappa.annals.ui.components.TagInput
import com.sappa.annals.ui.components.TimePickerDialog
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.LocalDate

private val fieldSuggestions = listOf("Doctor", "Hospital", "Amount", "Reference no.", "Policy no.", "Odometer", "Account", "Expiry date", "Contact", "Vendor")

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun EditorScreen(vm: MainViewModel, id: String) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val allTags by vm.tags.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val atts by remember(id) { c.repo.attachments.observeForEntry(id) }.collectAsStateWithLifecycle(emptyList())

    var loaded by remember { mutableStateOf<EntryEntity?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf(TextFieldValue("")) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var time by remember { mutableStateOf<Int?>(null) }
    var cat by remember { mutableStateOf<String?>(null) }
    var tagNames by remember { mutableStateOf(listOf<String>()) }
    var notes by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    val fields = remember { mutableStateListOf<CustomField>() }
    var sensitive by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(0) }
    var duplicateOf by remember { mutableStateOf<String?>(null) }
    var savedAt by remember { mutableStateOf<Long?>(null) }
    var renaming by remember { mutableStateOf<AttachmentEntity?>(null) }
    var replacing by remember { mutableStateOf<AttachmentEntity?>(null) }
    var cameraFile by remember { mutableStateOf<java.io.File?>(null) }

    LaunchedEffect(id) {
        val e = c.repo.entries.get(id) ?: return@LaunchedEffect
        title = e.title; body = TextFieldValue(e.body); date = LocalDate.ofEpochDay(e.eventDate); time = e.eventTime
        cat = e.categoryId; notes = e.notes; location = e.location; sensitive = e.isSensitive
        fields.clear(); fields.addAll(JournalRepository.parseFields(e.fieldsJson))
        tagNames = c.repo.tags.forEntry(id).map { it.name }
        loaded = e
    }

    suspend fun persist(finish: Boolean) {
        val base = c.repo.entries.get(id) ?: loaded ?: return
        val tagIds = tagNames.mapNotNull { c.repo.getOrCreateTag(it)?.id }
        c.repo.save(
            base.copy(
                title = title.trim(), body = body.text, eventDate = date.toEpochDay(), eventTime = time, categoryId = cat,
                notes = notes, location = location.trim(), fieldsJson = JournalRepository.fieldsToJson(fields.toList()),
                isSensitive = sensitive, isDraft = if (finish) false else base.isDraft,
            ),
            tagIds,
        )
        savedAt = System.currentTimeMillis()
    }

    // Auto-save every change (debounced) so nothing is lost if the app is closed or crashes.
    LaunchedEffect(loaded) {
        if (loaded == null) return@LaunchedEffect
        snapshotFlow { listOf(title, body.text, date, time, cat, tagNames, notes, location, fields.toList(), sensitive) }
            .drop(1).debounce(700).collect { persist(false) }
    }
    LaunchedEffect(title, date) {
        duplicateOf = if (title.isBlank()) null else c.repo.findDuplicate(title, date.toEpochDay(), id)
    }

    fun isEmpty() = title.isBlank() && body.text.isBlank() && atts.isEmpty() && notes.isBlank() && fields.isEmpty()

    fun leave() {
        scope.launch {
            val e = c.repo.entries.get(id)
            if (e != null && e.isDraft && isEmpty()) c.repo.deletePermanently(listOf(id))
            else persist(false)
            nav.back()
        }
    }

    fun finish() {
        if (saving) return
        saving = true
        scope.launch {
            persist(true)
            val prev = nav.controller.previousBackStackEntry?.destination?.route
            nav.back()
            if (prev != "entry/{id}") nav.entry(id)
            snackbar.showSnackbar("Saved")
        }
    }

    BackHandler { leave() }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing += uris.size
        scope.launch {
            uris.forEach { u ->
                runCatching { c.repo.addAttachment(id, u) }.onFailure { snackbar.showSnackbar("Could not attach a file: ${it.message}") }
                importing--
            }
        }
    }
    val replaceFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val target = replacing
        replacing = null
        if (uri != null && target != null) scope.launch {
            importing++
            runCatching { c.repo.replaceAttachment(target.id, uri) }.onFailure { snackbar.showSnackbar("Could not replace: ${it.message}") }
            importing--
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok: Boolean ->
        val f = cameraFile
        cameraFile = null
        if (ok && f != null && f.length() > 0) scope.launch {
            importing++
            runCatching { c.repo.addAttachmentFromFile(id, f, "image/jpeg") }.onFailure { snackbar.showSnackbar("Could not save photo: ${it.message}") }
            importing--
        } else f?.delete()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (loaded?.isDraft == true) "Draft" else "Edit entry", style = MaterialTheme.typography.titleMedium)
                        Text(if (savedAt != null) "Saved automatically" else "Changes save automatically", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { preview = !preview }) { Icon(if (preview) Icons.Outlined.Edit else Icons.Outlined.Visibility, if (preview) "Edit" else "Preview") }
                    Button(onClick = { finish() }, enabled = !saving && (title.isNotBlank() || body.text.isNotBlank()), modifier = Modifier.padding(end = 8.dp)) { Text("Save") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (!preview) FormatBar(onWrap = { m -> val r = RichText.wrap(body.text, body.selection.start, body.selection.end, m); body = TextFieldValue(r.text, TextRange(r.selStart, r.selEnd)) },
                onPrefix = { p -> val r = RichText.toggleLinePrefix(body.text, body.selection.start, body.selection.end, p); body = TextFieldValue(r.text, TextRange(r.selStart, r.selEnd)) })
        },
    ) { pad ->
        if (loaded == null) return@Scaffold
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            if (duplicateOf != null) {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.width(10.dp))
                        Text("Another entry has the same title on this date.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.weight(1f))
                        TextButton(onClick = { duplicateOf?.let { nav.entry(it) } }) { Text("View") }
                    }
                }
            }
            val plain = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            )
            TextField(
                value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Event title", style = MaterialTheme.typography.headlineMedium) },
                textStyle = MaterialTheme.typography.headlineMedium, colors = plain,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { pickDate = true }, label = { Text(settings.dateStyle.format(date)) }, leadingIcon = { Icon(Icons.Outlined.CalendarToday, null, Modifier.size(16.dp)) })
                AssistChip(onClick = { pickTime = true }, label = { Text(time?.let { Dates.formatTime(it, settings.use24h) } ?: "Add time") }, leadingIcon = { Icon(Icons.Outlined.Schedule, null, Modifier.size(16.dp)) })
                if (time != null) TextButton(onClick = { time = null }) { Text("No time") }
            }
            Spacer(Modifier.height(8.dp))
            Text("CATEGORY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            CategoryChips(categories, cat, { cat = it })
            Spacer(Modifier.height(14.dp))
            Text("TAGS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            TagInput(allTags, tagNames, { tagNames = it })
            Spacer(Modifier.height(16.dp))
            Text("DESCRIPTION", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            if (preview) {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp)) {
                    Box(Modifier.padding(14.dp)) { if (body.text.isBlank()) Text("Nothing written yet", color = MaterialTheme.colorScheme.onSurfaceVariant) else RichTextView(body.text) }
                }
            } else {
                OutlinedTextField(
                    value = body, onValueChange = { body = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
                    placeholder = { Text("What happened, who was involved, what was decided…\nUse the toolbar below for headings, bold, lists and checklists.") },
                    textStyle = MaterialTheme.typography.bodyLarge, shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }

            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ATTACHMENTS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("Encrypted on this device", style = MaterialTheme.typography.labelSmall, color = LocalAnnalsColors.current.subtle)
            }
            Spacer(Modifier.height(8.dp))
            if (importing > 0) { LinearProgressIndicator(Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                atts.forEachIndexed { index, a ->
                    var m by remember(a.id) { mutableStateOf(false) }
                    AttachmentRow(c.repo.store, a, onClick = { nav.viewer(a.id) }) {
                        Box {
                            IconButton(onClick = { m = true }) { Icon(Icons.Outlined.MoreVert, "Attachment options") }
                            DropdownMenu(m, { m = false }) {
                                DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { m = false; renaming = a })
                                DropdownMenuItem(text = { Text("Replace file") }, leadingIcon = { Icon(Icons.Outlined.SwapHoriz, null) }, onClick = { m = false; replacing = a; replaceFile.launch(arrayOf("*/*")) })
                                if (index > 0) DropdownMenuItem(text = { Text("Move up") }, onClick = { m = false; vm.launch { c.repo.moveAttachment(a.id, -1) } })
                                if (index < atts.lastIndex) DropdownMenuItem(text = { Text("Move down") }, onClick = { m = false; vm.launch { c.repo.moveAttachment(a.id, 1) } })
                                DropdownMenuItem(text = { Text("Remove", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) }, onClick = { m = false; vm.launch { c.repo.removeAttachment(a.id) } })
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { pickFiles.launch(arrayOf("*/*")) }) { Icon(Icons.Outlined.AttachFile, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Attach files") }
                OutlinedButton(onClick = {
                    val (f, uri) = c.repo.store.newCameraFile()
                    cameraFile = f
                    runCatching { takePicture.launch(uri) }.onFailure { scope.launch { snackbar.showSnackbar("No camera app available") } }
                }) { Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Camera") }
            }
            Text("PDF, images, Word, Excel, text and any other file. Identical files are stored only once.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

            Spacer(Modifier.height(22.dp))
            Text("DETAILS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            fields.forEachIndexed { i, f ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(f.label, { fields[i] = f.copy(label = it) }, Modifier.weight(0.4f), placeholder = { Text("Label") }, singleLine = true, shape = MaterialTheme.shapes.medium)
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(f.value, { fields[i] = f.copy(value = it) }, Modifier.weight(0.6f), placeholder = { Text("Value") }, singleLine = true, shape = MaterialTheme.shapes.medium)
                    IconButton(onClick = { fields.removeAt(i) }) { Icon(Icons.Outlined.Close, "Remove field") }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { fields.add(CustomField("", "")) }, label = { Text("Custom field") }, leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(16.dp)) })
                fieldSuggestions.filter { s -> fields.none { it.label == s } }.forEach { s -> AssistChip(onClick = { fields.add(CustomField(s, "")) }, label = { Text(s) }) }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(location, { location = it }, Modifier.fillMaxWidth(), label = { Text("Location (optional)") }, leadingIcon = { Icon(Icons.Outlined.Place, null) }, singleLine = true, shape = MaterialTheme.shapes.medium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Additional notes") }, minLines = 2, shape = MaterialTheme.shapes.medium)
            Spacer(Modifier.height(10.dp))
            LabeledSwitchRow("Sensitive entry", "Hide the description and attachments in lists; ask for your PIN or biometrics to view.", sensitive, { sensitive = it })
            HorizontalDivider(color = LocalAnnalsColors.current.cardBorder)
        }
    }

    if (pickDate) DatePickerSheet(date, { date = it }, { pickDate = false })
    if (pickTime) TimePickerDialog(time, settings.use24h, { time = it }, { pickTime = false })
    renaming?.let { a ->
        var name by remember(a.id) { mutableStateOf(a.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename attachment") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { vm.launch { c.repo.renameAttachment(a.id, name) }; renaming = null }, enabled = name.isNotBlank()) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FormatBar(onWrap: (String) -> Unit, onPrefix: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
            IconButton(onClick = { onPrefix("## ") }) { Icon(Icons.Outlined.Title, "Heading") }
            IconButton(onClick = { onWrap("**") }) { Icon(Icons.Outlined.FormatBold, "Bold") }
            IconButton(onClick = { onWrap("_") }) { Icon(Icons.Outlined.FormatItalic, "Italic") }
            IconButton(onClick = { onWrap("~~") }) { Icon(Icons.Outlined.FormatStrikethrough, "Strikethrough") }
            IconButton(onClick = { onPrefix("- ") }) { Icon(Icons.Outlined.FormatListBulleted, "Bullet list") }
            IconButton(onClick = { onPrefix("1. ") }) { Icon(Icons.Outlined.FormatListNumbered, "Numbered list") }
            IconButton(onClick = { onPrefix("- [ ] ") }) { Icon(Icons.Outlined.CheckBox, "Checklist") }
            IconButton(onClick = { onPrefix("> ") }) { Icon(Icons.Outlined.FormatQuote, "Quote") }
        }
    }
}

