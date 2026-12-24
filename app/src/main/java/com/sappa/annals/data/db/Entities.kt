package com.sappa.annals.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "entries",
    indices = [
        Index("eventDate"), Index("categoryId"), Index("modifiedAt"), Index("createdAt"),
        Index("deletedAt"), Index("accessedAt"), Index(value = ["isArchived", "deletedAt", "eventDate"]),
    ],
)
data class EntryEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** LocalDate.toEpochDay() */
    val eventDate: Long,
    /** Minutes after midnight, or null when no time was recorded. */
    val eventTime: Int? = null,
    val categoryId: String? = null,
    /** Description as Markdown subset (see core.text.RichText). */
    val body: String = "",
    /** Description with formatting removed, for search and snippets. */
    val bodyPlain: String = "",
    val notes: String = "",
    /** JSON array of {"k": label, "v": value} custom fields. */
    val fieldsJson: String = "[]",
    val location: String = "",
    /** Optional map pin (WGS84). Captured offline from GPS or typed/pasted coordinates. */
    val latitude: Double? = null,
    val longitude: Double? = null,
    val createdAt: Long,
    val modifiedAt: Long,
    val accessedAt: Long? = null,
    val isDraft: Boolean = false,
    val isFavorite: Boolean = false,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isSensitive: Boolean = false,
    /** Set when moved to Recently deleted. */
    val deletedAt: Long? = null,
)

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String,
    val color: Long,
    val sortOrder: Int = 0,
)

@Entity(tableName = "tags", indices = [Index(value = ["normName"], unique = true)])
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Lower-cased, trimmed, single-spaced name; guarantees no duplicate tags. */
    val normName: String,
    val color: Long,
    val createdAt: Long,
)

@Entity(
    tableName = "entry_tags",
    primaryKeys = ["entryId", "tagId"],
    indices = [Index("tagId")],
    foreignKeys = [
        ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class EntryTagRef(val entryId: String, val tagId: String)

/** Content-addressed, encrypted file. Many attachments can point to one blob (no duplicate storage). */
@Entity(tableName = "blobs")
data class BlobEntity(
    @PrimaryKey val hash: String,
    val size: Long,
    val mime: String,
    val hasThumb: Boolean,
    val createdAt: Long,
)

@Entity(
    tableName = "attachments",
    indices = [Index("entryId"), Index("blobHash"), Index("name")],
    foreignKeys = [
        ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val blobHash: String,
    val name: String,
    val mime: String,
    val size: Long,
    val sortOrder: Int,
    val addedAt: Long,
)

@Entity(
    tableName = "reminders",
    indices = [Index("entryId"), Index("status"), Index("triggerAt")],
    foreignKeys = [
        ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.SET_NULL),
    ],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val entryId: String? = null,
    val title: String,
    val note: String = "",
    /** Next due time in epoch millis. Advanced automatically for recurring reminders. */
    val triggerAt: Long,
    val recurrence: String = "NONE",
    /** ACTIVE, DONE or DISMISSED */
    val status: String = "ACTIVE",
    val snoozedUntil: Long? = null,
    val lastFiredAt: Long? = null,
    val createdAt: Long,
    val completedAt: Long? = null,
)

/** Full-text index. One row per entry, rebuilt whenever the entry, its tags or attachments change. */
@Fts4(notIndexed = ["entryId"])
@Entity(tableName = "entry_fts")
data class EntryFts(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Int = 0,
    val entryId: String,
    val title: String,
    val body: String,
    val tags: String,
    val category: String,
    val attachments: String,
    val extra: String,
)

/** Lightweight row for lists and timelines; never loads full descriptions. */
data class EntrySummary(
    val id: String,
    val title: String,
    val eventDate: Long,
    val eventTime: Int?,
    val categoryId: String?,
    val snippet: String?,
    val location: String,
    val isDraft: Boolean,
    val isFavorite: Boolean,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val isSensitive: Boolean,
    val createdAt: Long,
    val modifiedAt: Long,
    val accessedAt: Long?,
    val attachmentCount: Int,
    val tagIds: String?,
) {
    val tagIdList: List<String> get() = tagIds?.split(',')?.filter { it.isNotEmpty() } ?: emptyList()
}

data class TagWithCount(
    val id: String,
    val name: String,
    val normName: String,
    val color: Long,
    val createdAt: Long,
    val entryCount: Int,
    val lastUsed: Long?,
) {
    fun toTag() = TagEntity(id, name, normName, color, createdAt)
}

data class CountRow(val key: String?, val count: Int)
data class YearCount(val year: Int, val count: Int)
data class DayCount(val eventDate: Long, val count: Int)

// ---------------------------------------------------------------------------------- Vault

/**
 * A note (table name kept from the Vault it replaced). Title and labels are plain; the body and every
 * detail value are encrypted with the separate vault key. Locked notes need the PIN or biometrics to open.
 */
@Entity(tableName = "vault_groups", indices = [Index("name")])
data class VaultGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Icon key, see ui.vault.VaultIcons. */
    val icon: String = "bank",
    val color: Long = 0xFF2E3A59,
    val note: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long,
    val modifiedAt: Long,
    val accessedAt: Long? = null,
    /** Encrypted note text. Older Vault groups may still have plain text in [note] instead. */
    @ColumnInfo(defaultValue = "") val bodyEnc: String = "",
    /** Background colour key, see ui NotePapers. */
    @ColumnInfo(defaultValue = "default") val paper: String = "default",
    @ColumnInfo(defaultValue = "0") val isArchived: Boolean = false,
    val trashedAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val isLocked: Boolean = false,
    /** Label names separated by U+001F. */
    @ColumnInfo(defaultValue = "") val labels: String = "",
    val reminderId: String? = null,
    /** "vault" for a Vault group, "note" for a note. Both share these tables. */
    @ColumnInfo(defaultValue = "vault") val space: String = "vault",
) {
    val labelList: List<String> get() = labels.split('\u001F').filter { it.isNotBlank() }
}

/** Second level, e.g. "Debit card" or "Savings account". */
@Entity(
    tableName = "vault_sections",
    indices = [Index("groupId")],
    foreignKeys = [ForeignKey(entity = VaultGroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE)],
)
data class VaultSectionEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val name: String,
    val icon: String = "other",
    val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "0") val isExpanded: Boolean = false,
)

/**
 * Third level: one labelled value. [valueEnc] is AES-256-GCM encrypted with a separate
 * Keystore-wrapped vault key (on top of the SQLCipher database encryption).
 */
@Entity(
    tableName = "vault_fields",
    indices = [Index("sectionId"), Index("groupId")],
    foreignKeys = [ForeignKey(entity = VaultSectionEntity::class, parentColumns = ["id"], childColumns = ["sectionId"], onDelete = ForeignKey.CASCADE)],
)
data class VaultFieldEntity(
    @PrimaryKey val id: String,
    val sectionId: String,
    val groupId: String,
    val label: String,
    val valueEnc: String,
    /** TEXT, SECRET, NUMBER, CARD, URL, EMAIL, PHONE, DATE, NOTE */
    val kind: String = "TEXT",
    val sortOrder: Int = 0,
    val modifiedAt: Long,
)

data class VaultGroupSummary(
    val id: String,
    val name: String,
    val icon: String,
    val color: Long,
    val note: String,
    val isFavorite: Boolean,
    val modifiedAt: Long,
    val accessedAt: Long?,
    val sectionNames: String?,
    val fieldCount: Int,
) {
    val sections: List<String> get() = sectionNames?.split('\u001F')?.filter { it.isNotEmpty() } ?: emptyList()
}
