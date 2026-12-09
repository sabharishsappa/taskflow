package com.example.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    fun formatBytes(bytes: Long, decimals: Int = 1): String {
        if (bytes < 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        val tb = gb * 1024.0
        return when {
            bytes >= tb -> String.format(Locale.US, "%.${decimals}f TB", bytes / tb)
            bytes >= gb -> String.format(Locale.US, "%.${decimals}f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.${decimals}f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.${decimals}f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 B/s"
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytesPerSec >= mb -> String.format(Locale.US, "%.2f MB/s", bytesPerSec / mb)
            bytesPerSec >= kb -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / kb)
            else -> "$bytesPerSec B/s"
        }
    }

    fun formatDuration(millis: Long): String {
        if (millis <= 0L) return "0m"
        val totalSeconds = millis / 1000L
        val days = totalSeconds / 86400L
        val hours = (totalSeconds % 86400L) / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            days > 0 -> "${days}d ${hours}h ${minutes}m"
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun formatDurationCompact(millis: Long): String {
        if (millis <= 0L) return "0m"
        val totalMinutes = millis / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            totalMinutes > 0 -> "${totalMinutes}m"
            else -> "<1m"
        }
    }

    fun formatFreqKhz(khz: Long?): String {
        if (khz == null || khz <= 0L) return "Restricted"
        return if (khz >= 1_000_000L) {
            String.format(Locale.US, "%.2f GHz", khz / 1_000_000.0)
        } else {
            "${khz / 1000L} MHz"
        }
    }

    fun formatTemp(celsius: Float): String = String.format(Locale.US, "%.1f°C", celsius)

    fun formatPercent(percent: Float): String = String.format(Locale.US, "%.0f%%", percent.coerceIn(0f, 100f))

    fun formatSignedMa(ma: Float?): String {
        if (ma == null) return "Unavailable"
        val sign = if (ma > 0f) "+" else if (ma < 0f) "-" else ""
        return String.format(Locale.US, "%s%.0f mA", sign, abs(ma))
    }

    fun formatDateTime(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
        return sdf.format(Date(timestampMillis))
    }

    fun formatShortDate(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("MMM d", Locale.getDefault())
        return sdf.format(Date(timestampMillis))
    }
}
