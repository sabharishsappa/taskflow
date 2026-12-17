package com.sappa.annals.data.repo

import android.net.Uri
import androidx.room.withTransaction
import com.sappa.annals.core.text.RichText
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.db.AnnalsDatabase
import com.sappa.annals.data.db.AttachmentEntity
import com.sappa.annals.data.db.BlobEntity
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.data.db.EntryEntity
import com.sappa.annals.data.db.EntryTagRef
import com.sappa.annals.data.db.ReminderEntity
import com.sappa.annals.data.db.TagEntity
import com.sappa.annals.data.files.AttachmentStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.UUID

data class CustomField(val label: String, val value: String)

/** The single write path for journal data: keeps tags, attachments and the search index consistent. */
class JournalRepository(
    val db: AnnalsDatabase,
    val store: AttachmentStore,
) {
    val entries = db.entries()
    val tags = db.tags()
    val categories = db.categories()
    val attachments = db.attachments()
    val reminders = db.reminders()
    private val search = db.search()

    suspend fun seedDefaults() {
        if (categories.count() > 0) return
        categories.insertIgnore(DefaultCategories.all)
    }

    // ------------------------------------------------------------------ entries

    suspend fun newDraft(
        title: String = "",
        date: LocalDate = Dates.today(),
        categoryId: String? = null,
        body: String = "",
    ): String {
        val now = System.currentTimeMillis()
        val id = newId()
        entries.upsert(
            EntryEntity(
                id = id, title = title, eventDate = date.toEpochDay(), categoryId = categoryId,
                body = body, bodyPlain = RichText.toPlain(body), createdAt = now, modifiedAt = now, isDraft = true,
            ),
        )
        reindex(id)
        return id
    }

    /** Saves an entry and its tag set atomically, then refreshes the search index. */
    suspend fun save(entry: EntryEntity, tagIds: List<String>) {
        val updated = entry.copy(bodyPlain = RichText.toPlain(entry.body), modifiedAt = System.currentTimeMillis())
        db.withTransaction {
            entries.upsert(updated)
            tags.clearRefs(entry.id)
            tags.addRefs(tagIds.distinct().map { EntryTagRef(entry.id, it) })
        }
        reindex(entry.id)
    }

    /** Quick entry: creates a finished entry in one call. */
    suspend fun quickAdd(title: String, date: LocalDate, time: Int?, categoryId: String?, tagIds: List<String>, body: String): String {
        val now = System.currentTimeMillis()
        val e = EntryEntity(
            id = newId(), title = title.trim(), eventDate = date.toEpochDay(), eventTime = time, categoryId = categoryId,
            body = body, createdAt = now, modifiedAt = now, isDraft = false,
        )
        save(e, tagIds)
        return e.id
    }

    suspend fun update(id: String, transform: (EntryEntity) -> EntryEntity) {
        val e = entries.get(id) ?: return
        entries.upsert(transform(e))
    }

    suspend fun touch(id: String) = entries.touch(id, System.currentTimeMillis())

    suspend fun duplicate(id: String): String? {
        val src = entries.get(id) ?: return null
        val now = System.currentTimeMillis()
        val copy = src.copy(
            id = newId(), title = if (src.title.isBlank()) "" else "${src.title} (copy)",
            createdAt = now, modifiedAt = now, accessedAt = null, isPinned = false, isDraft = true, deletedAt = null,
        )
        db.withTransaction {
            entries.upsert(copy)
            tags.addRefs(tags.forEntry(id).map { EntryTagRef(copy.id, it.id) })
            // New attachment rows point at the same encrypted blobs: no file is copied.
            attachments.forEntry(id).forEach { a -> attachments.upsert(a.copy(id = newId(), entryId = copy.id, addedAt = now)) }
        }
        reindex(copy.id)
        return copy.id
    }

    suspend fun moveToTrash(ids: List<String>) = entries.softDelete(ids, System.currentTimeMillis())
    suspend fun restoreFromTrash(ids: List<String>) = entries.restore(ids)

    suspend fun deletePermanently(ids: List<String>) {
        if (ids.isEmpty()) return
        ids.forEach { search.delete(it) }
        entries.hardDelete(ids)
        collectGarbage()
    }

    suspend fun emptyTrash() = deletePermanently(entries.trashIds())

    suspend fun purgeExpiredTrash(days: Int) {
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        deletePermanently(entries.expiredTrash(cutoff))
    }

    suspend fun findDuplicate(title: String, day: Long, excludeId: String): String? =
        if (title.isBlank()) null else entries.findDuplicate(title, day, excludeId)

    // ------------------------------------------------------------------ tags

    suspend fun getOrCreateTag(name: String): TagEntity? {
        val clean = name.trim().replace(Regex("\\s+"), " ").removePrefix("#").take(40)
        if (clean.isEmpty()) return null
        val norm = normalize(clean)
        tags.byNorm(norm)?.let { return it }
        val existingCount = tags.all().size
        val t = TagEntity(newId(), clean, norm, Palette.tagColors[existingCount % Palette.tagColors.size], System.currentTimeMillis())
        tags.upsert(t)
        return t
    }

    /** Renames a tag. Renaming onto an existing tag merges the two, so duplicates can't appear. */
    suspend fun renameTag(id: String, newName: String): String {
        val t = tags.get(id) ?: return id
        val clean = newName.trim().replace(Regex("\\s+"), " ").removePrefix("#").take(40)
        if (clean.isEmpty()) return id
        val norm = normalize(clean)
        val other = tags.byNorm(norm)
        val affected = tags.entryIdsForTag(id)
        val resultId = if (other != null && other.id != id) {
            db.withTransaction {
                tags.moveRefs(id, other.id)
                tags.deleteRefsForTag(id)
                tags.delete(id)
            }
            other.id
        } else {
            tags.upsert(t.copy(name = clean, normName = norm)); id
        }
        affected.forEach { reindex(it) }
        return resultId
    }

    suspend fun setTagColor(id: String, color: Long) {
        tags.get(id)?.let { tags.upsert(it.copy(color = color)) }
    }

    suspend fun deleteTag(id: String) {
        val affected = tags.entryIdsForTag(id)
        tags.delete(id)
        affected.forEach { reindex(it) }
    }

    // ------------------------------------------------------------------ categories

    suspend fun saveCategory(c: CategoryEntity) {
        categories.upsert(c)
        reindexAll()
    }

    suspend fun deleteCategory(id: String) {
        entries.clearCategory(id)
        categories.delete(id)
        reindexAll()
    }

    // ------------------------------------------------------------------ attachments

    suspend fun addAttachment(entryId: String, uri: Uri): AttachmentEntity = withContext(Dispatchers.IO) {
        val imported = store.import(uri)
        registerAttachment(entryId, imported)
    }

    suspend fun addAttachmentFromFile(entryId: String, file: File, mime: String): AttachmentEntity = withContext(Dispatchers.IO) {
        val imported = file.inputStream().use { store.store(it, file.name, mime) }
        file.delete()
        registerAttachment(entryId, imported)
    }

    private suspend fun registerAttachment(entryId: String, imported: AttachmentStore.Imported): AttachmentEntity {
        val now = System.currentTimeMillis()
        attachments.upsertBlob(BlobEntity(imported.hash, imported.size, imported.mime, store.hasThumb(imported.hash), now))
        val a = AttachmentEntity(newId(), entryId, imported.hash, imported.name, imported.mime, imported.size, attachments.nextOrder(entryId), now)
        attachments.upsert(a)
        bumpModified(entryId)
        reindex(entryId)
        return a
    }

    suspend fun renameAttachment(id: String, name: String) {
        val a = attachments.get(id) ?: return
        val clean = name.trim().ifEmpty { return }
        attachments.update(a.copy(name = clean))
        bumpModified(a.entryId)
        reindex(a.entryId)
    }

    suspend fun removeAttachment(id: String) {
        val a = attachments.get(id) ?: return
        attachments.delete(id)
        bumpModified(a.entryId)
        reindex(a.entryId)
        collectGarbage()
    }

    suspend fun replaceAttachment(id: String, uri: Uri) = withContext(Dispatchers.IO) {
        val a = attachments.get(id) ?: return@withContext
        val imported = store.import(uri)
        attachments.upsertBlob(BlobEntity(imported.hash, imported.size, imported.mime, store.hasThumb(imported.hash), System.currentTimeMillis()))
        attachments.update(a.copy(blobHash = imported.hash, name = imported.name, mime = imported.mime, size = imported.size, addedAt = System.currentTimeMillis()))
        bumpModified(a.entryId)
        reindex(a.entryId)
        collectGarbage()
    }

    suspend fun moveAttachment(id: String, delta: Int) {
        val a = attachments.get(id) ?: return
        val list = attachments.forEntry(a.entryId).toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = (i + delta).coerceIn(0, list.lastIndex)
        if (i == j) return
        list.add(j, list.removeAt(i))
        list.forEachIndexed { idx, item -> if (item.sortOrder != idx) attachments.update(item.copy(sortOrder = idx)) }
    }

    private suspend fun bumpModified(entryId: String) {
        entries.get(entryId)?.let { entries.upsert(it.copy(modifiedAt = System.currentTimeMillis())) }
    }

    /** Deletes blobs that no attachment references any more, and stray files. */
    suspend fun collectGarbage() = withContext(Dispatchers.IO) {
        attachments.orphanBlobs().forEach { b ->
            store.delete(b.hash)
            attachments.deleteBlob(b.hash)
        }
        val known = attachments.allBlobs().map { it.hash }.toSet()
        store.allStoredHashes().filter { it !in known }.forEach { store.delete(it) }
    }

    // ------------------------------------------------------------------ reminders

    suspend fun saveReminder(r: ReminderEntity) = reminders.upsert(r)
    suspend fun deleteReminder(id: String) = reminders.delete(id)

    // ------------------------------------------------------------------ search index

    suspend fun reindex(entryId: String) {
        val e = entries.get(entryId)
        search.delete(entryId)
        if (e == null) return
        val tagNames = tags.forEntry(entryId).joinToString(" ") { it.name }
        val category = e.categoryId?.let { categories.get(it)?.name } ?: ""
        val att = attachments.forEntry(entryId).joinToString(" ") { it.name + " " + it.name.replace('.', ' ').replace('_', ' ').replace('-', ' ') }
        val extra = listOf(
            Dates.searchableDate(LocalDate.ofEpochDay(e.eventDate)),
            e.location, e.notes, fieldsToText(e.fieldsJson),
        ).joinToString(" ")
        search.insert(entryId, e.title, e.bodyPlain, tagNames, category, att, extra)
    }

    suspend fun reindexAll() = withContext(Dispatchers.IO) {
        db.withTransaction {
            search.clear()
            entries.allIds().forEach { reindex(it) }
        }
    }

    suspend fun searchIndexHealthy(): Boolean = search.count() == entries.allIds().size

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
        fun normalize(name: String) = name.trim().lowercase().replace(Regex("\\s+"), " ")

        fun parseFields(json: String): List<CustomField> = runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i -> arr.getJSONObject(i).let { CustomField(it.optString("k"), it.optString("v")) } }
        }.getOrDefault(emptyList())

        fun fieldsToJson(fields: List<CustomField>): String = JSONArray().apply {
            fields.filter { it.label.isNotBlank() || it.value.isNotBlank() }.forEach { put(JSONObject().put("k", it.label).put("v", it.value)) }
        }.toString()

        fun fieldsToText(json: String) = parseFields(json).joinToString(" ") { "${it.label} ${it.value}" }
    }
}

