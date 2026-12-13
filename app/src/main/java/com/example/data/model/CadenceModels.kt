package com.example.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shower
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.util.Calendar
import java.util.Locale

enum class FrequencyType(val label: String) {
    DAILY("Daily"),
    SELECTED_WEEKDAYS("Weekdays"),
    ALTERNATE_DAYS("Alternate Days"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    CUSTOM_INTERVAL("Custom Interval");

    companion object {
        fun fromName(name: String): FrequencyType =
            entries.firstOrNull { it.name == name } ?: DAILY
    }
}

enum class ActivityStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    DISCONTINUED("Discontinued");

    companion object {
        fun fromName(name: String): ActivityStatus =
            entries.firstOrNull { it.name == name } ?: ACTIVE
    }
}

enum class OccurrenceRecordStatus {
    PENDING,
    COMPLETED,
    SKIPPED,
    RESCHEDULED;

    companion object {
        fun fromName(name: String): OccurrenceRecordStatus =
            entries.firstOrNull { it.name == name } ?: PENDING
    }
}

enum class DisplayOccurrenceStatus(val label: String) {
    COMPLETED("Completed"),
    PENDING("Pending"),
    OVERDUE("Overdue"),
    SKIPPED("Skipped"),
    RESCHEDULED("Rescheduled"),
    MISSED("Missed")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(name: String): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

enum class AppColorTheme(
    val label: String,
    val previewLightArgb: Long,
    val previewDarkArgb: Long
) {
    FOREST_GREEN("Forest Green", 0xFF15803D, 0xFF4ADE80),
    ROYAL_COBALT("Royal Cobalt", 0xFF2563EB, 0xFF60A5FA),
    INDIGO_DUSK("Indigo Dusk", 0xFF4F46E5, 0xFF818CF8),
    WARM_TERRACOTTA("Terracotta", 0xFFC2410C, 0xFFFB923C),
    ROSE_BERRY("Rose Berry", 0xFFBE123C, 0xFFFB7185),
    SLATE_MONO("Slate Mono", 0xFF334155, 0xFF94A3B8),
    CHARCOAL("Charcoal", 0xFF545863, 0xFF9EA3B2),
    ELECTRIC_AQUA("Electric Aqua", 0xFF00E8FC, 0xFF00E8FC),
    BURNT_PEACH("Burnt Peach", 0xFFF96E46, 0xFFF96E46),
    TUSCAN_SUN("Tuscan Sun", 0xFFF9C846, 0xFFF9C846),
    SOFT_BLUSH("Soft Blush", 0xFFFFE3E3, 0xFFFFE3E3),
    SUNSET_PALETTE("Sunset Palette", 0xFFF96E46, 0xFF00E8FC);

    companion object {
        fun fromName(name: String): AppColorTheme =
            entries.firstOrNull { it.name == name } ?: FOREST_GREEN
    }
}

enum class AppDisplaySize(
    val label: String,
    val densityScale: Float,
    val fontScale: Float
) {
    COMPACT("Compact", 0.92f, 0.92f),
    DEFAULT("Default", 1.00f, 1.00f),
    LARGE("Large", 1.06f, 1.08f),
    EXTRA_LARGE("Extra Large", 1.12f, 1.16f);

    companion object {
        fun fromName(name: String): AppDisplaySize =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

enum class AppFontStyle(val label: String) {
    CADENCE("Cadence"),
    INTER("Inter"),
    NUNITO("Nunito"),
    LORA("Lora"),
    JETBRAINS_MONO("JetBrains Mono"),
    SYSTEM("System Default");

    companion object {
        fun fromName(name: String): AppFontStyle =
            entries.firstOrNull { it.name == name } ?: CADENCE
    }
}

enum class AnalyticsTimeframe(val label: String, val days: Int?) {
    WEEK("7 Days", 7),
    MONTH("30 Days", 30),
    QUARTER("90 Days", 90),
    ALL("All Time", null);

    companion object {
        fun fromName(name: String): AnalyticsTimeframe =
            entries.firstOrNull { it.name == name } ?: MONTH
    }
}

enum class BackupScheduleFrequency(val label: String, val intervalDays: Int) {
    OFF("Off", 0),
    DAILY("Daily", 1),
    WEEKLY("Weekly", 7),
    MONTHLY("Monthly", 30);

    companion object {
        fun fromName(name: String): BackupScheduleFrequency =
            entries.firstOrNull { it.name == name } ?: OFF
    }
}

enum class TimelineFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    COMPLETED("Completed"),
    OVERDUE("Overdue"),
    SKIPPED("Skipped")
}

enum class TimelineViewMode(val label: String, val subtitle: String) {
    DAY("Day View", "Single day with date strip"),
    DATE_WISE_LIST("Date-wise List", "Continuous list grouped by date"),
    COMPACT_LIST("Compact List", "Dense date-wise checklist");

    companion object {
        fun fromName(name: String): TimelineViewMode =
            entries.firstOrNull { it.name == name } ?: DAY
    }
}

data class CivilDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) {
    fun toEpochDay(): Long = DateTimeUtil.daysFromCivil(year, month, day)

