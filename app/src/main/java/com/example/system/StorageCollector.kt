package com.example.system

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import com.example.model.AppStorageItem
import com.example.model.DataProvenance
import com.example.model.InspectedFileItem
import com.example.model.StorageCategoryItem
import com.example.model.StorageSnapshot
import java.util.Locale

class StorageCollector(private val context: Context) {

    fun collect(
        includeAppBreakdown: Boolean = false,
        inspectedFolderUriString: String? = null
    ): StorageSnapshot {
        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalBytes = statFs.totalBytes.coerceAtLeast(1L)
        val availableBytes = statFs.availableBytes.coerceIn(0L, totalBytes)
        val usedBytes = (totalBytes - availableBytes).coerceAtLeast(0L)
        val utilPercent = (usedBytes.toFloat() / totalBytes.toFloat() * 100f).coerceIn(0f, 100f)

        val hasUsagePerm = PermissionHelper.hasUsageStatsPermission(context)
        val largestApps = if (includeAppBreakdown && hasUsagePerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            collectInstalledAppStorage()
        } else {
            emptyList()
        }

        val totalAppBytes = largestApps.sumOf { it.totalBytes }
        val safScan = inspectedFolderUriString?.let { scanSafTree(Uri.parse(it)) }

        val categories = buildList {
            if (totalAppBytes > 0L) {
                add(
                    StorageCategoryItem(
                        name = "Installed Applications",
                        bytes = totalAppBytes,
                        colorIndex = 0,
                        provenance = DataProvenance.OS_STATS,
                        detail = "${largestApps.size} launchable apps measured via StorageStatsManager"
                    )
                )
            }
            if (safScan != null) {
                val order = listOf(
                    "Images & Photos" to 1,
                    "Videos" to 2,
                    "Audio Files" to 3,
                    "Documents" to 4,
                    "Downloads & Archives" to 5,
                    "Other Folder Files" to 6
                )
                order.forEach { (catName, colorIdx) ->
                    val bytes = safScan.categoryBytes[catName] ?: 0L
                    if (bytes > 0L) {
                        add(
                            StorageCategoryItem(
                                name = catName,
                                bytes = bytes,
                                colorIndex = colorIdx,
                                provenance = DataProvenance.MEASURED,
                                detail = "Measured in user-selected folder"
                            )
                        )
                    }
                }
            }
            val accountedBytes = totalAppBytes + (safScan?.totalScannedBytes ?: 0L)
            val remainingUsed = (usedBytes - accountedBytes).coerceAtLeast(0L)
            if (remainingUsed > 0L) {
                add(
                    StorageCategoryItem(
                        name = "Android OS, Media & Scoped Files",
                        bytes = remainingUsed,
                        colorIndex = 7,
                        provenance = DataProvenance.MEASURED,
                        detail = "System partition data & uninspected scoped storage"
                    )
                )
            }
        }

        val scopedNote = buildString {
            append("Total, Used, and Available internal storage are directly measured via StatFs. ")
            if (!hasUsagePerm) {
                append("Grant Usage Access to inspect exact per-app storage via Android StorageStatsManager. ")
            }
            append("To comply with Android Scoped Storage & Google Play policies, DevicePulse never requests broad file permissions; select any folder via Android's Storage Access Framework to inspect file categories and largest files.")
        }

        return StorageSnapshot(
            totalBytes = totalBytes,
            availableBytes = availableBytes,
            usedBytes = usedBytes,
            utilizationPercent = utilPercent,
            categories = categories,
            largestApps = largestApps.take(25),
            inspectedFolderLabel = safScan?.folderLabel,
            inspectedFiles = safScan?.largestFiles.orEmpty(),
            inspectedCategoryBytes = safScan?.categoryBytes.orEmpty(),
            hasUsagePermission = hasUsagePerm,
            scopedStorageNote = scopedNote
        )
    }

    private fun collectInstalledAppStorage(): List<AppStorageItem> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
        val ssm = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            ?: return emptyList()
        val pm = context.packageManager

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchable = pm.queryIntentActivities(launcherIntent, 0)
        val seenPackages = hashSetOf<String>()
        val results = mutableListOf<AppStorageItem>()
        val userHandle = android.os.Process.myUserHandle()

        for (resolveInfo in launchable) {
            val pkg = resolveInfo.activityInfo?.packageName ?: continue
            if (!seenPackages.add(pkg)) continue
            try {
                val stats = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, userHandle)
                val appLabel = resolveInfo.loadLabel(pm).toString()
                results.add(
                    AppStorageItem(
                        appName = appLabel,
                        packageName = pkg,
                        appBytes = stats.appBytes,
                        dataBytes = stats.dataBytes,
                        cacheBytes = stats.cacheBytes
                    )
                )
            } catch (_: Exception) {
                // Skip packages that deny stats lookup
            }
        }
        return results.sortedByDescending { it.totalBytes }
    }

    private data class SafScanResult(
        val folderLabel: String,
        val categoryBytes: Map<String, Long>,
        val largestFiles: List<InspectedFileItem>,
        val totalScannedBytes: Long
    )

    private fun scanSafTree(treeUri: Uri): SafScanResult? {
        return try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val folderLabel = rootDocId.substringAfterLast(':').ifBlank { "Selected Folder" }
            val categoryMap = linkedMapOf(
                "Images & Photos" to 0L,
                "Videos" to 0L,
                "Audio Files" to 0L,
                "Documents" to 0L,
                "Downloads & Archives" to 0L,
                "Other Folder Files" to 0L
            )
            val files = mutableListOf<InspectedFileItem>()
            var scannedCount = 0
            val maxFiles = 1500 // Keep scanning fast and battery-light

            fun walk(parentDocId: String, depth: Int) {
                if (depth > 4 || scannedCount >= maxFiles) return
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
                )
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                    while (cursor.moveToNext() && scannedCount < maxFiles) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Unnamed" else "Unnamed"
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            walk(docId, depth + 1)
                        } else if (size > 0L) {
                            scannedCount++
                            val category = classifyFile(name, mime)
                            categoryMap[category] = (categoryMap[category] ?: 0L) + size
                            files.add(InspectedFileItem(name, size, mime, category))
                        }
                    }
                }
            }

            walk(rootDocId, 0)
            val totalScanned = categoryMap.values.sum()
            SafScanResult(
                folderLabel = folderLabel,
                categoryBytes = categoryMap,
                largestFiles = files.sortedByDescending { it.sizeBytes }.take(15),
                totalScannedBytes = totalScanned
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun classifyFile(name: String, mimeType: String): String {
        val lowerMime = mimeType.lowercase(Locale.US)
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            lowerMime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "heic", "gif", "dng") -> "Images & Photos"
            lowerMime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "avi") -> "Videos"
            lowerMime.startsWith("audio/") || ext in setOf("mp3", "wav", "flac", "aac", "ogg", "m4a") -> "Audio Files"
            lowerMime.startsWith("text/") || lowerMime.contains("pdf") || lowerMime.contains("document") ||
                lowerMime.contains("sheet") || lowerMime.contains("presentation") ||
                ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv") -> "Documents"
            lowerMime.contains("zip") || lowerMime.contains("archive") || lowerMime.contains("android.package") ||
                ext in setOf("zip", "rar", "7z", "tar", "gz", "apk") -> "Downloads & Archives"
            else -> "Other Folder Files"
        }
    }
}
