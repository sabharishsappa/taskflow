package com.example.system

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import com.example.model.MemorySegment
import com.example.model.RamSnapshot
import java.io.File

class RamCollector(private val context: Context) {

    fun collect(): RamSnapshot {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val totalBytes = memInfo.totalMem.coerceAtLeast(1L)
        val availBytes = memInfo.availMem.coerceIn(0L, totalBytes)
        val usedBytes = (totalBytes - availBytes).coerceAtLeast(0L)
        val utilPercent = (usedBytes.toFloat() / totalBytes.toFloat() * 100f).coerceIn(0f, 100f)

        val procMem = parseProcMemInfo()
        val cachedBytes = procMem["Cached"]
        val buffersBytes = procMem["Buffers"]
        val swapTotal = procMem["SwapTotal"]
        val swapFree = procMem["SwapFree"]
        val swapUsed = if (swapTotal != null && swapFree != null) (swapTotal - swapFree).coerceAtLeast(0L) else null
        val slabBytes = procMem["Slab"]

        val pm = context.packageManager
        val appSegments = mutableListOf<MemorySegment>()
        var measuredAppsTotal = 0L

        val runningProcesses = try {
            activityManager.runningAppProcesses.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        if (runningProcesses.isNotEmpty()) {
            val pids = runningProcesses.map { it.pid }.toIntArray()
            val memInfos = try {
                activityManager.getProcessMemoryInfo(pids)
            } catch (_: Exception) {
                emptyArray()
            }

            val aggregatedByPkg = linkedMapOf<String, Long>()
            runningProcesses.forEachIndexed { index, proc ->
                val pssKb = memInfos.getOrNull(index)?.totalPss?.toLong() ?: 0L
                val bytes = pssKb * 1024L
                if (bytes > 0L) {
                    val pkg = proc.pkgList?.firstOrNull() ?: proc.processName
                    aggregatedByPkg[pkg] = (aggregatedByPkg[pkg] ?: 0L) + bytes
                }
            }

            val sortedApps = aggregatedByPkg.entries
                .sortedByDescending { it.value }
                .take(8)

            sortedApps.forEachIndexed { idx, (pkg, bytes) ->
                val label = resolveAppName(pm, pkg)
                measuredAppsTotal += bytes
                appSegments.add(
                    MemorySegment(
                        id = pkg,
                        label = label,
                        packageName = pkg,
                        bytes = bytes,
                        colorIndex = idx,
                        isSystemOrKernel = false
                    )
                )
            }
        }

        val systemAndOtherBytes = (usedBytes - measuredAppsTotal).coerceAtLeast(0L)
        val allSegments = buildList {
            addAll(appSegments)
            if (systemAndOtherBytes > 0L) {
                add(
                    MemorySegment(
                        id = "system_and_isolated",
                        label = "System, Kernel & OS-Isolated Apps",
                        packageName = null,
                        bytes = systemAndOtherBytes,
                        colorIndex = 99,
                        isSystemOrKernel = true
                    )
                )
            }
        }

        val visibilityNote = if (appSegments.size <= 1) {
            "Android sandboxes process inspection on modern OS releases (API 26+), so third-party apps can directly measure only their own PSS footprint; remaining allocated RAM is truthfully grouped under System & OS-Isolated Apps."
        } else {
            "Directly measured PSS memory for ${appSegments.size} OS-visible processes via ActivityManager; remaining allocated RAM reflects kernel, cached frameworks, and OS-isolated processes."
        }

        return RamSnapshot(
            totalBytes = totalBytes,
            availableBytes = availBytes,
            usedBytes = usedBytes,
            utilizationPercent = utilPercent,
            lowMemory = memInfo.lowMemory,
            lowMemoryThresholdBytes = memInfo.threshold,
            cachedBytes = cachedBytes,
            buffersBytes = buffersBytes,
            swapTotalBytes = swapTotal,
            swapUsedBytes = swapUsed,
            kernelSlabBytes = slabBytes,
            appProcessSegments = allSegments,
            systemMemoryBytes = systemAndOtherBytes,
            processVisibilityNote = visibilityNote
        )
    }

    private fun parseProcMemInfo(): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        try {
            val file = File("/proc/meminfo")
            if (!file.exists() || !file.canRead()) return result
            file.useLines { lines ->
                lines.forEach { line ->
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim()
                        val valuePart = line.substring(colon + 1).trim()
                        val kb = valuePart.split(Regex("\\s+")).firstOrNull()?.toLongOrNull()
                        if (kb != null) {
                            result[key] = kb * 1024L
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // SELinux may restrict /proc/meminfo on some builds; fallback gracefully.
        }
        return result
    }

    private fun resolveAppName(pm: PackageManager, packageName: String): String {
        return try {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
