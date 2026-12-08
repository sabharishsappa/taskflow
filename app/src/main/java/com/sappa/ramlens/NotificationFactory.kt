package com.sappa.ramlens

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.sappa.ramlens.ui.MainActivity

object NotificationFactory {
    const val ID = 41
    private val CHANNELS = arrayOf("ram_min", "ram_low", "ram_default")
    private val NAMES = arrayOf("RAM monitor (minimal)", "RAM monitor (silent)", "RAM monitor (standard)")
    private val IMPORTANCE = intArrayOf(
        NotificationManager.IMPORTANCE_MIN, NotificationManager.IMPORTANCE_LOW, NotificationManager.IMPORTANCE_DEFAULT,
    )

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        for (i in CHANNELS.indices) {
            val ch = NotificationChannel(CHANNELS[i], NAMES[i], IMPORTANCE[i]).apply {
                description = "Live RAM usage with a segmented memory bar"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
                enableLights(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun isNight(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Text that decides whether a refresh is worth re-posting; avoids pointless notification updates. */
    fun signature(context: Context, s: Snapshot, prefs: Prefs): String {
        val m = s.mem
        val sb = StringBuilder()
        sb.append(Fmt.size(m.usedBytes, prefs.unitGb)).append('|').append(Fmt.size(m.availBytes, prefs.unitGb))
        sb.append('|').append(Math.round(m.usedFraction * 100))
        if (s.appsAvailable) for (a in s.apps.take(5)) sb.append('|').append(a.key).append(a.bytes / (8L shl 20))
        sb.append('|').append(s.access)
        sb.append('|').append(prefs.detailedLayout).append(prefs.showAppNames).append(prefs.showAvailable)
            .append(prefs.statusPercent).append(prefs.priority).append(prefs.lockVisibility).append(prefs.unitGb)
        sb.append('|').append(isNight(context))
        return sb.toString()
    }

    fun build(context: Context, s: Snapshot, prefs: Prefs): Notification {
        val m = s.mem
        val gb = prefs.unitGb
        val pct = Math.round(m.usedFraction * 100).toInt()
        val dm = context.resources.displayMetrics
        val night = isNight(context)
        val availColor = if (night) 0xFF5A616C.toInt() else AppCatalog.AVAIL_LIGHT
        val segs = Monitor.segments(s, 4)

        val title = "Used ${Fmt.size(m.usedBytes, gb)} of ${Fmt.size(m.totalBytes, true)}"
        val summary = buildString {
            append("Total ").append(Fmt.size(m.installedBytes, true))
            append("  |  Used ").append(Fmt.size(m.usedBytes, gb))
            if (prefs.showAvailable) append("  |  Available ").append(Fmt.size(m.availBytes, gb))
        }

        val barW = (dm.widthPixels * 0.86f).toInt()
        val small = BarRenderer.bitmap(barW, (10 * dm.density).toInt(), segs, m.totalBytes, availColor, 1.5f * dm.density)
        val big = BarRenderer.bitmap(barW, (14 * dm.density).toInt(), segs, m.totalBytes, availColor, 2f * dm.density)

        val collapsed = RemoteViews(context.packageName, R.layout.notif_collapsed).apply {
            setTextViewText(R.id.n_title, if (prefs.showAvailable) "$title · ${Fmt.size(m.availBytes, gb)} free" else title)
            setTextViewText(R.id.n_percent, "$pct%")
            setImageViewBitmap(R.id.n_bar, small)
        }
        val expanded = RemoteViews(context.packageName, R.layout.notif_expanded).apply {
            setTextViewText(R.id.n_title, title)
            setTextViewText(R.id.n_percent, "$pct%")
            setImageViewBitmap(R.id.n_bar, big)
            setTextViewText(R.id.n_summary, summary)
            val legend = if (prefs.detailedLayout && prefs.showAppNames) segs else emptyList()
            for (i in 0 until 5) {
                val row = intArrayOf(R.id.n_row0, R.id.n_row1, R.id.n_row2, R.id.n_row3, R.id.n_row4)[i]
                val dot = intArrayOf(R.id.n_dot0, R.id.n_dot1, R.id.n_dot2, R.id.n_dot3, R.id.n_dot4)[i]
                val name = intArrayOf(R.id.n_name0, R.id.n_name1, R.id.n_name2, R.id.n_name3, R.id.n_name4)[i]
                val value = intArrayOf(R.id.n_val0, R.id.n_val1, R.id.n_val2, R.id.n_val3, R.id.n_val4)[i]
                val seg = legend.getOrNull(i)
                if (seg == null) {
                    setViewVisibility(row, View.GONE)
                } else {
                    setViewVisibility(row, View.VISIBLE)
                    setInt(dot, "setColorFilter", seg.color)
                    setTextViewText(name, seg.label)
                    setTextViewText(value, "${Fmt.mb(seg.bytes)}  ·  ${Fmt.pct1(seg.bytes.toDouble() / m.totalBytes)}")
                }
            }
            setViewVisibility(R.id.n_legend, if (legend.isEmpty()) View.GONE else View.VISIBLE)
            val note = when {
                s.appsAvailable && s.apps.any { it.isRss } -> "App figures: Android's last RSS reading (includes shared memory)"
                s.appsAvailable -> "App figures: Android's last PSS measurement per app"
                prefs.detailedLayout -> "Per-app RAM is restricted by Android · tap to unlock"
                else -> null
            }
            if (note == null) setViewVisibility(R.id.n_note, View.GONE)
            else { setViewVisibility(R.id.n_note, View.VISIBLE); setTextViewText(R.id.n_note, note) }
        }

        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val refresh = PendingIntent.getForegroundService(
            context, 1, Intent(context, MonitorService::class.java).setAction(MonitorService.ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val repost = PendingIntent.getForegroundService(
            context, 2, Intent(context, MonitorService::class.java).setAction(MonitorService.ACTION_DISMISSED),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val smallIcon = if (prefs.statusPercent)
            Icon.createWithBitmap(BarRenderer.percentIcon((24 * dm.density).toInt(), pct))
        else Icon.createWithResource(context, R.drawable.ic_stat_ram)

        val visibility = when (prefs.lockVisibility) {
            1 -> Notification.VISIBILITY_PRIVATE
            2 -> Notification.VISIBILITY_SECRET
            else -> Notification.VISIBILITY_PUBLIC
        }
        val channel = CHANNELS[prefs.priority]

        val publicVersion = Notification.Builder(context, channel)
            .setSmallIcon(Icon.createWithResource(context, R.drawable.ic_stat_ram))
            .setContentTitle("RAM Lens")
            .setContentText("Monitoring memory")
            .build()

        val b = Notification.Builder(context, channel)
            .setSmallIcon(smallIcon)
            .setContentTitle("$pct% RAM used")
            .setContentText(summary)
            .setCustomContentView(collapsed)
            .setCustomBigContentView(expanded)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setLocalOnly(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setColor(0xFF5B7CFA.toInt())
            .setVisibility(visibility)
            .setPublicVersion(publicVersion)
            .setContentIntent(open)
            .setDeleteIntent(repost)
            .addAction(Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_refresh), "Refresh", refresh).build())
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return b.build()
    }
}
