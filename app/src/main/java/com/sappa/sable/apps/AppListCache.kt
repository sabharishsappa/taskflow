package com.sappa.sable.apps

import com.sappa.sable.model.AppKey
import java.io.File
import java.io.IOException

/**
 * The app list from the last run. Reading every app's name from its package takes a moment after a
 * restart, so the home screen starts from this copy and is corrected when the real list arrives.
 */
class AppListCache(private val file: File) {

    fun read(): List<InstalledApp>? = try {
        file.takeIf(File::exists)?.useLines { lines -> lines.mapNotNull(::decode).toList() }?.ifEmpty { null }
    } catch (_: IOException) {
        null
    }

    fun write(apps: List<InstalledApp>) {
        val partial = File(file.path + ".new")
        try {
            partial.writeText(apps.joinToString("\n", transform = ::encode))
            if (!partial.renameTo(file)) partial.delete()
        } catch (_: IOException) {
            // Only the next start is slower.
            partial.delete()
        }
    }

    private fun encode(app: InstalledApp) = listOf(
        app.key,
        if (app.isSystem) 1 else 0,
        if (app.isOtherProfile) 1 else 0,
        app.installedAt,
        app.label.replace('\t', ' ').replace('\n', ' '),
    ).joinToString("\t")

    private fun decode(line: String): InstalledApp? {
        val parts = line.split('\t')
        if (parts.size != 5) return null
        return InstalledApp(
            key = AppKey.parse(parts[0]) ?: return null,
            label = parts[4],
            isSystem = parts[1] == "1",
            isOtherProfile = parts[2] == "1",
            installedAt = parts[3].toLongOrNull() ?: return null,
            revision = 0,
        )
    }
}
