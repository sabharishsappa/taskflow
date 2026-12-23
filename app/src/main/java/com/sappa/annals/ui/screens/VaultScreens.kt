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
internal fun VaultLockPane() {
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

    fun tryBio() = activity.authenticate("Unlock locked notes", onSuccess = { c.vaultSession.unlock() }, onFail = { err = it.takeIf { m -> m.isNotBlank() } })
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
        Text("Locked note", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Locked notes are encrypted twice on this phone. Their text stays hidden in the notes list, search and exports.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (!hasPin) {
            Text("Set a PIN first. It protects locked notes and can also lock the whole app.", style = MaterialTheme.typography.bodyMedium,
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
        Text("Locked notes close again after ${VaultSession.TIMEOUT_MS / 60000} minutes without use and whenever you leave the app.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
    if (setPin) PinSetupDialog(onDone = { secret, num ->
        c.lock.setCredential(secret.toCharArray(), num); hasPin = true; setPin = false; c.vaultSession.unlock()
    }, onDismiss = { setPin = false })
}

// ================================================================================== dialogs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VaultFieldDialog(f: VaultField?, onDismiss: () -> Unit, onDelete: (() -> Unit)?, initialKind: FieldKind = FieldKind.TEXT, onSave: (String, String, FieldKind) -> Unit) {
    var label by remember { mutableStateOf(f?.label ?: "") }
    var value by remember { mutableStateOf(f?.value ?: "") }
    var kind by remember { mutableStateOf(f?.kind ?: initialKind) }
    val isCheck = kind == FieldKind.CHECK || kind == FieldKind.CHECKED
    var kindTouched by remember { mutableStateOf(f != null) }
    var show by remember { mutableStateOf(f == null || !(f.kind.secret)) }
    var kindOpen by remember { mutableStateOf(false) }
    var generator by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(when { isCheck -> if (f == null) "Add checklist item" else "Edit checklist item"; f == null -> "Add detail"; else -> "Edit detail" }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!isCheck) OutlinedTextField(
                    label, { label = it; if (!kindTouched) kind = FieldKind.guess(it) },
                    label = { Text("Field name (optional)") }, placeholder = { Text("e.g. Account number") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                    supportingText = { Text("Leave empty for a plain line of text.") },
                    modifier = Modifier.fillMaxWidth().testTag("vault_field_label"),
                )
                if (!isCheck) Spacer(Modifier.height(6.dp))
                if (!isCheck) ExposedDropdownMenuBox(kindOpen, { kindOpen = it }) {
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
                    label = { Text(if (isCheck) "Item" else if (label.isBlank()) "Text" else "Value") }, shape = MaterialTheme.shapes.medium,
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
                    Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp)); Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(label, value.trim().let { if (kind == FieldKind.CARD) it.filter { c -> c.isDigit() } else it }, kind) }, enabled = label.isNotBlank() || value.isNotBlank(), modifier = Modifier.testTag("vault_field_save")) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (generator) PasswordGeneratorDialog(onDismiss = { generator = false }) { value = it; show = true; generator = false }
    if (confirmDelete && onDelete != null) ConfirmDialog("Delete this ${if (isCheck) "item" else "detail"}?", "It is removed from the note.", "Delete", onConfirm = { confirmDelete = false; onDelete() }, onDismiss = { confirmDelete = false }, destructive = true)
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
internal fun VaultSectionDialog(existing: VaultSection?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add heading" else "Rename heading") },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text("Heading") }, placeholder = { Text("e.g. Current account") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("vault_section_name"), shape = MaterialTheme.shapes.medium)
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank(), modifier = Modifier.testTag("vault_section_save")) { Text(if (existing == null) "Add" else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

