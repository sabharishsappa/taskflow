package com.sappa.annals.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.sappa.annals.core.text.NoteLines.Kind as NK
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AddAlert
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.vault.FieldKind
import com.sappa.annals.core.vault.VaultFormat
import com.sappa.annals.data.db.ReminderEntity
import com.sappa.annals.data.repo.NoteCard
import com.sappa.annals.data.repo.VaultField
import com.sappa.annals.data.repo.VaultSection
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.LocalSnackbar
import com.sappa.annals.ui.components.ConfirmDialog
import com.sappa.annals.ui.components.DatePickerSheet
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.TimePickerDialog
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

// ================================================================================== colours

data class NotePaper(val key: String, val name: String, val light: Color, val dark: Color)

val NotePapers = listOf(
    NotePaper("default", "Default", Color.Unspecified, Color.Unspecified),
    NotePaper("coral", "Coral", Color(0xFFFAAFA8), Color(0xFF77172E)),
    NotePaper("peach", "Peach", Color(0xFFF39F76), Color(0xFF692B17)),
    NotePaper("sand", "Sand", Color(0xFFFFF8B8), Color(0xFF7C4A03)),
    NotePaper("mint", "Mint", Color(0xFFE2F6D3), Color(0xFF264D3B)),
    NotePaper("sage", "Sage", Color(0xFFB4DDD3), Color(0xFF0C625D)),
    NotePaper("fog", "Fog", Color(0xFFD4E4ED), Color(0xFF256377)),
    NotePaper("storm", "Storm", Color(0xFFAECCDC), Color(0xFF284255)),
    NotePaper("dusk", "Dusk", Color(0xFFD3BFDB), Color(0xFF472E5B)),
    NotePaper("blossom", "Blossom", Color(0xFFF6E2DD), Color(0xFF6C394F)),
    NotePaper("clay", "Clay", Color(0xFFE9E3D4), Color(0xFF4B443A)),
    NotePaper("chalk", "Chalk", Color(0xFFEFEFF1), Color(0xFF232427)),
)

@Composable
fun paperColor(key: String): Color {
    val p = NotePapers.firstOrNull { it.key == key } ?: NotePapers.first()
    return if (p.key == "default") MaterialTheme.colorScheme.surfaceContainerLowest else if (LocalAnnalsColors.current.isDark) p.dark else p.light
}

private const val NOTE_MARK = "annals-note:"
fun noteIdOfReminder(r: ReminderEntity): String? = r.note.takeIf { r.entryId == null && it.startsWith(NOTE_MARK) }?.removePrefix(NOTE_MARK)

private fun edited(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return if (t.toLocalDate() == LocalDate.now()) "Edited " + DateTimeFormatter.ofPattern("h:mm a").format(t)
    else "Edited " + DateTimeFormatter.ofPattern("d MMM yyyy").format(t)
}

@Composable
private fun noteImage(hash: String, maxPx: Int = 1080): Bitmap? {
    val store = LocalContainer.current.store
    val bmp by produceState<Bitmap?>(null, hash) {
        value = withContext(Dispatchers.IO) {
            // Grid tiles use the cached thumbnail, so scrolling never decodes full photos.
            if (maxPx <= 480) runCatching { store.thumbnail(hash) }.getOrNull()?.let { return@withContext it }
            runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                store.open(hash).use { BitmapFactory.decodeStream(it, null, o) }
                var sample = 1
                while (o.outWidth / (sample * 2) >= maxPx) sample *= 2
                store.open(hash).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            }.getOrNull()
        }
    }
    return bmp
}

