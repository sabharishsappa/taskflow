package com.sappa.plume.bubble

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sappa.plume.R
import com.sappa.plume.dictation.Dictation
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Quick settings tile: pull down the shade and tap "Speak" to dictate into the text box you were in. */
class VoiceTileService : TileService() {
    private var scope = MainScope()

    override fun onStartListening() {
        super.onStartListening()
        Dictation.init(this)
        scope.cancel(); scope = MainScope()
        scope.launch { Dictation.state.collect { update() } }
    }

    override fun onStopListening() {
        scope.cancel()
        super.onStopListening()
    }

    private fun update() {
        val t = qsTile ?: return
        val on = Dictation.isActive
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = if (on) "Listening" else "Speak"
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = "Plume Voice"
        t.icon = Icon.createWithResource(this, R.drawable.ic_mic)
        t.updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (MicService.running) {
            Dictation.toggle(this)
            // Close the shade so the words go into the app underneath.
            if (Dictation.isActive) collapse()
            return
        }
        collapse()
    }

    @Suppress("DEPRECATION")
    private fun collapse() {
        val i = Intent(this, StartMicActivity::class.java).putExtra(StartMicActivity.EXTRA_TOGGLE, !Dictation.isActive)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else startActivityAndCollapse(i)
    }
}
