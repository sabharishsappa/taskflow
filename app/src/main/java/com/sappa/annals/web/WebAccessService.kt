package com.sappa.annals.web

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.sappa.annals.AnnalsApp
import com.sappa.annals.MainActivity
import com.sappa.annals.R

/** Keeps the local web server alive while it is on, with an ongoing "tap to stop" notification. */
class WebAccessService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            WebAccess.stopServer()
            stopSelf()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Web access", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shown while your journal can be opened from a browser on this Wi-Fi"
        })
        val open = PendingIntent.getActivity(
            this, 41, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "webaccess"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(this, 42, Intent(this, WebAccessService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_annals)
            .setContentTitle("Web access is on")
            .setContentText("Your journal can be opened from this Wi-Fi. Stops when idle.")
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (!WebAccess.startServer(application as AnnalsApp)) stopSelf()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        WebAccess.stopServer()
        stopSelf()
    }

    override fun onDestroy() {
        WebAccess.stopServer()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "web_access"
        const val NOTIFICATION_ID = 7310
        const val ACTION_STOP = "com.sappa.annals.web.STOP"
    }
}
