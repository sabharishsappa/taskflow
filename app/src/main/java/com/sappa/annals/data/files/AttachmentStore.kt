package com.sappa.annals.data.files

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.sappa.annals.core.crypto.StreamCipher
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Encrypted, content-addressed attachment storage.
 *
 * Every file is stored once, named by the SHA-256 of its plain content, and encrypted with the
 * device file key (AES-256-GCM, streamed in 64 KiB segments). Attaching the same document to
 * several entries, duplicating entries or restoring a backup never stores a second copy.
 * Decrypted copies are only ever written to the app's private cache, for viewing, and are
 * removed when no longer needed.
 */
class AttachmentStore(private val context: Context, private val fileKey: ByteArray) {
    private val root = File(context.filesDir, "vault").apply { mkdirs() }
    private val blobsDir = File(root, "blobs").apply { mkdirs() }
    private val thumbsDir = File(root, "thumbs").apply { mkdirs() }
    private val tmpDir = File(root, "tmp").apply { mkdirs() }
    private val openDir get() = File(context.cacheDir, "open").apply { mkdirs() }
    val cameraDir get() = File(context.cacheDir, "camera").apply { mkdirs() }

    private val thumbCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    data class Imported(val hash: String, val size: Long, val mime: String, val name: String, val isNew: Boolean)

    private fun blobFile(hash: String) = File(blobsDir, "$hash.bin")
    private fun thumbFile(hash: String) = File(thumbsDir, "$hash.bin")

    fun exists(hash: String) = blobFile(hash).exists()
    fun hasThumb(hash: String) = thumbFile(hash).exists()

