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
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ViewHeadline
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.ui.unit.sp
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
internal fun rememberVaultCountdown(): Long {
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
internal fun VaultLockPane(forNote: Boolean = false) {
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

    fun tryBio() = activity.authenticate(if (forNote) "Unlock note" else "Unlock Vault", onSuccess = { c.vaultSession.unlock() }, onFail = { err = it.takeIf { m -> m.isNotBlank() } })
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
        Text(if (forNote) "Locked note" else "Vault", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (forNote) "This note is locked. Its text stays hidden in the notes list, search and exports." else "Bank details, cards, logins and other secrets. Encrypted twice on this phone and never shown in search, exports or notifications.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (!hasPin) {
            Text("Set a PIN first. It protects the Vault and locked notes, and can also lock the whole app.", style = MaterialTheme.typography.bodyMedium,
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
    val compact by remember { c.settings.vaultCompact }.collectAsState(initial = false)
    val left = rememberVaultCountdown()
    val snackbar = LocalSnackbar.current
    var blank by remember { mutableStateOf(0) }
    LaunchedEffect(groups) { blank = c.vault.countEmpty() }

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
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Clear") } },
                )
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(filter == "all", { filter = "all" }, label = { Text("All · ${groups?.size ?: 0}") })
                        FilterChip(filter == "fav", { filter = "fav" }, label = { Text("Favourites") }, leadingIcon = { Icon(Icons.Outlined.Star, null, Modifier.size(16.dp)) })
                        FilterChip(filter == "recent", { filter = "recent" }, label = { Text("Recently opened") })
                    }
                    // View mode: detailed cards or a compact list of group names. Remembered.
                    IconButton(onClick = { scope.launch { c.settings.setVaultCompact(!compact) } }, modifier = Modifier.testTag("vault_view_mode")) {
                        Icon(if (compact) Icons.Outlined.ViewAgenda else Icons.Outlined.ViewHeadline, if (compact) "Detailed view" else "Compact view")
                    }
                }
                if (blank > 0) Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
                        Text("$blank blank field${if (blank == 1) "" else "s"} in your Vault", style = MaterialTheme.typography.titleSmall)
                        Text("Remove every field with no value, and sub-groups left empty. Anything you filled in stays.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Row(Modifier.align(Alignment.End)) {
                            TextButton(onClick = {
                                scope.launch {
                                    val (nf, ns) = c.vault.removeEmpty()
                                    blank = 0
                                    snackbar.showSnackbar("Removed $nf blank fields and $ns empty sub-groups")
                                }
                            }, modifier = Modifier.testTag("vault_cleanup")) { Text("Clean up") }
                        }
                    }
                }
                if (query.isNotBlank()) Text("Searches names, sub-groups and field names. Values are never searched.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            if (groups != null && groups!!.isEmpty()) item {
                EmptyState(Icons.Outlined.Shield, "Your Vault is empty",
                    "Create a group (for example ABC Bank), add your own sub-groups inside it (Debit card, Savings account…), then add field names and values.") {
                    FilledTonalButton(onClick = { creating = true }) { Text("Add your first group") }
                }
            } else if (groups != null && shown.isEmpty()) item {
                Text(if (query.isNotBlank()) "Nothing matches “$query”." else "Nothing here yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            if (compact && shown.isNotEmpty()) item(key = "compact") {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth()) {
                    Column {
                        shown.forEachIndexed { i, g ->
                            VaultCompactRow(g) { c.vaultSession.touch(); nav.go("vault/${g.id}") }
                            if (i < shown.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp), color = LocalAnnalsColors.current.cardBorder.copy(alpha = 0.7f))
                        }
                    }
                }
            } else items(shown, key = { it.id }) { g -> VaultGroupCard(g, query) { c.vaultSession.touch(); nav.go("vault/${g.id}") } }
        }
    }
    if (creating) NewVaultGroupDialog(onDismiss = { creating = false }) { name, icon, color ->
        creating = false
        scope.launch { val id = c.vault.createGroup(name, icon, color); nav.go("vault/$id?new=1") }
    }
}