// ================================================================================== list

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotesScreen() {
    val c = LocalContainer.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val notes by remember { c.vault.observeNotes() }.collectAsState(initial = null)
    val unlocked by c.vaultSession.unlocked.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var view by rememberSaveable { mutableStateOf("notes") } // notes, reminders, archive, trash, label:<name>
    var grid by rememberSaveable { mutableStateOf(true) }
    var trashAsk by remember { mutableStateOf<NoteCard?>(null) }
    var emptyTrash by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { c.vault.purgeTrash() }

    val all = notes.orEmpty()
    val labels = all.filter { it.group.trashedAt == null }.flatMap { it.group.labelList }.distinct().sortedBy { it.lowercase() }
    val shown = all.filter { n ->
        val g = n.group
        val inView = when {
            view == "trash" -> g.trashedAt != null
            g.trashedAt != null -> false
            view == "archive" -> g.isArchived
            view == "reminders" -> g.reminderId != null
            view.startsWith("label:") -> view.removePrefix("label:") in g.labelList
            else -> !g.isArchived
        }
        inView && c.vault.matches(n, query)
    }.sortedByDescending { it.group.modifiedAt }
    val pinned = if (view == "notes") shown.filter { it.group.isFavorite } else emptyList()
    val others = shown - pinned.toSet()

    fun newNote(checklist: Boolean = false) = scope.launch {
        val id = c.vault.createNote(labels = if (view.startsWith("label:")) listOf(view.removePrefix("label:")) else emptyList())
        nav.go("note/$id?new=${if (checklist) "check" else "1"}")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notes", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    if (view == "trash" && shown.isNotEmpty()) TextButton(onClick = { emptyTrash = true }) { Text("Empty trash") }
                    IconButton(onClick = { grid = !grid }) { Icon(if (grid) Icons.Outlined.ViewAgenda else Icons.Outlined.GridView, if (grid) "List view" else "Grid view") }
                    if (unlocked) IconButton(onClick = { c.vaultSession.lockNow() }) { Icon(Icons.Outlined.Lock, "Close locked notes") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            if (view != "trash") Row(verticalAlignment = Alignment.CenterVertically) {
                FloatingActionButton(onClick = { newNote(checklist = true) }, containerColor = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.padding(end = 12.dp).size(48.dp)) {
                    Icon(Icons.Outlined.CheckBox, "New checklist")
                }
                FloatingActionButton(onClick = { newNote() }, modifier = Modifier.testTag("note_new")) { Icon(Icons.Outlined.Edit, "New note") }
            }
        },
    ) { pad ->
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(if (grid) 2 else 1),
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 110.dp),
            verticalItemSpacing = 10.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Column {
                    OutlinedTextField(
                        query, { query = it }, modifier = Modifier.fillMaxWidth().testTag("notes_search"),
                        placeholder = { Text("Search your notes") }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true,
                        shape = RoundedCornerShape(50),
                        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Clear") } },
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(view == "notes", { view = "notes" }, label = { Text("Notes") }, leadingIcon = { Icon(Icons.Outlined.Lightbulb, null, Modifier.size(16.dp)) })
                        FilterChip(view == "reminders", { view = "reminders" }, label = { Text("Reminders") }, leadingIcon = { Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(16.dp)) })
                        labels.forEach { l -> FilterChip(view == "label:$l", { view = "label:$l" }, label = { Text(l) }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.size(16.dp)) }) }
                        FilterChip(view == "archive", { view = "archive" }, label = { Text("Archive") }, leadingIcon = { Icon(Icons.Outlined.Archive, null, Modifier.size(16.dp)) })
                        FilterChip(view == "trash", { view = "trash" }, label = { Text("Trash") }, leadingIcon = { Icon(Icons.Outlined.Delete, null, Modifier.size(16.dp)) })
                    }
                    if (view == "trash") Text("Notes in Trash are deleted after 7 days.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            if (notes != null && shown.isEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
                when {
                    query.isNotBlank() -> Text("No notes match “$query”.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
                    view == "trash" -> EmptyState(Icons.Outlined.Delete, "No notes in Trash", "Deleted notes stay here for 7 days.")
                    view == "archive" -> EmptyState(Icons.Outlined.Archive, "Your archived notes appear here", "Archive a note to keep it without it filling your list.")
                    view == "reminders" -> EmptyState(Icons.Outlined.NotificationsActive, "Notes with reminders appear here", "Open a note and tap the bell.")
                    else -> EmptyState(Icons.Outlined.Lightbulb, "Notes you add appear here",
                        "Write anything. Use the toolbar for checkboxes, bold, numbered lists and headings.")
                }
            }
            if (pinned.isNotEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine) { SmallHeader("Pinned") }
                items(pinned, key = { it.id }) { n -> NoteTile(n) { nav.go("note/${n.id}") } }
                if (others.isNotEmpty()) item(span = StaggeredGridItemSpan.FullLine) { SmallHeader("Others") }
            }
            items(others, key = { it.id }) { n -> NoteTile(n) { if (view == "trash") trashAsk = n else nav.go("note/${n.id}") } }
        }
    }
    trashAsk?.let { n ->
        AlertDialog(
            onDismissRequest = { trashAsk = null },
            title = { Text(n.group.name.ifBlank { "Untitled note" }) },
            text = { Text("This note is in Trash. Restore it to edit it.") },
            confirmButton = { TextButton(onClick = { scope.launch { c.vault.untrash(n.id) }; trashAsk = null }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { scope.launch { c.vault.deleteGroup(n.id) }; trashAsk = null }) { Text("Delete forever", color = MaterialTheme.colorScheme.error) } },
        )
    }
    if (emptyTrash) ConfirmDialog("Empty Trash?", "All notes in Trash will be permanently deleted.", "Empty Trash",
        onConfirm = { emptyTrash = false; scope.launch { shown.forEach { c.vault.deleteGroup(it.id) } } }, onDismiss = { emptyTrash = false }, destructive = true)
}