    /** Reads metadata about a content Uri chosen by the user. */
    fun describe(uri: Uri): Pair<String, String> {
        val resolver = context.contentResolver
        var name: String? = null
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)
            }
        }
        if (name.isNullOrBlank()) name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        val mime = resolver.getType(uri)?.takeIf { it != "application/octet-stream" } ?: mimeFromName(name!!)
        return name!! to mime
    }

    /** Encrypts and stores the content at [uri]. */
    fun import(uri: Uri, displayName: String? = null): Imported {
        val (name, mime) = describe(uri)
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot read the selected file")
        return input.use { store(it, displayName ?: name, mime) }
    }

    /** Encrypts a plain stream into the vault, deduplicating by content hash. */
    fun store(input: InputStream, name: String, mime: String, expectedHash: String? = null): Imported {
        val digest = MessageDigest.getInstance("SHA-256")
        val tmp = File(tmpDir, UUID.randomUUID().toString())
        var size = 0L
        try {
            DigestInputStream(input, digest).use { din ->
                StreamCipher.encrypt(FileOutputStream(tmp), fileKey, AAD).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = din.read(buf); if (n < 0) break
                        out.write(buf, 0, n); size += n
                    }
                }
            }
            val hash = digest.digest().toHex()
            if (expectedHash != null && expectedHash != hash) throw IOException("File content does not match its checksum")
            val target = blobFile(hash)
            val isNew = !target.exists()
            if (isNew) {
                if (!tmp.renameTo(target)) throw IOException("Could not store file")
            } else {
                tmp.delete()
            }
            if (!hasThumb(hash)) runCatching { makeThumbnail(hash, mime) }
            return Imported(hash, size, mime, name, isNew)
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    fun open(hash: String): InputStream = StreamCipher.decrypt(FileInputStream(blobFile(hash)), fileKey, AAD)

    /** Recomputes the hash of the decrypted content. False means missing, tampered or corrupted. */
    fun verify(hash: String): Boolean = try {
        val md = MessageDigest.getInstance("SHA-256")
        open(hash).use { s ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        md.digest().toHex() == hash
    } catch (e: Exception) {
        false
    }

    fun delete(hash: String) {
        blobFile(hash).delete(); thumbFile(hash).delete(); thumbCache.remove(hash)
    }

    fun allStoredHashes(): Set<String> = blobsDir.listFiles()?.map { it.name.removeSuffix(".bin") }?.toSet() ?: emptySet()

    fun diskUsage(): Long = (blobsDir.listFiles()?.sumOf { it.length() } ?: 0L) + (thumbsDir.listFiles()?.sumOf { it.length() } ?: 0L)

    // ---------- Thumbnails & images ----------

    private fun makeThumbnail(hash: String, mime: String) {
        val bmp: Bitmap? = when {
            mime.startsWith("image/") -> decodeSampled(hash, THUMB_PX)
            mime == "application/pdf" -> renderPdfPage(hash, 0, THUMB_PX)
            else -> null
        }
        bmp ?: return
        StreamCipher.encrypt(FileOutputStream(thumbFile(hash)), fileKey, AAD).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        }
        thumbCache.put(hash, bmp)
    }

    fun thumbnail(hash: String): Bitmap? {
        thumbCache.get(hash)?.let { return it }
        val f = thumbFile(hash)
        if (!f.exists()) return null
        return try {
            StreamCipher.decrypt(FileInputStream(f), fileKey, AAD).use { BitmapFactory.decodeStream(it) }?.also { thumbCache.put(hash, it) }
        } catch (e: Exception) {
            null
        }
    }

    /** Regenerates a missing thumbnail (e.g. after restore). */
    fun ensureThumbnail(hash: String, mime: String) {
        if (!hasThumb(hash) && exists(hash)) runCatching { makeThumbnail(hash, mime) }
    }

    /** Decodes an image with sampling so even 50 MP photos load without exhausting memory. */
    fun decodeSampled(hash: String, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(hash).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = open(hash).use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orientation = runCatching {
            open(hash).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scaled = run {
            val longest = maxOf(bmp.width, bmp.height)
            if (longest > maxPx) {
                val r = maxPx.toFloat() / longest
                Bitmap.createScaledBitmap(bmp, (bmp.width * r).toInt().coerceAtLeast(1), (bmp.height * r).toInt().coerceAtLeast(1), true)
            } else bmp
        }
        if (degrees == 0f) return scaled
        return Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, Matrix().apply { postRotate(degrees) }, true)
    }

    // ---------- PDF ----------

    /** Decrypts a PDF to a private temp file and opens a renderer over it. Caller must close. */
    fun openPdf(hash: String): PdfHandle {
        val f = File(openDir, "pdf-${UUID.randomUUID()}.pdf")
        open(hash).use { input -> FileOutputStream(f).use { input.copyTo(it, 64 * 1024) } }
        val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
        return PdfHandle(PdfRenderer(pfd), pfd, f)
    }

    class PdfHandle(val renderer: PdfRenderer, private val pfd: ParcelFileDescriptor, private val file: File) : AutoCloseable {
        val pageCount get() = renderer.pageCount

        @Synchronized
        fun render(index: Int, widthPx: Int): Bitmap {
            val page = renderer.openPage(index)
            try {
                val w = widthPx.coerceAtLeast(64)
                val h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(bmp).drawColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bmp
            } finally {
                page.close()
            }
        }

        override fun close() {
            runCatching { renderer.close() }; runCatching { pfd.close() }; file.delete()
        }
    }

    private fun renderPdfPage(hash: String, index: Int, width: Int): Bitmap? =
        openPdf(hash).use { if (it.pageCount > index) it.render(index, width) else null }

    // ---------- Opening in other apps ----------

    /** Decrypts to the private cache and returns a temporary, permission-scoped content Uri. */
    fun shareableUri(hash: String, name: String): Uri {
        val dir = File(openDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val f = File(dir, safeFileName(name))
        open(hash).use { input -> FileOutputStream(f).use { input.copyTo(it, 64 * 1024) } }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", f)
    }

    fun readText(hash: String, maxChars: Int = 2_000_000): String = open(hash).use { s ->
        val bytes = s.readBytes()
        String(bytes, Charsets.UTF_8).take(maxChars)
    }

    /** Removes decrypted temporary copies and interrupted imports. */
    fun clearTemp(olderThanMs: Long = 0) {
        val cutoff = System.currentTimeMillis() - olderThanMs
        listOf(openDir, tmpDir, cameraDir).forEach { dir ->
            dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.deleteRecursively() }
        }
    }

    fun newCameraFile(): Pair<File, Uri> {
        val f = File(cameraDir, "Photo ${java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss", java.util.Locale.US).format(java.util.Date())}.jpg")
        return f to FileProvider.getUriForFile(context, "${context.packageName}.files", f)
    }

    companion object {
        private val AAD = "annals-vault-v1".toByteArray()
        private const val THUMB_PX = 480

        fun mimeFromName(name: String): String {
            val ext = name.substringAfterLast('.', "").lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
                "md", "log", "csv" -> "text/plain"
                else -> "application/octet-stream"
            }
        }

        fun safeFileName(name: String): String =
            name.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim().take(120).ifBlank { "file" }
    }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
