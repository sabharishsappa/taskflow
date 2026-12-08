package com.sappa.ramlens

import android.content.Context
import android.content.SharedPreferences

/** User settings. Only display preferences are stored; no usage data is ever written. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var notificationEnabled: Boolean
        get() = sp.getBoolean("notif_enabled", true)
        set(v) = sp.edit().putBoolean("notif_enabled", v).apply()

    /** Seconds between notification refreshes: 5, 10, 15, 30 or 60. */
    var intervalSec: Int
        get() = sp.getInt("interval", 10).let { if (it in INTERVALS) it else 10 }
        set(v) = sp.edit().putInt("interval", v).apply()

    var detailedLayout: Boolean
        get() = sp.getBoolean("detailed", true)
        set(v) = sp.edit().putBoolean("detailed", v).apply()

    var unitGb: Boolean
        get() = sp.getBoolean("unit_gb", true)
        set(v) = sp.edit().putBoolean("unit_gb", v).apply()

    var showAppNames: Boolean
        get() = sp.getBoolean("show_names", true)
        set(v) = sp.edit().putBoolean("show_names", v).apply()

    var showAvailable: Boolean
        get() = sp.getBoolean("show_avail", true)
        set(v) = sp.edit().putBoolean("show_avail", v).apply()

    var statusPercent: Boolean
        get() = sp.getBoolean("status_pct", true)
        set(v) = sp.edit().putBoolean("status_pct", v).apply()

    /** 0 = minimum, 1 = low (silent, default), 2 = default. */
    var priority: Int
        get() = sp.getInt("priority", 1).coerceIn(0, 2)
        set(v) = sp.edit().putInt("priority", v).apply()

    /** 0 = show everything on lock screen, 1 = hide details, 2 = hide completely. */
    var lockVisibility: Int
        get() = sp.getInt("lock_vis", 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt("lock_vis", v).apply()

    /** 0 = follow system, 1 = light, 2 = dark. */
    var theme: Int
        get() = sp.getInt("theme", 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt("theme", v).apply()

    companion object {
        val INTERVALS = intArrayOf(5, 10, 15, 30, 60)
    }
}
