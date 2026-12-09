package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RamLensApplication
import com.example.data.LiveTelemetryBundle
import com.example.data.local.NotificationLayoutStyle
import com.example.data.local.UserPreferences
import com.example.model.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SystemMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch {
                val repo = (application as RamLensApplication).telemetryRepository
                repo.preferencesRepository.setNotificationEnabled(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val initialNotification = buildPlaceholderNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val repo = (application as RamLensApplication).telemetryRepository
            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            while (isActive) {
                val prefs = repo.preferencesRepository.preferences.first()
                if (!prefs.persistentNotificationEnabled) {
                    stopSelf()
                    break
                }
                val bundle = repo.sampleLiveTelemetry(
                    persistIfDue = true,
                    minPersistIntervalMs = 30_000L
                )
                val notification = buildTelemetryNotification(bundle, prefs)
                notificationManager.notify(NOTIFICATION_ID, notification)

                val delaySec = prefs.refreshIntervalSeconds.coerceIn(2, 30)
                delay(delaySec * 1000L)
            }
        }
    }

    private fun buildPlaceholderNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ram_lens)
            .setContentTitle(getString(R.string.notif_title_compact))
            .setContentText("Reading local system telemetry...")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun buildTelemetryNotification(
        bundle: LiveTelemetryBundle,
        prefs: UserPreferences
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SystemMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val compactParts = mutableListOf<String>()
        val expandedLines = mutableListOf<String>()

        if (prefs.notifShowRam) {
            val pct = Formatters.formatPercent(bundle.ram.utilizationPercent)
            compactParts.add("RAM $pct")
            val ramDetail = if (prefs.notifShowRamDetails) {
                " (${Formatters.formatBytes(bundle.ram.usedBytes)} / ${Formatters.formatBytes(bundle.ram.totalBytes)})"
            } else {
                ""
            }
            expandedLines.add("RAM: $pct$ramDetail")
        }
        if (prefs.notifShowBattery) {
            val tempSuffix = if (prefs.notifShowBatteryTemp) {
                " · ${Formatters.formatTemp(bundle.battery.temperatureCelsius)}"
            } else {
                ""
            }
            compactParts.add("Bat ${bundle.battery.percentage}%$tempSuffix")
            expandedLines.add(
                "Battery: ${bundle.battery.percentage}% · ${bundle.battery.statusLabel}$tempSuffix · ${bundle.battery.voltageMv} mV"
            )
        } else if (prefs.notifShowBatteryTemp) {
            val temp = Formatters.formatTemp(bundle.battery.temperatureCelsius)
            compactParts.add(temp)
            expandedLines.add("Battery Temp: $temp")
        }
        if (prefs.notifShowNetwork) {
            val down = Formatters.formatSpeed(bundle.network.downloadBytesPerSec)
            val up = Formatters.formatSpeed(bundle.network.uploadBytesPerSec)
            compactParts.add("↓$down")
            expandedLines.add(
                "Network (${bundle.network.connectionType}): ↓ $down · ↑ $up"
            )
        }
        if (prefs.notifShowCpu) {
            val cpuText = bundle.cpuThermal.cpuUtilizationPercent?.let {
                Formatters.formatPercent(it)
            } ?: bundle.cpuThermal.thermalStatusLabel
            compactParts.add("CPU $cpuText")
            expandedLines.add(
                "CPU & Thermal: ${bundle.cpuThermal.cpuUtilizationPercent?.let { Formatters.formatPercent(it) } ?: "OS Restricted"} · ${bundle.cpuThermal.thermalStatusLabel}"
            )
        }
        if (prefs.notifShowStorage) {
            val free = Formatters.formatBytes(bundle.storage.availableBytes)
            compactParts.add("Free $free")
            expandedLines.add(
                "Storage: ${Formatters.formatPercent(bundle.storage.utilizationPercent)} used · $free free"
            )
        }
        if (prefs.notifShowScreenTime) {
            val usageCollector = com.example.system.UsageCollector(this)
            val todayUsage = usageCollector.collect(com.example.model.UsageDateFilter.TODAY)
            if (todayUsage.hasPermission) {
                val st = Formatters.formatDurationCompact(todayUsage.totalScreenTimeMillis)
                compactParts.add("Screen $st")
                expandedLines.add("Screen Time Today: $st (${todayUsage.totalLaunches} launches)")
            } else {
                expandedLines.add("Screen Time: Grant Usage Access to show")
            }
        }

        if (compactParts.isEmpty()) {
            val pct = Formatters.formatPercent(bundle.ram.utilizationPercent)
            compactParts.add("RAM $pct")
            expandedLines.add("RAM: $pct (${Formatters.formatBytes(bundle.ram.usedBytes)} / ${Formatters.formatBytes(bundle.ram.totalBytes)})")
        }

        val compactSummary = compactParts.joinToString(" · ")
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ram_lens)
            .setContentTitle(
                if (prefs.notificationLayoutStyle == NotificationLayoutStyle.COMPACT) compactSummary
                else "DevicePulse · ${bundle.cpuThermal.thermalStatusLabel}"
            )
            .setContentText(
                if (prefs.notificationLayoutStyle == NotificationLayoutStyle.COMPACT) {
                    "Offline local monitor · ${prefs.refreshIntervalSeconds}s cadence"
                } else {
                    compactSummary
                }
            )
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .addAction(0, getString(R.string.notif_action_stop), stopPending)

        if (prefs.notificationLayoutStyle == NotificationLayoutStyle.EXPANDED) {
            val inbox = NotificationCompat.InboxStyle()
                .setBigContentTitle("DevicePulse Live Telemetry")
                .setSummaryText("100% Offline · ${prefs.refreshIntervalSeconds}s refresh")
            expandedLines.forEach { inbox.addLine(it) }
            builder.setStyle(inbox)
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "ram_lens_live_monitor"
        const val NOTIFICATION_ID = 1042
        const val ACTION_STOP = "com.example.action.STOP_SYSTEM_MONITOR"

        fun startOrUpdate(context: Context) {
            val intent = Intent(context, SystemMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, SystemMonitorService::class.java)
            context.stopService(intent)
        }
    }
}
