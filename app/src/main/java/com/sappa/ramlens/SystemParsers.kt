package com.sappa.ramlens

/** Pure parsers for Android's own diagnostic output. Kept free of Android classes so they are unit tested. */
object SystemParsers {

    data class ProcRecord(
        val pid: Int,
        val uid: Int,
        val processName: String,
        val pssKb: Long,      // -1 when Android has not measured the process yet
        val rssKb: Long = -1, // resident set size; counts shared pages in full, used only when PSS is missing
        val oomAdj: Int?,
        val packages: List<String>,
        val persistent: Boolean,
    )

    data class PowerEntry(val uid: Int, val mah: Double)

    data class PowerReport(val capacityMah: Double?, val computedDrainMah: Double?, val entries: List<PowerEntry>)

    private val recordHeader =
        Regex("""^\s*\*(\w+)\*\s+UID\s+(\d+)\s+ProcessRecord\{\S+\s+(\d+):([^/\s]+)/(\S+)\}""")
    private val lastPss = Regex("""(?:^|\s)lastPss=(\S+)""")
    private val lastRss = Regex("""(?:^|\s)lastRss=(\S+)""")
    private val packageList = Regex("""packageList=\{([^}]*)\}""")
    private val oomCur = Regex("""(?:^|\s)cur=(-?\d+)""")

    /**
     * Parses `dumpsys activity processes`. Each running app process has a ProcessRecord block that
     * contains Android's last PSS measurement of that process.
     */
    fun parseActivityProcesses(lines: Sequence<String>): List<ProcRecord> {
        val out = LinkedHashMap<Int, ProcRecord>()
        var cur: ProcRecord? = null
        fun flush() {
            cur?.let { if (it.pid > 0 && !out.containsKey(it.pid)) out[it.pid] = it }
            cur = null
        }
        for (line in lines) {
            val h = recordHeader.find(line)
            if (h != null) {
                flush()
                val kind = h.groupValues[1]
                cur = ProcRecord(
                    pid = h.groupValues[3].toIntOrNull() ?: 0,
                    uid = h.groupValues[2].toIntOrNull() ?: -1,
                    processName = h.groupValues[4],
                    pssKb = -1,
                    oomAdj = null,
                    packages = emptyList(),
                    persistent = kind.startsWith("PERS"),
                )
                continue
            }
            val c = cur ?: continue
            val trimmed = line.trimStart()
            if (trimmed.startsWith("Process LRU list") || trimmed.startsWith("PID mappings") ||
                trimmed.startsWith("Isolated process list")) {
                flush(); continue
            }
            if (c.pssKb < 0) lastPss.find(line)?.let { m ->
                parseSizeKb(m.groupValues[1])?.let { cur = c.copy(pssKb = it) }
            }
            val cr = cur ?: continue
            if (cr.rssKb < 0) lastRss.find(line)?.let { m ->
                parseSizeKb(m.groupValues[1])?.let { cur = cr.copy(rssKb = it) }
            }
            val c2 = cur ?: continue
            if (c2.packages.isEmpty()) packageList.find(line)?.let { m ->
                val pk = m.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }
                cur = c2.copy(packages = pk)
            }
            val c3 = cur ?: continue
            if (c3.oomAdj == null && line.contains("curRaw=")) oomCur.find(line)?.let { m ->
                cur = c3.copy(oomAdj = m.groupValues[1].toIntOrNull())
            }
        }
        flush()
        return out.values.toList()
    }

    /**
     * Parses sizes printed by android.util.DebugUtils.printSizeValue, e.g. "45MB", "1.2GB", "900KB", "0.00".
     * A value without a suffix is in bytes. Returns kibibytes.
     */
    fun parseSizeKb(raw: String): Long? {
        val m = Regex("""^([\d.,]+)([KMGT]?B)?""").find(raw.trim()) ?: return null
        var num = m.groupValues[1]
        if (num.contains(',') && !num.contains('.')) num = num.replace(',', '.') else num = num.replace(",", "")
        val v = num.toDoubleOrNull() ?: return null
        val kb = when (m.groupValues[2]) {
            "", "B" -> v / 1024.0
            "KB" -> v
            "MB" -> v * 1024.0
            "GB" -> v * 1024.0 * 1024.0
            "TB" -> v * 1024.0 * 1024.0 * 1024.0
            else -> return null
        }
        return Math.round(kb)
    }

    private val uidLine = Regex("""^\s*(?:UID|Uid)\s+(\S+):\s+([\d.,]+)""")
    private val capacity = Regex("""Capacity:\s*([\d.,]+)""")
    private val computed = Regex("""Computed drain:\s*([\d.,]+)""")

    /** Parses the "Estimated power use (mAh)" section of `dumpsys batterystats`. */
    fun parseBatteryStats(lines: Sequence<String>): PowerReport {
        var inSection = false
        var sectionIndent = 0
        var cap: Double? = null
        var drain: Double? = null
        val totals = LinkedHashMap<Int, Double>()
        for (line in lines) {
            if (!inSection) {
                if (line.trimStart().startsWith("Estimated power use")) {
                    inSection = true
                    sectionIndent = line.length - line.trimStart().length
                }
                continue
            }
            if (line.isBlank()) {
                if (totals.isNotEmpty()) break else continue
            }
            val indent = line.length - line.trimStart().length
            if (indent <= sectionIndent) break
            capacity.find(line)?.let { cap = num(it.groupValues[1]) }
            computed.find(line)?.let { drain = num(it.groupValues[1]) }
            val m = uidLine.find(line) ?: continue
            val uid = parseUid(m.groupValues[1]) ?: continue
            val mah = num(m.groupValues[2]) ?: continue
            totals[uid] = (totals[uid] ?: 0.0) + mah
        }
        return PowerReport(cap, drain, totals.map { PowerEntry(it.key, it.value) }.sortedByDescending { it.mah })
    }

    private fun num(s: String): Double? = s.replace(",", "").toDoubleOrNull()

    /** "u0a123" -> 10123, "1000" -> 1000, "u10a5" -> 1010005. Isolated and shared ids are ignored. */
    fun parseUid(s: String): Int? {
        s.toIntOrNull()?.let { return it }
        val m = Regex("""^u(\d+)a(\d+)$""").find(s) ?: return null
        val user = m.groupValues[1].toInt()
        val app = m.groupValues[2].toInt()
        return user * 100000 + 10000 + app
    }

    /** Human label for an oom_adj score, which Android uses to decide what to reclaim first. */
    fun stateFor(oomAdj: Int?, persistent: Boolean): String = when {
        persistent || (oomAdj != null && oomAdj < 0) -> "System"
        oomAdj == null -> "Running"
        oomAdj == 0 -> "Foreground"
        oomAdj < 200 -> "Visible"
        oomAdj < 300 -> "Perceptible"
        oomAdj < 600 -> "Service"
        oomAdj < 700 -> "Home"
        oomAdj < 800 -> "Previous"
        oomAdj < 900 -> "Service"
        else -> "Cached"
    }
}
