package com.sappa.annals.ui.screens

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
    var blank by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { c.vault.purgeTrash() }
    LaunchedEffect(notes) { blank = c.vault.countEmpty() }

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
                    if (blank > 0 && view == "notes") Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("$blank empty line${if (blank == 1) "" else "s"} in your notes", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { scope.launch { val (nf, ns) = c.vault.removeEmpty(); blank = 0; snackbar.showSnackbar("Removed $nf empty lines and $ns empty headings") } }, modifier = Modifier.testTag("vault_cleanup")) { Text("Clean up") }
                        }
                    }
                }
            }
            if (notes != null && shown.isEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
                when {
                    query.isNotBlank() -> Text("No notes match “$query”.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
                    view == "trash" -> EmptyState(Icons.Outlined.Delete, "No notes in Trash", "Deleted notes stay here for 7 days.")
                    view == "archive" -> EmptyState(Icons.Outlined.Archive, "Your archived notes appear here", "Archive a note to keep it without it filling your list.")
                    view == "reminders" -> EmptyState(Icons.Outlined.NotificationsActive, "Notes with reminders appear here", "Open a note and tap the bell.")
                    else -> EmptyState(Icons.Outlined.Lightbulb, "Notes you add appear here",
                        "Write anything. Add a heading such as Current account, then details under it; tap the heading to open or close it.")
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
            val firstImage = n.sections.flatMap { it.fields }.firstOrNull { it.kind == FieldKind.IMAGE }
            firstImage?.let { f -> noteImage(f.label, 480)?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)) } }
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    if (g.name.isNotBlank()) Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    else Spacer(Modifier.weight(1f))
                    if (g.isFavorite) Icon(Icons.Filled.PushPin, "Pinned", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (n.locked) {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp)); Text("Locked note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    if (n.body.isNotBlank()) Text(n.body, style = MaterialTheme.typography.bodyMedium, maxLines = 10, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    n.sections.firstOrNull { it.isTop }?.fields?.filter { it.kind != FieldKind.IMAGE }?.take(6)?.forEach { f -> PreviewLine(f) }
                    n.sections.filter { !it.isTop }.take(6).forEach { s ->
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(s.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (s.fields.isNotEmpty()) Text("  ${s.fields.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (g.name.isBlank() && n.body.isBlank() && n.sections.all { it.fields.isEmpty() } && n.sections.none { !it.isTop })
                        Text("Empty note", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (g.labelList.isNotEmpty() || g.reminderId != null) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (g.reminderId != null) Pill(Icons.Outlined.NotificationsActive, "Reminder")
                    g.labelList.take(3).forEach { Pill(null, it) }
                    if (g.labelList.size > 3) Pill(null, "+${g.labelList.size - 3}")
                }
            }
        }
    }
}

