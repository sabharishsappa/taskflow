package com.sappa.ramlens

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.io.File

/**
 * Device-wide memory, measured exactly from the kernel (/proc/meminfo) and ActivityManager.MemoryInfo.
 * All "Kb" fields are kibibytes as the kernel reports them; -1 means the kernel did not expose the value.
 */
data class DeviceMemory(
    val totalBytes: Long,
    val availBytes: Long,
    val thresholdBytes: Long,
    val lowMemory: Boolean,
    val installedBytes: Long,
    val installedIsExact: Boolean,
    val memFreeKb: Long,
    val cachedKb: Long,
    val buffersKb: Long,
    val shmemKb: Long,
    val sReclaimableKb: Long,
    val sUnreclaimKb: Long,
    val kernelStackKb: Long,
    val pageTablesKb: Long,
    val anonKb: Long,
    val swapTotalKb: Long,
    val swapFreeKb: Long,
    val time: Long,
) {
    val usedBytes: Long get() = (totalBytes - availBytes).coerceAtLeast(0)
    val usedFraction: Double get() = if (totalBytes > 0) usedBytes.toDouble() / totalBytes else 0.0
    val availFraction: Double get() = if (totalBytes > 0) availBytes.toDouble() / totalBytes else 0.0
    val kernelKb: Long
        get() = listOf(sUnreclaimKb, kernelStackKb, pageTablesKb).filter { it > 0 }.sum()
    val swapUsedKb: Long get() = if (swapTotalKb > 0 && swapFreeKb >= 0) swapTotalKb - swapFreeKb else 0
}

object MemoryReader {

    fun read(context: Context): DeviceMemory {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val k = readMeminfo()
        var installed = 0L
        var exact = false
        if (Build.VERSION.SDK_INT >= 34) {
            installed = mi.advertisedMem
            exact = installed > 0
        }
        if (installed <= 0) installed = roundToMarketedSize(mi.totalMem)
        return DeviceMemory(
            totalBytes = mi.totalMem,
            availBytes = mi.availMem,
            thresholdBytes = mi.threshold,
            lowMemory = mi.lowMemory,
            installedBytes = installed,
            installedIsExact = exact,
            memFreeKb = k["MemFree"] ?: -1,
            cachedKb = k["Cached"] ?: -1,
            buffersKb = k["Buffers"] ?: -1,
            shmemKb = k["Shmem"] ?: -1,
            sReclaimableKb = k["SReclaimable"] ?: -1,
            sUnreclaimKb = k["SUnreclaim"] ?: -1,
            kernelStackKb = k["KernelStack"] ?: -1,
            pageTablesKb = k["PageTables"] ?: -1,
            anonKb = k["AnonPages"] ?: -1,
            swapTotalKb = k["SwapTotal"] ?: -1,
            swapFreeKb = k["SwapFree"] ?: -1,
            time = System.currentTimeMillis(),
        )
    }

    private fun readMeminfo(): Map<String, Long> = try {
        parseMeminfo(File("/proc/meminfo").readText())
    } catch (e: Exception) {
        emptyMap()
    }

    fun parseMeminfo(text: String): Map<String, Long> {
        val out = HashMap<String, Long>()
        for (line in text.lineSequence()) {
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim()
            val num = line.substring(colon + 1).trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull() ?: continue
            out[key] = num
        }
        return out
    }

    /** Kernel-visible RAM is always a little below the installed size; round up to the size on the box. */
    fun roundToMarketedSize(totalBytes: Long): Long {
        val gib = 1024L * 1024L * 1024L
        val sizes = longArrayOf(1, 2, 3, 4, 6, 8, 10, 12, 16, 18, 20, 24, 32, 48, 64)
        for (s in sizes) if (totalBytes <= s * gib) return s * gib
        return totalBytes
    }
}
