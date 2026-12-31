package com.sappa.annals.data.repo

import androidx.room.withTransaction
import com.sappa.annals.core.vault.FieldKind
import com.sappa.annals.core.vault.VaultCipher
import com.sappa.annals.data.db.AnnalsDatabase
import com.sappa.annals.data.db.VaultFieldEntity
import com.sappa.annals.data.db.VaultGroupEntity
import com.sappa.annals.data.db.VaultGroupSummary
import com.sappa.annals.data.db.VaultSectionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONObject
import java.util.UUID

/** A decrypted field. Lives only in memory while the Vault is unlocked. */
data class VaultField(val id: String, val sectionId: String, val label: String, val value: String, val kind: FieldKind, val sortOrder: Int) {
    /** The attached file's name, type and size, for [FieldKind.FILE] fields. The blob hash is [label]. */
    val doc: com.sappa.annals.core.vault.VaultDoc? get() = when (kind) {
        FieldKind.FILE -> com.sappa.annals.core.vault.VaultDoc.decode(value)
        FieldKind.IMAGE -> com.sappa.annals.core.vault.VaultDoc(value.ifEmpty { "image/jpeg" }, "Image", 0)
        else -> null
    }
}
data class VaultSection(val id: String, val name: String, val icon: String, val sortOrder: Int, val fields: List<VaultField>, val expanded: Boolean = false) {
    /** A section with no name holds the note's own checklist items and images, shown without a heading. */
    val isTop: Boolean get() = name.isEmpty()
}
data class VaultGroupDetail(val group: VaultGroupEntity, val sections: List<VaultSection>, val body: String = "") {
    val headings: List<VaultSection> get() = sections.filter { !it.isTop }
    val top: VaultSection? get() = sections.firstOrNull { it.isTop }
}

/** A note as shown in the grid. Locked notes carry no content until opened. */
data class NoteCard(val group: VaultGroupEntity, val body: String, val images: List<VaultField>, val documents: Int = 0) {
    val id get() = group.id
    val locked get() = group.isLocked
}

/**
 * The Vault: groups (e.g. "ABC Bank") → sub-groups ("Debit card") → labelled values.
 *
 * Values are encrypted with their own Keystore-wrapped key ([VaultCipher]) on top of SQLCipher.
 * Names and labels stay searchable; values are never indexed, never searched, never exported
 * to PDF/CSV/Excel, and only leave the device inside password-encrypted backups.
 */
class VaultRepository(private val db: AnnalsDatabase, private val cipher: VaultCipher, private val store: com.sappa.annals.data.files.AttachmentStore? = null) {
    private val dao = db.vault()

    fun observeGroups(): Flow<List<VaultGroupSummary>> = dao.observeGroups()
    fun observeCount(): Flow<Int> = dao.observeCount()

    fun observeDetail(groupId: String): Flow<VaultGroupDetail?> =
        combine(dao.observeGroup(groupId), dao.observeSections(groupId), dao.observeFields(groupId)) { g, s, f -> g?.let { build(it, s, f) } }

    suspend fun detail(groupId: String): VaultGroupDetail? = dao.group(groupId)?.let { build(it, dao.sections(groupId), dao.fields(groupId)) }

