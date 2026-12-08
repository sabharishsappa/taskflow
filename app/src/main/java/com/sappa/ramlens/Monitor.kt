package com.sappa.ramlens

import android.content.Context
import android.os.Debug
import android.os.Process

/** One app's memory, combined over all of its processes. */
data class AppMem(
    val key: String,
    val label: String,
    val isSystem: Boolean,
    val bytes: Long,
    val processCount: Int,
    val state: String,
    /** True when we measured it ourselves just now (only possible for this app). */
    val measuredNow: Boolean,
    /** True when the figure is RSS (shared pages counted in full) because Android gave no PSS. */
    val isRss: Boolean,
)

enum class AppAccess { FULL, NEEDS_USAGE_ACCESS, NEEDS_DUMP, FAILED }

class Snapshot(
    val mem: DeviceMemory,
    val apps: List<AppMem>,
    val access: AppAccess,
    val accessError: String?,
    val appsTime: Long,
    val own: AppMem,
) {
    val appsAvailable: Boolean get() = access == AppAccess.FULL && apps.isNotEmpty()
}

data class Segment(val label: String, val bytes: Long, val color: Int, val isApp: Boolean = false)

object Monitor {
    @Volatile var last: Snapshot? = null
        private set

    private var lastApps: List<AppMem> = emptyList()
    private var lastAppsTime = 0L
    private var lastAccess = AppAccess.NEEDS_DUMP
    private var lastError: String? = null
    private var lastOwn: AppMem? = null

    /** Minimum gap between per-app scans. `dumpsys` costs real CPU, so it never runs as often as the cheap device read. */
    const val APP_SCAN_MIN_MS = 30_000L

    /** True when both permissions from the one-time ADB command are granted. */
    fun hasDump(context: Context): Boolean {
        val ok = android.content.pm.PackageManager.PERMISSION_GRANTED
        return context.checkSelfPermission("android.permission.DUMP") == ok &&
            context.checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == ok
    }

    @Synchronized
    fun collect(context: Context, forceApps: Boolean = false, appScanMs: Long = APP_SCAN_MIN_MS): Snapshot {
        val ctx = context.applicationContext
        val mem = MemoryReader.read(ctx)
        val now = System.currentTimeMillis()
        if (forceApps || lastOwn == null || now - lastAppsTime >= appScanMs.coerceAtLeast(APP_SCAN_MIN_MS)) {
            scanApps(ctx)
            lastAppsTime = now
        }
        val snap = Snapshot(mem, lastApps, lastAccess, lastError, lastAppsTime, lastOwn!!)
        last = snap
        return snap
    }

    /** Memory-only snapshot, cheap enough for the main thread (used for the very first notification). */
    fun quick(context: Context): Snapshot {
        val mem = MemoryReader.read(context)
        val own = lastOwn ?: ownProcess(context)
        return last?.let { Snapshot(mem, it.apps, it.access, it.accessError, it.appsTime, it.own) }
            ?: Snapshot(mem, emptyList(), AppAccess.NEEDS_DUMP, null, 0, own)
    }

    private fun ownProcess(ctx: Context): AppMem {
        val mi = Debug.MemoryInfo()
        Debug.getMemoryInfo(mi)
        val id = AppCatalog.identify(ctx, ctx.packageName)
        return AppMem(ctx.packageName, id.label, false, mi.totalPss * 1024L, 1, "Foreground", true, false)
    }

    private fun scanApps(ctx: Context) {
        val own = ownProcess(ctx)
        lastOwn = own
        if (!hasDump(ctx)) {
            lastAccess = AppAccess.NEEDS_DUMP; lastError = null; lastApps = emptyList(); return
        }
        val lines = ArrayList<String>(4096)
        val r = Shell.run(listOf("dumpsys", "activity", "processes")) { lines.add(it) }
        val procs = SystemParsers.parseActivityProcesses(lines.asSequence())
        if (!r.ok || procs.isEmpty()) {
            lastAccess = AppAccess.FAILED
            lastError = r.error ?: "Android returned no process list"
            lastApps = emptyList()
            return
        }
        val myPid = Process.myPid()
        val anyPss = procs.any { it.pssKb > 0 }
        class Acc(var bytes: Long = 0, var n: Int = 0, var bestAdj: Int = Int.MAX_VALUE, var pers: Boolean = false, var rss: Boolean = false)
        val groups = LinkedHashMap<String, Acc>()
        for (p in procs) {
            if (p.pid == myPid) continue
            val kb = when {
                p.pssKb > 0 -> p.pssKb
                !anyPss && p.rssKb > 0 -> p.rssKb
                else -> continue
            }
            val pkg = AppCatalog.packageOf(p.processName, p.packages)
            val a = groups.getOrPut(pkg) { Acc() }
            a.bytes += kb * 1024L
            a.n++
            p.oomAdj?.let { if (it < a.bestAdj) a.bestAdj = it }
            if (p.persistent) a.pers = true
            if (!anyPss) a.rss = true
        }
        val list = ArrayList<AppMem>(groups.size + 1)
        for ((pkg, a) in groups) {
            val id = AppCatalog.identify(ctx, pkg)
            val adj = if (a.bestAdj == Int.MAX_VALUE) null else a.bestAdj
            list.add(AppMem(pkg, id.label, id.isSystem || a.pers, a.bytes, a.n, SystemParsers.stateFor(adj, a.pers), false, a.rss))
        }
        list.add(own)
        list.sortByDescending { it.bytes }
        lastApps = list
        lastAccess = AppAccess.FULL
        lastError = null
    }

    /**
     * Splits total RAM into bar segments. With per-app access: the top apps, other apps, then system/kernel
     * (Used minus what apps account for), then Available. Without it: kernel-level categories only.
     */
    fun segments(s: Snapshot, maxApps: Int): List<Segment> {
        val used = s.mem.usedBytes
        val out = ArrayList<Segment>()
        if (s.appsAvailable) {
            val sum = s.apps.sumOf { it.bytes }
            val scale = if (sum > used && sum > 0) used.toDouble() / sum else 1.0
            val top = s.apps.take(maxApps)
            val colors = AppCatalog.distinctColors(top.map { it.key })
            for (a in top) out.add(Segment(a.label, (a.bytes * scale).toLong(), colors.getValue(a.key), true))
            val rest = ((sum - top.sumOf { it.bytes }) * scale).toLong()
            if (rest > 0) out.add(Segment("Other apps", rest, AppCatalog.COLOR_OTHER_APPS))
            val sys = used - (sum * scale).toLong()
            if (sys > 0) out.add(Segment("System & kernel", sys, AppCatalog.COLOR_SYSTEM))
        } else {
            val m = s.mem
            var anon = if (m.anonKb > 0) m.anonKb * 1024 else 0L
            var kernel = m.kernelKb * 1024
            if (anon + kernel > used && anon + kernel > 0) {
                val f = used.toDouble() / (anon + kernel)
                anon = (anon * f).toLong(); kernel = (kernel * f).toLong()
            }
            if (anon == 0L && kernel == 0L) {
                out.add(Segment("Used", used, AppCatalog.COLOR_ANON))
            } else {
                out.add(Segment("Apps & services", anon, AppCatalog.COLOR_ANON))
                out.add(Segment("Kernel", kernel, AppCatalog.COLOR_KERNEL))
                val misc = used - anon - kernel
                if (misc > 0) out.add(Segment("Graphics, drivers & other", misc, AppCatalog.COLOR_MISC))
            }
        }
        return out
    }
}