object Palette {
    /** Muted, print-friendly tag colours that work on light and dark surfaces. */
    val tagColors: List<Long> = listOf(
        0xFF3E63DD, 0xFF12A594, 0xFFE5484D, 0xFFF76B15, 0xFF8E4EC6, 0xFF30A46C,
        0xFFD6409F, 0xFF0090FF, 0xFFAD7F58, 0xFF6E56CF, 0xFF00A2C7, 0xFF978365,
    )
}

object DefaultCategories {
    val all = listOf(
        CategoryEntity("cat_health", "Health & Medical", "health", 0xFFE5484D, 0),
        CategoryEntity("cat_family", "Family & Personal", "family", 0xFFD6409F, 1),
        CategoryEntity("cat_finance", "Finance & Investments", "finance", 0xFF30A46C, 2),
        CategoryEntity("cat_property", "Property & Home", "home", 0xFFAD7F58, 3),
        CategoryEntity("cat_vehicle", "Vehicle", "vehicle", 0xFF0090FF, 4),
        CategoryEntity("cat_insurance", "Insurance", "shield", 0xFF6E56CF, 5),
        CategoryEntity("cat_work", "Meetings & Decisions", "work", 0xFFF76B15, 6),
        CategoryEntity("cat_documents", "Documents & IDs", "document", 0xFF12A594, 7),
        CategoryEntity("cat_travel", "Travel", "travel", 0xFF00A2C7, 8),
        CategoryEntity("cat_other", "Other", "other", 0xFF978365, 9),
    )
}
