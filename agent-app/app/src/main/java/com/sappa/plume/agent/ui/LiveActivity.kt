package com.sappa.plume.agent.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.sappa.plume.agent.assistant.LiveService

/**
 * Shows nothing. Android gives the microphone only to a service that was started while the app was on
 * screen, so this is there for the moment it takes to start [LiveService].
 */
class LiveActivity : ComponentActivity() {
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() else finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
        else if (savedInstanceState == null) askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun begin() {
        LiveService.onStarted = { LiveService.onStarted = null; close() }
        try { ContextCompat.startForegroundService(this, Intent(this, LiveService::class.java)) } catch (e: Exception) { Log.w("PlumeAgent", "Live listening not started", e); close() }
        Handler(Looper.getMainLooper()).postDelayed({ close() }, 2000)
    }

    @Suppress("DEPRECATION")
    private fun close() { if (!isFinishing) { finish(); overridePendingTransition(0, 0) } }

    companion object {
        fun intent(c: Context): Intent = Intent(c, LiveActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    }
}
