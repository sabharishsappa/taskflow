package com.taskflow.app.excel

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

/** A cell to write. Numbers carry a style so Excel shows dates and times as dates and times. */
sealed interface XCell {
    data class Text(val value: String, val style: Int = XStyle.DEFAULT) : XCell
    data class Num(val value: Double, val style: Int = XStyle.DEFAULT) : XCell
    data object Blank : XCell
}

object XStyle {
    const val DEFAULT = 0
    const val HEADER = 1
    const val DATE = 2
    const val TIME = 3
    const val DATETIME = 4
    const val WRAP = 5
}

data class XSheet(val name: String, val rows: List<List<XCell>>, val widths: List<Double> = emptyList(), val freezeHeader: Boolean = true)

/**
 * Minimal, dependency-free .xlsx writer (Office Open XML). Produces files that open in Excel, Google Sheets, LibreOffice
 * and Numbers. Strings are written inline, so no shared-string table is needed.
 */
object XlsxWriter {
    fun write(out: OutputStream, sheets: List<XSheet>) {
        ZipOutputStream(out).use { zip ->
            fun put(path: String, body: String) {
                zip.putNextEntry(ZipEntry(path)); zip.write(body.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
            put("[Content_Types].xml", buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
                append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""")
                append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
                append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
                sheets.indices.forEach { append("""<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""") }
                append("</Types>")
            })
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
                sheets.forEachIndexed { i, s -> append("""<sheet name="${esc(s.name.take(31))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
                append("</sheets></workbook>")
            })
            put("xl/_rels/workbook.xml.rels", buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                sheets.indices.forEach { append("""<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""") }
                append("""<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
                append("</Relationships>")
            })
            put("xl/styles.xml", STYLES)
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(s)) }
        }
    }

    private fun sheetXml(s: XSheet) = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        if (s.freezeHeader) append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        if (s.widths.isNotEmpty()) {
            append("<cols>")
            s.widths.forEachIndexed { i, w -> append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""") }
            append("</cols>")
        }
        append("<sheetData>")
        s.rows.forEachIndexed { r, row ->
            append("""<row r="${r + 1}">""")
            row.forEachIndexed { c, cell ->
                val ref = colName(c) + (r + 1)
                when (cell) {
                    is XCell.Text -> if (cell.value.isNotEmpty()) append("""<c r="$ref" t="inlineStr"${st(cell.style)}><is><t xml:space="preserve">${esc(cell.value)}</t></is></c>""")
                    is XCell.Num -> append("""<c r="$ref"${st(cell.style)}><v>${num(cell.value)}</v></c>""")
                    XCell.Blank -> Unit
                }
            }
            append("</row>")
        }
        append("</sheetData>")
        val cols = s.rows.firstOrNull()?.size ?: 0
        if (s.freezeHeader && cols > 0 && s.rows.size > 0) append("""<autoFilter ref="A1:${colName(cols - 1)}${s.rows.size}"/>""")
        append("</worksheet>")
    }

    private fun st(style: Int) = if (style == 0) "" else """ s="$style""""
    private fun num(d: Double) = if (d == Math.floor(d) && !d.isInfinite() && kotlin.math.abs(d) < 1e15) d.toLong().toString() else d.toString()

    fun colName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) { val m = (n - 1) % 26; sb.insert(0, ('A' + m)); n = (n - 1) / 26 }
        return sb.toString()
    }

    /** Escapes XML and drops control characters that are illegal in XML 1.0. */
    fun esc(s: String) = buildString {
        s.forEach { ch ->
            when {
                ch == '&' -> append("&amp;"); ch == '<' -> append("&lt;"); ch == '>' -> append("&gt;"); ch == '"' -> append("&quot;")
                ch < ' ' && ch != '\n' && ch != '\t' && ch != '\r' -> Unit
                else -> append(ch)
            }
        }
    }

    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="3"><numFmt numFmtId="164" formatCode="yyyy-mm-dd"/><numFmt numFmtId="165" formatCode="hh:mm"/><numFmt numFmtId="166" formatCode="yyyy-mm-dd hh:mm"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFECECF3"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="6"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="166" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}

