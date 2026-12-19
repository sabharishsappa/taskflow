package com.taskflow.app.web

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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.taskflow.app.R
import com.taskflow.app.TaskflowApp
import com.taskflow.app.notifications.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

/** Keeps the local web server running while web access is on, with a notification showing the address and PIN. */
class WebAccessService : Service() {
    private var server: WebServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Web access", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        val pin = pin(this)
        val url = address()
        val stop = PendingIntent.getService(this, 0, Intent(this, WebAccessService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF4F5BD5.toInt())
            .setContentTitle("Web access is on")
            .setContentText("${url ?: "Connect to Wi-Fi"} · PIN $pin")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Open ${url ?: "the address shown in Taskflow"} in a browser on the same Wi-Fi and enter PIN $pin."))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(NotificationHelper.openAppIntent(this, null))
            .addAction(0, "Stop", stop)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, n, type)
        if (server == null) {
            val s = WebServer(applicationContext, (application as TaskflowApp).container, PORT, pin)
            try { s.start(); server = s; _running.value = true } catch (e: Exception) { _error.value = e.message; stopSelf() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        server?.stop(); server = null
        _running.value = false
        super.onDestroy()
    }

    companion object {
        const val PORT = 8765
        private const val CHANNEL = "web_access"
        private const val NOTIFICATION_ID = 2_500_000
        private const val ACTION_STOP = "com.taskflow.app.action.STOP_WEB"
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()
        private val _error = MutableStateFlow<String?>(null)
        val error: StateFlow<String?> = _error.asStateFlow()

        fun address(): String? = WebServer.localAddress()?.let { "http://$it:$PORT" }

        fun pin(context: Context): String {
            val sp = context.getSharedPreferences("web_access", Context.MODE_PRIVATE)
            return sp.getString("pin", null) ?: newPin(context)
        }

        fun newPin(context: Context): String {
            val p = "%06d".format(SecureRandom().nextInt(1_000_000))
            context.getSharedPreferences("web_access", Context.MODE_PRIVATE).edit().putString("pin", p).commit()
            return p
        }

        fun start(context: Context) { _error.value = null; ContextCompat.startForegroundService(context, Intent(context, WebAccessService::class.java)) }
        fun stop(context: Context) { context.stopService(Intent(context, WebAccessService::class.java)) }
    }
}
