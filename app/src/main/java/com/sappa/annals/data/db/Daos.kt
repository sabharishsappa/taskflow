package com.sappa.annals.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

private const val SUMMARY = """SELECT e.id, e.title, e.eventDate, e.eventTime, e.categoryId, substr(e.bodyPlain, 1, 400) AS snippet,
        e.location, e.isDraft, e.isFavorite, e.isPinned, e.isArchived, e.isSensitive, e.createdAt, e.modifiedAt, e.accessedAt,
        (SELECT COUNT(*) FROM attachments a WHERE a.entryId = e.id) AS attachmentCount,
        (SELECT group_concat(et.tagId) FROM entry_tags et WHERE et.entryId = e.id) AS tagIds
        FROM entries e"""

@Dao
interface EntryDao {
    @Upsert suspend fun upsert(entry: EntryEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(entries: List<EntryEntity>)
    @Upsert suspend fun upsertAll(entries: List<EntryEntity>)

    @Query("SELECT * FROM entries WHERE id = :id") suspend fun get(id: String): EntryEntity?
    @Query("SELECT * FROM entries WHERE id = :id") fun observe(id: String): Flow<EntryEntity?>
    @Query("SELECT * FROM entries") suspend fun all(): List<EntryEntity>
    @Query("SELECT id FROM entries") suspend fun allIds(): List<String>
    @Query("SELECT * FROM entries WHERE id IN (:ids)") suspend fun byIds(ids: List<String>): List<EntryEntity>

    @Query("$SUMMARY WHERE e.deletedAt IS NULL AND e.isArchived = 0 ORDER BY e.eventDate DESC, COALESCE(e.eventTime, -1) DESC, e.createdAt DESC")
    fun timeline(): Flow<List<EntrySummary>>

    @Query("$SUMMARY WHERE e.deletedAt IS NULL AND e.isArchived = 0 AND e.isDraft = 0 ORDER BY e.createdAt DESC LIMIT :limit")
    fun recentlyAdded(limit: Int): Flow<List<EntrySummary>>

    @Query("$SUMMARY WHERE e.deletedAt IS NULL AND e.accessedAt IS NOT NULL ORDER BY e.accessedAt DESC LIMIT :limit")
    fun recentlyAccessed(limit: Int): Flow<List<EntrySummary>>

    @Query("$SUMMARY WHERE e.deletedAt IS NULL AND e.isPinned = 1 AND e.isArchived = 0 ORDER BY e.eventDate DESC")
    fun pinned(): Flow<List<EntrySummary>>

    @Query("$SUMMARY WHERE e.deletedAt IS NULL AND e.isDraft = 1 ORDER BY e.modifiedAt DESC")
    fun drafts(): Flow<List<EntrySummary>>

    @Query("$SUMMARY WHERE e.deletedAt IS NULL AND e.isArchived = 1 ORDER BY e.eventDate DESC")
    fun archived(): Flow<List<EntrySummary>>

    @Query("$SUMMARY WHERE e.deletedAt IS NOT NULL ORDER BY e.deletedAt DESC")
    fun trash(): Flow<List<EntrySummary>>

    @Query("$SUMMARY WHERE e.deletedAt IS NULL AND e.isFavorite = 1 ORDER BY e.eventDate DESC")
    fun favorites(): Flow<List<EntrySummary>>

    @Query("$SUMMARY WHERE e.deletedAt IS NULL AND e.eventDate = :day ORDER BY COALESCE(e.eventTime, -1), e.createdAt")
    fun onDay(day: Long): Flow<List<EntrySummary>>

    @Query("SELECT eventDate, COUNT(*) AS count FROM entries WHERE deletedAt IS NULL AND eventDate BETWEEN :from AND :to GROUP BY eventDate")
    fun dayCounts(from: Long, to: Long): Flow<List<DayCount>>

    /** Full entries for a tag's consolidated history (descriptions included). */
    @Query("""SELECT e.* FROM entries e JOIN entry_tags et ON et.entryId = e.id
        WHERE et.tagId = :tagId AND e.deletedAt IS NULL ORDER BY e.eventDate DESC, COALESCE(e.eventTime, -1) DESC""")
    fun forTag(tagId: String): Flow<List<EntryEntity>>

    @RawQuery(observedEntities = [EntryEntity::class, EntryTagRef::class, AttachmentEntity::class])
    fun observeSummaries(query: SupportSQLiteQuery): Flow<List<EntrySummary>>

    @RawQuery suspend fun summaries(query: SupportSQLiteQuery): List<EntrySummary>

    @Query("SELECT * FROM entries WHERE deletedAt IS NULL AND isArchived = 0 ORDER BY eventDate DESC")
    suspend fun allActive(): List<EntryEntity>

    @Query("UPDATE entries SET accessedAt = :t WHERE id = :id") suspend fun touch(id: String, t: Long)
    @Query("UPDATE entries SET deletedAt = :t, isPinned = 0 WHERE id IN (:ids)") suspend fun softDelete(ids: List<String>, t: Long)
    @Query("UPDATE entries SET deletedAt = NULL WHERE id IN (:ids)") suspend fun restore(ids: List<String>)
    @Query("DELETE FROM entries WHERE id IN (:ids)") suspend fun hardDelete(ids: List<String>)
    @Query("SELECT id FROM entries WHERE deletedAt IS NOT NULL AND deletedAt < :before") suspend fun expiredTrash(before: Long): List<String>
    @Query("SELECT id FROM entries WHERE deletedAt IS NOT NULL") suspend fun trashIds(): List<String>
    @Query("UPDATE entries SET categoryId = NULL WHERE categoryId = :categoryId") suspend fun clearCategory(categoryId: String)

    @Query("SELECT COUNT(*) FROM entries WHERE deletedAt IS NULL") fun countActive(): Flow<Int>

    @Query("SELECT CAST(strftime('%Y', eventDate * 86400, 'unixepoch') AS INTEGER) AS year, COUNT(*) AS count FROM entries WHERE deletedAt IS NULL GROUP BY year ORDER BY year")
    fun countsByYear(): Flow<List<YearCount>>

    @Query("SELECT categoryId AS `key`, COUNT(*) AS count FROM entries WHERE deletedAt IS NULL GROUP BY categoryId ORDER BY count DESC")
    fun countsByCategory(): Flow<List<CountRow>>

    /** Entries sharing the same title (case-insensitive) and date — likely duplicates. */
    @Query("""$SUMMARY WHERE e.deletedAt IS NULL AND EXISTS (SELECT 1 FROM entries o WHERE o.id != e.id AND o.deletedAt IS NULL
        AND o.eventDate = e.eventDate AND lower(trim(o.title)) = lower(trim(e.title)) AND trim(e.title) != '')
        ORDER BY e.eventDate DESC, lower(e.title)""")
    fun duplicates(): Flow<List<EntrySummary>>

    @Query("""SELECT id FROM entries WHERE deletedAt IS NULL AND id != :excludeId AND eventDate = :day
        AND lower(trim(title)) = lower(trim(:title)) LIMIT 1""")
    suspend fun findDuplicate(title: String, day: Long, excludeId: String): String?
}

@Dao
interface TagDao {
    @Upsert suspend fun upsert(tag: TagEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(tags: List<TagEntity>)
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE") fun observeAll(): Flow<List<TagEntity>>
    @Query("SELECT * FROM tags") suspend fun all(): List<TagEntity>
    @Query("SELECT * FROM tags WHERE id = :id") suspend fun get(id: String): TagEntity?
    @Query("SELECT * FROM tags WHERE id = :id") fun observe(id: String): Flow<TagEntity?>
    @Query("SELECT * FROM tags WHERE normName = :norm") suspend fun byNorm(norm: String): TagEntity?
    @Query("DELETE FROM tags WHERE id = :id") suspend fun delete(id: String)

    @Query("""SELECT t.id, t.name, t.normName, t.color, t.createdAt,
        (SELECT COUNT(*) FROM entry_tags et JOIN entries e ON e.id = et.entryId WHERE et.tagId = t.id AND e.deletedAt IS NULL) AS entryCount,
        (SELECT MAX(e.eventDate) FROM entry_tags et JOIN entries e ON e.id = et.entryId WHERE et.tagId = t.id AND e.deletedAt IS NULL) AS lastUsed
        FROM tags t ORDER BY t.name COLLATE NOCASE""")
    fun withCounts(): Flow<List<TagWithCount>>

    @Query("SELECT * FROM entry_tags") suspend fun allRefs(): List<EntryTagRef>
    @Query("SELECT t.* FROM tags t JOIN entry_tags et ON et.tagId = t.id WHERE et.entryId = :entryId ORDER BY t.name COLLATE NOCASE")
    suspend fun forEntry(entryId: String): List<TagEntity>
    @Query("SELECT t.* FROM tags t JOIN entry_tags et ON et.tagId = t.id WHERE et.entryId = :entryId ORDER BY t.name COLLATE NOCASE")
    fun observeForEntry(entryId: String): Flow<List<TagEntity>>
    @Query("SELECT entryId FROM entry_tags WHERE tagId = :tagId") suspend fun entryIdsForTag(tagId: String): List<String>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addRefs(refs: List<EntryTagRef>)
    @Query("DELETE FROM entry_tags WHERE entryId = :entryId") suspend fun clearRefs(entryId: String)
    @Query("UPDATE OR IGNORE entry_tags SET tagId = :to WHERE tagId = :from") suspend fun moveRefs(from: String, to: String)
    @Query("DELETE FROM entry_tags WHERE tagId = :tagId") suspend fun deleteRefsForTag(tagId: String)
}

@Dao
interface CategoryDao {
    @Upsert suspend fun upsert(c: CategoryEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(c: List<CategoryEntity>)
    @Query("SELECT * FROM categories ORDER BY sortOrder, name") fun observeAll(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories ORDER BY sortOrder, name") suspend fun all(): List<CategoryEntity>
    @Query("SELECT * FROM categories WHERE id = :id") suspend fun get(id: String): CategoryEntity?
    @Query("SELECT * FROM categories WHERE lower(name) = lower(:name)") suspend fun byName(name: String): CategoryEntity?
    @Query("DELETE FROM categories WHERE id = :id") suspend fun delete(id: String)
    @Query("SELECT COUNT(*) FROM categories") suspend fun count(): Int
}

@Dao
interface AttachmentDao {
    @Upsert suspend fun upsert(a: AttachmentEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(a: List<AttachmentEntity>)
    @Update suspend fun update(a: AttachmentEntity)
    @Query("SELECT * FROM attachments WHERE id = :id") suspend fun get(id: String): AttachmentEntity?
    @Query("SELECT * FROM attachments WHERE entryId = :entryId ORDER BY sortOrder, addedAt") fun observeForEntry(entryId: String): Flow<List<AttachmentEntity>>
    @Query("SELECT * FROM attachments WHERE entryId = :entryId ORDER BY sortOrder, addedAt") suspend fun forEntry(entryId: String): List<AttachmentEntity>
    @Query("SELECT * FROM attachments WHERE entryId IN (SELECT entryId FROM entry_tags WHERE tagId = :tagId) ORDER BY sortOrder, addedAt")
    fun observeForTag(tagId: String): Flow<List<AttachmentEntity>>
    @Query("SELECT * FROM attachments") suspend fun all(): List<AttachmentEntity>
    @Query("SELECT a.* FROM attachments a JOIN entries e ON e.id = a.entryId WHERE e.deletedAt IS NULL ORDER BY e.eventDate DESC")
    suspend fun allActive(): List<AttachmentEntity>
    @Query("DELETE FROM attachments WHERE id = :id") suspend fun delete(id: String)
    @Query("SELECT COUNT(*) FROM attachments WHERE blobHash = :hash") suspend fun refCount(hash: String): Int
    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM attachments WHERE entryId = :entryId") suspend fun nextOrder(entryId: String): Int

    @Upsert suspend fun upsertBlob(b: BlobEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertBlobsIgnore(b: List<BlobEntity>)
    @Query("SELECT * FROM blobs WHERE hash = :hash") suspend fun blob(hash: String): BlobEntity?
    @Query("SELECT * FROM blobs") suspend fun allBlobs(): List<BlobEntity>
    @Query("SELECT * FROM blobs WHERE hash NOT IN (SELECT blobHash FROM attachments) AND hash NOT IN (SELECT label FROM vault_fields WHERE kind IN ('IMAGE', 'FILE'))") suspend fun orphanBlobs(): List<BlobEntity>
    @Query("DELETE FROM blobs WHERE hash = :hash") suspend fun deleteBlob(hash: String)
    @Query("SELECT COALESCE(SUM(size), 0) FROM blobs") fun observeStoredBytes(): Flow<Long>
    @Query("SELECT COALESCE(SUM(size), 0) FROM attachments") fun observeLogicalBytes(): Flow<Long>
    @Query("SELECT COUNT(*) FROM attachments") fun observeCount(): Flow<Int>
    @Query("SELECT mime AS `key`, COUNT(*) AS count FROM attachments GROUP BY mime ORDER BY count DESC") fun countsByMime(): Flow<List<CountRow>>
}

@Dao
interface ReminderDao {
    @Upsert suspend fun upsert(r: ReminderEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(r: List<ReminderEntity>)
    @Query("SELECT * FROM reminders WHERE id = :id") suspend fun get(id: String): ReminderEntity?
    @Query("SELECT * FROM reminders") suspend fun all(): List<ReminderEntity>
    @Query("SELECT * FROM reminders WHERE status = 'ACTIVE'") suspend fun active(): List<ReminderEntity>
    @Query("SELECT * FROM reminders WHERE status = 'ACTIVE' ORDER BY COALESCE(snoozedUntil, triggerAt)") fun observeActive(): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders WHERE status != 'ACTIVE' ORDER BY COALESCE(completedAt, triggerAt) DESC LIMIT 200") fun observeDone(): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders WHERE entryId = :entryId ORDER BY triggerAt") fun observeForEntry(entryId: String): Flow<List<ReminderEntity>>
    @Query("DELETE FROM reminders WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface SearchDao {
    @Query("DELETE FROM entry_fts WHERE entryId = :entryId") suspend fun delete(entryId: String)
    @Query("DELETE FROM entry_fts") suspend fun clear()
    @Query("INSERT INTO entry_fts(entryId, title, body, tags, category, attachments, extra) VALUES (:entryId, :title, :body, :tags, :category, :attachments, :extra)")
    suspend fun insert(entryId: String, title: String, body: String, tags: String, category: String, attachments: String, extra: String)
    @Query("SELECT COUNT(*) FROM entry_fts") suspend fun count(): Int
}

@Dao
interface VaultDao {
    @Query(
        """SELECT g.id, g.name, g.icon, g.color, g.note, g.isFavorite, g.modifiedAt, g.accessedAt,
        (SELECT group_concat(name, char(31)) FROM (SELECT s.name FROM vault_sections s WHERE s.groupId = g.id AND s.name <> '' ORDER BY s.sortOrder, s.name)) AS sectionNames,
        (SELECT COUNT(*) FROM vault_fields f WHERE f.groupId = g.id) AS fieldCount
        FROM vault_groups g WHERE g.space = 'vault' ORDER BY g.isFavorite DESC, g.name COLLATE NOCASE""",
    )
    fun observeGroups(): Flow<List<VaultGroupSummary>>

    @Query("SELECT * FROM vault_groups WHERE id = :id") fun observeGroup(id: String): Flow<VaultGroupEntity?>
    @Query("SELECT * FROM vault_groups WHERE id = :id") suspend fun group(id: String): VaultGroupEntity?
    @Query("SELECT * FROM vault_groups") suspend fun allGroups(): List<VaultGroupEntity>
    @Query("SELECT * FROM vault_sections WHERE groupId = :groupId ORDER BY sortOrder, name") fun observeSections(groupId: String): Flow<List<VaultSectionEntity>>
    @Query("SELECT * FROM vault_sections WHERE groupId = :groupId ORDER BY sortOrder, name") suspend fun sections(groupId: String): List<VaultSectionEntity>
    @Query("SELECT * FROM vault_sections WHERE id = :id") suspend fun section(id: String): VaultSectionEntity?
    @Query("SELECT * FROM vault_sections") suspend fun allSections(): List<VaultSectionEntity>
    @Query("SELECT * FROM vault_fields WHERE groupId = :groupId ORDER BY sortOrder, label") fun observeFields(groupId: String): Flow<List<VaultFieldEntity>>
    @Query("SELECT * FROM vault_fields WHERE groupId = :groupId ORDER BY sortOrder, label") suspend fun fields(groupId: String): List<VaultFieldEntity>
    @Query("SELECT * FROM vault_fields WHERE id = :id") suspend fun field(id: String): VaultFieldEntity?
    @Query("SELECT * FROM vault_fields") suspend fun allFields(): List<VaultFieldEntity>
    @Query("SELECT COUNT(*) FROM vault_groups WHERE space = 'vault'") fun observeCount(): Flow<Int>
    @Query("SELECT * FROM vault_groups WHERE space = 'note'") fun observeNoteGroups(): Flow<List<VaultGroupEntity>>
    @Query("SELECT * FROM vault_fields WHERE kind IN ('IMAGE', 'FILE') AND groupId IN (SELECT id FROM vault_groups WHERE space = 'note') ORDER BY sortOrder") fun observeNoteImages(): Flow<List<VaultFieldEntity>>
    @Query("SELECT * FROM vault_fields WHERE kind = 'FILE' AND groupId IN (SELECT id FROM vault_groups WHERE space = 'vault')") suspend fun vaultDocs(): List<VaultFieldEntity>
    @Query("SELECT * FROM vault_groups WHERE space = :space") suspend fun groupsIn(space: String): List<VaultGroupEntity>
    /** Image fields keep their blob hash in the label column so file clean-up can see it. */
    @Query("SELECT label FROM vault_fields WHERE kind IN ('IMAGE', 'FILE')") suspend fun imageHashes(): List<String>
    @Query("SELECT id FROM vault_groups WHERE trashedAt IS NOT NULL AND trashedAt < :before") suspend fun trashedBefore(before: Long): List<String>

    /** Groups whose name, note, sub-group names or field labels match. Values are never searched. */
    @Query(
        """SELECT DISTINCT g.id FROM vault_groups g
        LEFT JOIN vault_sections s ON s.groupId = g.id
        LEFT JOIN vault_fields f ON f.groupId = g.id AND f.kind NOT IN ('IMAGE', 'FILE')
        WHERE g.space = 'vault' AND (g.name LIKE :q ESCAPE '\' OR g.note LIKE :q ESCAPE '\' OR s.name LIKE :q ESCAPE '\' OR f.label LIKE :q ESCAPE '\')""",
    )
    suspend fun searchIds(q: String): List<String>

    @Upsert suspend fun upsertGroup(g: VaultGroupEntity)
    @Upsert suspend fun upsertSection(s: VaultSectionEntity)
    @Upsert suspend fun upsertField(f: VaultFieldEntity)
    @Upsert suspend fun upsertSections(s: List<VaultSectionEntity>)
    @Upsert suspend fun upsertFields(f: List<VaultFieldEntity>)
    @Query("DELETE FROM vault_groups WHERE id = :id") suspend fun deleteGroup(id: String)
    @Query("DELETE FROM vault_sections WHERE id = :id") suspend fun deleteSection(id: String)
    @Query("DELETE FROM vault_fields WHERE id = :id") suspend fun deleteField(id: String)
    @Query("UPDATE vault_groups SET accessedAt = :t WHERE id = :id") suspend fun touch(id: String, t: Long)
    @Query("UPDATE vault_groups SET modifiedAt = :t WHERE id = :id") suspend fun bump(id: String, t: Long)
    @Query("DELETE FROM vault_groups") suspend fun clearAll()
}
