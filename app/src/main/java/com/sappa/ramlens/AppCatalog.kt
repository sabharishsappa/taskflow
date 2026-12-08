package com.sappa.ramlens

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

class AppIdentity(val key: String, val label: String, val isSystem: Boolean, val known: Boolean)

/** Resolves package names to names, icons and system/user type with PackageManager. Cached in memory only. */
object AppCatalog {
    private val cache = HashMap<String, AppIdentity>()
    private val icons = HashMap<String, Drawable?>()

    /** Curated palette. A package always maps to the same colour, so segments stay stable across refreshes. */
    val PALETTE = intArrayOf(
        0xFF5B7CFA.toInt(), // blue
        0xFFF5A524.toInt(), // amber
        0xFFEC4899.toInt(), // pink
        0xFF22C55E.toInt(), // green
        0xFF9B6CF6.toInt(), // violet
        0xFFF97316.toInt(), // orange
        0xFF06B6D4.toInt(), // cyan
        0xFFEF4444.toInt(), // red
        0xFF84CC16.toInt(), // lime
        0xFFD946EF.toInt(), // magenta
    )
    const val COLOR_SYSTEM = 0xFF64748B.toInt()
    const val COLOR_OTHER_APPS = 0xFFA0A9B8.toInt()
    const val COLOR_KERNEL = 0xFFF472B6.toInt()
    const val COLOR_ANON = 0xFF38BDF8.toInt()
    const val COLOR_MISC = 0xFFFBBF24.toInt()
    const val AVAIL_LIGHT = 0xFFE4E7EC.toInt()
    const val AVAIL_DARK = 0xFF3A404A.toInt()

    fun colorFor(key: String): Int {
        var h = 0
        for (c in key) h = h * 31 + c.code
        return PALETTE[Math.floorMod(h xor (h ushr 16), PALETTE.size)]
    }

    /**
     * Each app keeps its own colour; when two visible apps hash to the same colour, the one whose name sorts
     * later moves to the next free colour. Depends only on which apps are shown, never on their order by size.
     */
    fun distinctColors(keys: List<String>): Map<String, Int> {
        val out = HashMap<String, Int>()
        val used = HashSet<Int>()
        for (k in keys.sorted()) {
            var idx = PALETTE.indexOf(colorFor(k))
            var tries = 0
            while (PALETTE[idx] in used && tries < PALETTE.size) { idx = (idx + 1) % PALETTE.size; tries++ }
            used.add(PALETTE[idx]); out[k] = PALETTE[idx]
        }
        return out
    }

    fun packageOf(processName: String, packages: List<String>): String =
        packages.firstOrNull() ?: processName.substringBefore(':')

    @Synchronized
    fun identify(context: Context, pkg: String): AppIdentity {
        cache[pkg]?.let { return it }
        val pm = context.packageManager
        val id = try {
            val ai = pm.getApplicationInfo(pkg, 0)
            val sys = (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
            val label = if (pkg == "android") "Android System" else pm.getApplicationLabel(ai).toString()
            AppIdentity(pkg, label, sys, true)
        } catch (e: PackageManager.NameNotFoundException) {
            AppIdentity(pkg, pkg, true, false)
        }
        cache[pkg] = id
        return id
    }

    @Synchronized
    fun icon(context: Context, pkg: String): Drawable? {
        if (icons.containsKey(pkg)) return icons[pkg]
        val d = try {
            context.packageManager.getApplicationIcon(pkg)
        } catch (e: Exception) {
            null
        }
        icons[pkg] = d
        return d
    }

    fun uidPackages(context: Context, uid: Int): List<String> =
        context.packageManager.getPackagesForUid(uid)?.toList() ?: emptyList()
}
