package com.sappa.annals.backup

import androidx.room.withTransaction
import com.sappa.annals.BuildConfig
import com.sappa.annals.data.repo.VaultRepository
import com.sappa.annals.core.crypto.BackupHeader
import com.sappa.annals.core.crypto.BackupKeys
import com.sappa.annals.core.crypto.IntegrityException
import com.sappa.annals.core.crypto.StreamCipher
import com.sappa.annals.data.db.AttachmentEntity
import com.sappa.annals.data.db.BlobEntity
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.data.db.EntryEntity
import com.sappa.annals.data.db.EntryTagRef
import com.sappa.annals.data.db.ReminderEntity
import com.sappa.annals.data.db.TagEntity
import com.sappa.annals.data.files.toHex
import com.sappa.annals.data.prefs.SettingsRepository
import com.sappa.annals.data.repo.JournalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Encrypted backup format (.annals):
 *
 *   BackupHeader (magic, version, Argon2id parameters, random salt, created time, key-check HMAC)
 *   StreamCipher payload (AES-256-GCM, 64 KiB authenticated segments, header bound as AAD)
 *     └─ ZIP
 *         ├─ manifest.json   format, counts, created time
 *         ├─ data.ndjson     one JSON record per line: categories, tags, entries, links, attachments, reminders, prefs
 *         └─ blobs/<sha256>  every attachment file, verified against its hash on restore
 *
 * Everything after the header is encrypted, including file names and metadata.
 */
