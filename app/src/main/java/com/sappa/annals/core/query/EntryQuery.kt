package com.sappa.annals.core.query

/** Every filter the search and timeline screens can apply. Pure data so it is unit tested. */
data class EntryFilter(
    val text: String = "",
    val fromEpochDay: Long? = null,
    val toEpochDay: Long? = null,
    val year: Int? = null,
    val month: Int? = null, // 1..12, only with year
    val categoryIds: Set<String> = emptySet(),
    val tagIds: Set<String> = emptySet(),
    val matchAllTags: Boolean = true,
    val withAttachments: Boolean = false,
    val modifiedSinceMillis: Long? = null,
    val favoritesOnly: Boolean = false,
    val includeArchived: Boolean = false,
    val includeDrafts: Boolean = true,
    val newestFirst: Boolean = true,
) {
    val isEmpty: Boolean
        get() = text.isBlank() && fromEpochDay == null && toEpochDay == null && year == null &&
            categoryIds.isEmpty() && tagIds.isEmpty() && !withAttachments && modifiedSinceMillis == null && !favoritesOnly

    val activeFilterCount: Int
        get() = listOf(
            fromEpochDay != null || toEpochDay != null,
            year != null,
            categoryIds.isNotEmpty(),
            tagIds.isNotEmpty(),
            withAttachments,
            modifiedSinceMillis != null,
            favoritesOnly,
            includeArchived,
        ).count { it }
}

data class SqlQuery(val sql: String, val args: List<Any>)

object EntryQuery {
    /** Columns of the EntrySummary projection. Keep in sync with data.db.EntrySummary. */
    const val SUMMARY_COLUMNS = """e.id, e.title, e.eventDate, e.eventTime, e.categoryId, substr(e.bodyPlain, 1, 400) AS snippet,
        e.location, e.isDraft, e.isFavorite, e.isPinned, e.isArchived, e.isSensitive, e.createdAt, e.modifiedAt, e.accessedAt,
        (SELECT COUNT(*) FROM attachments a WHERE a.entryId = e.id) AS attachmentCount,
        (SELECT group_concat(et.tagId) FROM entry_tags et WHERE et.entryId = e.id) AS tagIds"""

    /** Splits free text into search terms (used for highlighting too). */
    fun terms(text: String): List<String> =
        text.split(Regex("[^\\p{L}\\p{N}]+")).map { it.trim() }.filter { it.isNotEmpty() }.take(12)

    /** FTS4 MATCH expression: every term must match, as a prefix. Returns null if nothing to match. */
    fun ftsMatch(text: String): String? {
        val t = terms(text)
        if (t.isEmpty()) return null
        return t.joinToString(" ") { "${it.lowercase()}*" }
    }

    fun build(f: EntryFilter, limit: Int = 2000): SqlQuery {
        val where = ArrayList<String>()
        val args = ArrayList<Any>()
        where += "e.deletedAt IS NULL"
        if (!f.includeArchived) where += "e.isArchived = 0"
        if (!f.includeDrafts) where += "e.isDraft = 0"
        ftsMatch(f.text)?.let {
            where += "e.id IN (SELECT entryId FROM entry_fts WHERE entry_fts MATCH ?)"
            args += it
        }
        f.fromEpochDay?.let { where += "e.eventDate >= ?"; args += it }
        f.toEpochDay?.let { where += "e.eventDate <= ?"; args += it }
        if (f.year != null) {
            val m = f.month
            val (start, end) = if (m != null) {
                val s = java.time.LocalDate.of(f.year, m, 1)
                s.toEpochDay() to s.plusMonths(1).minusDays(1).toEpochDay()
            } else {
                java.time.LocalDate.of(f.year, 1, 1).toEpochDay() to java.time.LocalDate.of(f.year, 12, 31).toEpochDay()
            }
            where += "e.eventDate BETWEEN ? AND ?"; args += start; args += end
        }
        if (f.categoryIds.isNotEmpty()) {
            where += "e.categoryId IN (${f.categoryIds.joinToString(",") { "?" }})"
            args.addAll(f.categoryIds.sorted())
        }
        if (f.tagIds.isNotEmpty()) {
            val ids = f.tagIds.sorted()
            val placeholders = ids.joinToString(",") { "?" }
            if (f.matchAllTags) {
                where += "(SELECT COUNT(DISTINCT et.tagId) FROM entry_tags et WHERE et.entryId = e.id AND et.tagId IN ($placeholders)) = ?"
                args.addAll(ids); args += ids.size
            } else {
                where += "EXISTS (SELECT 1 FROM entry_tags et WHERE et.entryId = e.id AND et.tagId IN ($placeholders))"
                args.addAll(ids)
            }
        }
        if (f.withAttachments) where += "EXISTS (SELECT 1 FROM attachments a WHERE a.entryId = e.id)"
        f.modifiedSinceMillis?.let { where += "e.modifiedAt >= ?"; args += it }
        if (f.favoritesOnly) where += "e.isFavorite = 1"
        val dir = if (f.newestFirst) "DESC" else "ASC"
        val order = if (f.modifiedSinceMillis != null) "e.modifiedAt DESC" else
            "e.eventDate $dir, COALESCE(e.eventTime, -1) $dir, e.createdAt $dir"
        val sql = "SELECT $SUMMARY_COLUMNS FROM entries e WHERE ${where.joinToString(" AND ")} ORDER BY $order LIMIT $limit"
        return SqlQuery(sql, args)
    }

    /**
     * "On this day": finished entries whose month and day match [today] in earlier years.
     * Feb 29 memories also show on Feb 28 in non-leap years.
     */
    fun onThisDay(today: java.time.LocalDate): SqlQuery {
        val md = "%02d-%02d".format(today.monthValue, today.dayOfMonth)
        val extra = if (today.monthValue == 2 && today.dayOfMonth == 28 && !today.isLeapYear) " OR strftime('%m-%d', e.eventDate * 86400, 'unixepoch') = '02-29'" else ""
        val sql = "SELECT $SUMMARY_COLUMNS FROM entries e WHERE e.deletedAt IS NULL AND e.isArchived = 0 AND e.isDraft = 0 " +
            "AND (strftime('%m-%d', e.eventDate * 86400, 'unixepoch') = ?$extra) AND e.eventDate < ? ORDER BY e.eventDate DESC LIMIT 50"
        return SqlQuery(sql, listOf(md, java.time.LocalDate.of(today.year, 1, 1).toEpochDay()))
    }
}
