package com.sappa.annals.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.sappa.annals.core.time.DateStyle
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.db.AttachmentEntity
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.data.db.EntryEntity
import com.sappa.annals.data.db.TagEntity
import com.sappa.annals.data.files.AttachmentStore
import com.sappa.annals.data.repo.JournalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * User-initiated, NOT encrypted exports: PDF, CSV, Excel (.xlsx) and ZIP with attachments.
 * The UI always warns before running these.
 */
class Exporter(private val context: Context, private val repo: JournalRepository) {

    data class Row(val entry: EntryEntity, val tags: List<TagEntity>, val category: CategoryEntity?, val attachments: List<AttachmentEntity>)

    suspend fun rows(entryIds: List<String>?): List<Row> = withContext(Dispatchers.IO) {
        val entries = if (entryIds == null) repo.entries.allActive() else repo.entries.byIds(entryIds).sortedByDescending { it.eventDate }
        val cats = repo.categories.all().associateBy { it.id }
        entries.filter { it.deletedAt == null }.map { e ->
            Row(e, repo.tags.forEntry(e.id), e.categoryId?.let { cats[it] }, repo.attachments.forEntry(e.id))
        }
    }

    // ------------------------------------------------------------------ CSV

    suspend fun csv(rows: List<Row>, out: OutputStream, style: DateStyle) = withContext(Dispatchers.IO) {
        val w = out.bufferedWriter(Charsets.UTF_8)
        w.write("\uFEFF") // BOM so Excel opens UTF-8 correctly
        w.write(header.joinToString(",") { csvCell(it) }); w.write("\r\n")
        rows.forEach { r -> w.write(cells(r, style).joinToString(",") { csvCell(it) }); w.write("\r\n") }
        w.flush()
    }

    private val header = listOf("ID", "Date", "Time", "Title", "Category", "Tags", "Description", "Notes", "Custom fields", "Location", "Attachments", "Favourite", "Created", "Modified")

    private fun cells(r: Row, style: DateStyle): List<String> {
        val e = r.entry
        return listOf(
            e.id, style.format(LocalDate.ofEpochDay(e.eventDate)), e.eventTime?.let { Dates.formatTime(it, true) } ?: "",
            e.title, r.category?.name ?: "", r.tags.joinToString("; ") { it.name }, e.bodyPlain, e.notes,
            JournalRepository.parseFields(e.fieldsJson).joinToString("; ") { "${it.label}: ${it.value}" }, listOfNotNull(e.location.ifBlank { null }, e.latitude?.let { la -> e.longitude?.let { lo -> String.format(java.util.Locale.US, "%.5f, %.5f", la, lo) } }).joinToString(" · "),
            r.attachments.joinToString("; ") { it.name }, if (e.isFavorite) "Yes" else "", ts(e.createdAt), ts(e.modifiedAt),
        )
    }

