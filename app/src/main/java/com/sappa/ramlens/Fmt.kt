package com.sappa.ramlens

import java.util.Locale

object Fmt {
    private const val GB = 1024.0 * 1024.0 * 1024.0
    private const val MB = 1024.0 * 1024.0

    /** Bytes as GB with one decimal, or whole MB. */
    fun size(bytes: Long, gb: Boolean = true): String =
        if (gb) String.format(Locale.US, "%.1f GB", bytes / GB)
        else String.format(Locale.US, "%,d MB", Math.round(bytes / MB))

    /** Short app-size format: MB under 1 GB, GB above. */
    fun mb(bytes: Long): String =
        if (bytes >= 1000 * MB) String.format(Locale.US, "%.2f GB", bytes / GB)
        else String.format(Locale.US, "%,d MB", Math.round(bytes / MB))

    fun pct(fraction: Double): String = String.format(Locale.US, "%.0f%%", fraction * 100)

    fun pct1(fraction: Double): String =
        if (fraction < 0.1) String.format(Locale.US, "%.1f%%", fraction * 100)
        else String.format(Locale.US, "%.0f%%", fraction * 100)

    fun duration(ms: Long): String {
        val totalMin = ms / 60000
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            totalMin > 0 -> "${m}m"
            ms > 0 -> "<1m"
            else -> "0m"
        }
    }

    fun hourRange(hour: Int): String {
        fun h(x: Int): String {
            val v = ((x % 24) + 24) % 24
            val ampm = if (v < 12) "AM" else "PM"
            val hh = if (v % 12 == 0) 12 else v % 12
            return "$hh $ampm"
        }
        return "${h(hour)} – ${h(hour + 1)}"
    }

    fun hourShort(hour: Int): String {
        val v = ((hour % 24) + 24) % 24
        val hh = if (v % 12 == 0) 12 else v % 12
        return "$hh${if (v < 12) "a" else "p"}"
    }
}