@Composable
private fun SmallHeader(t: String) = Text(t.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteTile(n: NoteCard, onClick: () -> Unit) {
    val g = n.group
    val bg = paperColor(g.paper)
    Surface(
        shape = RoundedCornerShape(14.dp), color = bg,
        border = BorderStroke(1.dp, if (g.paper == "default") LocalAnnalsColors.current.cardBorder else Color.Transparent),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).testTag("note_tile_${g.name}"),
    ) {
        Column {
            n.images.firstOrNull()?.let { f -> noteImage(f.label, 480)?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)) } }
            Column(Modifier.padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    if (g.name.isNotBlank()) Text(g.name, style = MaterialTheme.typography.titleMedium.copy(fontFamily = com.sappa.annals.ui.theme.Sans), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    else Spacer(Modifier.weight(1f))
                    if (g.isFavorite) Icon(Icons.Filled.PushPin, "Pinned", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (n.locked) {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp)); Text("Locked note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (n.body.isNotBlank()) {
                    if (g.name.isNotBlank()) Spacer(Modifier.height(6.dp))
                    com.sappa.annals.ui.components.RichTextView(n.body, compact = true, maxBlocks = 10)
                    val more = remember(n.body) { com.sappa.annals.core.text.RichText.parse(n.body).count { it !is com.sappa.annals.core.text.RichText.Block.Blank } > 10 }
                    if (more)
                        Text("…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (g.name.isBlank() && n.images.isEmpty()) Text("Empty note", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (g.labelList.isNotEmpty() || g.reminderId != null || n.documents > 0) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (g.reminderId != null) Pill(Icons.Outlined.NotificationsActive, "Reminder")
                    if (n.documents > 0) Pill(Icons.Outlined.AttachFile, "${n.documents}")
                    g.labelList.take(3).forEach { Pill(null, it) }
                    if (g.labelList.size > 3) Pill(null, "+${g.labelList.size - 3}")
                }
            }
        }
    }
}