    private fun ts(ms: Long) = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(ms))

    private fun csvCell(s: String): String {
        // Neutralise spreadsheet formula injection and quote everything.
        val safe = if (s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    // ------------------------------------------------------------------ XLSX (Office Open XML, written directly)

    suspend fun xlsx(rows: List<Row>, out: OutputStream, style: DateStyle) = withContext(Dispatchers.IO) {
        ZipOutputStream(out).use { z ->
            fun put(name: String, xml: String) { z.putNextEntry(ZipEntry(name)); z.write(xml.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Journal" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            put("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            put("xl/styles.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="3"><xf/><xf fontId="1" applyFont="1"/><xf applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf></cellXfs></styleSheet>""")
            z.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val w = z.bufferedWriter(Charsets.UTF_8)
            w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols><col min="1" max="1" width="12" customWidth="1"/><col min="2" max="3" width="13" customWidth="1"/><col min="4" max="4" width="34" customWidth="1"/><col min="5" max="6" width="22" customWidth="1"/><col min="7" max="7" width="60" customWidth="1"/><col min="8" max="14" width="20" customWidth="1"/></cols><sheetData>""")
            fun row(idx: Int, values: List<String>, styleId: Int) {
                w.write("<row r=\"$idx\">")
                values.forEachIndexed { c, v ->
                    w.write("<c r=\"${colName(c)}$idx\" t=\"inlineStr\" s=\"$styleId\"><is><t xml:space=\"preserve\">${xml(v)}</t></is></c>")
                }
                w.write("</row>")
            }
            row(1, header, 1)
            rows.forEachIndexed { i, r -> row(i + 2, cells(r, style), 2) }
            w.write("</sheetData></worksheet>")
            w.flush()
            z.closeEntry()
        }
    }

    private fun colName(i: Int): String { var n = i; var s = ""; do { s = ('A' + n % 26) + s; n = n / 26 - 1 } while (n >= 0); return s }
    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        .filter { it == '\n' || it == '\t' || it >= ' ' }

    // ------------------------------------------------------------------ PDF

    suspend fun pdf(rows: List<Row>, out: OutputStream, style: DateStyle, includeImages: Boolean = true) = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageW = 595; val pageH = 842; val margin = 48
        val contentW = pageW - margin * 2
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); color = 0xFF1B1F2A.toInt() }
        val meta = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = 0xFF5B6270.toInt() }
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = 0xFF1B1F2A.toInt() }
        val rule = Paint().apply { color = 0xFFD9DCE3.toInt(); strokeWidth = 1f }
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            y = margin.toFloat()
            page!!.canvas.drawText("Annals · page $pageNo", margin.toFloat(), (pageH - 24).toFloat(), meta)
        }
        fun ensure(h: Float) { if (page == null || y + h > pageH - margin - 16) newPage() }
        fun text(t: String, p: TextPaint, gapAfter: Float = 6f) {
            if (t.isBlank()) return
            val layout = StaticLayout.Builder.obtain(t, 0, t.length, p, contentW).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
            var line = 0
            while (line < layout.lineCount) {
                ensure(layout.getLineBottom(line).toFloat() - layout.getLineTop(line))
                // Draw as many lines as fit on this page.
                val startTop = layout.getLineTop(line)
                var last = line
                while (last + 1 < layout.lineCount && y + (layout.getLineBottom(last + 1) - startTop) <= pageH - margin - 16) last++
                val c = page!!.canvas
                c.save()
                c.translate(margin.toFloat(), y - startTop)
                c.clipRect(0, startTop, contentW, layout.getLineBottom(last))
                layout.draw(c)
                c.restore()
                y += (layout.getLineBottom(last) - startTop).toFloat()
                line = last + 1
            }
            y += gapAfter
        }

        rows.forEachIndexed { i, r ->
            val e = r.entry
            if (i > 0) { ensure(40f); page!!.canvas.drawLine(margin.toFloat(), y + 8, (pageW - margin).toFloat(), y + 8, rule); y += 22 }
            text(e.title.ifBlank { "Untitled entry" }, title, 4f)
            val metaLine = buildList {
                add(style.format(LocalDate.ofEpochDay(e.eventDate)) + (e.eventTime?.let { " · " + Dates.formatTime(it, false) } ?: ""))
                r.category?.let { add(it.name) }
                if (r.tags.isNotEmpty()) add(r.tags.joinToString(", ") { "#" + it.name })
                if (e.location.isNotBlank()) add(e.location)
                if (e.latitude != null && e.longitude != null) add(String.format(java.util.Locale.US, "%.5f, %.5f", e.latitude, e.longitude))
            }.joinToString("   ")
            text(metaLine, meta, 10f)
            text(e.bodyPlain, body, 8f)
            val fields = JournalRepository.parseFields(e.fieldsJson)
            if (fields.isNotEmpty()) text(fields.joinToString("\n") { "${it.label}: ${it.value}" }, body, 8f)
            if (e.notes.isNotBlank()) text("Notes: " + e.notes, body, 8f)
            if (r.attachments.isNotEmpty()) {
                text("Attachments: " + r.attachments.joinToString(", ") { "${it.name} (${formatSize(it.size)})" }, meta, 8f)
                if (includeImages) r.attachments.filter { it.mime.startsWith("image/") }.take(6).forEach { a ->
                    val bmp: Bitmap? = runCatching { repo.store.decodeSampled(a.blobHash, 1200) }.getOrNull()
                    if (bmp != null) {
                        val scale = minOf(contentW.toFloat() / bmp.width, 320f / bmp.height, 1f)
                        val w = bmp.width * scale; val h = bmp.height * scale
                        ensure(h + 8)
                        page!!.canvas.drawBitmap(bmp, null, Rect(margin, y.toInt(), (margin + w).toInt(), (y + h).toInt()), null)
                        y += h + 8
                    }
                }
            }
            text("Entry ID ${e.id.take(8).uppercase()} · created ${ts(e.createdAt)} · modified ${ts(e.modifiedAt)}", meta, 4f)
        }
        if (page == null) newPage()
        doc.finishPage(page!!)
        doc.writeTo(out)
        doc.close()
    }

    // ------------------------------------------------------------------ ZIP with attachments

    /** One entry (or several) as a PDF plus its original attachments, in a folder per entry. */
    suspend fun entriesWithAttachments(rows: List<Row>, out: OutputStream, style: DateStyle) = withContext(Dispatchers.IO) {
        ZipOutputStream(out).use { z ->
            val used = HashSet<String>()
            rows.forEach { r ->
                val folder = uniqueName(used, folderName(r.entry, style))
                z.putNextEntry(ZipEntry("$folder/entry.pdf"))
                pdf(listOf(r), NonClosingOut(z), style)
                z.closeEntry()
                writeAttachments(z, "$folder/attachments", r.attachments)
            }
        }
    }

    /** All attachments, organised as Year/YYYY-MM-DD Title/file. */
    suspend fun allAttachments(out: OutputStream, style: DateStyle) = withContext(Dispatchers.IO) {
        val rows = rows(null).filter { it.attachments.isNotEmpty() }
        ZipOutputStream(out).use { z ->
            val used = HashSet<String>()
            rows.forEach { r ->
                val year = LocalDate.ofEpochDay(r.entry.eventDate).year
                val folder = uniqueName(used, "$year/" + folderName(r.entry, style))
                writeAttachments(z, folder, r.attachments)
            }
        }
    }

    private fun writeAttachments(z: ZipOutputStream, folder: String, atts: List<AttachmentEntity>) {
        val names = HashSet<String>()
        atts.forEach { a ->
            if (!repo.store.exists(a.blobHash)) return@forEach
            val name = uniqueName(names, AttachmentStore.safeFileName(a.name))
            z.putNextEntry(ZipEntry("$folder/$name"))
            repo.store.open(a.blobHash).use { it.copyTo(z, 64 * 1024) }
            z.closeEntry()
        }
    }

    private fun folderName(e: EntryEntity, @Suppress("UNUSED_PARAMETER") style: DateStyle) =
        AttachmentStore.safeFileName("${LocalDate.ofEpochDay(e.eventDate)} ${e.title.ifBlank { "Untitled" }}").take(80)

    private fun uniqueName(used: MutableSet<String>, base: String): String {
        if (used.add(base)) return base
        var i = 2
        val dot = base.lastIndexOf('.')
        while (true) {
            val n = if (dot > 0 && !base.contains('/')) "${base.substring(0, dot)} ($i)${base.substring(dot)}" else "$base ($i)"
            if (used.add(n)) return n
            i++
        }
    }

    private class NonClosingOut(private val inner: OutputStream) : OutputStream() {
        override fun write(b: Int) = inner.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) = inner.write(b, off, len)
        override fun flush() = inner.flush()
        override fun close() { inner.flush() }
    }

    fun open(uri: Uri): OutputStream = context.contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException("Cannot write the export file")
}

fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
}
