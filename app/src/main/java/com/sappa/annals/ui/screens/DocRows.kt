package com.sappa.annals.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sappa.annals.core.vault.VaultDoc
import com.sappa.annals.data.repo.VaultField
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.LocalSnackbar
import com.sappa.annals.ui.components.ConfirmDialog
import com.sappa.annals.ui.components.fileIcon
import com.sappa.annals.ui.components.fileTypeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A file picker for documents and photos that keeps the Vault open while the system picker is showing.
 * [attach] stores each chosen file; failures are reported in a snackbar.
 */
@Composable
internal fun rememberDocumentPicker(attach: suspend (input: java.io.InputStream, name: String, mime: String) -> Unit): () -> Unit {
    val c = LocalContainer.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            var failed = 0
            uris.forEach { uri ->
                runCatching {
                    withContext(Dispatchers.IO) {
                        val (name, mime) = c.store.describe(uri)
                        ctx.contentResolver.openInputStream(uri)!!.use { attach(it, name, mime) }
                    }
                }.onFailure { failed++ }
            }
            val ok = uris.size - failed
            snackbar.showSnackbar(when {
                failed == 0 -> if (ok == 1) "Document attached" else "$ok documents attached"
                ok == 0 -> "Couldn't attach the document"
                else -> "$ok attached, $failed couldn't be read"
            })
        }
    }
    return {
        c.vaultSession.keepUnlockedOnce()
        launcher.launch(arrayOf("application/pdf", "image/*", "text/*", "application/*", "*/*"))
    }
}

@Composable
private fun docThumb(hash: String): Bitmap? {
    val store = LocalContainer.current.store
    val bmp by produceState<Bitmap?>(null, hash) { value = withContext(Dispatchers.IO) { runCatching { store.thumbnail(hash) }.getOrNull() } }
    return bmp
}

/** One attached document: a thumbnail or type icon, its name and size. Tap opens it; long-press for options. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DocRow(
    f: VaultField, accent: Color, modifier: Modifier = Modifier,
    onMoveUp: (() -> Unit)? = null, onMoveDown: (() -> Unit)? = null,
) {
    val c = LocalContainer.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val d = f.doc ?: VaultDoc("application/octet-stream", "Document", 0)
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp)
                .combinedClickable(onClick = { c.vaultSession.touch(); nav.go("viewer/vf:${f.id}") }, onLongClick = { menu = true })
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                .testTag("doc_${d.name}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = RoundedCornerShape(10.dp), color = accent.copy(alpha = 0.10f), modifier = Modifier.size(44.dp)) {
                val thumb = if (d.isImage || d.isPdf) docThumb(f.label) else null
                if (thumb != null) Image(thumb.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
                else Box(contentAlignment = Alignment.Center) { Icon(fileIcon(d.mime, d.name), null, tint = accent, modifier = Modifier.size(22.dp)) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(fileTypeLabel(d.mime, d.name), VaultDoc.sizeText(d.size)).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight, "Open", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp).size(20.dp))
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; rename = true })
            onMoveUp?.let { DropdownMenuItem(text = { Text("Move up") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, null) }, onClick = { menu = false; it() }) }
            onMoveDown?.let { DropdownMenuItem(text = { Text("Move down") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, null) }, onClick = { menu = false; it() }) }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Remove", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { menu = false; remove = true })
        }
    }
    if (rename) {
        var name by remember { mutableStateOf(d.name) }
        AlertDialog(
            onDismissRequest = { rename = false },
            title = { Text("Rename document") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { rename = false; scope.launch { c.vault.renameDocument(f.id, name) } }, enabled = name.isNotBlank()) { Text("Save") } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Cancel") } },
        )
    }
    if (remove) ConfirmDialog("Remove “${d.name}”?", "The document is removed from here. Older backups still contain it.", "Remove",
        onConfirm = { remove = false; scope.launch { c.vault.deleteField(f.id) } }, onDismiss = { remove = false }, destructive = true)
}