/** Compact view: one line per group, with just its badge and name. */
@Composable
private fun VaultCompactRow(g: VaultGroupSummary, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp).testTag("vault_row_${g.name}"),
        verticalAlignment = Alignment.CenterVertically) {
        VaultBadge(g.icon, g.color, 36)
        Spacer(Modifier.width(14.dp))
        Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (g.isFavorite) Icon(Icons.Filled.Star, "Favourite", tint = LocalAnnalsColors.current.gold, modifier = Modifier.padding(start = 6.dp).size(16.dp))
        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp).size(20.dp))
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
                Text(listOfNotNull(
                    if (g.sections.isNotEmpty()) "${g.sections.size} sub-group${if (g.sections.size == 1) "" else "s"}" else null,
                    "${g.fieldCount} item${if (g.fieldCount == 1) "" else "s"}",
                ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewVaultGroupDialog(onDismiss: () -> Unit, onCreate: (String, String, Long) -> Unit) {
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("folder") }
    var color by remember { mutableStateOf(VaultColors.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New group") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Group name") }, placeholder = { Text("e.g. ABC Bank") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vault_group_name"), shape = MaterialTheme.shapes.medium)
                Text("Icon (optional)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                IconColorPicker(icon, color, { icon = it }, { color = it })
                Text("It starts empty. Next you add your own sub-groups, field names and values.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name, icon, color) }, enabled = name.isNotBlank(), modifier = Modifier.testTag("vault_create")) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconColorPicker(icon: String, color: Long, onIcon: (String) -> Unit, onColor: (Long) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VaultIcons.forEach { (k, v) ->
            val sel = k == icon
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) color.asColor().copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh).clickable { onIcon(k) }, contentAlignment = Alignment.Center) {
                Icon(v, k, tint = if (sel) color.asColor() else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VaultColors.forEach { col ->
            Box(Modifier.size(30.dp).clip(CircleShape).background(col.asColor()).clickable { onColor(col) }, contentAlignment = Alignment.Center) {
                if (col == color) Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White))
            }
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
    // Which sub-groups are open is remembered between visits (stored with the sub-group).
    val expanded = detail?.sections?.filter { it.expanded }?.map { it.id }?.toSet() ?: emptySet()
    fun setOpen(ids: Collection<String>, open: Boolean) { scope.launch { ids.forEach { c.vault.setExpanded(it, open) } } }
    var revealed by remember { mutableStateOf(setOf<String>()) }
    var editField by remember { mutableStateOf<Pair<String, VaultField?>?>(null) }
    var sectionDialog by remember { mutableStateOf<VaultSection?>(null) }
    var addingSection by remember { mutableStateOf(false) }
    var editGroup by remember { mutableStateOf(false) }
    var deleteGroup by remember { mutableStateOf(false) }
    var deleteSection by remember { mutableStateOf<VaultSection?>(null) }
    var menu by remember { mutableStateOf(false) }
    // Where the next picked document goes: TOP = straight in the group, otherwise a sub-group id.
    var attachTo by remember { mutableStateOf(TOP) }
    val pickDocument = rememberDocumentPicker { input, name, mime -> c.vault.addDocument(groupId, attachTo.takeIf { it != TOP }, input, name, mime) }
    fun attach(to: String) { c.vaultSession.touch(); attachTo = to; pickDocument() }
    rememberVaultCountdown()

    LaunchedEffect(groupId) { c.vault.touch(groupId) }
    LaunchedEffect(detail) {
        val d = detail ?: return@LaunchedEffect
        if (!loaded) {
            loaded = true
            // Sub-groups start collapsed; one you open stays open (even after leaving) until you collapse it.
            // A brand-new group goes straight to its first detail: sub-groups are optional.
            if (isNew && d.sections.all { it.fields.isEmpty() }) editField = TOP to null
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
                title = {},
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                actions = {
                    if (d != null) {
                        IconButton(onClick = { scope.launch { c.vault.setFavorite(groupId, !d.group.isFavorite) } }) {
                            if (d.group.isFavorite) Icon(Icons.Filled.Star, "Unfavourite", tint = LocalAnnalsColors.current.gold) else Icon(Icons.Outlined.StarBorder, "Favourite")
                        }
                        val heads = d.headings.map { it.id }
                        val all = heads.isNotEmpty() && expanded.containsAll(heads)
                        if (heads.size > 1) IconButton(onClick = { setOpen(heads, !all); c.vaultSession.touch() }) {
                            Icon(if (all) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore, if (all) "Collapse all" else "Expand all")
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("Edit name, icon & note") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; editGroup = true })
                                DropdownMenuItem(text = { Text("Add field") }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { menu = false; editField = TOP to null })
                                DropdownMenuItem(text = { Text("Attach document") }, leadingIcon = { Icon(Icons.Outlined.AttachFile, null) }, onClick = { menu = false; attach(TOP) })
                                DropdownMenuItem(text = { Text("Add sub-group") }, leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) }, onClick = { menu = false; addingSection = true })
                                DropdownMenuItem(text = { Text("Remove blank fields") }, leadingIcon = { Icon(Icons.Outlined.UnfoldLess, null) }, onClick = {
                                    menu = false
                                    scope.launch { val (nf, ns) = c.vault.removeEmpty(groupId); snackbar.showSnackbar("Removed $nf blank fields and $ns empty sub-groups") }
                                })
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
                    VaultBadge(d.group.icon, d.group.color, 52)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.group.name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        val all = d.sections.flatMap { it.fields }
                        val docs = all.count { it.kind.isAttachment }
                        val fields = all.size - docs
                        val heads = d.headings.size
                        Text(listOfNotNull(
                            if (heads > 0) "$heads sub-group${if (heads == 1) "" else "s"}" else null,
                            "$fields field${if (fields == 1) "" else "s"}",
                            if (docs > 0) "$docs document${if (docs == 1) "" else "s"}" else null,
                            "updated ${fmtDate(d.group.modifiedAt)}",
                        ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (d.body.isNotBlank()) Surface(shape = MaterialTheme.shapes.medium, color = d.group.color.asColor().copy(alpha = 0.07f), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(d.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
            // Details kept straight in the group, without a sub-group heading.
            val top = d.top
            val topFields = top?.fields.orEmpty()
            if (topFields.isNotEmpty() || d.headings.isEmpty()) item(key = "top") {
                Surface(
                    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth().animateContentSize(),
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        if (topFields.isEmpty()) Text(
                            "Add details such as Policy number or Renewal date, and attach documents like the policy copy. Use sub-groups only when this group has several parts, for example two cards.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 4.dp),
                        )
                        FieldList(topFields, d.group.color.asColor(), revealed,
                            onReveal = { f -> c.vaultSession.touch(); revealed = if (f.id in revealed) revealed - f.id else revealed + f.id },
                            onCopy = ::copy, onEdit = { f -> c.vaultSession.touch(); editField = TOP to f },
                            onMove = { f, delta -> scope.launch { c.vault.moveField(f.id, delta) } })
                        AddRow(d.group.color.asColor(), onAddField = { c.vaultSession.touch(); editField = TOP to null }, onAttach = { attach(TOP) })
                    }
                }
            }
            items(d.headings, key = { it.id }) { s ->
                VaultSectionCard(
                    s, color = d.group.color.asColor(), expanded = s.id in expanded, revealed = revealed,
                    onToggle = { c.vaultSession.touch(); setOpen(listOf(s.id), s.id !in expanded) },
                    onReveal = { f -> c.vaultSession.touch(); revealed = if (f.id in revealed) revealed - f.id else revealed + f.id },
                    onCopy = ::copy,
                    onEditField = { f -> c.vaultSession.touch(); editField = s.id to f },
                    onAddField = { c.vaultSession.touch(); editField = s.id to null },
                    onAttach = { attach(s.id) },
                    onRename = { sectionDialog = s },
                    onMove = { delta -> scope.launch { c.vault.moveSection(s.id, delta) } },
                    onDelete = { deleteSection = s },
                    onMoveField = { f, delta -> scope.launch { c.vault.moveField(f.id, delta) } },
                )
            }
            item(key = "add_section") {
                Column {
                    OutlinedButton(onClick = { addingSection = true }, modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vault_add_section")) {
                        Icon(Icons.Outlined.CreateNewFolder, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Add sub-group")
                    }
                    if (d.headings.isEmpty()) Text("Optional. For groups with several parts, such as Savings account and Debit card.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
                }
            }
        }
    }

    editField?.let { (sid, f) ->
        VaultFieldDialog(f, onDismiss = { editField = null }, onDelete = f?.let { { scope.launch { c.vault.deleteField(it.id) }; editField = null } }) { label, value, kind ->
            scope.launch { c.vault.saveField(if (sid == TOP) c.vault.topSection(groupId) else sid, f?.id, label, value, kind) }
            editField = null
        }
    }
    if (addingSection) VaultSectionDialog(null, onDismiss = { addingSection = false }) { name ->
        addingSection = false
        // Straight on to the first field of the new sub-group.
        scope.launch { val id = c.vault.addSection(groupId, name); c.vault.setExpanded(id, true); editField = id to null }
    }
    sectionDialog?.let { s -> VaultSectionDialog(s, onDismiss = { sectionDialog = null }) { name -> scope.launch { c.vault.renameSection(s.id, name) }; sectionDialog = null } }
    if (editGroup && d != null) VaultGroupEditDialog(d.group.name, d.group.icon, d.group.color, d.body, onDismiss = { editGroup = false }) { n, i, col, note ->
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
    onAttach: () -> Unit, onRename: () -> Unit, onMove: (Int) -> Unit, onDelete: () -> Unit, onMoveField: (VaultField, Int) -> Unit,
) {
    val rot by animateFloatAsState(if (expanded) 90f else 0f, label = "chevron")
    var menu by remember { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, if (expanded) color.copy(alpha = 0.45f) else LocalAnnalsColors.current.cardBorder),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp).testTag("vault_section_${s.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.ExpandMore, if (expanded) "Collapse" else "Expand", tint = color, modifier = Modifier.padding(horizontal = 10.dp).size(22.dp).rotate(rot - 90f))
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val docs = s.fields.count { it.kind.isAttachment }
                    val nf = s.fields.size - docs
                    Text(if (expanded || s.fields.isEmpty()) listOfNotNull("$nf field${if (nf == 1) "" else "s"}", if (docs > 0) "$docs document${if (docs == 1) "" else "s"}" else null).joinToString(" · ")
                        else s.fields.take(3).joinToString(" · ") { it.doc?.name ?: it.label },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Sub-group options", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Add field") }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { menu = false; onAddField() })
                        DropdownMenuItem(text = { Text("Attach document") }, leadingIcon = { Icon(Icons.Outlined.AttachFile, null) }, onClick = { menu = false; onAttach() })
                        DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; onRename() })
                        DropdownMenuItem(text = { Text("Move up") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, null) }, onClick = { menu = false; onMove(-1) })
                        DropdownMenuItem(text = { Text("Move down") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, null) }, onClick = { menu = false; onMove(1) })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Delete sub-group", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(bottom = 6.dp)) {
                    HorizontalDivider(color = LocalAnnalsColors.current.cardBorder)
                    FieldList(s.fields, color, revealed, onReveal, onCopy, onEditField, onMoveField)
                    AddRow(color, onAddField, onAttach)
                }
            }
        }
    }
}