    private fun build(g: VaultGroupEntity, sections: List<VaultSectionEntity>, fields: List<VaultFieldEntity>): VaultGroupDetail {
        val byS = fields.groupBy { it.sectionId }
        return VaultGroupDetail(g, sections.map { s ->
            VaultSection(s.id, s.name, s.icon, s.sortOrder, byS[s.id].orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.label })).map { decrypt(it) }, s.isExpanded)
        }, bodyOf(g))
    }

    fun bodyOf(g: VaultGroupEntity): String =
        if (g.bodyEnc.isNotEmpty()) runCatching { cipher.decrypt("body:" + g.id, g.bodyEnc) }.getOrDefault("") else g.note

    // ------------------------------------------------------------------ notes

    /** Every note, decrypted for the grid. Locked notes only show their title. */
    fun observeNotes(): Flow<List<NoteCard>> = combine(dao.observeNoteGroups(), dao.observeNoteImages()) { gs, imgs ->
        val byG = imgs.groupBy { it.groupId }
        gs.map { g ->
            val att = byG[g.id].orEmpty()
            if (g.isLocked) NoteCard(g, "", emptyList())
            else NoteCard(g, bodyOf(g), att.filter { it.kind == FieldKind.IMAGE.name }.map { decrypt(it) }, att.count { it.kind == FieldKind.FILE.name })
        }
    }

    /** Keep-style search: title and labels always, the text of unlocked notes too. */
    fun matches(n: NoteCard, query: String): Boolean {
        val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return true
        val hay = buildString {
            append(n.group.name).append(' ').append(n.group.labelList.joinToString(" "))
            if (!n.locked) append(' ').append(com.sappa.annals.core.text.RichText.toPlain(n.body))
        }.lowercase()
        return terms.all { it in hay }
    }

    /** Ticks or unticks the checklist line [lineIndex] of a note's text. */
    suspend fun toggleNoteCheck(id: String, lineIndex: Int) {
        val g = dao.group(id) ?: return
        setBody(id, com.sappa.annals.core.text.RichText.toggleCheck(bodyOf(g), lineIndex))
    }

    /**
     * 1.4 kept checklists and details as separate lines. 1.5 notes are formatted text, so those lines are
     * folded into the note text. A 1.4 note built like a Vault group (headings with details) moves to the
     * Vault instead. Safe to run at every start: a converted note has nothing left to convert.
     */
    suspend fun convertLegacyNotes(): Int = db.withTransaction {
        var n = 0
        for (g in dao.groupsIn("note")) {
            val secs = dao.sections(g.id)
            val fields = dao.fields(g.id).filter { !FieldKind.of(it.kind).isAttachment }
            if (fields.isEmpty() && secs.none { it.name.isNotEmpty() }) continue
            val named = secs.filter { it.name.isNotEmpty() }
            val structured = g.trashedAt == null && named.any { s -> fields.any { it.sectionId == s.id } }
            if (structured) {
                secs.filter { it.name.isEmpty() }.forEach { top -> if (fields.any { it.sectionId == top.id }) dao.upsertSection(top.copy(name = "Details")) }
                dao.upsertGroup(g.copy(space = "vault", icon = "folder", isArchived = false, isLocked = false, labels = "", reminderId = null))
            } else {
                val byS = fields.groupBy { it.sectionId }
                val text = buildString {
                    append(bodyOf(g).trimEnd())
                    for (s in secs.sortedBy { it.sortOrder }) {
                        val fs = byS[s.id].orEmpty().sortedBy { it.sortOrder }
                        if (fs.isEmpty() && s.name.isEmpty()) continue
                        if (isNotEmpty()) append("\n\n")
                        if (s.name.isNotEmpty()) append("## ").append(s.name).append('\n')
                        fs.forEachIndexed { i, f ->
                            val v = decrypt(f)
                            if (i > 0) append('\n')
                            append(when (v.kind) {
                                FieldKind.CHECK -> "- [ ] " + v.value
                                FieldKind.CHECKED -> "- [x] " + v.value
                                else -> if (v.label.isBlank()) v.value else "${v.label}: ${v.value}"
                            })
                        }
                    }
                }.trimEnd()
                fields.forEach { dao.deleteField(it.id) }
                val imgSections = dao.fields(g.id).map { it.sectionId }.toSet()
                secs.filter { it.id !in imgSections }.forEach { dao.deleteSection(it.id) }
                dao.upsertGroup(g.copy(bodyEnc = if (text.isEmpty()) "" else cipher.encrypt("body:${g.id}", text), note = ""))
            }
            n++
        }
        n
    }

    suspend fun createNote(title: String = "", body: String = "", paper: String = "default", locked: Boolean = false, labels: List<String> = emptyList()): String {
        val now = System.currentTimeMillis()
        val id = newId()
        dao.upsertGroup(VaultGroupEntity(id, title.trim(), "note", 0xFF455A64, "", false, now, now, now,
            bodyEnc = if (body.isEmpty()) "" else cipher.encrypt("body:$id", body), paper = paper, isLocked = locked, labels = labels.joinToString("\u001F"), space = "note"))
        return id
    }

    private suspend fun edit(id: String, bump: Boolean = true, f: (VaultGroupEntity) -> VaultGroupEntity) {
        val g = dao.group(id) ?: return
        val n = f(g)
        dao.upsertGroup(if (bump) n.copy(modifiedAt = System.currentTimeMillis()) else n)
    }

    suspend fun setTitle(id: String, title: String) = edit(id) { it.copy(name = title) }
    suspend fun setBody(id: String, body: String) = edit(id) { it.copy(bodyEnc = if (body.isEmpty()) "" else cipher.encrypt("body:$id", body), note = "") }
    suspend fun setPaper(id: String, paper: String) = edit(id) { it.copy(paper = paper) }
    suspend fun setPinned(id: String, v: Boolean) = edit(id, bump = false) { it.copy(isFavorite = v, isArchived = if (v) false else it.isArchived) }
    suspend fun setArchived(id: String, v: Boolean) = edit(id, bump = false) { it.copy(isArchived = v, isFavorite = if (v) false else it.isFavorite) }
    suspend fun setLocked(id: String, v: Boolean) = edit(id, bump = false) { it.copy(isLocked = v) }
    suspend fun setLabels(id: String, labels: List<String>) = edit(id) { it.copy(labels = labels.map { l -> l.trim() }.filter { l -> l.isNotEmpty() }.distinct().joinToString("\u001F")) }
    suspend fun setReminderId(id: String, rid: String?) = edit(id, bump = false) { it.copy(reminderId = rid) }
    suspend fun trash(id: String) = edit(id, bump = false) { it.copy(trashedAt = System.currentTimeMillis(), isFavorite = false) }
    suspend fun untrash(id: String) = edit(id, bump = false) { it.copy(trashedAt = null) }

    /** Keep empties the trash after 7 days; so do we. */
    suspend fun purgeTrash(days: Int = 7) {
        dao.trashedBefore(System.currentTimeMillis() - days * 86_400_000L).forEach { deleteGroup(it) }
    }

    suspend fun allLabels(): List<String> = dao.groupsIn("note").flatMap { it.labelList }.distinct().sortedBy { it.lowercase() }

    suspend fun setExpanded(sectionId: String, v: Boolean) { dao.section(sectionId)?.let { dao.upsertSection(it.copy(isExpanded = v)) } }

    /** The unnamed section that holds a note's own checklist and images. */
    suspend fun topSection(groupId: String): String {
        dao.sections(groupId).firstOrNull { it.name.isEmpty() }?.let { return it.id }
        val sid = newId()
        dao.upsertSection(VaultSectionEntity(sid, groupId, "", "folder", -1, true))
        return sid
    }

    suspend fun toggleCheck(fieldId: String) {
        val f = dao.field(fieldId) ?: return
        val k = when (FieldKind.of(f.kind)) { FieldKind.CHECK -> FieldKind.CHECKED; FieldKind.CHECKED -> FieldKind.CHECK; else -> return }
        dao.upsertField(f.copy(kind = k.name, modifiedAt = System.currentTimeMillis()))
        dao.bump(f.groupId, System.currentTimeMillis())
    }

    /** Adds an image (stored encrypted like journal attachments) to a note or one of its headings. */
    suspend fun addImage(groupId: String, sectionId: String?, input: java.io.InputStream, name: String, mime: String): String {
        val st = store ?: error("No file store")
        val imported = st.store(input, name, mime)
        db.attachments().upsertBlob(com.sappa.annals.data.db.BlobEntity(imported.hash, imported.size, imported.mime, st.hasThumb(imported.hash), System.currentTimeMillis()))
        val sid = sectionId ?: topSection(groupId)
        // The hash goes in the label column (not secret, needed for file clean-up); the value holds the mime type.
        return saveField(sid, null, imported.hash, imported.mime, FieldKind.IMAGE)
    }

    /**
     * Attaches a document or photo to a Vault group, one of its sub-groups, or a note ([sectionId] null =
     * straight in the group). Stored encrypted and de-duplicated like journal attachments.
     */
    suspend fun addDocument(groupId: String, sectionId: String?, input: java.io.InputStream, name: String, mime: String): String {
        val st = store ?: error("No file store")
        val imported = st.store(input, name, mime)
        db.attachments().upsertBlob(com.sappa.annals.data.db.BlobEntity(imported.hash, imported.size, imported.mime, st.hasThumb(imported.hash), System.currentTimeMillis()))
        val sid = sectionId ?: topSection(groupId)
        val doc = com.sappa.annals.core.vault.VaultDoc(imported.mime, name.ifBlank { imported.name }, imported.size)
        return saveField(sid, null, imported.hash, doc.encode(), FieldKind.FILE)
    }

    suspend fun renameDocument(fieldId: String, name: String) {
        val f = dao.field(fieldId)?.let { decrypt(it) } ?: return
        val d = f.doc ?: return
        if (name.isBlank()) return
        saveField(f.sectionId, f.id, f.label, d.copy(name = name.trim()).encode(), FieldKind.FILE)
    }

    /** Plain-text version of a note for the Android share sheet. */
    fun shareText(title: String, body: String): String = buildString {
        if (title.isNotBlank()) appendLine(title)
        if (body.isNotBlank()) { if (isNotEmpty()) appendLine(); append(com.sappa.annals.core.text.RichText.toPlain(body).trim()) }
    }.trim()

    private fun decrypt(f: VaultFieldEntity) = VaultField(
        f.id, f.sectionId, f.label,
        runCatching { cipher.decrypt(f.id, f.valueEnc) }.getOrDefault("⚠ unreadable"),
        FieldKind.of(f.kind), f.sortOrder,
    )

    /** Group ids matching [query] in group names, notes, sub-group names or field labels (never values). */
    suspend fun search(query: String): Set<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptySet()
        val like = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        val hits = dao.searchIds(like).toMutableSet()
        // Attached document names are encrypted, so they are matched here rather than in SQL.
        dao.vaultDocs().forEach { f -> if (f.groupId !in hits && decrypt(f).doc?.name?.contains(q, ignoreCase = true) == true) hits += f.groupId }
        return hits
    }

    /** Whether opening this field's document needs the Vault PIN: anything in the Vault, or in a locked note. */
    suspend fun needsUnlock(fieldId: String): Boolean {
        val f = dao.field(fieldId) ?: return true
        val g = dao.group(f.groupId) ?: return true
        return g.space == "vault" || g.isLocked
    }

    suspend fun reveal(fieldId: String): VaultField? = dao.field(fieldId)?.let { decrypt(it) }
    suspend fun touch(groupId: String) = dao.touch(groupId, System.currentTimeMillis())

    // ------------------------------------------------------------------ edits

    /** A new group always starts empty; the person adds their own sub-groups and fields. */
    suspend fun createGroup(name: String, icon: String = "folder", color: Long = 0xFF1F4E79, note: String = ""): String {
        val now = System.currentTimeMillis()
        val id = newId()
        dao.upsertGroup(VaultGroupEntity(id, name.trim().ifEmpty { "Untitled" }, icon, color, note, false, now, now, now))
        return id
    }

    suspend fun updateGroup(id: String, name: String, icon: String, color: Long, note: String) {
        val g = dao.group(id) ?: return
        dao.upsertGroup(g.copy(name = name.trim().ifEmpty { g.name }, icon = icon, color = color, note = note,
            bodyEnc = "", modifiedAt = System.currentTimeMillis()))
    }

    suspend fun setFavorite(id: String, fav: Boolean) {
        val g = dao.group(id) ?: return
        dao.upsertGroup(g.copy(isFavorite = fav))
    }

    suspend fun deleteGroup(id: String) = db.withTransaction {
        dao.fields(id).forEach { dao.deleteField(it.id) }
        dao.sections(id).forEach { dao.deleteSection(it.id) }
        dao.deleteGroup(id)
    }

    suspend fun addSection(groupId: String, name: String, icon: String = "folder"): String = db.withTransaction {
        val now = System.currentTimeMillis()
        val order = (dao.sections(groupId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        val sid = newId()
        dao.upsertSection(VaultSectionEntity(sid, groupId, name.trim().ifEmpty { "Details" }, icon, order))
        dao.bump(groupId, now)
        sid
    }

    /**
     * Removes blank fields, then sub-groups left with no fields. Anything with a value is kept.
     * [groupId] null tidies the whole Vault. Returns (fields removed, sub-groups removed).
     */
    suspend fun removeEmpty(groupId: String? = null): Pair<Int, Int> = db.withTransaction {
        val groups = groupId?.let { listOf(it) } ?: dao.groupsIn("vault").map { it.id }
        var nf = 0; var ns = 0
        for (g in groups) {
            val fields = dao.fields(g)
            val blank = fields.filter { runCatching { cipher.decrypt(it.id, it.valueEnc) }.getOrDefault("x").isEmpty() }
            blank.forEach { dao.deleteField(it.id) }
            nf += blank.size
            val left = (fields - blank.toSet()).map { it.sectionId }.toSet()
            dao.sections(g).filter { it.id !in left }.forEach { dao.deleteSection(it.id); ns++ }
            if (blank.isNotEmpty()) dao.bump(g, System.currentTimeMillis())
        }
        nf to ns
    }

    /** How many blank fields the Vault (or one group) holds, to offer a clean-up. */
    suspend fun countEmpty(groupId: String? = null): Int {
        val fields = groupId?.let { dao.fields(it) } ?: dao.groupsIn("vault").flatMap { dao.fields(it.id) }
        return fields.count { runCatching { cipher.decrypt(it.id, it.valueEnc) }.getOrDefault("x").isEmpty() }
    }

    suspend fun renameSection(id: String, name: String) {
        val s = dao.section(id) ?: return
        dao.upsertSection(s.copy(name = name.trim().ifEmpty { s.name }))
        dao.bump(s.groupId, System.currentTimeMillis())
    }

    suspend fun deleteSection(id: String) = db.withTransaction {
        val s = dao.section(id) ?: return@withTransaction
        dao.fields(s.groupId).filter { it.sectionId == id }.forEach { dao.deleteField(it.id) }
        dao.deleteSection(id)
        dao.bump(s.groupId, System.currentTimeMillis())
    }

    suspend fun moveSection(id: String, delta: Int) = db.withTransaction {
        val s = dao.section(id) ?: return@withTransaction
        val list = dao.sections(s.groupId).toMutableList()
        val i = list.indexOfFirst { it.id == id }; val j = i + delta
        if (i < 0 || j !in list.indices) return@withTransaction
        list.add(j, list.removeAt(i))
        dao.upsertSections(list.mapIndexed { k, x -> x.copy(sortOrder = k) })
    }

    /** Adds ([id] = null) or updates a field. Returns its id. */
    suspend fun saveField(sectionId: String, id: String?, label: String, value: String, kind: FieldKind): String = db.withTransaction {
        val s = dao.section(sectionId) ?: error("Sub-group not found")
        val now = System.currentTimeMillis()
        val existing = id?.let { dao.field(it) }
        val fid = existing?.id ?: newId()
        val order = existing?.sortOrder ?: ((dao.fields(s.groupId).filter { it.sectionId == sectionId }.maxOfOrNull { it.sortOrder } ?: -1) + 1)
        dao.upsertField(VaultFieldEntity(fid, sectionId, s.groupId, label.trim(), cipher.encrypt(fid, value), kind.name, order, now))
        dao.bump(s.groupId, now)
        fid
    }

    suspend fun deleteField(id: String) {
        val f = dao.field(id) ?: return
        dao.deleteField(id)
        dao.bump(f.groupId, System.currentTimeMillis())
    }

    suspend fun moveField(id: String, delta: Int) = db.withTransaction {
        val f = dao.field(id) ?: return@withTransaction
        val list = dao.fields(f.groupId).filter { it.sectionId == f.sectionId }.toMutableList()
        val i = list.indexOfFirst { it.id == id }; val j = i + delta
        if (i < 0 || j !in list.indices) return@withTransaction
        list.add(j, list.removeAt(i))
        dao.upsertFields(list.mapIndexed { k, x -> x.copy(sortOrder = k) })
    }

    /** Makes a copy of a whole group, e.g. to add a second account at the same bank. */
    suspend fun duplicateGroup(id: String): String? = db.withTransaction {
        val g = dao.group(id) ?: return@withTransaction null
        val now = System.currentTimeMillis()
        val nid = newId()
        val body = bodyOf(g)
        dao.upsertGroup(g.copy(id = nid, name = if (g.name.isBlank()) "" else g.name + " (copy)", isFavorite = false, createdAt = now, modifiedAt = now, accessedAt = now,
            bodyEnc = if (body.isEmpty()) "" else cipher.encrypt("body:$nid", body), note = "", reminderId = null, trashedAt = null))
        val fields = dao.fields(id).groupBy { it.sectionId }
        for (s in dao.sections(id)) {
            val sid = newId()
            dao.upsertSection(s.copy(id = sid, groupId = nid))
            for (f in fields[s.id].orEmpty()) {
                val fid = newId()
                val v = runCatching { cipher.decrypt(f.id, f.valueEnc) }.getOrDefault("")
                dao.upsertField(f.copy(id = fid, sectionId = sid, groupId = nid, valueEnc = cipher.encrypt(fid, v), modifiedAt = now))
            }
        }
        nid
    }

    // ------------------------------------------------------------------ backup

    /** Records for the encrypted backup. Values are in plain text here; the backup stream itself is encrypted. */
    suspend fun backupRecords(): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        dao.allGroups().forEach { g ->
            out += JSONObject().put("t", "vg").put("id", g.id).put("name", g.name).put("icon", g.icon).put("color", g.color).put("note", g.note)
                .put("fav", g.isFavorite).put("c", g.createdAt).put("m", g.modifiedAt)
                .put("body", bodyOf(g)).put("paper", g.paper).put("arch", g.isArchived).put("trash", g.trashedAt ?: JSONObject.NULL)
                .put("lock", g.isLocked).put("labels", g.labels).put("sp", g.space)
        }
        dao.allSections().forEach { s -> out += JSONObject().put("t", "vs").put("id", s.id).put("g", s.groupId).put("name", s.name).put("icon", s.icon).put("o", s.sortOrder).put("x", s.isExpanded) }
        dao.allFields().forEach { f ->
            out += JSONObject().put("t", "vf").put("id", f.id).put("s", f.sectionId).put("g", f.groupId).put("label", f.label)
                .put("v", runCatching { cipher.decrypt(f.id, f.valueEnc) }.getOrDefault("")).put("k", f.kind).put("o", f.sortOrder).put("m", f.modifiedAt)
        }
        return out
    }

    suspend fun imageHashes(): Set<String> = dao.imageHashes().toSet()

    class Incoming { val groups = ArrayList<JSONObject>(); val sections = ArrayList<JSONObject>(); val fields = ArrayList<JSONObject>() }

    /**
     * Restores Vault records. Values are re-encrypted with this device's vault key.
     * REPLACE wipes the Vault first; MERGE replaces a group only when the backup copy is newer.
     * Must run inside the caller's transaction.
     */
    suspend fun restore(inc: Incoming, replace: Boolean): Int {
        if (replace) { db.openHelper.writableDatabase.apply { execSQL("DELETE FROM vault_fields"); execSQL("DELETE FROM vault_sections"); execSQL("DELETE FROM vault_groups") } }
        val sectionsByG = inc.sections.groupBy { it.getString("g") }
        val fieldsByS = inc.fields.groupBy { it.getString("s") }
        var n = 0
        for (g in inc.groups) {
            val id = g.getString("id")
            val local = dao.group(id)
            if (local != null && local.modifiedAt >= g.optLong("m")) continue
            if (local != null) deleteGroup(id)
            val body = g.optString("body", g.optString("note"))
            dao.upsertGroup(VaultGroupEntity(id, g.getString("name"), g.optString("icon", "folder"), g.optLong("color", 0xFF455A64), "",
                g.optBoolean("fav"), g.optLong("c"), g.optLong("m"), null,
                bodyEnc = if (body.isEmpty()) "" else cipher.encrypt("body:$id", body), paper = g.optString("paper", "default"),
                isArchived = g.optBoolean("arch"), trashedAt = if (g.isNull("trash") || !g.has("trash")) null else g.optLong("trash"),
                isLocked = g.optBoolean("lock"), labels = g.optString("labels"),
                space = g.optString("sp", if (g.optString("icon") == "note") "note" else "vault")))
            for (s in sectionsByG[id].orEmpty()) {
                val sid = s.getString("id")
                dao.upsertSection(VaultSectionEntity(sid, id, s.getString("name"), s.optString("icon", "folder"), s.optInt("o"), s.optBoolean("x")))
                for (f in fieldsByS[sid].orEmpty()) {
                    val fid = f.getString("id")
                    dao.upsertField(VaultFieldEntity(fid, sid, id, f.getString("label"), cipher.encrypt(fid, f.optString("v")), f.optString("k", "TEXT"), f.optInt("o"), f.optLong("m")))
                }
            }
            n++
        }
        return n
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
