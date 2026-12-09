package com.example.model

import kotlin.math.roundToInt

/** Which screen a health tip should open when tapped. */
enum class TipTarget { RAM, STORAGE, BATTERY, CPU_THERMAL, SCREEN_TIME, NONE }

enum class TipSeverity { GOOD, INFO, WARNING, CRITICAL }

data class HealthTip(
    val title: String,
    val body: String,
    val severity: TipSeverity,
    val target: TipTarget
)

data class DeviceHealthSummary(
    val score: Int,
    val label: String,
    val headline: String,
    val memoryScore: Int,
    val storageScore: Int,
    val batteryScore: Int,
    val thermalScore: Int,
    val tips: List<HealthTip>
)

/**
 * Turns raw telemetry into one plain-language health score and a short list of tips.
 * Pure logic so it can be unit tested without a device.
 */
object HealthInsights {

    fun summarize(
        ram: RamSnapshot,
        storage: StorageSnapshot,
        battery: BatterySnapshot,
        cpu: CpuThermalSnapshot,
        hasUsageAccess: Boolean
    ): DeviceHealthSummary {
        val memoryScore = memoryScore(ram)
        val storageScore = storageScore(storage)
        val tempScore = temperatureScore(battery.temperatureCelsius)
        val thermalStatusScore = thermalStatusScore(cpu.thermalStatusCode)
        val thermalScore = minOf(tempScore, thermalStatusScore)
        val batteryScore = batteryScore(battery)

        val weighted = memoryScore * 0.25f +
            storageScore * 0.25f +
            thermalScore * 0.30f +
            batteryScore * 0.20f
        // The weakest area pulls the score down so one serious problem is never hidden by averages.
        val weakest = minOf(memoryScore, storageScore, thermalScore, batteryScore)
        val score = minOf(weighted.roundToInt(), weakest + 35).coerceIn(0, 100)

        val label = when {
            score >= 85 -> "Excellent"
            score >= 70 -> "Good"
            score >= 50 -> "Fair"
            else -> "Needs attention"
        }

        val tips = buildList {
            if (ram.lowMemory || ram.utilizationPercent >= 85f) {
                add(
                    HealthTip(
                        "Memory is almost full",
                        "${Formatters.formatPercent(ram.utilizationPercent)} of RAM is in use. Closing apps you are not using will make your phone feel faster.",
                        if (ram.lowMemory) TipSeverity.CRITICAL else TipSeverity.WARNING,
                        TipTarget.RAM
                    )
                )
            }
            if (storage.totalBytes > 0 && storage.utilizationPercent >= 85f) {
                add(
                    HealthTip(
                        "Storage is running low",
                        "Only ${Formatters.formatBytes(storage.availableBytes)} left. Clear large videos, downloads or app caches to keep updates working.",
                        if (storage.utilizationPercent >= 95f) TipSeverity.CRITICAL else TipSeverity.WARNING,
                        TipTarget.STORAGE
                    )
                )
            }
            if (battery.temperatureCelsius >= 40f) {
                add(
                    HealthTip(
                        "Your phone is warm",
                        "The battery is at ${Formatters.formatTemp(battery.temperatureCelsius)}. Take off the case or pause games and fast charging for a while.",
                        if (battery.temperatureCelsius >= 45f) TipSeverity.CRITICAL else TipSeverity.WARNING,
                        TipTarget.CPU_THERMAL
                    )
                )
            } else if (cpu.thermalStatusCode >= 2) {
                add(
                    HealthTip(
                        "Android is limiting speed to cool down",
                        "Thermal status is ${cpu.thermalStatusLabel}. Performance returns once the phone cools.",
                        TipSeverity.WARNING,
                        TipTarget.CPU_THERMAL
                    )
                )
            }
            if (!battery.isCharging && battery.percentage in 1..20) {
                add(
                    HealthTip(
                        "Battery is low",
                        "${battery.percentage}% left. Plug in soon or turn on Battery Saver.",
                        if (battery.percentage <= 10) TipSeverity.CRITICAL else TipSeverity.WARNING,
                        TipTarget.BATTERY
                    )
                )
            }
            if (!hasUsageAccess) {
                add(
                    HealthTip(
                        "Unlock screen time and app insights",
                        "Allow Usage Access once to see which apps you use most and which apps take the most space.",
                        TipSeverity.INFO,
                        TipTarget.SCREEN_TIME
                    )
                )
            }
            if (none { it.severity == TipSeverity.WARNING || it.severity == TipSeverity.CRITICAL }) {
                add(
                    HealthTip(
                        "Everything looks healthy",
                        "Memory, storage, battery and temperature are all in a comfortable range.",
                        TipSeverity.GOOD,
                        TipTarget.NONE
                    )
                )
            }
        }.sortedBy { severityOrder(it.severity) }

        val headline = when {
            tips.any { it.severity == TipSeverity.CRITICAL } -> tips.first().title
            tips.any { it.severity == TipSeverity.WARNING } -> "Running well, with one thing to check"
            else -> "Your phone is running smoothly"
        }

        return DeviceHealthSummary(
            score = score,
            label = label,
            headline = headline,
            memoryScore = memoryScore,
            storageScore = storageScore,
            batteryScore = batteryScore,
            thermalScore = thermalScore,
            tips = tips
        )
    }

    private fun severityOrder(s: TipSeverity) = when (s) {
        TipSeverity.CRITICAL -> 0
        TipSeverity.WARNING -> 1
        TipSeverity.INFO -> 2
        TipSeverity.GOOD -> 3
    }

    internal fun memoryScore(ram: RamSnapshot): Int {
        if (ram.totalBytes <= 0L) return 100
        val base = 100f - (ram.utilizationPercent - 55f).coerceAtLeast(0f) * 2.2f
        val score = base.roundToInt().coerceIn(0, 100)
        return if (ram.lowMemory) minOf(score, 30) else score
    }

    internal fun storageScore(storage: StorageSnapshot): Int {
        if (storage.totalBytes <= 0L) return 100
        return (100f - (storage.utilizationPercent - 65f).coerceAtLeast(0f) * 2.8f)
            .roundToInt().coerceIn(0, 100)
    }

    internal fun temperatureScore(celsius: Float): Int = when {
        celsius <= 0f -> 100 // not reported
        celsius <= 37f -> 100
        celsius >= 48f -> 10
        else -> (100f - (celsius - 37f) * (90f / 11f)).roundToInt().coerceIn(10, 100)
    }

    internal fun thermalStatusScore(code: Int): Int = when {
        code <= 0 -> 100
        code == 1 -> 80
        code == 2 -> 55
        else -> 25
    }

    internal fun batteryScore(battery: BatterySnapshot): Int = when {
        battery.isCharging -> 100
        battery.percentage <= 0 -> 100 // not reported
        battery.percentage <= 10 -> 35
        battery.percentage <= 20 -> 60
        battery.percentage <= 30 -> 80
        else -> 100
    }
}
