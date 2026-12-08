package com.sappa.ramlens

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager

/**
 * Foreground service that keeps the RAM notification live. It refreshes on a background thread at the chosen
 * interval, pauses completely while the screen is off, and only re-posts the notification when what it shows
 * actually changed.
 */
class MonitorService : Service() {
    private lateinit var worker: HandlerThread
    private lateinit var handler: Handler
    private lateinit var prefs: Prefs
    private var lastSignature: String? = null
    private var screenOn = true
    @Volatile private var forceAppsNext = false

    private val tick = object : Runnable {
        override fun run() {
            refresh(forceApps = forceAppsNext)
            forceAppsNext = false
            if (screenOn) handler.postDelayed(this, prefs.intervalSec * 1000L)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { screenOn = false; handler.removeCallbacks(tick) }
                Intent.ACTION_SCREEN_ON -> { screenOn = true; handler.removeCallbacks(tick); handler.post(tick) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        worker = HandlerThread("ram-monitor", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        handler = Handler(worker.looper)
        screenOn = getSystemService(PowerManager::class.java).isInteractive
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !prefs.notificationEnabled) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        // Must call startForeground promptly on every start, so post a cheap memory-only notification first.
        val first = NotificationFactory.build(this, Monitor.quick(this), prefs)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NotificationFactory.ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NotificationFactory.ID, first)
            }
        } catch (e: Exception) {
            // Android refused a foreground start (for example from the background on Android 12+). Stop cleanly.
            stopSelf()
            return START_NOT_STICKY
        }
        lastSignature = null
        if (intent?.action == ACTION_REFRESH || intent?.action == null || intent.action == ACTION_RECONFIGURE) forceAppsNext = true
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    private fun refresh(forceApps: Boolean) {
        try {
            val snap = Monitor.collect(this, forceApps, prefs.intervalSec * 1000L)
            val sig = NotificationFactory.signature(this, snap, prefs)
            if (sig == lastSignature) return
            lastSignature = sig
            getSystemService(NotificationManager::class.java)
                .notify(NotificationFactory.ID, NotificationFactory.build(this, snap, prefs))
        } catch (e: Exception) {
            // Never crash the monitor on a transient read failure; the next tick retries.
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        handler.removeCallbacksAndMessages(null)
        worker.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_REFRESH = "com.sappa.ramlens.REFRESH"
        const val ACTION_RECONFIGURE = "com.sappa.ramlens.RECONFIGURE"
        const val ACTION_DISMISSED = "com.sappa.ramlens.DISMISSED"
        const val ACTION_STOP = "com.sappa.ramlens.STOP"

        /** Starts or updates the monitor according to settings. Safe to call from the foreground UI. */
        fun sync(context: Context, action: String = ACTION_RECONFIGURE) {
            val prefs = Prefs(context)
            val i = Intent(context, MonitorService::class.java).setAction(action)
            try {
                if (prefs.notificationEnabled) context.startForegroundService(i)
                else context.stopService(Intent(context, MonitorService::class.java))
            } catch (e: Exception) {
                // Background start not allowed right now; it will start next time the app is opened or on boot.
            }
        }
    }
}
