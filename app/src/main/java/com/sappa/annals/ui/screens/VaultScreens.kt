package com.sappa.annals.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.security.VaultSession
import com.sappa.annals.core.vault.FieldKind
import com.sappa.annals.core.vault.PasswordGenerator
import com.sappa.annals.core.vault.VaultFormat
import com.sappa.annals.core.vault.VaultTemplates
import com.sappa.annals.data.db.VaultGroupSummary
import com.sappa.annals.data.repo.VaultField
import com.sappa.annals.data.repo.VaultSection
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.LocalSnackbar
import com.sappa.annals.ui.components.ConfirmDialog
import com.sappa.annals.ui.components.EmptyState
import com.sappa.annals.ui.components.asColor
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// ================================================================================== shared bits

val VaultIcons: Map<String, ImageVector> = linkedMapOf(
    "bank" to Icons.Outlined.AccountBalance,
    "card" to Icons.Outlined.CreditCard,
    "login" to Icons.Outlined.Login,
    "email" to Icons.Outlined.Email,
    "wifi" to Icons.Outlined.Wifi,
    "shield" to Icons.Outlined.Shield,
    "id" to Icons.Outlined.Badge,
    "phone" to Icons.Outlined.PhoneAndroid,
    "home" to Icons.Outlined.Home,
    "web" to Icons.Outlined.Language,
    "key" to Icons.Outlined.Key,
    "note" to Icons.AutoMirrored.Outlined.Notes,
    "folder" to Icons.Outlined.Folder,
)

fun vaultIcon(key: String?): ImageVector = VaultIcons[key] ?: Icons.Outlined.Folder

val VaultColors = listOf(0xFF1F4E79, 0xFF6A1B9A, 0xFF00695C, 0xFFC62828, 0xFF0277BD, 0xFF2E7D32, 0xFFEF6C00, 0xFF455A64, 0xFF7A5A1E, 0xFFAD1457)

/**
 * Clipboard for secrets: marks the clip as sensitive (hidden from the Android 13+ preview and
 * keyboard suggestions) and clears it after [CLEAR_MS] if it still holds what we copied.
 */
object SecureClipboard {
    const val CLEAR_MS = 30_000L
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    fun copy(context: Context, label: String, text: String, sensitive: Boolean) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
            }
        }
        cm.setPrimaryClip(clip)
        pending?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            val still = runCatching { cm.primaryClip?.getItemAt(0)?.text?.toString() }.getOrNull()
            if (still == null || still == text) {
                if (Build.VERSION.SDK_INT >= 28) runCatching { cm.clearPrimaryClip() } else cm.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
        pending = r
        handler.postDelayed(r, CLEAR_MS)
    }
}

/** Keeps the Vault's idle timer and returns seconds left; the Vault locks itself at zero. */
@Composable
private fun rememberVaultCountdown(): Long {
    val session = LocalContainer.current.vaultSession
    var left by remember { mutableLongStateOf(session.check()) }
    LaunchedEffect(Unit) { while (true) { left = session.check(); delay(1000) } }
    return left / 1000
}

@Composable
private fun VaultBadge(icon: String, color: Long, size: Int = 44) {
    val c = color.asColor()
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 3.4).dp)).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Icon(vaultIcon(icon), null, tint = c, modifier = Modifier.size((size * 0.52).dp))
    }
}

// ================================================================================== lock

/** Wraps Vault content behind its own unlock. */
@Composable
fun VaultGate(content: @Composable () -> Unit) {
    val c = LocalContainer.current
    val unlocked by c.vaultSession.unlocked.collectAsStateWithLifecycle()
    if (unlocked) content() else VaultLockPane()
}

