package com.sappa.annals.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sappa.annals.data.db.AttachmentEntity
import androidx.compose.material.icons.outlined.Share
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.data.files.AttachmentStore
import com.sappa.annals.export.formatSize
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.LocalNav
import com.sappa.annals.ui.LocalSnackbar
import com.sappa.annals.ui.components.fileIcon
import com.sappa.annals.ui.components.fileTypeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opens attachments inside the app (images, PDFs, text). Other types open in another app on request. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentViewerScreen(attachmentId: String) {
    val nav = LocalNav.current
    val c = LocalContainer.current
    val activity = LocalActivity.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    // "vf:<id>" opens a document attached in the Vault or in a note; those may need the Vault PIN.
    val vaultFieldId = attachmentId.takeIf { it.startsWith("vf:") }?.removePrefix("vf:")
    val gate by produceState<Boolean?>(null, vaultFieldId) { value = vaultFieldId?.let { c.vault.needsUnlock(it) } ?: false }
    val unlocked by c.vaultSession.unlocked.collectAsStateWithLifecycle()
    if (gate == true && !unlocked) {
        Box(Modifier.fillMaxSize()) {
            VaultLockPane()
            IconButton(onClick = { nav.back() }, modifier = Modifier.padding(8.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        }
        return
    }
    if (gate == true) rememberVaultCountdown()
    val att by produceState<AttachmentEntity?>(null, attachmentId) {
        value = if (vaultFieldId != null) c.vault.reveal(vaultFieldId)?.let { f ->
            val d = f.doc ?: return@let null
            AttachmentEntity(f.id, "", f.label, d.name, d.mime, if (d.size > 0) d.size else runCatching { c.repo.store.open(f.label).use { s -> s.skip(Long.MAX_VALUE) } }.getOrDefault(0L), 0, 0)
        } else c.repo.attachments.get(attachmentId)
    }
    val a = att

    fun openExternally() {
        val x = a ?: return
        c.vaultSession.keepUnlockedOnce()
        scope.launch {
            runCatching {
                val uri = withContext(Dispatchers.IO) { c.repo.store.shareableUri(x.blobHash, x.name) }
                val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, x.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                activity.startActivity(Intent.createChooser(i, "Open with"))
            }.onFailure {
                snackbar.showSnackbar(if (it is ActivityNotFoundException) "No app on this phone can open this file type" else "Could not open: ${it.message}")
            }
        }
    }
    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val x = a
        if (uri != null && x != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    activity.contentResolver.openOutputStream(uri, "wt")!!.use { out -> c.repo.store.open(x.blobHash).use { it.copyTo(out, 64 * 1024) } }
                }
            }.onSuccess { snackbar.showSnackbar("Saved an unencrypted copy") }.onFailure { snackbar.showSnackbar("Could not save: ${it.message}") }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(a?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        if (a != null) Text("${fileTypeLabel(a.mime, a.name)} · ${formatSize(a.size)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { a?.let { c.vaultSession.keepUnlockedOnce(); saveCopy.launch(it.name) } }) { Icon(Icons.Outlined.Download, "Save a copy") }
                    IconButton(onClick = {
                        val x = a ?: return@IconButton
                        c.vaultSession.keepUnlockedOnce()
                        scope.launch {
                            runCatching {
                                val uri = withContext(Dispatchers.IO) { c.repo.store.shareableUri(x.blobHash, x.name) }
                                activity.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(x.mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Send ${x.name}"))
                            }.onFailure { snackbar.showSnackbar("Could not send: ${it.message}") }
                        }
                    }) { Icon(Icons.Outlined.Share, "Send") }
                    IconButton(onClick = { openExternally() }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Open in another app") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            when {
                a == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                !c.repo.store.exists(a.blobHash) -> Unsupported(a, "This file is missing from storage. Restore it from a backup.", null)
                a.mime.startsWith("image/") -> ImageViewer(c.repo.store, a)
                a.mime == "application/pdf" -> PdfViewer(c.repo.store, a)
                a.mime.startsWith("text/") || a.name.substringAfterLast('.').lowercase() in setOf("txt", "md", "csv", "log", "json", "xml") -> TextViewer(c.repo.store, a)
                else -> Unsupported(a, "This file type opens in another app. A temporary decrypted copy is made in private storage and removed later.") { openExternally() }
            }
        }
    }
}

@Composable
private fun ImageViewer(store: AttachmentStore, a: AttachmentEntity) {
    val bmp by produceState<Bitmap?>(null, a.blobHash) { value = withContext(Dispatchers.IO) { runCatching { store.decodeSampled(a.blobHash, 2560) }.getOrNull() } }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val b = bmp
    if (b == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return }
    Image(
        b.asImageBitmap(), a.name, contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            }
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
    )
}

@Composable
private fun PdfViewer(store: AttachmentStore, a: AttachmentEntity) {
    val handle by produceState<AttachmentStore.PdfHandle?>(null, a.blobHash) {
        value = withContext(Dispatchers.IO) { runCatching { store.openPdf(a.blobHash) }.getOrNull() }
    }
    val h = handle
    DisposableEffect(h) { onDispose { h?.close() } }
    if (h == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.toInt().coerceAtMost(1600)
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(h.pageCount) { i ->
                val page by produceState<Bitmap?>(null, i) { value = withContext(Dispatchers.IO) { runCatching { h.render(i, widthPx) }.getOrNull() } }
                Surface(shadowElevation = 2.dp) {
                    val p = page
                    if (p != null) Image(p.asImageBitmap(), "Page ${i + 1}", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                    else Box(Modifier.fillMaxWidth().aspectRatio(0.707f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
        }
    }
}

@Composable
private fun TextViewer(store: AttachmentStore, a: AttachmentEntity) {
    val text by produceState<String?>(null, a.blobHash) { value = withContext(Dispatchers.IO) { runCatching { store.readText(a.blobHash, 500_000) }.getOrDefault("Could not read this file") } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        SelectionContainer {
            Text(text ?: "", Modifier.verticalScroll(rememberScrollState()).padding(16.dp), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
        }
    }
}

@Composable
private fun Unsupported(a: AttachmentEntity, message: String, onOpen: (() -> Unit)?) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(fileIcon(a.mime, a.name), null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(a.name, style = MaterialTheme.typography.titleMedium)
        Text("${fileTypeLabel(a.mime, a.name)} · ${formatSize(a.size)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (onOpen != null) { Spacer(Modifier.height(16.dp)); Button(onClick = onOpen) { Text("Open in another app") } }
    }
}