/** Reads the cell values of one sheet of an .xlsx file as text; numbers come back as their raw value (e.g. Excel date serials). */
object XlsxReader {
    class XlsxException(message: String) : Exception(message)

    private const val MAX_ENTRY = 40L * 1024 * 1024

    /** Rows of the sheet named [preferredSheet] (or the first sheet), each as column index → text. Empty cells are absent. */
    fun read(input: InputStream, preferredSheet: String? = null): List<Map<Int, String>> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var e = zip.nextEntry
            if (e == null) throw XlsxException("This file isn't an Excel workbook (.xlsx).")
            while (e != null) {
                val name = e.name.trimStart('/')
                if (!e.isDirectory && (name.startsWith("xl/") || name == "[Content_Types].xml")) {
                    val buf = java.io.ByteArrayOutputStream()
                    val tmp = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val n = zip.read(tmp)
                        if (n < 0) break
                        total += n
                        if (total > MAX_ENTRY) throw XlsxException("The workbook is too large to import.")
                        buf.write(tmp, 0, n)
                    }
                    files[name] = buf.toByteArray()
                }
                e = zip.nextEntry
            }
        }
        val workbook = files["xl/workbook.xml"]?.let(::parse) ?: throw XlsxException("This file isn't an Excel workbook (.xlsx).")
        val rels = files["xl/_rels/workbook.xml.rels"]?.let(::parse)
        val relTargets = rels?.let { doc ->
            elements(doc.documentElement, "Relationship").associate { it.getAttribute("Id") to it.getAttribute("Target") }
        } ?: emptyMap()
        val sheets = elements(workbook.documentElement, "sheet").map { el ->
            val rid = el.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id").ifEmpty { el.getAttribute("r:id") }
            el.getAttribute("name") to relTargets[rid]
        }
        val chosen = sheets.firstOrNull { preferredSheet != null && it.first.equals(preferredSheet, ignoreCase = true) } ?: sheets.firstOrNull()
            ?: throw XlsxException("The workbook has no sheets.")
        val target = chosen.second?.let { t -> if (t.startsWith("/")) t.trimStart('/') else "xl/" + t.removePrefix("./") }
            ?: "xl/worksheets/sheet1.xml"
        val sheet = files[target]?.let(::parse) ?: throw XlsxException("The sheet \"${chosen.first}\" couldn't be read.")
        val shared = files["xl/sharedStrings.xml"]?.let(::parse)?.let { doc ->
            elements(doc.documentElement, "si").map { si -> elements(si, "t").joinToString("") { it.textContent } }
        } ?: emptyList()

        val rows = ArrayList<Map<Int, String>>()
        elements(sheet.documentElement, "row").forEach { row ->
            val rIndex = row.getAttribute("r").toIntOrNull()?.minus(1) ?: rows.size
            while (rows.size < rIndex) rows.add(emptyMap())
            val cells = HashMap<Int, String>()
            var next = 0
            elements(row, "c").forEach { c ->
                val col = c.getAttribute("r").takeIf { it.isNotEmpty() }?.let(::colIndex) ?: next
                next = col + 1
                val v = elements(c, "v").firstOrNull()?.textContent
                val text = when (c.getAttribute("t")) {
                    "s" -> v?.trim()?.toIntOrNull()?.let { shared.getOrNull(it) }
                    "inlineStr" -> elements(c, "t").joinToString("") { it.textContent }
                    "b" -> if (v?.trim() == "1") "TRUE" else "FALSE"
                    else -> v
                }
                if (!text.isNullOrEmpty()) cells[col] = text
            }
            rows.add(cells)
        }
        return rows
    }

    fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) { if (ch !in 'A'..'Z' && ch !in 'a'..'z') break; n = n * 26 + (ch.uppercaseChar() - 'A' + 1) }
        return n - 1
    }

    private fun parse(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { isExpandEntityReferences = false }
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))

    private fun elements(parent: Element, local: String): List<Element> {
        val list = parent.getElementsByTagNameNS("*", local)
        return (0 until list.length).map { list.item(it) as Element }
    }
}
