package com.sappa.annals.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.BuildConfig
import com.sappa.annals.core.time.DateStyle
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.data.prefs.ThemeMode
import com.sappa.annals.data.repo.JournalRepository
import com.sappa.annals.data.repo.Palette
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.CategoryIcons
import com.sappa.annals.ui.components.ConfirmDialog
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.EntryCard
import com.sappa.annals.ui.components.InfoBanner
import com.sappa.annals.ui.components.LabeledSwitchRow
import com.sappa.annals.ui.components.asColor
import com.sappa.annals.ui.components.categoryIcon
import com.sappa.annals.ui.components.relativeOrDate
import com.sappa.annals.ui.theme.Accents
import com.sappa.annals.ui.theme.LocalAnnalsColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScaffold(title: String, actions: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    val nav = LocalNav.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        content = content,
    )
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Group(title: String) {
    Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 22.dp, bottom = 4.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val nav = LocalNav.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val count by vm.entryCount.collectAsStateWithLifecycle()
    val lastBackup = settings.lastBackupAt?.let { SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(it)) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings", style = MaterialTheme.typography.headlineSmall) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)) },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WifiOff, null, tint = LocalAnnalsColors.current.gold)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Private by design", style = MaterialTheme.typography.titleSmall)
                        Text("$count entries, stored and encrypted only on this phone. No cloud, account or tracking. Web access works only on your Wi-Fi, and only when you turn it on.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Group("Data security")
            SettingRow(Icons.Outlined.Backup, "Backup & restore", lastBackup?.let { "Last backup $it" } ?: "Encrypted backups, automatic schedule, restore") { nav.go("backup") }
            SettingRow(Icons.Outlined.Lock, "App lock & privacy", if (settings.lockEnabled) "Locked with PIN" + (if (settings.biometricEnabled) " and biometrics" else "") else "PIN, biometrics, auto-lock, hide in recents") { nav.go("security") }
            val web by com.sappa.annals.web.WebAccess.state.collectAsState()
            SettingRow(Icons.Outlined.Computer, "Web access", if (web is com.sappa.annals.web.WebAccess.State.On) "On: open it from a computer on this Wi-Fi" else "Use Annals from a computer on the same Wi-Fi") { nav.go("webaccess") }
            SettingRow(Icons.Outlined.IosShare, "Export", "PDF, Excel, CSV, attachments (not encrypted)") { nav.go("export") }
            Group("Organise")
            SettingRow(Icons.Outlined.Category, "Categories", "Rename, recolour, add your own") { nav.go("categories") }
            SettingRow(Icons.Outlined.AutoAwesome, "On this day", if (settings.memoriesEnabled) "Memories from earlier years, daily notification on" else "Memories from earlier years") { nav.go("memories") }
            SettingRow(Icons.Outlined.AlarmOn, "Reminders", "Renewals, servicing, follow-ups") { nav.go("reminders") }
            SettingRow(Icons.Outlined.Star, "Favourites") { nav.go("list/favorites") }
            SettingRow(Icons.Outlined.Archive, "Archive", "Old entries kept out of the timeline") { nav.go("list/archived") }
            SettingRow(Icons.Outlined.RestoreFromTrash, "Recently deleted", "Recover within ${settings.trashDays} days") { nav.go("list/trash") }
            Group("Insights & maintenance")
            SettingRow(Icons.Outlined.BarChart, "Statistics & storage", "Entries by year, category, tag; attachment usage") { nav.go("stats") }
            SettingRow(Icons.Outlined.HealthAndSafety, "Data integrity & duplicates", "Verify database and files, find duplicates") { nav.go("datatools") }
            Group("Personalise")
            SettingRow(Icons.Outlined.Palette, "Appearance", "Theme, accent colour, date format") { nav.go("appearance") }
            SettingRow(Icons.Outlined.Info, "About Annals", "Version ${BuildConfig.VERSION_NAME} · privacy and security model") { nav.go("about") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(vm: MainViewModel) {
    val c = LocalContainer.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    SubScaffold("Appearance") { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Group("Theme")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(settings.themeMode == m, { vm.launch { c.settings.setTheme(m) } }, SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size)) {
                        Text(when (m) { ThemeMode.SYSTEM -> "System"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" })
                    }
                }
            }
            Group("Accent colour")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Accents.forEach { a ->
                    val sel = settings.accent == a.key
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp).clickable { vm.launch { c.settings.setAccent(a.key) } }) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(if (LocalAnnalsColors.current.isDark) a.dark else a.light)
                                .then(if (sel) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) { if (sel) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.surface) }
                        Text(a.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            Group("Date format")
            DateStyle.entries.forEach { d ->
                Row(Modifier.fillMaxWidth().clickable { vm.launch { c.settings.setDateStyle(d) } }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(settings.dateStyle == d, { vm.launch { c.settings.setDateStyle(d) } })
                    Text(d.format(java.time.LocalDate.now()), style = MaterialTheme.typography.bodyLarge)
                }
            }
            LabeledSwitchRow("24-hour time", null, settings.use24h, { v -> vm.launch { c.settings.setUse24h(v) } })
        }
    }
}

