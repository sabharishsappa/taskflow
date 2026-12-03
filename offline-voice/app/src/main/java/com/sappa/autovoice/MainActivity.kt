package com.sappa.autovoice

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

  private lateinit var status: TextView
  private lateinit var enabled: Switch
  private lateinit var polish: Switch
  private val main = Handler(Looper.getMainLooper())
  private val ticker = object : Runnable {
    override fun run() {
      updateStatus()
      main.postDelayed(this, 1000)
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_main)
    status = findViewById(R.id.status)
    enabled = findViewById(R.id.enabled)

    enabled.isChecked = VoiceTyping.isEnabled(this)
    enabled.setOnCheckedChangeListener { _, on -> VoiceTyping.setEnabled(this, on) }
    polish = findViewById(R.id.polish)
    polish.isChecked = VoiceTyping.isPolishOn(this)
    polish.setOnCheckedChangeListener { _, on -> VoiceTyping.setPolishOn(this, on) }

    findViewById<View>(R.id.permissions).setOnClickListener { askPermissions() }
    findViewById<View>(R.id.restricted).setOnClickListener {
      startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
      )
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      findViewById<View>(R.id.restricted).visibility = View.GONE
      findViewById<View>(R.id.restricted_help).visibility = View.GONE
    }
    findViewById<View>(R.id.accessibility).setOnClickListener {
      startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    findViewById<View>(R.id.start).setOnClickListener {
      if (hasMic()) VoiceService.start(this) else askPermissions()
    }

    if (!hasMic()) askPermissions()
  }

  override fun onResume() {
    super.onResume()
    enabled.isChecked = VoiceTyping.isEnabled(this)
    // The app is on screen, so Android allows the microphone service to start now.
    if (hasMic() && VoiceTyping.service == null) VoiceService.start(this)
    main.post(ticker)
  }

  override fun onPause() {
    main.removeCallbacks(ticker)
    super.onPause()
  }

  override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
    super.onRequestPermissionsResult(code, permissions, results)
    if (hasMic() && VoiceTyping.service == null) VoiceService.start(this)
    updateStatus()
  }

  private fun hasMic() =
    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  private fun askPermissions() {
    val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      wanted += Manifest.permission.POST_NOTIFICATIONS
    }
    requestPermissions(wanted.toTypedArray(), 1)
  }

  private fun accessibilityOn(): Boolean {
    val me = ComponentName(this, TypingWatcherService::class.java).flattenToString()
    val list = Settings.Secure.getString(
      contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    return list.split(':').any { it.equals(me, ignoreCase = true) }
  }

  private fun updateStatus() {
    val mic = hasMic()
    val access = accessibilityOn()
    val service = VoiceTyping.service
    val lines = mutableListOf(
      (if (mic) "✓" else "✗") + " Microphone allowed",
      (if (access) "✓" else "✗") + " Accessibility turned on",
      (if (service != null) "✓" else "✗") + " Voice typing running",
    )
    if (service != null) lines += "\n" + service.status
    status.text = lines.joinToString("\n")
  }
}
