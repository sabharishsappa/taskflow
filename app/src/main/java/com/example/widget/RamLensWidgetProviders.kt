package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.model.Formatters
import com.example.system.BatteryCollector
import com.example.system.CpuThermalCollector
import com.example.system.NetworkCollector
import com.example.system.RamCollector
import com.example.system.StorageCollector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RamLensCompactWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateCompactWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_COMPACT) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(
                ComponentName(context, RamLensCompactWidgetProvider::class.java)
            )
            onUpdate(context, mgr, ids)
        }
    }

    companion object {
        const val ACTION_REFRESH_COMPACT = "com.example.widget.ACTION_REFRESH_COMPACT"

        fun updateCompactWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val ram = RamCollector(context).collect()
            val battery = BatteryCollector(context).collect()
            val storage = StorageCollector(context).collect(includeAppBreakdown = false)

            val views = RemoteViews(context.packageName, R.layout.widget_ram_lens_compact)
            val pctInt = ram.utilizationPercent.toInt().coerceIn(0, 100)
            views.setTextViewText(R.id.widget_compact_ram_pct, "$pctInt%")
            views.setTextViewText(
                R.id.widget_compact_ram_detail,
                "${Formatters.formatBytes(ram.usedBytes)} / ${Formatters.formatBytes(ram.totalBytes)}"
            )
            views.setProgressBar(R.id.widget_compact_ram_bar, 100, pctInt, false)
            views.setTextViewText(
                R.id.widget_compact_footer,
                "Bat ${battery.percentage}% · ${Formatters.formatTemp(battery.temperatureCelsius)} · ${Formatters.formatBytes(storage.availableBytes)} free"
            )

            val launchPending = PendingIntent.getActivity(
                context,
                appWidgetId,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_compact_root, launchPending)

            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId + 1000,
                Intent(context, RamLensCompactWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH_COMPACT
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_compact_refresh, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

class RamLensDashboardWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateDashboardWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_DASHBOARD) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(
                ComponentName(context, RamLensDashboardWidgetProvider::class.java)
            )
            onUpdate(context, mgr, ids)
        }
    }

    companion object {
        const val ACTION_REFRESH_DASHBOARD = "com.example.widget.ACTION_REFRESH_DASHBOARD"

        fun updateDashboardWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val ram = RamCollector(context).collect()
            val battery = BatteryCollector(context).collect()
            val storage = StorageCollector(context).collect(includeAppBreakdown = false)
            val cpu = CpuThermalCollector(context).collect(battery.temperatureCelsius)
            val net = NetworkCollector(context).collect(includePerAppStats = false)

            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val views = RemoteViews(context.packageName, R.layout.widget_ram_lens_dashboard)
            views.setTextViewText(R.id.widget_dash_updated, "Synced $timeStr")
            views.setTextViewText(R.id.widget_dash_ram_val, Formatters.formatPercent(ram.utilizationPercent))
            views.setTextViewText(
                R.id.widget_dash_ram_sub,
                "${Formatters.formatBytes(ram.usedBytes)} / ${Formatters.formatBytes(ram.totalBytes)}"
            )
            views.setTextViewText(R.id.widget_dash_bat_val, "${battery.percentage}%")
            views.setTextViewText(
                R.id.widget_dash_bat_sub,
                "${battery.statusLabel} · ${Formatters.formatTemp(battery.temperatureCelsius)}"
            )
            views.setTextViewText(R.id.widget_dash_sto_val, Formatters.formatPercent(storage.utilizationPercent))
            views.setTextViewText(
                R.id.widget_dash_sto_sub,
                "${Formatters.formatBytes(storage.availableBytes)} free"
            )
            views.setTextViewText(R.id.widget_dash_therm_val, cpu.thermalStatusLabel)
            views.setTextViewText(R.id.widget_dash_net_sub, net.connectionType)

            val launchPending = PendingIntent.getActivity(
                context,
                appWidgetId + 2000,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_dashboard_root, launchPending)

            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId + 3000,
                Intent(context, RamLensDashboardWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH_DASHBOARD
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_dash_refresh, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

object WidgetPinHelper {
    fun requestPinWidget(context: Context, providerClass: Class<out AppWidgetProvider>): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(context, providerClass)
        return mgr.requestPinAppWidget(provider, null, null)
    }

    fun updateAllActiveWidgets(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val compactIds = mgr.getAppWidgetIds(
            ComponentName(context, RamLensCompactWidgetProvider::class.java)
        )
        compactIds.forEach { RamLensCompactWidgetProvider.updateCompactWidget(context, mgr, it) }

        val dashIds = mgr.getAppWidgetIds(
            ComponentName(context, RamLensDashboardWidgetProvider::class.java)
        )
        dashIds.forEach { RamLensDashboardWidgetProvider.updateDashboardWidget(context, mgr, it) }
    }
}
