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
data class VaultField(val id: String, val sectionId: String, val label: String, val value: String, val kind: FieldKind, val sortOrder: Int)
data class VaultSection(val id: String, val name: String, val icon: String, val sortOrder: Int, val fields: List<VaultField>)
data class VaultGroupDetail(val group: VaultGroupEntity, val sections: List<VaultSection>)

/**
 * The Vault: groups (e.g. "ABC Bank") → sub-groups ("Debit card") → labelled values.
 *
 * Values are encrypted with their own Keystore-wrapped key ([VaultCipher]) on top of SQLCipher.
 * Names and labels stay searchable; values are never indexed, never searched, never exported
 * to PDF/CSV/Excel, and only leave the device inside password-encrypted backups.
 */
class VaultRepository(private val db: AnnalsDatabase, private val cipher: VaultCipher) {
    private val dao = db.vault()

    fun observeGroups(): Flow<List<VaultGroupSummary>> = dao.observeGroups()
    fun observeCount(): Flow<Int> = dao.observeCount()

    fun observeDetail(groupId: String): Flow<VaultGroupDetail?> =
        combine(dao.observeGroup(groupId), dao.observeSections(groupId), dao.observeFields(groupId)) { g, s, f -> g?.let { build(it, s, f) } }

    suspend fun detail(groupId: String): VaultGroupDetail? = dao.group(groupId)?.let { build(it, dao.sections(groupId), dao.fields(groupId)) }

    private fun build(g: VaultGroupEntity, sections: List<VaultSectionEntity>, fields: List<VaultFieldEntity>): VaultGroupDetail {
        val byS = fields.groupBy { it.sectionId }
        return VaultGroupDetail(g, sections.map { s ->
            VaultSection(s.id, s.name, s.icon, s.sortOrder, byS[s.id].orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.label })).map { decrypt(it) })
        })
    }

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
        return dao.searchIds(like).toSet()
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
        dao.upsertGroup(g.copy(name = name.trim().ifEmpty { g.name }, icon = icon, color = color, note = note, modifiedAt = System.currentTimeMillis()))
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
        val groups = groupId?.let { listOf(it) } ?: dao.allGroups().map { it.id }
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
        val fields = groupId?.let { dao.fields(it) } ?: dao.allFields()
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
        dao.upsertField(VaultFieldEntity(fid, sectionId, s.groupId, label.trim().ifEmpty { "Field" }, cipher.encrypt(fid, value), kind.name, order, now))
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
        dao.upsertGroup(g.copy(id = nid, name = g.name + " (copy)", isFavorite = false, createdAt = now, modifiedAt = now, accessedAt = now))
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
        }
        dao.allSections().forEach { s -> out += JSONObject().put("t", "vs").put("id", s.id).put("g", s.groupId).put("name", s.name).put("icon", s.icon).put("o", s.sortOrder) }
        dao.allFields().forEach { f ->
            out += JSONObject().put("t", "vf").put("id", f.id).put("s", f.sectionId).put("g", f.groupId).put("label", f.label)
                .put("v", runCatching { cipher.decrypt(f.id, f.valueEnc) }.getOrDefault("")).put("k", f.kind).put("o", f.sortOrder).put("m", f.modifiedAt)
        }
        return out
    }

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
            dao.upsertGroup(VaultGroupEntity(id, g.getString("name"), g.optString("icon", "folder"), g.optLong("color", 0xFF455A64), g.optString("note"),
                g.optBoolean("fav"), g.optLong("c"), g.optLong("m"), null))
            for (s in sectionsByG[id].orEmpty()) {
                val sid = s.getString("id")
                dao.upsertSection(VaultSectionEntity(sid, id, s.getString("name"), s.optString("icon", "folder"), s.optInt("o")))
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