@Composable
private fun VaultLockPane() {
    val c = LocalContainer.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var hasPin by remember { mutableStateOf(c.lock.hasCredential()) }
    val numeric = remember(hasPin) { c.lock.credentialIsNumeric() }
    val bio = remember { activity.biometricAvailable() }
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var setPin by remember { mutableStateOf(false) }

    fun tryBio() = activity.authenticate("Unlock Vault", onSuccess = { c.vaultSession.unlock() }, onFail = { err = it.takeIf { m -> m.isNotBlank() } })
    LaunchedEffect(hasPin) { if (hasPin && bio) tryBio() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 48.dp).testTag("vault_lock"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("Vault", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Bank details, cards, logins and other secrets. Encrypted twice on this phone and never shown in search, exports or notifications.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (!hasPin) {
            Text("Set a PIN first. It protects the Vault and can also lock the whole app.", style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(bottom = 16.dp))
            Button(onClick = { setPin = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Icon(Icons.Outlined.Lock, null); Spacer(Modifier.width(8.dp)); Text("Set a PIN") }
        } else {
            OutlinedTextField(
                pin, { v -> if (!numeric || v.all { it.isDigit() }) { pin = v; err = null } },
                label = { Text(if (numeric) "App PIN" else "App password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.NumberPassword else KeyboardType.Password),
                isError = err != null, supportingText = { err?.let { Text(it) } },
                modifier = Modifier.fillMaxWidth().testTag("vault_pin"), shape = MaterialTheme.shapes.medium,
            )
            Button(
                enabled = pin.isNotEmpty() && !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        val wait = c.lock.lockoutRemaining()
                        val ok = if (wait > 0) null else withContext(Dispatchers.Default) { c.lock.verify(pin.toCharArray()) }
                        busy = false
                        when (ok) {
                            true -> { pin = ""; c.vaultSession.unlock() }
                            false -> { pin = ""; err = "That's not right" }
                            null -> err = "Too many tries. Wait ${wait / 1000 + 1} s."
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp).padding(top = 4.dp).testTag("vault_unlock"),
            ) { Icon(Icons.Outlined.LockOpen, null); Spacer(Modifier.width(8.dp)); Text("Unlock") }
            if (bio) TextButton(onClick = { tryBio() }, modifier = Modifier.padding(top = 8.dp)) {
                Icon(Icons.Outlined.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("Use fingerprint or face")
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Locks after ${VaultSession.TIMEOUT_MS / 60000} minutes without use and whenever you leave the app.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
    if (setPin) PinSetupDialog(onDone = { secret, num ->
        c.lock.setCredential(secret.toCharArray(), num); hasPin = true; setPin = false; c.vaultSession.unlock()
    }, onDismiss = { setPin = false })
}

// ================================================================================== list

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen() = VaultGate { VaultHome() }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun VaultHome() {
    val c = LocalContainer.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val groups by remember { c.vault.observeGroups() }.collectAsState(initial = null)
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var hits by remember { mutableStateOf<Set<String>?>(null) }
    var creating by remember { mutableStateOf(false) }
    val left = rememberVaultCountdown()

    LaunchedEffect(query) {
        c.vaultSession.touch()
        hits = if (query.isBlank()) null else { delay(120); c.vault.search(query) }
    }
    val shown = groups.orEmpty().filter { hits == null || it.id in hits!! }.let { l ->
        when (filter) {
            "fav" -> l.filter { it.isFavorite }
            "recent" -> l.filter { it.accessedAt != null }.sortedByDescending { it.accessedAt }.take(10)
            else -> l
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vault", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(end = 4.dp)) {
                        Text("Locks in %d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                    IconButton(onClick = { c.vaultSession.lock() }) { Icon(Icons.Outlined.Lock, "Lock now") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("New group") }, modifier = Modifier.testTag("vault_new"))
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().testTag("vault_search"),
                    placeholder = { Text("Search banks, cards, logins…") }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true,
                    shape = RoundedCornerShape(50),
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Refresh, "Clear") } },
                )
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(filter == "all", { filter = "all" }, label = { Text("All ${groups?.size ?: 0}") })
                    FilterChip(filter == "fav", { filter = "fav" }, label = { Text("Favourites") }, leadingIcon = { Icon(Icons.Outlined.Star, null, Modifier.size(16.dp)) })
                    FilterChip(filter == "recent", { filter = "recent" }, label = { Text("Recently opened") })
                }
                if (query.isNotBlank()) Text("Searches names, sub-groups and field names. Values are never searched.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            if (groups != null && groups!!.isEmpty()) item {
                EmptyState(Icons.Outlined.Shield, "Your Vault is empty",
                    "Add a bank, card or login. Each group holds sub-groups like Debit card or Net banking, and each of those holds details such as account number or PIN.") {
                    FilledTonalButton(onClick = { creating = true }) { Text("Add your first group") }
                }
            } else if (groups != null && shown.isEmpty()) item {
                Text(if (query.isNotBlank()) "Nothing matches “$query”." else "Nothing here yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            items(shown, key = { it.id }) { g -> VaultGroupCard(g, query) { c.vaultSession.touch(); nav.go("vault/${g.id}") } }
        }
    }
    if (creating) NewVaultGroupSheet(onDismiss = { creating = false }) { name, t ->
        creating = false
        scope.launch { val id = c.vault.createGroup(name, t); nav.go("vault/$id?new=1") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultGroupCard(g: VaultGroupSummary, query: String, onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder),
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            VaultBadge(g.icon, g.color)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (g.isFavorite) Icon(Icons.Filled.Star, "Favourite", tint = LocalAnnalsColors.current.gold, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                }
                if (g.note.isNotBlank()) Text(g.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (g.sections.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    g.sections.take(6).forEach { s ->
                        val match = query.isNotBlank() && s.contains(query.trim(), ignoreCase = true)
                        Surface(shape = RoundedCornerShape(50), color = if (match) g.color.asColor().copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Text(s, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                color = if (match) g.color.asColor() else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (g.sections.size > 6) Text("+${g.sections.size - 6}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
                }
                Text("${g.sections.size} sub-group${if (g.sections.size == 1) "" else "s"} · ${g.fieldCount} detail${if (g.fieldCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NewVaultGroupSheet(onDismiss: () -> Unit, onCreate: (String, VaultTemplates.Template) -> Unit) {
    var template by remember { mutableStateOf(VaultTemplates.all.first()) }
    var name by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text("New Vault group", style = MaterialTheme.typography.titleLarge)
            Text("Pick a starting layout. You can rename, add or remove anything later.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            VaultTemplates.all.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    row.forEach { t ->
                        val sel = t == template
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (sel) t.color.asColor().copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) t.color.asColor() else LocalAnnalsColors.current.cardBorder),
                            modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable { template = t },
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                VaultBadge(t.icon, t.color, 36)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            OutlinedTextField(
                name, { name = it }, label = { Text("Name") },
                placeholder = { Text(when (template.key) { "bank" -> "e.g. ABC Bank"; "card" -> "e.g. XYZ Platinum card"; "login" -> "e.g. Netflix"; "wifi" -> "e.g. Home Wi-Fi"; else -> template.title }) },
                singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("vault_group_name"), shape = MaterialTheme.shapes.medium,
            )
            if (template.sections.isNotEmpty()) Text("Includes: " + template.sections.joinToString(" · ") { it.name }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            Button(onClick = { onCreate(name, template) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(50.dp).testTag("vault_create")) { Text("Create") }
        }
    }
}

// ================================================================================== group detail

@Composable
fun VaultGroupScreen(groupId: String, isNew: Boolean) = VaultGate { VaultGroupDetailScreen(groupId, isNew) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultGroupDetailScreen(groupId: String, isNew: Boolean) {
    val c = LocalContainer.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val detail by remember(groupId) { c.vault.observeDetail(groupId) }.collectAsState(initial = null)
    var loaded by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    var revealed by remember { mutableStateOf(setOf<String>()) }
    var editField by remember { mutableStateOf<Pair<String, VaultField?>?>(null) }
    var sectionDialog by remember { mutableStateOf<VaultSection?>(null) }
    var addingSection by remember { mutableStateOf(false) }
    var editGroup by remember { mutableStateOf(false) }
    var deleteGroup by remember { mutableStateOf(false) }
    var deleteSection by remember { mutableStateOf<VaultSection?>(null) }
    var menu by remember { mutableStateOf(false) }
    rememberVaultCountdown()

    LaunchedEffect(groupId) { c.vault.touch(groupId) }
    LaunchedEffect(detail) {
        val d = detail ?: return@LaunchedEffect
        if (!loaded) {
            loaded = true
            // One sub-group, or a group just made from a template: open the first one straight away.
            if (d.sections.size == 1 || isNew) d.sections.firstOrNull()?.let { expanded = expanded + it.id }
        }
    }
    // Hide revealed values again after 20 s.
    LaunchedEffect(revealed) { if (revealed.isNotEmpty()) { delay(20_000); revealed = emptySet() } }

    fun copy(f: VaultField) {
        c.vaultSession.touch()
        if (f.value.isEmpty()) return
        val sensitive = f.kind.secret || f.kind == FieldKind.CARD
        SecureClipboard.copy(ctx, f.label, VaultFormat.copyText(f.kind, f.value), sensitive)
        scope.launch { snackbar.showSnackbar(if (sensitive) "${f.label} copied · clipboard clears in 30 s" else "${f.label} copied") }
    }

    val d = detail
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(d?.group?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                actions = {
                    if (d != null) {
                        IconButton(onClick = { scope.launch { c.vault.setFavorite(groupId, !d.group.isFavorite) } }) {
                            if (d.group.isFavorite) Icon(Icons.Filled.Star, "Unfavourite", tint = LocalAnnalsColors.current.gold) else Icon(Icons.Outlined.StarBorder, "Favourite")
                        }
                        val all = d.sections.isNotEmpty() && expanded.containsAll(d.sections.map { it.id })
                        IconButton(onClick = { expanded = if (all) emptySet() else d.sections.map { it.id }.toSet(); c.vaultSession.touch() }) {
                            Icon(if (all) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore, if (all) "Collapse all" else "Expand all")
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("Edit name, icon & note") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; editGroup = true })
                                DropdownMenuItem(text = { Text("Add sub-group") }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { menu = false; addingSection = true })
                                DropdownMenuItem(text = { Text("Duplicate group") }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) }, onClick = {
                                    menu = false
                                    scope.launch { c.vault.duplicateGroup(groupId)?.let { nav.back(); nav.go("vault/$it") } }
                                })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Delete group", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = { menu = false; deleteGroup = true })
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        if (d == null) return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    VaultBadge(d.group.icon, d.group.color, 56)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.group.name, style = MaterialTheme.typography.headlineSmall)
                        val fields = d.sections.sumOf { it.fields.size }
                        Text("${d.sections.size} sub-groups · $fields details · updated ${fmtDate(d.group.modifiedAt)}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (d.group.note.isNotBlank()) Text(d.group.note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp))
            }
            if (d.sections.isEmpty()) item {
                EmptyState(Icons.Outlined.Folder, "No sub-groups yet", "Add one such as Savings account, Debit card or Net banking.") {
                    FilledTonalButton(onClick = { addingSection = true }) { Text("Add sub-group") }
                }
            }
            items(d.sections, key = { it.id }) { s ->
                VaultSectionCard(
                    s, color = d.group.color.asColor(), expanded = s.id in expanded, revealed = revealed,
                    onToggle = { c.vaultSession.touch(); expanded = if (s.id in expanded) expanded - s.id else expanded + s.id },
                    onReveal = { f -> c.vaultSession.touch(); revealed = if (f.id in revealed) revealed - f.id else revealed + f.id },
                    onCopy = ::copy,
                    onEditField = { f -> c.vaultSession.touch(); editField = s.id to f },
                    onAddField = { c.vaultSession.touch(); editField = s.id to null },
                    onRename = { sectionDialog = s },
                    onMove = { delta -> scope.launch { c.vault.moveSection(s.id, delta) } },
                    onDelete = { deleteSection = s },
                    onMoveField = { f, delta -> scope.launch { c.vault.moveField(f.id, delta) } },
                )
            }
            if (d.sections.isNotEmpty()) item {
                OutlinedButton(onClick = { addingSection = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text("Add sub-group")
                }
            }
        }
    }

    editField?.let { (sid, f) ->
        VaultFieldDialog(f, onDismiss = { editField = null }, onDelete = f?.let { { scope.launch { c.vault.deleteField(it.id) }; editField = null } }) { label, value, kind ->
            scope.launch { c.vault.saveField(sid, f?.id, label, value, kind) }
            editField = null
        }
    }
    if (addingSection) VaultSectionDialog(null, onDismiss = { addingSection = false }) { name, preset ->
        addingSection = false
        scope.launch { val id = c.vault.addSection(groupId, name, preset); expanded = expanded + id }
    }
    sectionDialog?.let { s -> VaultSectionDialog(s, onDismiss = { sectionDialog = null }) { name, _ -> scope.launch { c.vault.renameSection(s.id, name) }; sectionDialog = null } }
    if (editGroup && d != null) VaultGroupEditDialog(d.group.name, d.group.icon, d.group.color, d.group.note, onDismiss = { editGroup = false }) { n, i, col, note ->
        scope.launch { c.vault.updateGroup(groupId, n, i, col, note) }; editGroup = false
    }
    if (deleteGroup && d != null) ConfirmDialog("Delete “${d.group.name}”?", "All its sub-groups and details are removed from this phone. Older backups still contain them.", "Delete",
        onConfirm = { deleteGroup = false; scope.launch { c.vault.deleteGroup(groupId); nav.back() } }, onDismiss = { deleteGroup = false }, destructive = true)
    deleteSection?.let { s -> ConfirmDialog("Delete “${s.name}”?", "Its ${s.fields.size} details are removed.", "Delete",
        onConfirm = { deleteSection = null; scope.launch { c.vault.deleteSection(s.id) } }, onDismiss = { deleteSection = null }, destructive = true) }
}

private fun fmtDate(ms: Long): String = DateTimeFormatter.ofPattern("d MMM yyyy").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultSectionCard(
    s: VaultSection, color: Color, expanded: Boolean, revealed: Set<String>,
    onToggle: () -> Unit, onReveal: (VaultField) -> Unit, onCopy: (VaultField) -> Unit, onEditField: (VaultField) -> Unit, onAddField: () -> Unit,
    onRename: () -> Unit, onMove: (Int) -> Unit, onDelete: () -> Unit, onMoveField: (VaultField, Int) -> Unit,
) {
    val rot by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    var menu by remember { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, if (expanded) color.copy(alpha = 0.45f) else LocalAnnalsColors.current.cardBorder),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp).testTag("vault_section_${s.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(vaultIcon(s.icon), null, tint = color, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.titleMedium)
                    Text(if (expanded) "${s.fields.size} details" else s.fields.take(3).joinToString(" · ") { it.label }.ifEmpty { "No details yet" },
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Sub-group options", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Add detail") }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { menu = false; onAddField() })
                        DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; onRename() })
                        DropdownMenuItem(text = { Text("Move up") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, null) }, onClick = { menu = false; onMove(-1) })
                        DropdownMenuItem(text = { Text("Move down") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, null) }, onClick = { menu = false; onMove(1) })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Delete sub-group", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                    }
                }
                Icon(Icons.Outlined.ExpandMore, if (expanded) "Collapse" else "Expand", modifier = Modifier.rotate(rot).padding(end = 8.dp))
            }
            AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(bottom = 6.dp)) {
                    HorizontalDivider(color = LocalAnnalsColors.current.cardBorder)
                    s.fields.forEachIndexed { i, f ->
                        VaultFieldRow(f, f.id in revealed, onReveal = { onReveal(f) }, onCopy = { onCopy(f) }, onEdit = { onEditField(f) },
                            onMoveUp = if (i > 0) ({ onMoveField(f, -1) }) else null, onMoveDown = if (i < s.fields.lastIndex) ({ onMoveField(f, 1) }) else null)
                        if (i < s.fields.lastIndex) HorizontalDivider(Modifier.padding(start = 14.dp), color = LocalAnnalsColors.current.cardBorder.copy(alpha = 0.6f))
                    }
                    TextButton(onClick = onAddField, modifier = Modifier.padding(start = 6.dp)) { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add detail") }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultFieldRow(f: VaultField, revealed: Boolean, onReveal: () -> Unit, onCopy: () -> Unit, onEdit: () -> Unit, onMoveUp: (() -> Unit)?, onMoveDown: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    val masked = VaultFormat.maskedByDefault(f.kind)
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).combinedClickable(onClick = onEdit, onLongClick = { menu = true }).padding(start = 14.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Column 1: field name
            Text(f.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.42f).padding(end = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Column 2: value
            val shown = VaultFormat.display(f.kind, f.value, revealed || !masked)
            if (f.value.isEmpty()) Text("Add", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), modifier = Modifier.weight(0.58f))
            else Text(
                shown, modifier = Modifier.weight(0.58f).testTag("vault_value_${f.label}"),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = if (f.kind.secret || f.kind == FieldKind.CARD || f.kind == FieldKind.NUMBER) FontFamily.Monospace else MaterialTheme.typography.bodyLarge.fontFamily,
                    letterSpacing = if (f.kind.secret && !revealed) MaterialTheme.typography.bodyLarge.letterSpacing else MaterialTheme.typography.bodyLarge.letterSpacing,
                ),
                fontWeight = FontWeight.Medium, maxLines = if (f.kind == FieldKind.NOTE) 6 else 2, overflow = TextOverflow.Ellipsis,
            )
            if (masked && f.value.isNotEmpty()) IconButton(onClick = onReveal, modifier = Modifier.size(40.dp)) {
                Icon(if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (revealed) "Hide" else "Show", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Spacer(Modifier.width(40.dp))
            IconButton(onClick = onCopy, enabled = f.value.isNotEmpty(), modifier = Modifier.size(40.dp).testTag("vault_copy_${f.label}")) {
                Icon(Icons.Outlined.ContentCopy, "Copy ${f.label}", modifier = Modifier.size(19.dp))
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; onEdit() })
            onMoveUp?.let { DropdownMenuItem(text = { Text("Move up") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, null) }, onClick = { menu = false; it() }) }
            onMoveDown?.let { DropdownMenuItem(text = { Text("Move down") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, null) }, onClick = { menu = false; it() }) }
        }
    }
}

// ================================================================================== dialogs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultFieldDialog(f: VaultField?, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (String, String, FieldKind) -> Unit) {
    var label by remember { mutableStateOf(f?.label ?: "") }
    var value by remember { mutableStateOf(f?.value ?: "") }
    var kind by remember { mutableStateOf(f?.kind ?: FieldKind.TEXT) }
    var kindTouched by remember { mutableStateOf(f != null) }
    var show by remember { mutableStateOf(f == null || !(f.kind.secret)) }
    var labelOpen by remember { mutableStateOf(false) }
    var kindOpen by remember { mutableStateOf(false) }
    var generator by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (f == null) "Add detail" else "Edit detail") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val suggestions = VaultTemplates.labelSuggestions.filter { label.isBlank() || (it.contains(label, true) && !it.equals(label, true)) }.take(8)
                ExposedDropdownMenuBox(labelOpen && suggestions.isNotEmpty(), { labelOpen = it }) {
                    OutlinedTextField(
                        label, { label = it; labelOpen = true; if (!kindTouched) kind = FieldKind.guess(it) },
                        label = { Text("Field name") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable).testTag("vault_field_label"),
                    )
                    ExposedDropdownMenu(labelOpen && suggestions.isNotEmpty(), { labelOpen = false }) {
                        suggestions.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { label = s; labelOpen = false; if (!kindTouched) kind = FieldKind.guess(s) }) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                ExposedDropdownMenuBox(kindOpen, { kindOpen = it }) {
                    OutlinedTextField(
                        kind.label, {}, readOnly = true, label = { Text("Type") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(kindOpen) },
                        supportingText = { if (kind.secret) Text("Hidden until you tap the eye. Copies are cleared after 30 s.") else if (kind == FieldKind.CARD) Text("Shown as •••• 1234 until revealed.") },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(kindOpen, { kindOpen = false }) {
                        FieldKind.entries.forEach { k -> DropdownMenuItem(text = { Text(k.label) }, onClick = { kind = k; kindTouched = true; kindOpen = false; if (k.secret) show = false }) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value, { v -> value = if (kind == FieldKind.CARD) v.filter { it.isDigit() || it == ' ' }.take(23) else v },
                    label = { Text("Value") }, shape = MaterialTheme.shapes.medium,
                    singleLine = kind != FieldKind.NOTE, minLines = if (kind == FieldKind.NOTE) 3 else 1,
                    visualTransformation = if (kind.secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = when (kind) {
                        FieldKind.SECRET -> KeyboardType.Password; FieldKind.CARD, FieldKind.NUMBER -> KeyboardType.Number
                        FieldKind.EMAIL -> KeyboardType.Email; FieldKind.URL -> KeyboardType.Uri; FieldKind.PHONE -> KeyboardType.Phone; else -> KeyboardType.Text
                    }, autoCorrectEnabled = false),
                    trailingIcon = {
                        Row {
                            if (kind.secret) IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (show) "Hide" else "Show") }
                            if (kind == FieldKind.SECRET) IconButton(onClick = { generator = true }) { Icon(Icons.Outlined.Password, "Generate password") }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("vault_field_value"),
                )
                if (kind == FieldKind.SECRET && value.length >= 4 && value.any { !it.isDigit() }) {
                    val (lbl, p) = PasswordGenerator.strengthLabel(value)
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp).clip(RoundedCornerShape(2.dp)))
                    Text(lbl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
                if (onDelete != null) TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp)); Text("Delete this detail", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(label, value.trim().let { if (kind == FieldKind.CARD) it.filter { c -> c.isDigit() } else it }, kind) }, enabled = label.isNotBlank(), modifier = Modifier.testTag("vault_field_save")) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (generator) PasswordGeneratorDialog(onDismiss = { generator = false }) { value = it; show = true; generator = false }
    if (confirmDelete && onDelete != null) ConfirmDialog("Delete “$label”?", "This detail is removed from the Vault.", "Delete", onConfirm = { confirmDelete = false; onDelete() }, onDismiss = { confirmDelete = false }, destructive = true)
}