class BackupManager(
    private val repo: JournalRepository,
    private val settings: SettingsRepository,
    private val vault: VaultRepository? = null,
) {
    data class Summary(
        val createdAt: Long,
        val appVersion: String,
        val entries: Int,
        val tags: Int,
        val categories: Int,
        val attachments: Int,
        val files: Int,
        val fileBytes: Long,
        val reminders: Int,
    )

    enum class Mode { MERGE, REPLACE }

    data class RestoreResult(val added: Int, val updated: Int, val skipped: Int, val files: Int, val summary: Summary)

    // ------------------------------------------------------------------ create

    suspend fun write(out: OutputStream, password: CharArray, progress: (Float) -> Unit = {}): Summary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val (header, key) = BackupKeys.newHeader(password, now)
        val headerBytes = header.toBytes()
        out.write(headerBytes)
        val entries = repo.entries.all()
        val tags = repo.tags.all()
        val refs = repo.tags.allRefs()
        val cats = repo.categories.all()
        val atts = repo.attachments.all()
        val reminders = repo.reminders.all()
        val vaultRecords = vault?.backupRecords().orEmpty()
        val usedHashes = atts.map { it.blobHash }.toSet() + vault?.imageHashes().orEmpty()
        val blobs = repo.attachments.allBlobs().filter { it.hash in usedHashes && repo.store.exists(it.hash) }
        val totalBytes = blobs.sumOf { it.size }.coerceAtLeast(1)
        val summary = Summary(now, BuildConfig.VERSION_NAME, entries.size, tags.size, cats.size, atts.size, blobs.size, blobs.sumOf { it.size }, reminders.size)

        val enc = StreamCipher.encrypt(out, key, headerBytes)
        key.fill(0)
        ZipOutputStream(BufferedOutputStream(enc, 64 * 1024)).use { zip ->
            zip.setLevel(3)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestJson(summary).toString(2).toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("data.ndjson"))
            val w = zip.bufferedWriter(Charsets.UTF_8)
            fun line(o: JSONObject) { w.write(o.toString()); w.write("\n") }
            cats.forEach { line(Codec.category(it)) }
            tags.forEach { line(Codec.tag(it)) }
            entries.forEach { line(Codec.entry(it)) }
            refs.forEach { line(Codec.ref(it)) }
            blobs.forEach { line(Codec.blob(it)) }
            atts.forEach { line(Codec.attachment(it)) }
            reminders.forEach { line(Codec.reminder(it)) }
            vaultRecords.forEach { line(it) }
            line(JSONObject().put("t", "prefs").put("v", JSONObject(settings.exportPortable() as Map<*, *>)))
            w.flush()
            zip.closeEntry()

            var done = 0L
            for (b in blobs) {
                zip.putNextEntry(ZipEntry("blobs/${b.hash}").apply { time = b.createdAt })
                repo.store.open(b.hash).use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        zip.write(buf, 0, n); done += n
                        progress((done.toFloat() / totalBytes).coerceAtMost(0.99f))
                    }
                }
                zip.closeEntry()
            }
        }
        progress(1f)
        summary
    }

    private fun manifestJson(s: Summary) = JSONObject()
        .put("app", "Annals").put("format", 1).put("appVersion", s.appVersion).put("createdAt", s.createdAt)
        .put("entries", s.entries).put("tags", s.tags).put("categories", s.categories)
        .put("attachments", s.attachments).put("files", s.files).put("fileBytes", s.fileBytes).put("reminders", s.reminders)

    // ------------------------------------------------------------------ verify

    /**
     * Fully decrypts and validates a backup without changing anything: password, header integrity,
     * every encrypted segment, the record stream and the SHA-256 of every file.
     */
    suspend fun verify(open: () -> InputStream, password: CharArray, progress: (Float) -> Unit = {}): Summary = withContext(Dispatchers.IO) {
        var summary: Summary? = null
        val referenced = HashSet<String>()
        val verified = HashSet<String>()
        var records = 0
        readPayload(open, password) { zip ->
            while (true) {
                val ze = zip.nextEntry ?: break
                when {
                    ze.name == "manifest.json" -> summary = parseManifest(zip)
                    ze.name == "data.ndjson" -> {
                        val r = BufferedReader(InputStreamReader(NonClosing(zip), Charsets.UTF_8))
                        while (true) {
                            val l = r.readLine() ?: break
                            if (l.isBlank()) continue
                            val o = JSONObject(l)
                            if (o.optString("t") == "att") referenced += o.getString("blobHash")
                            records++
                        }
                    }
                    ze.name.startsWith("blobs/") -> {
                        val hash = ze.name.removePrefix("blobs/")
                        val md = MessageDigest.getInstance("SHA-256")
                        val buf = ByteArray(64 * 1024)
                        while (true) { val n = zip.read(buf); if (n < 0) break; md.update(buf, 0, n) }
                        if (md.digest().toHex() != hash) throw IntegrityException("A file inside the backup is corrupted")
                        verified += hash
                        summary?.let { progress(verified.size.toFloat() / it.files.coerceAtLeast(1)) }
                    }
                }
            }
        }
        val s = summary ?: throw IntegrityException("The backup has no manifest")
        val missing = referenced - verified
        if (missing.isNotEmpty()) throw IntegrityException("The backup is incomplete: ${missing.size} file(s) are missing")
        if (records == 0) throw IntegrityException("The backup contains no data")
        s
    }

    private fun parseManifest(zip: InputStream): Summary {
        val o = JSONObject(String(NonClosing(zip).readBytes(), Charsets.UTF_8))
        if (o.optString("app") != "Annals") throw IntegrityException("Not an Annals backup")
        return Summary(
            o.getLong("createdAt"), o.optString("appVersion"), o.optInt("entries"), o.optInt("tags"), o.optInt("categories"),
            o.optInt("attachments"), o.optInt("files"), o.optLong("fileBytes"), o.optInt("reminders"),
        )
    }

    /** Opens, authenticates and decrypts; [block] reads the ZIP. Remaining bytes are drained so truncation is detected. */
    private fun readPayload(open: () -> InputStream, password: CharArray, block: (ZipInputStream) -> Unit) {
        open().buffered(64 * 1024).use { raw ->
            val header = BackupHeader.read(raw)
            val key = BackupKeys.unlock(password, header)
            val dec = StreamCipher.decrypt(raw, key, header.toBytes())
            key.fill(0)
            try {
                val zip = ZipInputStream(dec)
                block(zip)
                val buf = ByteArray(64 * 1024)
                while (dec.read(buf) >= 0) { /* authenticate to the final segment */ }
            } catch (e: ZipException) {
                throw IntegrityException("The backup structure is damaged")
            } catch (e: org.json.JSONException) {
                throw IntegrityException("The backup data is damaged")
            }
        }
    }

    // ------------------------------------------------------------------ restore

    suspend fun restore(open: () -> InputStream, password: CharArray, mode: Mode, progress: (Float) -> Unit = {}): RestoreResult = withContext(Dispatchers.IO) {
        // Pass 1: validate everything before touching existing data.
        val summary = verify(open, password) { progress(it * 0.4f) }

        // Pass 2: store files (content-addressed, so this never overwrites anything) and read records.
        val cats = ArrayList<CategoryEntity>(); val tags = ArrayList<TagEntity>(); val entries = ArrayList<EntryEntity>()
        val refs = ArrayList<EntryTagRef>(); val blobs = ArrayList<BlobEntity>(); val atts = ArrayList<AttachmentEntity>()
        val rems = ArrayList<ReminderEntity>(); val vaultIn = VaultRepository.Incoming(); var prefs: Map<String, String> = emptyMap()
        val blobMime = HashMap<String, String>()
        var files = 0
        readPayload(open, password) { zip ->
            while (true) {
                val ze = zip.nextEntry ?: break
                when {
                    ze.name == "data.ndjson" -> {
                        val r = BufferedReader(InputStreamReader(NonClosing(zip), Charsets.UTF_8))
                        while (true) {
                            val l = r.readLine() ?: break
                            if (l.isBlank()) continue
                            val o = JSONObject(l)
                            when (o.optString("t")) {
                                "cat" -> cats += Codec.category(o)
                                "tag" -> tags += Codec.tag(o)
                                "entry" -> entries += Codec.entry(o)
                                "ref" -> refs += Codec.ref(o)
                                "blob" -> Codec.blob(o).also { blobs += it; blobMime[it.hash] = it.mime }
                                "att" -> atts += Codec.attachment(o)
                                "rem" -> rems += Codec.reminder(o)
                                "vg" -> vaultIn.groups += o
                                "vs" -> vaultIn.sections += o
                                "vf" -> vaultIn.fields += o
                                "prefs" -> prefs = o.getJSONObject("v").let { p -> p.keys().asSequence().associateWith { p.getString(it) } }
                            }
                        }
                    }
                    ze.name.startsWith("blobs/") -> {
                        val hash = ze.name.removePrefix("blobs/")
                        if (repo.store.exists(hash)) {
                            val buf = ByteArray(64 * 1024); while (zip.read(buf) >= 0) { }
                        } else {
                            repo.store.store(NonClosing(zip), hash, blobMime[hash] ?: "application/octet-stream", expectedHash = hash)
                        }
                        files++
                        progress(0.4f + 0.5f * files / summary.files.coerceAtLeast(1))
                    }
                }
            }
        }

        var added = 0; var updated = 0; var skipped = 0
        val db = repo.db
        db.withTransaction {
            if (mode == Mode.REPLACE) {
                val w = db.openHelper.writableDatabase
                listOf("entry_tags", "attachments", "reminders", "entries", "tags", "categories", "blobs", "entry_fts").forEach { w.execSQL("DELETE FROM $it") }
                repo.categories.insertIgnore(cats)
                repo.tags.insertIgnore(tags)
                repo.entries.insertIgnore(entries)
                repo.tags.addRefs(refs)
                repo.attachments.insertBlobsIgnore(blobs)
                repo.attachments.insertIgnore(atts)
                repo.reminders.insertIgnore(rems)
                added = entries.size
            } else {
                // Categories: match by id, then by name.
                val catMap = HashMap<String, String>()
                for (c in cats) {
                    val existing = repo.categories.get(c.id) ?: repo.categories.byName(c.name)
                    if (existing == null) { repo.categories.upsert(c); catMap[c.id] = c.id } else catMap[c.id] = existing.id
                }
                // Tags: match by normalised name so the same tag never appears twice.
                val tagMap = HashMap<String, String>()
                for (t in tags) {
                    val existing = repo.tags.byNorm(t.normName)
                    if (existing == null) {
                        val id = if (repo.tags.get(t.id) == null) t.id else JournalRepository.newId()
                        repo.tags.upsert(t.copy(id = id)); tagMap[t.id] = id
                    } else tagMap[t.id] = existing.id
                }
                repo.attachments.insertBlobsIgnore(blobs)
                val refsByEntry = refs.groupBy { it.entryId }
                val attsByEntry = atts.groupBy { it.entryId }
                for (e in entries) {
                    val local = repo.entries.get(e.id)
                    val mapped = e.copy(categoryId = e.categoryId?.let { catMap[it] ?: it }?.takeIf { repo.categories.get(it) != null })
                    if (local == null || e.modifiedAt > local.modifiedAt) {
                        repo.entries.upsert(mapped)
                        if (local != null) repo.tags.clearRefs(e.id)
                        repo.tags.addRefs(refsByEntry[e.id].orEmpty().mapNotNull { r -> tagMap[r.tagId]?.let { EntryTagRef(e.id, it) } })
                        repo.attachments.insertIgnore(attsByEntry[e.id].orEmpty())
                        if (local == null) added++ else updated++
                    } else skipped++
                }
                repo.reminders.insertIgnore(rems.filter { r -> r.entryId == null || repo.entries.get(r.entryId) != null })
            }
            vault?.restore(vaultIn, replace = mode == Mode.REPLACE)
        }
        progress(0.95f)
        vault?.let { v -> runCatching { v.convertLegacyNotes() } }
        repo.reindexAll()
        blobs.forEach { repo.store.ensureThumbnail(it.hash, it.mime) }
        repo.collectGarbage()
        if (prefs.isNotEmpty()) settings.importPortable(prefs)
        progress(1f)
        RestoreResult(added, updated, skipped, files, summary)
    }

    /** Prevents readers/writers from closing the ZIP stream underneath us. */
    private class NonClosing(private val inner: InputStream) : InputStream() {
        override fun read(): Int = inner.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len)
        override fun close() {}
    }
}