@Composable
private fun Pill(icon: androidx.compose.ui.graphics.vector.ImageVector?, text: String) {
    Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.07f)) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, Modifier.size(13.dp)); Spacer(Modifier.width(4.dp)) }
            Text(text, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

// ================================================================================== editor

@Composable
fun NoteScreen(id: String, newMode: String) {
    val c = LocalContainer.current
    val note by remember(id) { c.vault.observeDetail(id) }.collectAsState(initial = null)
    val unlocked by c.vaultSession.unlocked.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val n = note
    if (n != null && n.group.isLocked && !unlocked) {
        Box(Modifier.fillMaxSize()) {
            VaultLockPane(forNote = true)
            IconButton(onClick = { nav.back() }, modifier = Modifier.padding(8.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        }
    } else if (n != null) NoteEditor(n, newMode)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun NoteEditor(d: com.sappa.annals.data.repo.VaultGroupDetail, newMode: String) {
    val c = LocalContainer.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val id = d.group.id
    var title by remember(id) { mutableStateOf(d.group.name) }
    // One row per line with a real checkbox, bullet or number; always editable, like a notes app.
    val editor = remember(id) { NoteEditorState(d.body, checklist = newMode == "check") }
    val bodyText by remember(editor) { androidx.compose.runtime.derivedStateOf { editor.markdown } }
    var attachMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var palette by remember { mutableStateOf(false) }
    var labelsDialog by remember { mutableStateOf(false) }
    var reminderDialog by remember { mutableStateOf(false) }
    var deleteImage by remember { mutableStateOf<VaultField?>(null) }
    val titleFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (d.group.isLocked) rememberVaultCountdown()

    LaunchedEffect(title) { delay(350); if (title != d.group.name) c.vault.setTitle(id, title) }
    LaunchedEffect(bodyText) { delay(350); if (bodyText != d.body) c.vault.setBody(id, bodyText) }
    LaunchedEffect(Unit) { c.vault.touch(id) }
    // A new note opens the keyboard: on the title, or on the first item of a new checklist.
    LaunchedEffect(Unit) {
        if (newMode.isEmpty()) return@LaunchedEffect
        delay(150)
        if (newMode == "check") editor.focusStart() else runCatching { titleFocus.requestFocus() }
    }
    val latestTitle by androidx.compose.runtime.rememberUpdatedState(title)
    val latestBody by androidx.compose.runtime.rememberUpdatedState(bodyText)
    DisposableEffect(id) {
        onDispose {
            // Save what's typed and, like Keep, discard a note left completely empty.
            CoroutineScope(Dispatchers.IO).launch {
                val cur = c.vault.detail(id) ?: return@launch
                if (latestTitle != cur.group.name) c.vault.setTitle(id, latestTitle)
                if (latestBody != cur.body) c.vault.setBody(id, latestBody)
                val blankBody = latestBody.isBlank() || latestBody.trim() == "- [ ]"
                if (latestTitle.isBlank() && blankBody && cur.sections.all { it.fields.isEmpty() } && cur.group.labelList.isEmpty()) c.vault.deleteGroup(id)
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"
                    ctx.contentResolver.openInputStream(uri)!!.use { c.vault.addImage(id, null, it, "image", mime) }
                }
            }.onFailure { snackbar.showSnackbar("Couldn't add the image") }
        }
    }
    fun pickImage() { c.vaultSession.keepUnlockedOnce(); picker.launch("image/*") }
    // Photos picked as documents still show at the top of the note; other files are listed under the text.
    val pickDocument = rememberDocumentPicker { input, name, mime ->
        if (mime.startsWith("image/")) c.vault.addImage(id, null, input, name, mime) else c.vault.addDocument(id, null, input, name, mime)
    }

    val images = d.sections.flatMap { it.fields }.filter { it.kind == FieldKind.IMAGE }
    val docs = d.sections.flatMap { it.fields }.filter { it.kind == FieldKind.FILE }
    val bg = paperColor(d.group.paper)
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
    )
    Scaffold(
        containerColor = bg,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { scope.launch { c.vault.setPinned(id, !d.group.isFavorite) } }) {
                        Icon(if (d.group.isFavorite) Icons.Filled.PushPin else Icons.Outlined.PushPin, if (d.group.isFavorite) "Unpin" else "Pin")
                    }
                    IconButton(onClick = { reminderDialog = true }) { Icon(if (d.group.reminderId != null) Icons.Outlined.NotificationsActive else Icons.Outlined.AddAlert, "Reminder") }
                    IconButton(onClick = { scope.launch { c.vault.setArchived(id, !d.group.isArchived); if (!d.group.isArchived) { nav.back(); snackbar.showSnackbar("Note archived") } } }) {
                        Icon(if (d.group.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, if (d.group.isArchived) "Unarchive" else "Archive")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bg),
            )
        },
        bottomBar = {
            Column(Modifier.imePadding()) {
                // Formatting applies to the line with the cursor; shown while typing in the note.
                if (editor.focusedId != null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                    val cur = editor.lines.getOrNull(editor.focusedIndex)?.kind
                    @Composable fun Fmt(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, tag: String = "", onClick: () -> Unit) =
                        androidx.compose.material3.IconToggleButton(checked = on, onCheckedChange = { onClick() }, modifier = if (tag.isEmpty()) Modifier else Modifier.testTag(tag)) { Icon(icon, label) }
                    Fmt(Icons.Outlined.CheckBox, "Checkbox", cur == NK.CHECK, "fmt_check") { editor.toggleKind(NK.CHECK) }
                    Fmt(Icons.Outlined.FormatListBulleted, "Bullet list", cur == NK.BULLET) { editor.toggleKind(NK.BULLET) }
                    Fmt(Icons.Outlined.FormatListNumbered, "Numbered list", cur == NK.NUMBER, "fmt_numbered") { editor.toggleKind(NK.NUMBER) }
                    Fmt(Icons.Outlined.Title, "Heading", cur == NK.HEADING) { editor.toggleKind(NK.HEADING) }
                    Fmt(Icons.Outlined.FormatQuote, "Quote", cur == NK.QUOTE) { editor.toggleKind(NK.QUOTE) }
                    Fmt(Icons.Outlined.FormatBold, "Bold", false, "fmt_bold") { editor.wrap("**") }
                    Fmt(Icons.Outlined.FormatItalic, "Italic", false) { editor.wrap("_") }
                    Fmt(Icons.Outlined.FormatStrikethrough, "Strikethrough", false) { editor.wrap("~~") }
                }
                BottomAppBar(containerColor = bg, tonalElevation = 0.dp) {
                    Box {
                        IconButton(onClick = { attachMenu = true }, modifier = Modifier.testTag("note_attach")) { Icon(Icons.Outlined.AddBox, "Add") }
                        DropdownMenu(attachMenu, { attachMenu = false }) {
                            DropdownMenuItem(text = { Text("Image") }, leadingIcon = { Icon(Icons.Outlined.Image, null) }, onClick = { attachMenu = false; pickImage() })
                            DropdownMenuItem(text = { Text("Document") }, leadingIcon = { Icon(Icons.Outlined.AttachFile, null) }, onClick = { attachMenu = false; pickDocument() })
                            DropdownMenuItem(text = { Text("Checkboxes") }, leadingIcon = { Icon(Icons.Outlined.CheckBox, null) }, onClick = {
                                attachMenu = false; editor.focusEnd(); editor.toggleKind(NK.CHECK)
                            })
                        }
                    }
                    IconButton(onClick = { palette = true }) { Icon(Icons.Outlined.Palette, "Colour") }
                    Text(edited(d.group.modifiedAt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    if (d.group.isLocked) Icon(Icons.Outlined.Lock, "Locked note", Modifier.padding(end = 4.dp).size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                        DropdownMenu(moreMenu, { moreMenu = false }) {
                            DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = {
                                moreMenu = false; scope.launch { c.vault.trash(id); nav.back(); snackbar.showSnackbar("Note moved to Trash") }
                            })
                            DropdownMenuItem(text = { Text("Make a copy") }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) }, onClick = {
                                moreMenu = false; scope.launch { c.vault.setBody(id, bodyText); c.vault.duplicateGroup(id)?.let { nav.back(); nav.go("note/$it") } }
                            })
                            DropdownMenuItem(text = { Text("Send") }, leadingIcon = { Icon(Icons.Outlined.Share, null) }, onClick = {
                                moreMenu = false
                                c.vaultSession.keepUnlockedOnce()
                                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, c.vault.shareText(title, bodyText)), "Send note"))
                            })
                            DropdownMenuItem(text = { Text("Copy text") }, leadingIcon = { Icon(Icons.Outlined.ContentPaste, null) }, onClick = {
                                moreMenu = false
                                SecureClipboard.copy(ctx, "Note", c.vault.shareText(title, bodyText), d.group.isLocked)
                                scope.launch { snackbar.showSnackbar("Copied") }
                            })
                            DropdownMenuItem(text = { Text("Labels") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) }, onClick = { moreMenu = false; labelsDialog = true })
                            DropdownMenuItem(
                                text = { Text(if (d.group.isLocked) "Unlock note" else "Lock note") },
                                leadingIcon = { Icon(if (d.group.isLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock, null) },
                                onClick = {
                                    moreMenu = false
                                    if (!d.group.isLocked && !c.lock.hasCredential()) scope.launch { snackbar.showSnackbar("Set an app PIN in Settings → Security first") }
                                    else scope.launch { c.vault.setLocked(id, !d.group.isLocked); if (!d.group.isLocked) c.vaultSession.unlock() }
                                },
                            )
                            DropdownMenuItem(text = { Text("Move ticked items to the end") }, leadingIcon = { Icon(Icons.Outlined.Sort, null) }, onClick = {
                                moreMenu = false
                                editor.replaceAll(com.sappa.annals.core.text.NoteLines.tickedLast(editor.lines))
                            })
                            DropdownMenuItem(text = { Text("Remove ticked items") }, leadingIcon = { Icon(Icons.Outlined.DeleteSweep, null) }, onClick = {
                                moreMenu = false
                                editor.replaceAll(com.sappa.annals.core.text.NoteLines.removeTicked(editor.lines))
                            })
                        }
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 24.dp)) {
            images.forEach { f ->
                noteImage(f.label)?.let { bmp ->
                    Image(bmp.asImageBitmap(), null, contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = { nav.go("viewer/vf:${f.id}") }, onLongClick = { deleteImage = f }))
                }
            }
            TextField(title, { title = it; c.vaultSession.touch() }, placeholder = { Text("Title", style = MaterialTheme.typography.headlineSmall) },
                textStyle = MaterialTheme.typography.headlineSmall, colors = fieldColors, modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).testTag("note_title"),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { editor.focusStart() }))
            NoteLinesEditor(editor, accent = Color(0xFF3E63DD), onTouch = { c.vaultSession.touch() }, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
            if (docs.isNotEmpty()) Surface(shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.035f), modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                Column(Modifier.padding(vertical = 4.dp)) { docs.forEach { DocRow(it, Color(0xFF3E63DD)) } }
            }
            if (d.group.labelList.isNotEmpty()) FlowRow(Modifier.padding(start = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                d.group.labelList.forEach { l -> Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.07f), modifier = Modifier.clickable { labelsDialog = true }) {
                    Text(l, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) } }
            }
        }
    }

    deleteImage?.let { f -> ConfirmDialog("Remove this image?", "The image is removed from the note.", "Remove",
        onConfirm = { deleteImage = null; scope.launch { c.vault.deleteField(f.id) } }, onDismiss = { deleteImage = null }, destructive = true) }
    if (palette) PaletteSheet(d.group.paper, onDismiss = { palette = false }) { scope.launch { c.vault.setPaper(id, it) } }
    if (labelsDialog) LabelsDialog(d.group.labelList, onDismiss = { labelsDialog = false }) { scope.launch { c.vault.setLabels(id, it) }; labelsDialog = false }
    if (reminderDialog) NoteReminderDialog(id, title.ifBlank { "Note" }, d.group.reminderId, onDismiss = { reminderDialog = false })
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PaletteSheet(current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp).navigationBarsPadding()) {
            Text("Colour", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NotePapers.forEach { p ->
                    val col = paperColor(p.key)
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(col)
                            .border(if (p.key == current) 2.dp else 1.dp, if (p.key == current) MaterialTheme.colorScheme.primary else LocalAnnalsColors.current.cardBorder, CircleShape)
                            .clickable { onPick(p.key) },
                        contentAlignment = Alignment.Center,
                    ) { if (p.key == current) Icon(Icons.Outlined.CheckBox, p.name, Modifier.size(18.dp)) }
                }
            }
        }
    }
}