    /** 0 = Monday .. 6 = Sunday */
    fun dayOfWeekIndex(): Int = DateTimeUtil.dayOfWeekFromEpochDay(toEpochDay())

    fun isoString(): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
}

object DateTimeUtil {
    private val monthShortNames = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    private val monthFullNames = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val weekdayShortNames = arrayOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val weekdaySingleNames = arrayOf("M", "T", "W", "T", "F", "S", "S")

    /**
     * Howard Hinnant's civil-to-days algorithm (UTC-independent pure calendar math).
     * 1970-01-01 -> 0
     */
    fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = (year - if (month <= 2) 1 else 0).toLong()
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month.toLong()
        val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun civilFromDays(epochDay: Long): CivilDate {
        val z = epochDay + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + if (mp < 10) 3 else -9
        val finalYear = y + if (m <= 2) 1 else 0
        return CivilDate(finalYear.toInt(), m.toInt(), d.toInt())
    }

    /** 0 = Monday .. 6 = Sunday */
    fun dayOfWeekFromEpochDay(epochDay: Long): Int =
        (((epochDay + 3) % 7) + 7).toInt() % 7

    fun daysInMonth(year: Int, month: Int): Int {
        return when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 30
        }
    }

    fun isLeapYear(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

    fun todayEpochDay(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return daysFromCivil(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun epochMillisFor(epochDay: Long, hour: Int, minute: Int): Long {
        val date = civilFromDays(epochDay)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, date.year)
            set(Calendar.MONTH, date.month - 1)
            set(Calendar.DAY_OF_MONTH, date.day)
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(epochDay: Long): Long {
        val date = civilFromDays(epochDay)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, date.year)
            set(Calendar.MONTH, date.month - 1)
            set(Calendar.DAY_OF_MONTH, date.day)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun formatDateTitle(epochDay: Long, todayEpochDay: Long = todayEpochDay()): String {
        val d = civilFromDays(epochDay)
        val dow = weekdayShortNames[dayOfWeekFromEpochDay(epochDay)]
        val month = monthShortNames[d.month - 1]
        return when (epochDay - todayEpochDay) {
            0L -> "Today, $month ${d.day}"
            -1L -> "Yesterday, $month ${d.day}"
            1L -> "Tomorrow, $month ${d.day}"
            else -> "$dow, $month ${d.day}"
        }
    }

    fun formatShortDate(epochDay: Long): String {
        val d = civilFromDays(epochDay)
        return "${monthShortNames[d.month - 1]} ${d.day}"
    }

    fun formatFullDate(epochDay: Long): String {
        val d = civilFromDays(epochDay)
        return "${monthFullNames[d.month - 1]} ${d.day}, ${d.year}"
    }

    fun weekdayShort(dayOfWeekIndex: Int): String = weekdayShortNames[dayOfWeekIndex.coerceIn(0, 6)]
    fun weekdaySingle(dayOfWeekIndex: Int): String = weekdaySingleNames[dayOfWeekIndex.coerceIn(0, 6)]

    fun formatTime(hour: Int?, minute: Int?, use24Hour: Boolean = false): String {
        if (hour == null || minute == null) return "Anytime"
        return if (use24Hour) {
            String.format(Locale.US, "%02d:%02d", hour, minute)
        } else {
            val suffix = if (hour < 12) "AM" else "PM"
            val displayHour = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            String.format(Locale.US, "%d:%02d %s", displayHour, minute, suffix)
        }
    }

    fun formatRelativeTime(targetMillis: Long, nowMillis: Long): String {
        val diffMin = (targetMillis - nowMillis) / 60_000L
        return when {
            diffMin < -60 -> {
                val hrs = (-diffMin) / 60
                if (hrs < 24) "${hrs}h overdue" else "${hrs / 24}d overdue"
            }
            diffMin < -1 -> "${-diffMin}m overdue"
            diffMin in -1..1 -> "Right now"
            diffMin < 60 -> "In ${diffMin}m"
            diffMin < 24 * 60 -> {
                val hrs = diffMin / 60
                val remMin = diffMin % 60
                if (remMin == 0L) "In ${hrs}h" else "In ${hrs}h ${remMin}m"
            }
            else -> {
                val days = diffMin / (24 * 60)
                if (days == 1L) "Tomorrow" else "In ${days}d"
            }
        }
    }

    fun parseIsoDate(iso: String): Long? {
        val parts = iso.trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return daysFromCivil(y, m, d)
    }

    fun formatWeekdaysMask(mask: Int): String {
        if (mask == 0b1111111) return "Every day"
        if (mask == 0b0011111) return "Mon – Fri"
        if (mask == 0b1100000) return "Weekends"
        val labels = (0..6).filter { (mask and (1 shl it)) != 0 }.map { weekdayShortNames[it] }
        return if (labels.isEmpty()) "No days" else labels.joinToString(", ")
    }
}

object IconCatalog {
    data class IconOption(val key: String, val label: String, val icon: ImageVector)

    val allIcons: List<IconOption> = listOf(
        IconOption("fitness", "Workout", Icons.Rounded.FitnessCenter),
        IconOption("walk", "Walking", Icons.Rounded.DirectionsWalk),
        IconOption("run", "Running", Icons.Rounded.DirectionsRun),
        IconOption("yoga", "Yoga & Mind", Icons.Rounded.SelfImprovement),
        IconOption("medication", "Medication", Icons.Rounded.Medication),
        IconOption("healing", "Supplements", Icons.Rounded.Healing),
        IconOption("hair_care", "Hair Oil & Spa", Icons.Rounded.Spa),
        IconOption("shower", "Bath & Wash", Icons.Rounded.Shower),
        IconOption("skincare", "Personal Care", Icons.Rounded.FaceRetouchingNatural),
        IconOption("water", "Hydration", Icons.Rounded.WaterDrop),
        IconOption("drink", "Tea & Drink", Icons.Rounded.LocalDrink),
        IconOption("sleep", "Sleep", Icons.Rounded.Bedtime),
        IconOption("sun", "Morning", Icons.Rounded.WbSunny),
        IconOption("book", "Reading", Icons.Rounded.MenuBook),
        IconOption("heart", "Wellness", Icons.Rounded.Favorite),
        IconOption("work", "Focus", Icons.Rounded.WorkOutline),
        IconOption("spark", "Routine", Icons.Rounded.AutoAwesome),
        IconOption("star", "Custom", Icons.Rounded.Star)
    )

    fun resolve(key: String): ImageVector =
        allIcons.firstOrNull { it.key == key }?.icon ?: Icons.Rounded.AutoAwesome
}

object ColorPalette {
    val swatches: List<Long> = listOf(
        0xFF0F766E, // Deep Emerald Teal
        0xFF10B981, // Vibrant Emerald (Fitness)
        0xFF3B82F6, // Royal Cobalt (Medication)
        0xFFF59E0B, // Warm Amber (Hair Care)
        0xFFEC4899, // Rose Orchid (Personal Care)
        0xFF6366F1, // Indigo
        0xFF8B5CF6, // Violet
        0xFFF97316, // Tangerine Coral
        0xFFEF4444, // Crimson
        0xFF06B6D4, // Cyan
        0xFF84CC16, // Lime
        0xFF64748B, // Slate
        0xFF545863, // Charcoal
        0xFF00E8FC, // Electric Aqua
        0xFFF96E46, // Burnt Peach
        0xFFF9C846, // Tuscan Sun
        0xFFFFE3E3  // Soft Blush
    )

    fun colorFromArgb(argb: Long): Color = Color(argb)
}

data class ScheduledOccurrence(
    val activityId: Long,
    val activityName: String,
    val activityNotes: String,
    val categoryId: Long,
    val categoryName: String,
    val iconKey: String,
    val colorArgb: Long,
    val originalDateEpochDay: Long,
    val effectiveDateEpochDay: Long,
    val scheduledHour: Int?,
    val scheduledMinute: Int?,
    val effectiveHour: Int?,
    val effectiveMinute: Int?,
    val isFlexibleTime: Boolean,
    val displayStatus: DisplayOccurrenceStatus,
    val recordStatus: OccurrenceRecordStatus,
    val wasRescheduled: Boolean,
    val completedAtMillis: Long?,
    val effectiveTimestampMillis: Long,
    val activityStatus: ActivityStatus,
    val frequencySummary: String
) {
    val uniqueKey: String get() = "${activityId}_${originalDateEpochDay}"
}