/** JSON codec for backup records. Field names are stable across app versions. */
object Codec {
    fun category(c: CategoryEntity) = JSONObject().put("t", "cat").put("id", c.id).put("name", c.name).put("icon", c.icon).put("color", c.color).put("order", c.sortOrder)
    fun category(o: JSONObject) = CategoryEntity(o.getString("id"), o.getString("name"), o.optString("icon", "other"), o.optLong("color"), o.optInt("order"))

    fun tag(t: TagEntity) = JSONObject().put("t", "tag").put("id", t.id).put("name", t.name).put("norm", t.normName).put("color", t.color).put("created", t.createdAt)
    fun tag(o: JSONObject) = TagEntity(o.getString("id"), o.getString("name"), o.optString("norm", JournalRepository.normalize(o.getString("name"))), o.optLong("color"), o.optLong("created"))

    fun entry(e: EntryEntity) = JSONObject().put("t", "entry").put("id", e.id).put("title", e.title).put("date", e.eventDate)
        .put("time", e.eventTime ?: JSONObject.NULL).put("cat", e.categoryId ?: JSONObject.NULL).put("body", e.body).put("plain", e.bodyPlain)
        .put("notes", e.notes).put("fields", e.fieldsJson).put("loc", e.location).put("lat", e.latitude ?: JSONObject.NULL).put("lng", e.longitude ?: JSONObject.NULL).put("created", e.createdAt).put("modified", e.modifiedAt)
        .put("accessed", e.accessedAt ?: JSONObject.NULL).put("draft", e.isDraft).put("fav", e.isFavorite).put("pin", e.isPinned)
        .put("arch", e.isArchived).put("sens", e.isSensitive).put("deleted", e.deletedAt ?: JSONObject.NULL)

