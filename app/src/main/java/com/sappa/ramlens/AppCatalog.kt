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
        0xFF5B7CFA.toInt(), 0xFF2EC4B6.toInt(), 0xFFF5A524.toInt(), 0xFFEF6F6C.toInt(),
        0xFF9B6CF6.toInt(), 0xFF22B07D.toInt(), 0xFFE5609B.toInt(), 0xFF2D9CDB.toInt(),
        0xFFB8892E.toInt(), 0xFFF0843C.toInt(), 0xFF6C7BD9.toInt(), 0xFF17A398.toInt(),
        0xFFC75C9E.toInt(), 0xFF4FA3A5.toInt(), 0xFFD2694B.toInt(), 0xFF7E8F3A.toInt(),
    )
    const val COLOR_SYSTEM = 0xFF64748B.toInt()
    const val COLOR_OTHER_APPS = 0xFFA0A9B8.toInt()
    const val COLOR_KERNEL = 0xFF475569.toInt()
    const val COLOR_ANON = 0xFF5B7CFA.toInt()
    const val COLOR_MISC = 0xFF94A3B8.toInt()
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