@Composable
private fun LabelsDialog(current: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val c = LocalContainer.current
    val all by produceState(emptyList<String>()) { value = c.vault.allLabels() }
    var chosen by remember { mutableStateOf(current.toSet()) }
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Labels") },
        text = {
            Column {
                OutlinedTextField(typed, { typed = it }, placeholder = { Text("Enter label name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { if (typed.isNotBlank()) TextButton(onClick = { chosen = chosen + typed.trim(); typed = "" }) { Text("Create") } })
                (all + chosen).distinct().sortedBy { it.lowercase() }.filter { typed.isBlank() || it.contains(typed, true) }.forEach { l ->
                    Row(Modifier.fillMaxWidth().clickable { chosen = if (l in chosen) chosen - l else chosen + l }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(l in chosen, { chosen = if (l in chosen) chosen - l else chosen + l }); Text(l)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave((chosen + listOfNotNull(typed.trim().ifBlank { null })).toList()) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NoteReminderDialog(noteId: String, title: String, reminderId: String?, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val existing by produceState<ReminderEntity?>(null, reminderId) { value = reminderId?.let { c.repo.reminders.get(it) } }
    val now = LocalDateTime.now()
    var date by remember { mutableStateOf(now.toLocalDate().plusDays(1)) }
    var minutes by remember { mutableStateOf(9 * 60) }
    var repeat by remember { mutableStateOf("NONE") }
    LaunchedEffect(existing) {
        existing?.let { r -> val t = Instant.ofEpochMilli(r.triggerAt).atZone(ZoneId.systemDefault()); date = t.toLocalDate(); minutes = t.hour * 60 + t.minute; repeat = r.recurrence }
    }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remind me") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(false, { date = LocalDate.now(); minutes = 20 * 60 }, label = { Text("Later today") })
                    FilterChip(false, { date = LocalDate.now().plusDays(1); minutes = 8 * 60 }, label = { Text("Tomorrow morning") })
                    FilterChip(false, { date = LocalDate.now().plusWeeks(1); minutes = 8 * 60 }, label = { Text("Next week") })
                }
                TextButton(onClick = { pickDate = true }) { Text(DateTimeFormatter.ofPattern("EEE, d MMM yyyy").format(date)) }
                TextButton(onClick = { pickTime = true }) { Text("%02d:%02d".format(minutes / 60, minutes % 60)) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("NONE" to "Once", "DAILY" to "Daily", "WEEKLY" to "Weekly", "MONTHLY" to "Monthly", "YEARLY" to "Yearly").forEach { (k, l) -> FilterChip(repeat == k, { repeat = k }, label = { Text(l) }) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val at = date.atTime(minutes / 60, minutes % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    val r = (existing ?: ReminderEntity(id = UUID.randomUUID().toString(), entryId = null, title = "", triggerAt = 0, createdAt = System.currentTimeMillis()))
                        .copy(title = title, note = NOTE_MARK + noteId, triggerAt = at, recurrence = repeat, status = "ACTIVE", snoozedUntil = null)
                    c.repo.saveReminder(r); c.reminders.schedule(r); c.vault.setReminderId(noteId, r.id)
                    snackbar.showSnackbar("Reminder set")
                }
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null) TextButton(onClick = {
                    scope.launch { existing?.let { c.reminders.cancel(it.id); c.repo.deleteReminder(it.id) }; c.vault.setReminderId(noteId, null) }
                    onDismiss()
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
    if (pickDate) DatePickerSheet(date, { date = it; pickDate = false }, { pickDate = false })
    if (pickTime) TimePickerDialog(minutes, true, { minutes = it; pickTime = false }, { pickTime = false })
}