    fun entry(o: JSONObject) = EntryEntity(
        id = o.getString("id"), title = o.optString("title"), eventDate = o.getLong("date"),
        eventTime = if (o.isNull("time")) null else o.getInt("time"), categoryId = if (o.isNull("cat")) null else o.getString("cat"),
        body = o.optString("body"), bodyPlain = o.optString("plain"), notes = o.optString("notes"), fieldsJson = o.optString("fields", "[]"),
        location = o.optString("loc"), latitude = if (o.isNull("lat")) null else o.getDouble("lat"),
        longitude = if (o.isNull("lng")) null else o.getDouble("lng"), createdAt = o.getLong("created"), modifiedAt = o.getLong("modified"),
        accessedAt = if (o.isNull("accessed")) null else o.getLong("accessed"), isDraft = o.optBoolean("draft"),
        isFavorite = o.optBoolean("fav"), isPinned = o.optBoolean("pin"), isArchived = o.optBoolean("arch"),
        isSensitive = o.optBoolean("sens"), deletedAt = if (o.isNull("deleted")) null else o.getLong("deleted"),
    )

    fun ref(r: EntryTagRef) = JSONObject().put("t", "ref").put("e", r.entryId).put("g", r.tagId)
    fun ref(o: JSONObject) = EntryTagRef(o.getString("e"), o.getString("g"))