@Composable
private fun PasswordGeneratorDialog(onDismiss: () -> Unit, onUse: (String) -> Unit) {
    var length by remember { mutableStateOf(16f) }
    var upper by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf(true) }
    var symbols by remember { mutableStateOf(true) }
    var pinOnly by remember { mutableStateOf(false) }
    fun gen() = PasswordGenerator.generate(PasswordGenerator.Options(length.toInt(), upper, digits, symbols, pinOnly))
    var pw by remember { mutableStateOf(gen()) }
    LaunchedEffect(length.toInt(), upper, digits, symbols, pinOnly) { pw = gen() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Generate") },
        text = {
            Column {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(pw, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
                        IconButton(onClick = { pw = gen() }) { Icon(Icons.Outlined.Refresh, "New") }
                    }
                }
                val (lbl, p) = PasswordGenerator.strengthLabel(pw)
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp).clip(RoundedCornerShape(2.dp)))
                Text("$lbl · ${PasswordGenerator.entropyBits(pw).toInt()} bits", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Length ${length.toInt()}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                Slider(length, { length = it }, valueRange = if (pinOnly) 4f..12f else 8f..40f)
                GenSwitch("Digits only (PIN)", pinOnly) { pinOnly = it; length = if (it) 6f else 16f }
                if (!pinOnly) {
                    GenSwitch("Capital letters", upper) { upper = it }
                    GenSwitch("Numbers", digits) { digits = it }
                    GenSwitch("Symbols", symbols) { symbols = it }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onUse(pw) }) { Text("Use") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun GenSwitch(label: String, v: Boolean, on: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { on(!v) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(v, on)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultSectionDialog(existing: VaultSection?, onDismiss: () -> Unit, onSave: (String, VaultTemplates.Section?) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var preset by remember { mutableStateOf<VaultTemplates.Section?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add sub-group" else "Rename sub-group") },
        text = {
            Column {
                OutlinedTextField(name, { name = it; if (preset?.name != it) preset = null }, label = { Text("Name") }, placeholder = { Text("e.g. Debit card") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium)
                if (existing == null) {
                    Text("Or start from", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        VaultTemplates.sectionPresets.forEach { p -> FilterChip(preset == p, { preset = p; name = p.name }, label = { Text(p.name) }, leadingIcon = { Icon(vaultIcon(p.icon), null, Modifier.size(16.dp)) }) }
                    }
                    preset?.let { Text("Adds: " + it.fields.joinToString(", ") { f -> f.label }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, preset) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultGroupEditDialog(name0: String, icon0: String, color0: Long, note0: String, onDismiss: () -> Unit, onSave: (String, String, Long, String) -> Unit) {
    var name by remember { mutableStateOf(name0) }
    var icon by remember { mutableStateOf(icon0) }
    var color by remember { mutableStateOf(color0) }
    var note by remember { mutableStateOf(note0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit group") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium)
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional, not secret)") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = MaterialTheme.shapes.medium, maxLines = 3)
                Text("Icon", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VaultIcons.forEach { (k, v) ->
                        val sel = k == icon
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) color.asColor().copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh).clickable { icon = k }, contentAlignment = Alignment.Center) {
                            Icon(v, k, tint = if (sel) color.asColor() else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("Colour", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VaultColors.forEach { col ->
                        Box(Modifier.size(32.dp).clip(CircleShape).background(col.asColor()).clickable { color = col }, contentAlignment = Alignment.Center) {
                            if (col == color) Box(Modifier.size(12.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, icon, color, note) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
