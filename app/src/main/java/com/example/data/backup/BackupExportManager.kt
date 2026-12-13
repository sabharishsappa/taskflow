package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import com.example.data.local.ActivityEntity
import com.example.data.local.CadenceDatabase
import com.example.data.local.CategoryEntity
import com.example.data.local.OccurrenceEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.data.model.ActivityStatus
import com.example.data.model.AnalyticsTimeframe
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplaySize
import com.example.data.model.AppFontStyle
import com.example.data.model.BackupScheduleFrequency
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.FrequencyType
import com.example.data.model.OccurrenceRecordStatus
import com.example.data.model.ThemeMode
import com.example.data.model.TimelineViewMode
import com.example.domain.ScheduleEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RestoreSummary(
    val categoriesCount: Int,
    val activitiesCount: Int,
    val occurrencesCount: Int,
    val preferencesRestored: Boolean = false
)

data class LocalBackupEntry(
    val fileName: String,
    val createdAtMillis: Long,
    val sizeBytes: Long,
    val isScheduled: Boolean,
    val categoriesCount: Int,
    val activitiesCount: Int,
    val occurrencesCount: Int,
    val syncedToExternalFolder: Boolean = false
)

class BackupExportManager(
    private val context: Context,
    private val database: CadenceDatabase,
    private val preferencesRepository: PreferencesRepository
) {
    private val backupsDir: File
        get() = File(context.filesDir, "cadence_backups").apply {
            if (!exists()) mkdirs()
        }

    /**
     * Generates an Excel-compatible UTF-8 BOM CSV containing full historical & scheduled activity records.
     */
    suspend fun exportHistoryToCsv(nowMillis: Long = System.currentTimeMillis()): String {
        val categories = database.categoryDao().getAll()
        val activities = database.activityDao().getAll()
        val occurrences = database.occurrenceDao().getAll()
        val categoryMap = categories.associateBy { it.id }

        val todayDay = DateTimeUtil.todayEpochDay(nowMillis)
        val earliestDay = activities.minOfOrNull { it.startDateEpochDay } ?: todayDay
        val allRecords = ScheduleEngine.buildOccurrencesForRange(
            fromEpochDay = maxOf(earliestDay, todayDay - 1095L),
            toEpochDay = todayDay,
            activities = activities,
            categories = categoryMap,
            occurrences = occurrences,
            nowMillis = nowMillis
        )

        val dateTimeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine(
            "Original Date,Scheduled Time,Effective Date,Effective Time,Activity Name,Category,Status,Was Rescheduled,Completed At,Notes"
        )

        for (rec in allRecords.sortedByDescending { it.effectiveTimestampMillis }) {
            val origDate = DateTimeUtil.civilFromDays(rec.originalDateEpochDay).isoString()
            val schedTime = DateTimeUtil.formatTime(rec.scheduledHour, rec.scheduledMinute, use24Hour = true)
            val effDate = DateTimeUtil.civilFromDays(rec.effectiveDateEpochDay).isoString()
            val effTime = DateTimeUtil.formatTime(rec.effectiveHour, rec.effectiveMinute, use24Hour = true)
            val completedAtStr = rec.completedAtMillis?.let { dateTimeFmt.format(Date(it)) } ?: ""

            sb.appendLine(
                listOf(
                    origDate,
                    schedTime,
                    effDate,
                    effTime,
                    rec.activityName,
                    rec.categoryName,
                    rec.displayStatus.label,
                    if (rec.wasRescheduled) "Yes" else "No",
                    completedAtStr,
                    rec.activityNotes
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    /**
     * Imports activity history records from a previously exported Cadence CSV file without duplicating records.
     */
    suspend fun importHistoryFromCsv(csvContent: String): RestoreSummary {
        val clean = csvContent.removePrefix("\uFEFF")
        val lines = clean.lines().filter { it.isNotBlank() }
        if (lines.size <= 1) return RestoreSummary(0, 0, 0)

        var newCats = 0
        var newActs = 0
        var importedOccs = 0

        database.withTransaction {
            val existingCats = database.categoryDao().getAll().associateBy { it.name.lowercase() }.toMutableMap()
            val existingActs = database.activityDao().getAll().associateBy { it.name.lowercase() }.toMutableMap()

            for (i in 1 until lines.size) {
                val cols = parseCsvLine(lines[i])
                if (cols.size < 7) continue
                val origDate = DateTimeUtil.parseIsoDate(cols[0]) ?: continue
                val schedTime = parseHourMinute(cols[1])
                val effDate = DateTimeUtil.parseIsoDate(cols[2]) ?: origDate
                val effTime = parseHourMinute(cols[3]) ?: schedTime
                val actName = cols[4].trim().ifEmpty { continue }
                val catName = cols[5].trim().ifEmpty { "General" }
                val statusLabel = cols[6].trim().lowercase()
                val wasResched = cols.getOrNull(7)?.trim()?.equals("Yes", ignoreCase = true) == true
                val notes = cols.getOrNull(9)?.trim().orEmpty()

                val cat = existingCats[catName.lowercase()] ?: run {
                    val insertedId = database.categoryDao().insert(
                        CategoryEntity(
                            name = catName,
                            iconKey = "star",
                            colorArgb = ColorPalette.swatches[existingCats.size % ColorPalette.swatches.size],
                            isDefault = false,
                            sortOrder = existingCats.size + 1
                        )
                    )
                    newCats++
                    CategoryEntity(
                        id = insertedId,
                        name = catName,
                        iconKey = "star",
                        colorArgb = ColorPalette.swatches[existingCats.size % ColorPalette.swatches.size]
                    ).also { existingCats[catName.lowercase()] = it }
                }

                val act = existingActs[actName.lowercase()] ?: run {
                    val newAct = ActivityEntity(
                        name = actName,
                        notes = notes,
                        categoryId = cat.id,
                        iconKey = cat.iconKey,
                        colorArgb = cat.colorArgb,
                        frequencyType = FrequencyType.DAILY.name,
                        isFlexibleTime = schedTime == null,
                        scheduledHour = schedTime?.first,
                        scheduledMinute = schedTime?.second,
                        startDateEpochDay = origDate,
                        status = ActivityStatus.ACTIVE.name
                    )
                    val id = database.activityDao().insert(newAct)
                    newActs++
                    newAct.copy(id = id).also { existingActs[actName.lowercase()] = it }
                }

                val recStatus = when {
                    statusLabel.contains("complete") -> OccurrenceRecordStatus.COMPLETED
                    statusLabel.contains("skip") -> OccurrenceRecordStatus.SKIPPED
                    wasResched || statusLabel.contains("resched") -> OccurrenceRecordStatus.RESCHEDULED
                    else -> OccurrenceRecordStatus.PENDING
                }

                val existingOcc = database.occurrenceDao().getOccurrence(act.id, origDate)
                database.occurrenceDao().upsert(
                    OccurrenceEntity(
                        id = existingOcc?.id ?: 0,
                        activityId = act.id,
                        originalDateEpochDay = origDate,
                        effectiveDateEpochDay = effDate,
                        effectiveHour = effTime?.first,
                        effectiveMinute = effTime?.second,
                        status = recStatus.name,
                        wasRescheduled = wasResched || effDate != origDate,
                        completedAtMillis = if (recStatus == OccurrenceRecordStatus.COMPLETED) {
                            existingOcc?.completedAtMillis ?: System.currentTimeMillis()
                        } else null
                    )
                )
                importedOccs++
            }
        }
        return RestoreSummary(newCats, newActs, importedOccs, preferencesRestored = false)
    }

    /**
     * Exports complete database state + ALL settings, choices, appearance & backup preferences
     * as a portable version 2 JSON backup.
     */
    suspend fun exportFullBackupJson(isScheduled: Boolean = false): String {
        val categories = database.categoryDao().getAll()
        val activities = database.activityDao().getAll()
        val occurrences = database.occurrenceDao().getAll()
        val prefs = preferencesRepository.getCurrentPreferences()
        val now = System.currentTimeMillis()

        val root = JSONObject()
        root.put("app", "Cadence")
        root.put("version", 2)
        root.put("exportedAtMillis", now)
        root.put("isScheduled", isScheduled)

        val prefsJson = JSONObject().apply {
            put("themeMode", prefs.themeMode.name)
            put("colorTheme", prefs.colorTheme.name)
            put("displaySize", prefs.displaySize.name)
            put("fontStyle", prefs.fontStyle.name)
            put("upcomingEventsCount", prefs.upcomingEventsCount)
            put("use24HourFormat", prefs.use24HourFormat)
            put("remindersGloballyEnabled", prefs.remindersGloballyEnabled)
            put("alwaysOnTimelineEnabled", prefs.alwaysOnTimelineEnabled)
            put("defaultReminderOffsetMinutes", prefs.defaultReminderOffsetMinutes)
            put("showCompletedInTimeline", prefs.showCompletedInTimeline)
            put("showSkippedInTimeline", prefs.showSkippedInTimeline)
            put("timelineViewMode", prefs.timelineViewMode.name)
            put("defaultAnalyticsTimeframe", prefs.defaultAnalyticsTimeframe.name)
            put("backupScheduleFrequency", prefs.backupScheduleFrequency.name)
            put("backupScheduleHour", prefs.backupScheduleHour)
            put("backupScheduleMinute", prefs.backupScheduleMinute)
            put("backupRetentionCount", prefs.backupRetentionCount)
        }
        root.put("preferences", prefsJson)

        val catsArray = JSONArray()
        for (c in categories) {
            catsArray.put(JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("iconKey", c.iconKey)
                put("colorArgb", c.colorArgb)
                put("isDefault", c.isDefault)
                put("sortOrder", c.sortOrder)
            })
        }
        root.put("categories", catsArray)

        val actsArray = JSONArray()
        for (a in activities) {
            actsArray.put(JSONObject().apply {
                put("id", a.id)
                put("name", a.name)
                put("notes", a.notes)
                put("categoryId", a.categoryId)
                put("iconKey", a.iconKey)
                put("colorArgb", a.colorArgb)
                put("frequencyType", a.frequencyType)
                put("weekdaysMask", a.weekdaysMask)
                put("intervalDays", a.intervalDays)
                put("dayOfMonth", a.dayOfMonth)
                put("isFlexibleTime", a.isFlexibleTime)
                put("scheduledHour", a.scheduledHour ?: JSONObject.NULL)
                put("scheduledMinute", a.scheduledMinute ?: JSONObject.NULL)
                put("startDateEpochDay", a.startDateEpochDay)
                put("endDateEpochDay", a.endDateEpochDay ?: JSONObject.NULL)
                put("discontinuedAtEpochDay", a.discontinuedAtEpochDay ?: JSONObject.NULL)
                put("reminderEnabled", a.reminderEnabled)
                put("reminderOffsetsCsv", a.reminderOffsetsCsv)
                put("status", a.status)
                put("createdAtMillis", a.createdAtMillis)
                put("updatedAtMillis", a.updatedAtMillis)
            })
        }
        root.put("activities", actsArray)

        val occsArray = JSONArray()
        for (o in occurrences) {
            occsArray.put(JSONObject().apply {
                put("id", o.id)
                put("activityId", o.activityId)
                put("originalDateEpochDay", o.originalDateEpochDay)
                put("effectiveDateEpochDay", o.effectiveDateEpochDay)
                put("effectiveHour", o.effectiveHour ?: JSONObject.NULL)
                put("effectiveMinute", o.effectiveMinute ?: JSONObject.NULL)
                put("status", o.status)
                put("wasRescheduled", o.wasRescheduled)
                put("completedAtMillis", o.completedAtMillis ?: JSONObject.NULL)
                put("note", o.note)
                put("updatedAtMillis", o.updatedAtMillis)
            })
        }
        root.put("occurrences", occsArray)

        return root.toString(2)
    }

    /**
     * Atomically restores all categories, activities, occurrence history, and ALL preferences
     * (appearance, theme, font, display size, timeline, reminders, always-on notification,
     * analytics choice, and backup schedule) from a Cadence JSON backup (v1 or v2).
     */
    suspend fun restoreFullBackupJson(jsonString: String): RestoreSummary {
        val root = JSONObject(jsonString)
        val catsArr = root.getJSONArray("categories")
        val actsArr = root.getJSONArray("activities")
        val occsArr = root.getJSONArray("occurrences")

        val categories = mutableListOf<CategoryEntity>()
        for (i in 0 until catsArr.length()) {
            val obj = catsArr.getJSONObject(i)
            categories.add(
                CategoryEntity(
                    id = obj.getLong("id"),
                    name = obj.getString("name"),
                    iconKey = obj.optString("iconKey", "star"),
                    colorArgb = obj.optLong("colorArgb", 0xFF0F766E),
                    isDefault = obj.optBoolean("isDefault", false),
                    sortOrder = obj.optInt("sortOrder", i)
                )
            )
        }

        val activities = mutableListOf<ActivityEntity>()
        for (i in 0 until actsArr.length()) {
            val obj = actsArr.getJSONObject(i)
            activities.add(
                ActivityEntity(
                    id = obj.getLong("id"),
                    name = obj.getString("name"),
                    notes = obj.optString("notes", ""),
                    categoryId = obj.getLong("categoryId"),
                    iconKey = obj.optString("iconKey", "spark"),
                    colorArgb = obj.optLong("colorArgb", 0xFF0F766E),
                    frequencyType = obj.optString("frequencyType", FrequencyType.DAILY.name),
                    weekdaysMask = obj.optInt("weekdaysMask", 0b1111111),
                    intervalDays = obj.optInt("intervalDays", 1),
                    dayOfMonth = obj.optInt("dayOfMonth", 1),
                    isFlexibleTime = obj.optBoolean("isFlexibleTime", false),
                    scheduledHour = if (obj.isNull("scheduledHour")) null else obj.getInt("scheduledHour"),
                    scheduledMinute = if (obj.isNull("scheduledMinute")) null else obj.getInt("scheduledMinute"),
                    startDateEpochDay = obj.getLong("startDateEpochDay"),
                    endDateEpochDay = if (obj.isNull("endDateEpochDay")) null else obj.getLong("endDateEpochDay"),
                    discontinuedAtEpochDay = if (obj.isNull("discontinuedAtEpochDay")) null else obj.getLong("discontinuedAtEpochDay"),
                    reminderEnabled = obj.optBoolean("reminderEnabled", true),
                    reminderOffsetsCsv = obj.optString("reminderOffsetsCsv", "0"),
                    status = obj.optString("status", ActivityStatus.ACTIVE.name),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            )
        }

        val occurrences = mutableListOf<OccurrenceEntity>()
        for (i in 0 until occsArr.length()) {
            val obj = occsArr.getJSONObject(i)
            occurrences.add(
                OccurrenceEntity(
                    id = obj.optLong("id", 0),
                    activityId = obj.getLong("activityId"),
                    originalDateEpochDay = obj.getLong("originalDateEpochDay"),
                    effectiveDateEpochDay = obj.getLong("effectiveDateEpochDay"),
                    effectiveHour = if (obj.isNull("effectiveHour")) null else obj.getInt("effectiveHour"),
                    effectiveMinute = if (obj.isNull("effectiveMinute")) null else obj.getInt("effectiveMinute"),
                    status = obj.optString("status", OccurrenceRecordStatus.PENDING.name),
                    wasRescheduled = obj.optBoolean("wasRescheduled", false),
                    completedAtMillis = if (obj.isNull("completedAtMillis")) null else obj.getLong("completedAtMillis"),
                    note = obj.optString("note", ""),
                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            )
        }

        database.withTransaction {
            database.occurrenceDao().deleteAll()
            database.activityDao().deleteAll()
            database.categoryDao().deleteAll()
            database.categoryDao().insertAll(categories)
            database.activityDao().insertAll(activities)
            database.occurrenceDao().upsertAll(occurrences)
        }

        var prefsRestored = false
        val currentPrefs = preferencesRepository.getCurrentPreferences()
        root.optJSONObject("preferences")?.let { p ->
            prefsRestored = true
            preferencesRepository.restorePreferences(
                UserPreferences(
                    themeMode = ThemeMode.fromName(p.optString("themeMode", ThemeMode.SYSTEM.name)),
                    colorTheme = AppColorTheme.fromName(p.optString("colorTheme", AppColorTheme.FOREST_GREEN.name)),
                    displaySize = AppDisplaySize.fromName(p.optString("displaySize", AppDisplaySize.DEFAULT.name)),
                    fontStyle = AppFontStyle.fromName(p.optString("fontStyle", AppFontStyle.CADENCE.name)),
                    upcomingEventsCount = p.optInt("upcomingEventsCount", 5),
                    use24HourFormat = p.optBoolean("use24HourFormat", false),
                    remindersGloballyEnabled = p.optBoolean("remindersGloballyEnabled", true),
                    alwaysOnTimelineEnabled = p.optBoolean("alwaysOnTimelineEnabled", true),
                    defaultReminderOffsetMinutes = p.optInt("defaultReminderOffsetMinutes", 0),
                    showCompletedInTimeline = p.optBoolean("showCompletedInTimeline", true),
                    showSkippedInTimeline = p.optBoolean("showSkippedInTimeline", true),
                    timelineViewMode = TimelineViewMode.fromName(
                        p.optString("timelineViewMode", TimelineViewMode.DAY.name)
                    ),
                    defaultAnalyticsTimeframe = AnalyticsTimeframe.fromName(
                        p.optString("defaultAnalyticsTimeframe", AnalyticsTimeframe.MONTH.name)
                    ),
                    backupScheduleFrequency = BackupScheduleFrequency.fromName(
                        p.optString("backupScheduleFrequency", currentPrefs.backupScheduleFrequency.name)
                    ),
                    backupScheduleHour = p.optInt("backupScheduleHour", currentPrefs.backupScheduleHour),
                    backupScheduleMinute = p.optInt("backupScheduleMinute", currentPrefs.backupScheduleMinute),
                    backupRetentionCount = p.optInt("backupRetentionCount", currentPrefs.backupRetentionCount)
                )
            )
        }

        return RestoreSummary(
            categoriesCount = categories.size,
            activitiesCount = activities.size,
            occurrencesCount = occurrences.size,
            preferencesRestored = prefsRestored
        )
    }

    /**
     * Creates a complete local backup snapshot in the app's private Backup Vault and, if the user
     * selected an external folder via Android's zero-permission Storage Access Framework (SAF),
     * writes a copy there automatically too. Also prunes old snapshots beyond retention limit.
     */
    suspend fun createManagedBackup(isScheduled: Boolean): LocalBackupEntry = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.getCurrentPreferences()
        val json = exportFullBackupJson(isScheduled = isScheduled)
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(now))
        val prefix = if (isScheduled) "cadence_auto" else "cadence_manual"
        val fileName = "${prefix}_${stamp}.json"

        val outFile = File(backupsDir, fileName)
        outFile.writeText(json, Charsets.UTF_8)

        val syncedExternal = prefs.backupFolderUri?.let { treeUriStr ->
            writeToSafFolder(treeUriStr, fileName, json)
        } ?: false

        pruneOldBackups(prefs.backupRetentionCount)
        preferencesRepository.setLastBackupAtMillis(now)

        parseEntryFromJson(outFile, json, syncedExternal)
    }

    /**
     * Lists all locally saved manual and scheduled backups, newest first.
     */
    suspend fun listManagedBackups(): List<LocalBackupEntry> = withContext(Dispatchers.IO) {
        val files = backupsDir.listFiles { file ->
            file.isFile && file.name.endsWith(".json", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() } ?: return@withContext emptyList()

        files.mapNotNull { file ->
            runCatching {
                val text = file.readText(Charsets.UTF_8)
                parseEntryFromJson(file, text, syncedToExternalFolder = false)
            }.getOrNull()
        }
    }

    suspend fun readManagedBackup(fileName: String): String = withContext(Dispatchers.IO) {
        val file = File(backupsDir, File(fileName).name)
        require(file.exists() && file.isFile) { "Backup snapshot not found" }
        file.readText(Charsets.UTF_8)
    }

    suspend fun deleteManagedBackup(fileName: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(backupsDir, File(fileName).name)
        if (file.exists() && file.isFile) file.delete() else false
    }

    private fun pruneOldBackups(retentionCount: Int) {
        val limit = retentionCount.coerceIn(1, 30)
        val files = backupsDir.listFiles { f ->
            f.isFile && f.name.endsWith(".json", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() } ?: return
        if (files.size > limit) {
            files.drop(limit).forEach { runCatching { it.delete() } }
        }
    }

    private fun writeToSafFolder(treeUriStr: String, fileName: String, json: String): Boolean {
        return runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                "application/json",
                fileName
            ) ?: return false
            context.contentResolver.openOutputStream(createdUri)?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    private fun parseEntryFromJson(
        file: File,
        json: String,
        syncedToExternalFolder: Boolean
    ): LocalBackupEntry {
        val root = JSONObject(json)
        val createdAt = root.optLong("exportedAtMillis", file.lastModified())
        val isScheduled = root.optBoolean("isScheduled", file.name.startsWith("cadence_auto"))
        val cats = root.optJSONArray("categories")?.length() ?: 0
        val acts = root.optJSONArray("activities")?.length() ?: 0
        val occs = root.optJSONArray("occurrences")?.length() ?: 0
        return LocalBackupEntry(
            fileName = file.name,
            createdAtMillis = createdAt,
            sizeBytes = file.length(),
            isScheduled = isScheduled,
            categoriesCount = cats,
            activitiesCount = acts,
            occurrencesCount = occs,
            syncedToExternalFolder = syncedToExternalFolder
        )
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                inQuotes && ch == '"' -> {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                }
                !inQuotes && ch == '"' -> inQuotes = true
                !inQuotes && ch == ',' -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun parseHourMinute(str: String): Pair<Int, Int>? {
        val s = str.trim()
        if (s.equals("Anytime", ignoreCase = true) || s.isEmpty()) return null
        val parts = s.split(":")
        if (parts.size < 2) return null
        val h = parts[0].trim().toIntOrNull() ?: return null
        val m = parts[1].trim().take(2).toIntOrNull() ?: return null
        return h.coerceIn(0, 23) to m.coerceIn(0, 59)
    }
}
