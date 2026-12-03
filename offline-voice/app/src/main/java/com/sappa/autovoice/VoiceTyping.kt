package com.sappa.autovoice

import android.content.Context

/** Shared state between the app screen, the microphone service and the text-box watcher. */
object VoiceTyping {
  @Volatile var service: VoiceService? = null
  @Volatile var watcher: TypingWatcherService? = null

  private const val PREFS = "settings"
  private const val KEY_ENABLED = "enabled"

  /** The manual on/off switch. When off, nothing listens automatically. */
  fun isEnabled(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

  fun setEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
      .putBoolean(KEY_ENABLED, enabled).apply()
    service?.refreshNotification()
    watcher?.evaluate()
  }
}