    fun blob(b: BlobEntity) = JSONObject().put("t", "blob").put("hash", b.hash).put("size", b.size).put("mime", b.mime).put("created", b.createdAt)
    fun blob(o: JSONObject) = BlobEntity(o.getString("hash"), o.getLong("size"), o.optString("mime", "application/octet-stream"), false, o.optLong("created"))

    fun attachment(a: AttachmentEntity) = JSONObject().put("t", "att").put("id", a.id).put("entryId", a.entryId).put("blobHash", a.blobHash)
        .put("name", a.name).put("mime", a.mime).put("size", a.size).put("order", a.sortOrder).put("added", a.addedAt)
    fun attachment(o: JSONObject) = AttachmentEntity(o.getString("id"), o.getString("entryId"), o.getString("blobHash"), o.getString("name"),
        o.optString("mime", "application/octet-stream"), o.optLong("size"), o.optInt("order"), o.optLong("added"))

    fun reminder(r: ReminderEntity) = JSONObject().put("t", "rem").put("id", r.id).put("entryId", r.entryId ?: JSONObject.NULL).put("title", r.title)
        .put("note", r.note).put("at", r.triggerAt).put("rec", r.recurrence).put("status", r.status)
        .put("snoozed", r.snoozedUntil ?: JSONObject.NULL).put("fired", r.lastFiredAt ?: JSONObject.NULL).put("created", r.createdAt)
        .put("completed", r.completedAt ?: JSONObject.NULL)
    fun reminder(o: JSONObject) = ReminderEntity(
        id = o.getString("id"), entryId = if (o.isNull("entryId")) null else o.getString("entryId"), title = o.getString("title"),
        note = o.optString("note"), triggerAt = o.getLong("at"), recurrence = o.optString("rec", "NONE"), status = o.optString("status", "ACTIVE"),
        snoozedUntil = if (o.isNull("snoozed")) null else o.getLong("snoozed"), lastFiredAt = if (o.isNull("fired")) null else o.getLong("fired"),
        createdAt = o.optLong("created"), completedAt = if (o.isNull("completed")) null else o.getLong("completed"),
    )
}
