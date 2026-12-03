package com.sappa.autovoice

import android.content.Context

/** Shared state between the app screen, the microphone service and the text-box watcher. */
object VoiceTyping {
  @Volatile var service: VoiceService? = null
  @Volatile var watcher: TypingWatcherService? = null

  private const val PREFS = "settings"
  private const val KEY_ENABLED = "enabled"
  private const val KEY_POLISH = "polish"

  /** The manual on/off switch. When off, nothing listens automatically. */
  fun isEnabled(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

  fun setEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
      .putBoolean(KEY_ENABLED, enabled).apply()
    service?.refreshNotification()
    watcher?.evaluate()
  }

  /** Whether each phrase is cleaned up by the offline AI model after it is typed. */
  fun isPolishOn(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_POLISH, true)

  fun setPolishOn(context: Context, on: Boolean) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
      .putBoolean(KEY_POLISH, on).apply()
    service?.refreshNotification()
  }
}