private const val TOP = "<top>"

/** Fields and attached documents, in their saved order, with thin dividers between them. */
@Composable
private fun FieldList(
    fields: List<VaultField>, color: Color, revealed: Set<String>,
    onReveal: (VaultField) -> Unit, onCopy: (VaultField) -> Unit, onEdit: (VaultField) -> Unit, onMove: (VaultField, Int) -> Unit,
) {
    fields.forEachIndexed { i, f ->
        val up = if (i > 0) ({ onMove(f, -1) }) else null
        val down = if (i < fields.lastIndex) ({ onMove(f, 1) }) else null
        if (f.kind.isAttachment) DocRow(f, color, onMoveUp = up, onMoveDown = down)
        else VaultFieldRow(color, f, f.id in revealed, onReveal = { onReveal(f) }, onCopy = { onCopy(f) }, onEdit = { onEdit(f) }, onMoveUp = up, onMoveDown = down)
        if (i < fields.lastIndex) HorizontalDivider(Modifier.padding(start = 18.dp), color = LocalAnnalsColors.current.cardBorder.copy(alpha = 0.6f))
    }
}

@Composable
private fun AddRow(color: Color, onAddField: () -> Unit, onAttach: () -> Unit) {
    Row(Modifier.padding(start = 6.dp, top = 2.dp)) {
        TextButton(onClick = onAddField, modifier = Modifier.testTag("vault_add_field")) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = color); Spacer(Modifier.width(6.dp)); Text("Add field", color = color)
        }
        TextButton(onClick = onAttach, modifier = Modifier.testTag("vault_attach")) {
            Icon(Icons.Outlined.AttachFile, null, Modifier.size(18.dp), tint = color); Spacer(Modifier.width(6.dp)); Text("Attach document", color = color)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultFieldRow(accent: Color, f: VaultField, revealed: Boolean, onReveal: () -> Unit, onCopy: () -> Unit, onEdit: () -> Unit, onMoveUp: (() -> Unit)?, onMoveDown: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    val masked = VaultFormat.maskedByDefault(f.kind)
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).combinedClickable(onClick = onEdit, onLongClick = { menu = true }).padding(start = 18.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 6.dp)) {
                Text(f.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                val shown = VaultFormat.display(f.kind, f.value, revealed || !masked)
                if (f.value.isEmpty()) Text("Tap to add", style = MaterialTheme.typography.bodyLarge, color = accent.copy(alpha = 0.75f))
                else Text(
                    shown, modifier = Modifier.testTag("vault_value_${f.label}"),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        // Tabular figures keep account and card numbers aligned without a typewriter font.
                        fontFeatureSettings = "tnum",
                        letterSpacing = if ((f.kind.secret || f.kind == FieldKind.CARD) && !revealed) 1.5.sp else 0.2.sp,
                    ),
                    fontWeight = FontWeight.Medium, maxLines = if (f.kind == FieldKind.NOTE) 8 else 3, overflow = TextOverflow.Ellipsis,
                )
            }
            if (masked && f.value.isNotEmpty()) IconButton(onClick = onReveal, modifier = Modifier.size(44.dp)) {
                Icon(if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (revealed) "Hide" else "Show", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (f.value.isNotEmpty()) IconButton(onClick = onCopy, modifier = Modifier.size(44.dp).testTag("vault_copy_${f.label}")) {
                Icon(Icons.Outlined.ContentCopy, "Copy ${f.label}", modifier = Modifier.size(19.dp), tint = accent)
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
    var kindOpen by remember { mutableStateOf(false) }
    var generator by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (f == null) "Add field" else "Edit field") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    label, { label = it; if (!kindTouched) kind = FieldKind.guess(it) },
                    label = { Text("Field name") }, placeholder = { Text("e.g. Account number") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("vault_field_label"),
                )
                Spacer(Modifier.height(10.dp))
                ExposedDropdownMenuBox(kindOpen, { kindOpen = it }) {
                    OutlinedTextField(
                        kind.label, {}, readOnly = true, label = { Text("Type") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(kindOpen) },
                        supportingText = { if (kind.secret) Text("Hidden until you tap the eye. Copies are cleared after 30 s.") else if (kind == FieldKind.CARD) Text("Shown as •••• 1234 until revealed.") },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(kindOpen, { kindOpen = false }) {
                        FieldKind.entries.filter { it.pickable }.forEach { k -> DropdownMenuItem(text = { Text(k.label) }, onClick = { kind = k; kindTouched = true; kindOpen = false; if (k.secret) show = false }) }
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

@Composable
private fun VaultSectionDialog(existing: VaultSection?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add sub-group" else "Rename sub-group") },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text("Sub-group name") }, placeholder = { Text("e.g. Debit card") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("vault_section_name"), shape = MaterialTheme.shapes.medium)
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank(), modifier = Modifier.testTag("vault_section_save")) { Text(if (existing == null) "Add" else "Save") } },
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