@Composable
private fun PreviewLine(f: VaultField) {
    when (f.kind) {
        FieldKind.CHECK, FieldKind.CHECKED -> Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (f.kind == FieldKind.CHECKED) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(f.value, style = MaterialTheme.typography.bodyMedium.copy(textDecoration = if (f.kind == FieldKind.CHECKED) TextDecoration.LineThrough else null),
                color = if (f.kind == FieldKind.CHECKED) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        else -> Text(
            if (f.label.isBlank()) f.value else "${f.label}: ${VaultFormat.display(f.kind, f.value, revealed = !VaultFormat.maskedByDefault(f.kind))}",
            style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp),
        )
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
            VaultLockPane()
            IconButton(onClick = { nav.back() }, modifier = Modifier.padding(8.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        }
    } else if (n != null) NoteEditor(n, newMode)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteEditor(d: com.sappa.annals.data.repo.VaultGroupDetail, newMode: String) {
    val c = LocalContainer.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val id = d.group.id
    var title by remember(id) { mutableStateOf(d.group.name) }
    var body by remember(id) { mutableStateOf(d.body) }
    var revealed by remember { mutableStateOf(setOf<String>()) }
    var editField by remember { mutableStateOf<Triple<String?, VaultField?, FieldKind>?>(null) } // section (null = top), field, kind
    var headingDialog by remember { mutableStateOf<VaultSection?>(null) }
    var addingHeading by remember { mutableStateOf(false) }
    var deleteHeading by remember { mutableStateOf<VaultSection?>(null) }
    var addMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var palette by remember { mutableStateOf(false) }
    var labelsDialog by remember { mutableStateOf(false) }
    var reminderDialog by remember { mutableStateOf(false) }
    var imageTarget by remember { mutableStateOf<String?>(null) }
    if (d.group.isLocked) rememberVaultCountdown()

    // Autosave title and text.
    LaunchedEffect(title) { delay(350); if (title != d.group.name) c.vault.setTitle(id, title) }
    LaunchedEffect(body) { delay(350); if (body != d.body) c.vault.setBody(id, body) }
    LaunchedEffect(revealed) { if (revealed.isNotEmpty()) { delay(20_000); revealed = emptySet() } }
    LaunchedEffect(Unit) { c.vault.touch(id); if (newMode == "check") editField = Triple(null, null, FieldKind.CHECK) }
    val latestTitle by androidx.compose.runtime.rememberUpdatedState(title)
    val latestBody by androidx.compose.runtime.rememberUpdatedState(body)
    DisposableEffect(id) {
        onDispose {
            // Save what's typed and, like Keep, discard a note left completely empty.
            CoroutineScope(Dispatchers.IO).launch {
                val cur = c.vault.detail(id) ?: return@launch
                if (latestTitle != cur.group.name) c.vault.setTitle(id, latestTitle)
                if (latestBody != cur.body) c.vault.setBody(id, latestBody)
                if (latestTitle.isBlank() && latestBody.isBlank() && cur.sections.all { it.fields.isEmpty() } && cur.headings.isEmpty() && cur.group.labelList.isEmpty()) c.vault.deleteGroup(id)
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"
                    ctx.contentResolver.openInputStream(uri)!!.use { c.vault.addImage(id, imageTarget, it, "image", mime) }
                }
            }.onFailure { snackbar.showSnackbar("Couldn't add the image") }
        }
    }
    fun pickImage(section: String?) { imageTarget = section; c.vaultSession.keepUnlockedOnce(); picker.launch("image/*") }

    fun copy(f: VaultField) {
        c.vaultSession.touch()
        if (f.value.isEmpty()) return
        val sensitive = f.kind.secret || f.kind == FieldKind.CARD || d.group.isLocked
        SecureClipboard.copy(ctx, f.label.ifBlank { "Note" }, VaultFormat.copyText(f.kind, f.value), sensitive)
        scope.launch { snackbar.showSnackbar(if (sensitive) "Copied · clipboard clears in 30 s" else "Copied") }
    }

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
            BottomAppBar(containerColor = bg, tonalElevation = 0.dp, modifier = Modifier.imePadding()) {
                Box {
                    IconButton(onClick = { addMenu = true }, modifier = Modifier.testTag("note_add")) { Icon(Icons.Outlined.AddBox, "Add") }
                    DropdownMenu(addMenu, { addMenu = false }) {
                        DropdownMenuItem(text = { Text("Heading") }, leadingIcon = { Icon(Icons.Outlined.Title, null) }, onClick = { addMenu = false; addingHeading = true }, modifier = Modifier.testTag("note_add_heading"))
                        DropdownMenuItem(text = { Text("Checklist item") }, leadingIcon = { Icon(Icons.Outlined.CheckBox, null) }, onClick = { addMenu = false; editField = Triple(null, null, FieldKind.CHECK) })
                        DropdownMenuItem(text = { Text("Detail (name and value)") }, leadingIcon = { Icon(Icons.Outlined.ShortText, null) }, onClick = { addMenu = false; editField = Triple(null, null, FieldKind.TEXT) })
                        DropdownMenuItem(text = { Text("Image") }, leadingIcon = { Icon(Icons.Outlined.Image, null) }, onClick = { addMenu = false; pickImage(null) })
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
                            moreMenu = false; scope.launch { c.vault.duplicateGroup(id)?.let { nav.back(); nav.go("note/$it") } }
                        })
                        DropdownMenuItem(text = { Text("Send") }, leadingIcon = { Icon(Icons.Outlined.Share, null) }, onClick = {
                            moreMenu = false
                            c.vaultSession.keepUnlockedOnce()
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, c.vault.shareText(d)), "Send note"))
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
                        DropdownMenuItem(text = { Text("Remove empty lines") }, leadingIcon = { Icon(Icons.Outlined.UnfoldLess, null) }, onClick = {
                            moreMenu = false; scope.launch { val (nf, ns) = c.vault.removeEmpty(id); snackbar.showSnackbar("Removed $nf empty lines and $ns empty headings") }
                        })
                    }
                }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 24.dp)) {
            item {
                TextField(title, { title = it; c.vaultSession.touch() }, placeholder = { Text("Title", style = MaterialTheme.typography.headlineSmall) },
                    textStyle = MaterialTheme.typography.headlineSmall, colors = fieldColors, modifier = Modifier.fillMaxWidth().testTag("note_title"))
                TextField(body, { body = it; c.vaultSession.touch() }, placeholder = { Text("Note") },
                    textStyle = MaterialTheme.typography.bodyLarge, colors = fieldColors, modifier = Modifier.fillMaxWidth().testTag("note_body"))
            }
            d.top?.let { top ->
                items(top.fields, key = { it.id }) { f ->
                    LineRow(f, f.id in revealed, d.group.isLocked,
                        onToggle = { scope.launch { c.vault.toggleCheck(f.id) } },
                        onReveal = { revealed = if (f.id in revealed) revealed - f.id else revealed + f.id },
                        onCopy = { copy(f) }, onEdit = { editField = Triple(top.id, f, f.kind) },
                        onDelete = { scope.launch { c.vault.deleteField(f.id) } })
                }
            }
            items(d.headings, key = { it.id }) { s ->
                HeadingCard(
                    s, d.group.isLocked, revealed,
                    onToggle = { c.vaultSession.touch(); scope.launch { c.vault.setExpanded(s.id, !s.expanded) } },
                    onReveal = { f -> revealed = if (f.id in revealed) revealed - f.id else revealed + f.id },
                    onCopy = ::copy,
                    onCheck = { f -> scope.launch { c.vault.toggleCheck(f.id) } },
                    onEditField = { f -> editField = Triple(s.id, f, f.kind) },
                    onDeleteField = { f -> scope.launch { c.vault.deleteField(f.id) } },
                    onAdd = { kind -> if (kind == FieldKind.IMAGE) pickImage(s.id) else editField = Triple(s.id, null, kind) },
                    onRename = { headingDialog = s },
                    onMove = { delta -> scope.launch { c.vault.moveSection(s.id, delta) } },
                    onDelete = { deleteHeading = s },
                    onMoveField = { f, delta -> scope.launch { c.vault.moveField(f.id, delta) } },
                )
            }
            item {
                Row(Modifier.padding(start = 8.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { addingHeading = true }) { Icon(Icons.Outlined.Title, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add heading") }
                    TextButton(onClick = { editField = Triple(null, null, FieldKind.CHECK) }) { Icon(Icons.Outlined.CheckBox, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Checklist item") }
                }
                if (d.group.labelList.isNotEmpty()) FlowRow(Modifier.padding(start = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    d.group.labelList.forEach { l -> Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.07f), modifier = Modifier.clickable { labelsDialog = true }) {
                        Text(l, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) } }
                }
            }
        }
    }

    editField?.let { (sid, f, kind) ->
        VaultFieldDialog(f, onDismiss = { editField = null }, onDelete = f?.let { { scope.launch { c.vault.deleteField(it.id) }; editField = null } }, initialKind = kind) { label, value, k ->
            scope.launch { c.vault.saveField(sid ?: c.vault.topSection(id), f?.id, label, value, k) }
            editField = null
            // Checklist: the next item opens straight away, like Keep. Cancel stops.
            if (f == null && k == FieldKind.CHECK) scope.launch { delay(150); editField = Triple(sid, null, FieldKind.CHECK) }
        }
    }
    if (addingHeading) VaultSectionDialog(null, onDismiss = { addingHeading = false }) { name ->
        addingHeading = false
        scope.launch { val sid = c.vault.addSection(id, name); c.vault.setExpanded(sid, true); editField = Triple(sid, null, FieldKind.TEXT) }
    }
    headingDialog?.let { s -> VaultSectionDialog(s, onDismiss = { headingDialog = null }) { name -> scope.launch { c.vault.renameSection(s.id, name) }; headingDialog = null } }
    deleteHeading?.let { s -> ConfirmDialog("Delete “${s.name}”?", "The heading and its ${s.fields.size} lines are removed.", "Delete",
        onConfirm = { deleteHeading = null; scope.launch { c.vault.deleteSection(s.id) } }, onDismiss = { deleteHeading = null }, destructive = true) }
    if (palette) PaletteSheet(d.group.paper, onDismiss = { palette = false }) { scope.launch { c.vault.setPaper(id, it) } }
    if (labelsDialog) LabelsDialog(d.group.labelList, onDismiss = { labelsDialog = false }) { scope.launch { c.vault.setLabels(id, it) }; labelsDialog = false }
    if (reminderDialog) NoteReminderDialog(id, title.ifBlank { "Note" }, d.group.reminderId, onDismiss = { reminderDialog = false })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeadingCard(
    s: VaultSection, locked: Boolean, revealed: Set<String>,
    onToggle: () -> Unit, onReveal: (VaultField) -> Unit, onCopy: (VaultField) -> Unit, onCheck: (VaultField) -> Unit,
    onEditField: (VaultField) -> Unit, onDeleteField: (VaultField) -> Unit, onAdd: (FieldKind) -> Unit,
    onRename: () -> Unit, onMove: (Int) -> Unit, onDelete: () -> Unit, onMoveField: (VaultField, Int) -> Unit,
) {
    val rot by animateFloatAsState(if (s.expanded) 0f else -90f, label = "chev")
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggle).padding(vertical = 6.dp).testTag("note_heading_${s.name}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.ExpandMore, if (s.expanded) "Collapse" else "Expand", Modifier.rotate(rot).padding(horizontal = 4.dp))
            Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (!s.expanded && s.fields.isNotEmpty()) Text("${s.fields.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 4.dp))
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.MoreVert, "Heading options", Modifier.size(20.dp)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Add detail") }, onClick = { menu = false; onAdd(FieldKind.TEXT) })
                    DropdownMenuItem(text = { Text("Add checklist item") }, onClick = { menu = false; onAdd(FieldKind.CHECK) })
                    DropdownMenuItem(text = { Text("Add image") }, onClick = { menu = false; onAdd(FieldKind.IMAGE) })
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Move up") }, onClick = { menu = false; onMove(-1) })
                    DropdownMenuItem(text = { Text("Move down") }, onClick = { menu = false; onMove(1) })
                    DropdownMenuItem(text = { Text("Delete heading", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                }
            }
        }
        AnimatedVisibility(s.expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(start = 22.dp)) {
                s.fields.forEachIndexed { i, f ->
                    LineRow(f, f.id in revealed, locked, onToggle = { onCheck(f) }, onReveal = { onReveal(f) }, onCopy = { onCopy(f) }, onEdit = { onEditField(f) }, onDelete = { onDeleteField(f) },
                        onMoveUp = if (i > 0) ({ onMoveField(f, -1) }) else null, onMoveDown = if (i < s.fields.lastIndex) ({ onMoveField(f, 1) }) else null)
                }
                TextButton(onClick = { onAdd(FieldKind.TEXT) }, modifier = Modifier.testTag("note_add_detail_${s.name}")) {
                    Icon(Icons.Outlined.AddBox, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add details")
                }
            }
        }
        HorizontalDivider(color = Color.Black.copy(alpha = 0.06f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LineRow(
    f: VaultField, revealed: Boolean, locked: Boolean,
    onToggle: () -> Unit, onReveal: () -> Unit, onCopy: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
    onMoveUp: (() -> Unit)? = null, onMoveDown: (() -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        when (f.kind) {
            FieldKind.IMAGE -> noteImage(f.label)?.let { bmp ->
                Image(bmp.asImageBitmap(), "Image", contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = {}, onLongClick = { menu = true }))
            } ?: Box(Modifier.fillMaxWidth().height(120.dp))
            FieldKind.CHECK, FieldKind.CHECKED -> Row(Modifier.fillMaxWidth().combinedClickable(onClick = onEdit, onLongClick = { menu = true }), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(f.kind == FieldKind.CHECKED, { onToggle() })
                Text(f.value, style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (f.kind == FieldKind.CHECKED) TextDecoration.LineThrough else null),
                    color = if (f.kind == FieldKind.CHECKED) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            }
            else -> {
                val masked = VaultFormat.maskedByDefault(f.kind)
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).combinedClickable(onClick = onEdit, onLongClick = { menu = true }).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (f.label.isNotBlank()) Text(f.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.42f).padding(end = 8.dp))
                    Text(
                        if (f.value.isEmpty()) "—" else VaultFormat.display(f.kind, f.value, revealed || !masked),
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = if (masked || f.kind == FieldKind.NUMBER) FontFamily.Monospace else MaterialTheme.typography.bodyLarge.fontFamily),
                        fontWeight = if (f.label.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
                        modifier = Modifier.weight(if (f.label.isNotBlank()) 0.58f else 1f).testTag("vault_value_${f.label}"),
                    )
                    if (masked && f.value.isNotEmpty()) IconButton(onClick = onReveal, modifier = Modifier.size(40.dp)) {
                        Icon(if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (revealed) "Hide" else "Show", Modifier.size(20.dp))
                    }
                    if (f.value.isNotEmpty()) IconButton(onClick = onCopy, modifier = Modifier.size(40.dp).testTag("vault_copy_${f.label}")) { Icon(Icons.Outlined.ContentCopy, "Copy", Modifier.size(19.dp)) }
                }
            }
        }
        DropdownMenu(menu, { menu = false }) {
            if (f.kind != FieldKind.IMAGE) DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
            onMoveUp?.let { DropdownMenuItem(text = { Text("Move up") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, null) }, onClick = { menu = false; it() }) }
            onMoveDown?.let { DropdownMenuItem(text = { Text("Move down") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, null) }, onClick = { menu = false; it() }) }
            DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
        }
    }
}

// ================================================================================== small dialogs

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
