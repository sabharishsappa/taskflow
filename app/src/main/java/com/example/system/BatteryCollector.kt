package com.example.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.example.data.local.TelemetrySnapshotEntity
import com.example.model.BatterySnapshot
import kotlin.math.abs

class BatteryCollector(private val context: Context) {

    fun collect(recentHistory: List<TelemetrySnapshotEntity> = emptyList()): BatterySnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percentage = if (level >= 0 && scale > 0) {
            (level * 100f / scale.toFloat()).toInt().coerceIn(0, 100)
        } else {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
        }

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val statusLabel = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> "Unknown"
        }

        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargingSource = when {
            plugged and BatteryManager.BATTERY_PLUGGED_AC != 0 -> "AC Wall Adapter"
            plugged and BatteryManager.BATTERY_PLUGGED_USB != 0 -> "USB Power"
            plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0 -> "Wireless Pad"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (plugged and BatteryManager.BATTERY_PLUGGED_DOCK != 0) -> "Dock Power"
            else -> "On Battery"
        }

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val temperatureCelsius = tempTenths / 10f
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
            ?.takeIf { it.isNotBlank() } ?: "Not Reported"

        val healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val osHealthLabel = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "OS Status: Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "OS Status: Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "OS Status: Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "OS Status: Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "OS Status: Cold"
            else -> "OS Status: Unknown"
        }

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val rawCycle = intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1
            if (rawCycle >= 0) rawCycle else null
        } else {
            null
        }

        val rawCurrentNow = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE && it != 0 }
        val currentMa = rawCurrentNow?.let { normalizeToMilliamps(it) }

        val rawCurrentAvg = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
            ?.takeIf { it != Int.MIN_VALUE && it != 0 }
        val avgCurrentMa = rawCurrentAvg?.let { normalizeToMilliamps(it) }

        val powerWatts = if (currentMa != null && voltageMv > 0) {
            (voltageMv / 1000f) * (abs(currentMa) / 1000f)
        } else {
            null
        }

        val rawChargeCounter = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it != Int.MIN_VALUE && it > 0 }
        val chargeCounterMah = rawChargeCounter?.let { it / 1000f }

        val estimatedRate = computePercentPerHourRate(recentHistory)

        val healthNote = buildString {
            append("Android reports a coarse condition flag ($osHealthLabel) and temperature, which do not measure actual remaining battery capacity or chemical wear.")
            if (cycleCount != null) {
                append(" Device firmware reports $cycleCount charge cycles (Android 14+ API).")
            } else {
                append(" Charge cycle count and design capacity are not exposed by this device's firmware.")
            }
        }

        return BatterySnapshot(
            percentage = percentage,
            isCharging = isCharging,
            statusLabel = statusLabel,
            chargingSource = chargingSource,
            temperatureCelsius = temperatureCelsius,
            voltageMv = voltageMv,
            currentMa = currentMa,
            averageCurrentMa = avgCurrentMa,
            powerWatts = powerWatts,
            chargeCounterMah = chargeCounterMah,
            technology = technology,
            osHealthLabel = osHealthLabel,
            cycleCount = cycleCount,
            estimatedRatePercentPerHour = estimatedRate,
            healthTransparencyNote = healthNote
        )
    }

    /**
     * Android spec defines BATTERY_PROPERTY_CURRENT_NOW in microamperes, though some OEM kernels
     * report milliamperes directly. Values with magnitude >= 10,000 are microamperes.
     */
    private fun normalizeToMilliamps(raw: Int): Float {
        return if (abs(raw) >= 10_000) raw / 1000f else raw.toFloat()
    }

    private fun computePercentPerHourRate(history: List<TelemetrySnapshotEntity>): Float? {
        if (history.size < 2) return null
        val latest = history.last()
        // Find oldest point within last 2 hours that matches the same charging state
        val windowStart = latest.timestampMillis - 2 * 3600_000L
        val earliest = history.firstOrNull {
            it.timestampMillis >= windowStart && it.isCharging == latest.isCharging
        } ?: return null
        val elapsedHours = (latest.timestampMillis - earliest.timestampMillis) / 3_600_000f
        if (elapsedHours < 0.05f) return null // Require at least 3 minutes of local history
        val deltaPct = (latest.batteryPercent - earliest.batteryPercent).toFloat()
        return deltaPct / elapsedHours
    }
}