@Composable
fun SecurityScreen(vm: MainViewModel) {
    val c = LocalContainer.current
    val activity = LocalActivity.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    var setPin by remember { mutableStateOf(false) }
    var hasCred by remember { mutableStateOf(c.lock.hasCredential()) }
    var confirmOff by remember { mutableStateOf(false) }
    val bioAvailable = remember { activity.biometricAvailable() }
    SubScaffold("App lock & privacy") { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            LabeledSwitchRow("App lock", if (hasCred) "Ask for your PIN or password when opening Annals" else "Set a PIN or password to turn on", settings.lockEnabled && hasCred, { on ->
                if (on) { if (hasCred) { vm.launch { c.settings.setLockEnabled(true) } } else { setPin = true } } else { confirmOff = true }
            })
            if (hasCred) TextButton(onClick = { setPin = true }) { Text("Change PIN or password") }
            LabeledSwitchRow(
                "Unlock with biometrics", if (bioAvailable) "Fingerprint or face, with PIN as fallback" else "No biometrics enrolled on this phone",
                settings.biometricEnabled && bioAvailable, { on -> vm.launch { c.settings.setBiometric(on) } }, enabled = bioAvailable && settings.lockEnabled,
            )
            Group("Auto-lock after leaving the app")
            val opts = listOf(0 to "Immediately", 30 to "30 seconds", 60 to "1 minute", 300 to "5 minutes", 900 to "15 minutes")
            opts.forEach { (sec, label) ->
                Row(Modifier.fillMaxWidth().clickable(enabled = settings.lockEnabled) { vm.launch { c.settings.setLockTimeout(sec) } }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(settings.lockTimeoutSec == sec, { vm.launch { c.settings.setLockTimeout(sec) } }, enabled = settings.lockEnabled)
                    Text(label, style = MaterialTheme.typography.bodyLarge, color = if (settings.lockEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = LocalAnnalsColors.current.cardBorder)
            LabeledSwitchRow("Hide content in recent apps", "Blanks the app preview in the task switcher and blocks screenshots", settings.secureScreen, { v -> vm.launch { c.settings.setSecureScreen(v) } })
            Group("How Annals protects your data")
            SecurityPoint(Icons.Outlined.Shield, "Encrypted at rest", "The database (SQLCipher, AES-256) and every attachment (AES-256-GCM) are encrypted with keys protected by this phone's hardware keystore. Copying the app's files off the phone reveals nothing.")
            SecurityPoint(Icons.Outlined.Lock, "App lock", "Your PIN or password controls who can open the app on this phone. It is stored only as a salted PBKDF2 hash and is never in backups. Repeated wrong attempts are slowed down.")
            SecurityPoint(Icons.Outlined.Backup, "Backup encryption", "Backups use a separate backup password (Argon2id + AES-256-GCM). They can be restored on any phone with that password, and only with it.")
            SecurityPoint(Icons.Outlined.WifiOff, "No cloud", "Annals never contacts the internet. The only network feature is optional web access on your own Wi-Fi, which is off until you turn it on.")
            SecurityPoint(Icons.Outlined.Fingerprint, "Sensitive entries", "Mark an entry as sensitive to hide its contents in lists and require authentication to view it.")
        }
    }
    if (setPin) PinSetupDialog(onDone = { secret, numeric ->
        c.lock.setCredential(secret.toCharArray(), numeric); hasCred = true; setPin = false
        vm.launch { c.settings.setLockEnabled(true) }
    }, onDismiss = { setPin = false })
    if (confirmOff) ConfirmDialog("Turn off app lock?", "Anyone with access to this phone will be able to open Annals. Your data stays encrypted on the device. The Vault will ask you to set a new PIN next time.", "Turn off",
        onConfirm = { c.lock.clearCredential(); hasCred = false; vm.launch { c.settings.setLockEnabled(false); c.settings.setBiometric(false) } }, onDismiss = { confirmOff = false }, destructive = true)
}

@Composable
private fun SecurityPoint(icon: ImageVector, title: String, text: String) {
    Row(Modifier.padding(vertical = 8.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun PinSetupDialog(onDone: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    var numeric by remember { mutableStateOf(true) }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set app lock") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(numeric, { numeric = true; a = ""; b = "" }, label = { Text("PIN") })
                    FilterChip(!numeric, { numeric = false; a = ""; b = "" }, label = { Text("Password") })
                }
                val kb = KeyboardOptions(keyboardType = if (numeric) KeyboardType.NumberPassword else KeyboardType.Password)
                OutlinedTextField(a, { v -> if (!numeric || v.all { it.isDigit() }) a = v; err = null }, label = { Text(if (numeric) "PIN (4–12 digits)" else "Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = kb, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(b, { v -> if (!numeric || v.all { it.isDigit() }) b = v; err = null }, label = { Text("Repeat") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = kb, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text("This is separate from your backup password.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                err = when {
                    numeric && a.length !in 4..12 -> "Use 4 to 12 digits"
                    !numeric && a.length < 6 -> "Use at least 6 characters"
                    a != b -> "They don't match"
                    else -> null
                }
                if (err == null) onDone(a, numeric)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoriesScreen(vm: MainViewModel) {
    val c = LocalContainer.current
    val categories by vm.categories.collectAsStateWithLifecycle()
    val counts by remember { c.repo.entries.countsByCategory() }.collectAsState(emptyList())
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    SubScaffold("Categories", actions = {
        IconButton(onClick = { editing = CategoryEntity(JournalRepository.newId(), "", "other", Palette.tagColors.random(), categories.size) }) { Icon(Icons.Outlined.Add, "New category") }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            items(categories, key = { it.id }) { cat ->
                val n = counts.firstOrNull { it.key == cat.id }?.count ?: 0
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.sappa.annals.ui.components.CategoryBadge(cat, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(cat.name, style = MaterialTheme.typography.titleSmall)
                        Text("$n ${if (n == 1) "entry" else "entries"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { editing = cat }) { Icon(Icons.Outlined.Edit, "Edit") }
                    IconButton(onClick = { deleting = cat }) { Icon(Icons.Outlined.DeleteOutline, "Delete") }
                }
            }
        }
    }
    editing?.let { cat ->
        var name by remember(cat.id) { mutableStateOf(cat.name) }
        var icon by remember(cat.id) { mutableStateOf(cat.icon) }
        var color by remember(cat.id) { mutableStateOf(cat.color) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (cat.name.isEmpty()) "New category" else "Edit category") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryIcons.forEach { (key, vec) ->
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (icon == key) color.asColor().copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { icon = key },
                                contentAlignment = Alignment.Center,
                            ) { Icon(vec, key, tint = if (icon == key) color.asColor() else MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Palette.tagColors.forEach { col ->
                            Box(Modifier.size(32.dp).clip(CircleShape).background(col.asColor()).then(if (col == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier).clickable { color = col })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && categories.none { it.id != cat.id && it.name.equals(name.trim(), true) }, onClick = {
                    vm.launch { c.repo.saveCategory(cat.copy(name = name.trim(), icon = icon, color = color)) }; editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { cat ->
        ConfirmDialog("Delete “${cat.name}”?", "Entries in this category are kept and become uncategorised.", "Delete",
            onConfirm = { vm.launch { c.repo.deleteCategory(cat.id) } }, onDismiss = { deleting = null }, destructive = true)
    }
}

@Composable
fun EntryListScreen(vm: MainViewModel, kind: String) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val catMap by vm.categoryMap.collectAsStateWithLifecycle()
    val tagMap by vm.tagMap.collectAsStateWithLifecycle()
    val flow = remember(kind) {
        when (kind) {
            "archived" -> c.repo.entries.archived()
            "trash" -> c.repo.entries.trash()
            "drafts" -> c.repo.entries.drafts()
            else -> c.repo.entries.favorites()
        }
    }
    val list by flow.collectAsState(emptyList())
    var confirmEmpty by remember { mutableStateOf(false) }
    val title = when (kind) { "archived" -> "Archive"; "trash" -> "Recently deleted"; "drafts" -> "Drafts"; else -> "Favourites" }
    SubScaffold(title, actions = {
        if (kind == "trash" && list.isNotEmpty()) TextButton(onClick = { confirmEmpty = true }) { Text("Empty", color = MaterialTheme.colorScheme.error) }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp)) {
            if (kind == "trash") item { InfoBanner(Icons.Outlined.RestoreFromTrash, "Deleted entries are kept for ${settings.trashDays} days, then removed permanently with any attachments only they use.", Modifier.padding(bottom = 12.dp)) }
            if (list.isEmpty()) item { EmptyState(Icons.Outlined.Archive, "Nothing here", when (kind) { "trash" -> "Deleted entries appear here."; "archived" -> "Archive old entries to keep the timeline focused without deleting anything."; "drafts" -> "Unfinished entries appear here."; else -> "Star entries to find them quickly." }) }
            items(list, key = { it.id }) { e ->
                Column(Modifier.padding(bottom = 10.dp)) {
                    EntryCard(e, e.categoryId?.let { catMap[it] }, e.tagIdList.mapNotNull { tagMap[it] }, relativeOrDate(e.eventDate) { settings.dateStyle.format(it) },
                        onClick = { if (kind == "drafts") nav.editor(e.id) else nav.entry(e.id) })
                    if (kind == "trash") Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        OutlinedButton(onClick = { vm.launch { c.repo.restoreFromTrash(listOf(e.id)) } }) { Text("Restore") }
                        TextButton(onClick = { vm.launch { c.repo.deletePermanently(listOf(e.id)) } }) { Text("Delete forever", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    if (confirmEmpty) ConfirmDialog("Empty Recently deleted?", "${list.size} entries will be erased permanently. This cannot be undone.", "Empty",
        onConfirm = { vm.launch { c.repo.emptyTrash() } }, onDismiss = { confirmEmpty = false }, destructive = true)
}

@Composable
fun AboutScreen() {
    SubScaffold("About Annals") { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text("Annals", style = MaterialTheme.typography.displaySmall)
            Text("Private journal & life-events archive · version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            listOf(
                "Your data stays on this phone" to "No account, registration, cloud or internet permission. No ads, analytics or tracking.",
                "Encrypted everywhere" to "Database and attachments are encrypted at rest; backups are encrypted end to end with your backup password.",
                "Built to last" to "Descriptions are stored as plain Markdown and exports use open formats (PDF, CSV, XLSX, ZIP), so your records remain readable for decades.",
                "Moving to a new phone" to "Make an encrypted backup, copy the .annals file to the new phone (or a USB drive), install Annals and choose Restore.",
            ).forEach { (t, d) ->
                Text(t, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 14.dp))
                Text(d, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(20.dp))
            Text("Fonts: Lora and Inter (SIL Open Font License). Encryption: SQLCipher, Bouncy Castle (Argon2id), Android Keystore.", style = MaterialTheme.typography.bodySmall, color = LocalAnnalsColors.current.subtle)
        }
    }
}

@Suppress("unused")
private fun iconFor(key: String) = categoryIcon(key)
