package com.sappa.ramlens

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

class DeviceBattery(val percent: Int, val charging: Boolean, val plugged: String?, val tempC: Double?, val health: String)

class AppPower(val key: String, val label: String, val isSystem: Boolean, val mah: Double, val share: Double)

class PowerResult(val ok: Boolean, val reason: String?, val apps: List<AppPower>, val computedDrainMah: Double?, val capacityMah: Double?)

object BatteryInsights {

    fun device(context: Context): DeviceBattery? {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val health = when (i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            else -> "Unknown"
        }
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = when (plug) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> null
        }
        return DeviceBattery(pct, charging, plugged, if (temp == Int.MIN_VALUE) null else temp / 10.0, health)
    }

    /**
     * Android's own per-app power estimate since the last full charge, read from `dumpsys batterystats`.
     * Only possible when the user granted the DUMP permission over ADB and usage access.
     */
    fun perApp(context: Context): PowerResult {
        if (!Monitor.hasDump(context)) return PowerResult(false, "dump", emptyList(), null, null)
        val lines = ArrayList<String>()
        var capture = false
        var captured = 0
        val r = Shell.run(listOf("dumpsys", "batterystats", "--charged"), timeoutMs = 15_000) { l ->
            // Keep only the power section; the rest of the dump (history) can be several megabytes.
            if (!capture && l.trimStart().startsWith("Estimated power use")) capture = true
            if (capture && captured < 4000) { lines.add(l); captured++ }
        }
        val report = SystemParsers.parseBatteryStats(lines.asSequence())
        if (report.entries.isEmpty()) {
            val why = if (r.error?.contains("Permission Denial") == true) "dump"
            else "Android has no per-app power estimate yet. It appears after the phone has spent some time on battery."
            return PowerResult(false, why, emptyList(), null, null)
        }
        val byKey = LinkedHashMap<String, Triple<String, Boolean, Double>>()
        for (e in report.entries) {
            val (key, label, sys) = labelForUid(context, e.uid)
            val prev = byKey[key]
            byKey[key] = Triple(label, sys, (prev?.third ?: 0.0) + e.mah)
        }
        val totalApps = byKey.values.sumOf { it.third }
        val denom = report.computedDrainMah?.takeIf { it > 0 } ?: totalApps
        val apps = byKey.map { (k, v) -> AppPower(k, v.first, v.second, v.third, if (denom > 0) v.third / denom else 0.0) }
            .filter { it.mah >= 0.05 }
            .sortedByDescending { it.mah }
        return PowerResult(true, null, apps, report.computedDrainMah, report.capacityMah)
    }

    private fun labelForUid(context: Context, uid: Int): Triple<String, String, Boolean> {
        val appId = uid % 100000
        if (appId < 10000) {
            val name = when (appId) {
                0 -> "Kernel (root)"
                1000 -> "Android System"
                1001 -> "Phone & radio"
                1002 -> "Bluetooth"
                1010 -> "Wi-Fi"
                1013 -> "Media server"
                1041 -> "Audio server"
                1047 -> "Camera server"
                else -> "System service ($appId)"
            }
            return Triple("uid:$appId", name, true)
        }
        val pkgs = AppCatalog.uidPackages(context, uid)
        val pkg = pkgs.firstOrNull() ?: return Triple("uid:$uid", "Removed app", false)
        val id = AppCatalog.identify(context, pkg)
        val label = if (pkgs.size > 1) "${id.label} (+${pkgs.size - 1} shared)" else id.label
        return Triple(pkg, label, id.isSystem)
    }
}
