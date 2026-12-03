package com.sappa.autovoice

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Watches for a focused text box (works with any keyboard).
 *  - Text box focused: listen.
 *  - You type a key: stop listening; start again after [RESUME_AFTER_MS] without typing.
 *  - Text box loses focus, password box, or switched off: stop.
 */
class TypingWatcherService : AccessibilityService() {

  private val main = Handler(Looper.getMainLooper())
  private var currentField: String? = null
  private var lastInsertAt = 0L
  private var expectedText: String? = null
  private var askedToStart = false

  var isTypingPaused = false
    private set

  private val resume = Runnable {
    isTypingPaused = false
    evaluate()
  }

  override fun onServiceConnected() {
    super.onServiceConnected()
    VoiceTyping.watcher = this
    evaluate()
  }

  override fun onDestroy() {
    if (VoiceTyping.watcher === this) VoiceTyping.watcher = null
    VoiceTyping.service?.setWanted(false)
    super.onDestroy()
  }

  override fun onInterrupt() {
    VoiceTyping.service?.setWanted(false)
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent) {
    when (event.eventType) {
      AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> onTextChanged(event)
      else -> evaluate()
    }
  }

  private fun onTextChanged(event: AccessibilityEvent) {
    val now = SystemClock.uptimeMillis()
    val changed = event.text?.joinToString("") ?: ""
    // Our own insertion also fires this event; don't mistake it for you typing.
    if (now - lastInsertAt < 700 || (expectedText != null && changed == expectedText)) return
    expectedText = null
    isTypingPaused = true
    main.removeCallbacks(resume)
    main.postDelayed(resume, RESUME_AFTER_MS)
    evaluate()
  }

  /** Works out whether we should be listening right now and tells the microphone service. */
  fun evaluate() {
    val node = focusedTextBox()
    val key = node?.let { "${it.packageName}|${it.windowId}|${it.viewIdResourceName}|${it.hashCode()}" }
    if (key != currentField) {
      currentField = key
      // A new text box: start fresh, listening straight away.
      isTypingPaused = false
      main.removeCallbacks(resume)
    }
    val listen = node != null && !isTypingPaused && VoiceTyping.isEnabled(this)
    val service = VoiceTyping.service
    if (service != null) {
      service.setWanted(listen)
    } else if (listen && !askedToStart) {
      askedToStart = true
      showStartNotification()
    }
  }

  private fun focusedTextBox(): AccessibilityNodeInfo? {
    val node = findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return null
    if (!node.isEditable || node.isPassword) return null
    return node
  }

  private fun textOf(node: AccessibilityNodeInfo): String {
    val showingHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && node.isShowingHintText
    return if (showingHint) "" else node.text?.toString() ?: ""
  }

  /** Current contents of the focused text box, or null if there is none. */
  fun currentText(): String? = focusedTextBox()?.let { textOf(it) }

  /**
   * Puts recognised text at the cursor of the focused text box.
   * Returns the space that was put before it ("" or " "), or null if nothing was inserted.
   */
  fun insert(text: String): String? {
    val node = focusedTextBox() ?: return null
    val current = textOf(node)
    var start = node.textSelectionStart
    var end = node.textSelectionEnd
    if (start < 0 || start > current.length) start = current.length
    if (end < start || end > current.length) end = start
    val before = current.substring(0, start)
    val after = current.substring(end)
    val spaceBefore = if (before.isEmpty() || before.last().isWhitespace()) "" else " "
    val spaceAfter = if (after.isNotEmpty() && !after.first().isWhitespace()) " " else ""
    val newText = before + spaceBefore + text + spaceAfter + after
    val cursor = before.length + spaceBefore.length + text.length

    lastInsertAt = SystemClock.uptimeMillis()
    expectedText = newText
    val args = Bundle().apply {
      putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
    }
    if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
      val selection = Bundle().apply {
        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
      }
      node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
      return spaceBefore
    }
    // Some apps (often web pages) refuse direct text changes; paste instead.
    val clipboard = getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("Voice typing", spaceBefore + text))
    return if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) spaceBefore else null
  }

  /** Swaps the last occurrence of [old] in the focused text box for [new]. Keeps the cursor in place. */
  fun replaceLast(old: String, new: String): Boolean {
    val node = focusedTextBox() ?: return false
    val current = textOf(node)
    val at = current.lastIndexOf(old)
    if (at < 0) return false
    val newText = current.substring(0, at) + new + current.substring(at + old.length)
    var cursor = node.textSelectionEnd
    if (cursor < 0 || cursor > current.length) cursor = current.length
    cursor = when {
      cursor >= at + old.length -> cursor + new.length - old.length
      cursor > at -> at + new.length
      else -> cursor
    }
    lastInsertAt = SystemClock.uptimeMillis()
    expectedText = newText
    val args = Bundle().apply {
      putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
    }
    if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return false
    val selection = Bundle().apply {
      putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
      putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
    }
    node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
    return true
  }

  /**
   * Android won't let us switch the microphone on from the background, so if the voice
   * service isn't running (for example after a restart) we ask you to tap once.
   */
  private fun showStartNotification() {
    VoiceService.createChannel(this)
    val start = PendingIntent.getForegroundService(
      this, 10, Intent(this, VoiceService::class.java).setAction(VoiceService.ACTION_START),
      PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = Notification.Builder(this, VoiceService.CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notify)
      .setContentTitle("Tap to start auto voice typing")
      .setContentText("Needed once after the phone restarts or the app is closed.")
      .setContentIntent(start)
      .setAutoCancel(true)
      .build()
    getSystemService(NotificationManager::class.java).notify(START_NOTIFICATION_ID, notification)
  }

  fun clearStartPrompt() {
    askedToStart = false
    getSystemService(NotificationManager::class.java).cancel(START_NOTIFICATION_ID)
  }

  companion object {
    /** How long after your last keystroke listening starts again. */
    const val RESUME_AFTER_MS = 2000L
    private const val START_NOTIFICATION_ID = 2
  }
}
