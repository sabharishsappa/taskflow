package com.sappa.plume.bubble

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.sappa.plume.R
import com.sappa.plume.data.Prefs
import com.sappa.plume.dictation.Dictation
import com.sappa.plume.settings.SettingsActivity
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps Plume Voice ready to listen from any app. Android only lets an app use the microphone in
 * the background from a "microphone" foreground service that was started while the app was on
 * screen, so this service is started from the app (or for a split second from [StartMicActivity]).
 * It does nothing until you tap the bubble; it shows a quiet notification with a Speak button.
 */
class MicService : Service() {
    private val scope = MainScope()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Dictation.init(this)
        if (!goForeground()) { stopSelf(); return }
        running = true
        scope.launch { Dictation.state.collect { refresh() } }
    }

    private fun goForeground(): Boolean = try {
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(ID, notification())
        true
    } catch (e: Exception) {
        Log.w("PlumeVoice", "Couldn't start the microphone service: ${e.message}")
        false
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> Dictation.toggle(this)
            ACTION_STOP -> { Dictation.stop(); Prefs(this).put(Prefs.BUBBLE_ON, false); stopSelf() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        Dictation.release()
        super.onDestroy()
    }

    private fun refresh() {
        if (!running) return
        getSystemService(NotificationManager::class.java)?.notify(ID, notification())
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ready to listen", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while the Plume Voice bubble is ready"; setShowBadge(false)
            })
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, SettingsActivity::class.java), flags)
        val toggle = PendingIntent.getService(this, 1, Intent(this, MicService::class.java).setAction(ACTION_TOGGLE), flags)
        val off = PendingIntent.getService(this, 2, Intent(this, MicService::class.java).setAction(ACTION_STOP), flags)
        val listening = Dictation.isActive
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(if (listening) "Listening…" else "Plume Voice is ready")
            .setContentText(if (listening) "Tap Stop when you're done" else "Tap the bubble in any app and speak")
            .setContentIntent(open)
            .setOngoing(true)
            .setColor(0xFF4F5BD5.toInt())
            .addAction(Notification.Action.Builder(null, if (listening) "Stop" else "Speak", toggle).build())
            .addAction(Notification.Action.Builder(null, "Turn off", off).build())
            .build()
    }

    companion object {
        private const val ID = 7
        private const val CHANNEL = "ready"
        const val ACTION_TOGGLE = "com.sappa.plume.TOGGLE"
        const val ACTION_STOP = "com.sappa.plume.STOP"
        @Volatile var running = false
            private set

        fun hasMic(context: Context) =
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        /** Starts the service from a screen of this app (allowed to use the mic from then on). */
        fun startFromApp(context: Context): Boolean {
            if (running) return true
            if (!hasMic(context)) return false
            return try {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(Intent(context, MicService::class.java))
                else context.startService(Intent(context, MicService::class.java))
                true
            } catch (e: Exception) { false }
        }

        /** Runs [then] once the service is ready, briefly opening [StartMicActivity] if it isn't running. */
        fun ensure(context: Context, toggle: Boolean) {
            if (running) { if (toggle) Dictation.toggle(context); return }
            if (!hasMic(context)) { Dictation.start(context); return } // asks for the permission
            context.startActivity(Intent(context, StartMicActivity::class.java)
                .putExtra(StartMicActivity.EXTRA_TOGGLE, toggle)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
        }
    }
}

/**
 * Invisible screen that is open for a split second after a restart of the phone, so that the
 * microphone service can start (Android only allows that while one of the app's screens is showing).
 */
class StartMicActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
        val toggle = intent.getBooleanExtra(EXTRA_TOGGLE, false)
        MicService.startFromApp(this)
        val started = System.currentTimeMillis()
        main.post(object : Runnable {
            override fun run() {
                if (MicService.running || System.currentTimeMillis() - started > 2500) {
                    finish(); overridePendingTransition(0, 0)
                    if (MicService.running && toggle) main.postDelayed({ Dictation.start(applicationContext) }, 250)
                } else main.postDelayed(this, 40)
            }
        })
    }

    companion object { const val EXTRA_TOGGLE = "toggle" }
}
