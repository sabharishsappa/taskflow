package com.taskflow.app.voice

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.taskflow.app.R

fun voiceIntent(context: Context): Intent =
    Intent(context, VoiceCaptureActivity::class.java).setAction(VoiceCaptureActivity.ACTION)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

/** Long-press the app icon: "Add task by voice". */
fun publishVoiceShortcut(context: Context) {
    runCatching {
        val s = ShortcutInfoCompat.Builder(context, "voice_task")
            .setShortLabel("Voice task").setLongLabel("Add task by voice")
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_mic))
            .setIntent(voiceIntent(context))
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, s)
    }
}

/** Quick settings tile: pull down the shade, tap "Voice task". */
class VoiceTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = voiceIntent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/** Home-screen widget with one button that starts voice capture. */
class VoiceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pi = PendingIntent.getActivity(context, 1, voiceIntent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_voice).apply { setOnClickPendingIntent(R.id.widget_root, pi) }
            manager.updateAppWidget(id, views)
        }
    }
}
