package com.sappa.autovoice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask

/**
 * Foreground service that owns the microphone and the speech model.
 * Android only lets an app record in the background from a foreground service of type
 * "microphone" that was started while the app was on screen or from its notification.
 */
class VoiceService : Service() {

  private val main = Handler(Looper.getMainLooper())
  private var engine: SpeechEngine? = null
  private var loadError: String? = null

  /** True while the watcher says a text box is focused and you are not typing. */
  private var wanted = false
  var status: String = "Loading speech model…"
    private set

  private val screenOff = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = setWanted(false)
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createChannel(this)
    goForeground()
    VoiceTyping.service = this
    VoiceTyping.watcher?.clearStartPrompt()
    registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    Thread {
      try {
        val loaded = SpeechEngine(this) { text -> main.post { onPhrase(text) } }
        main.post {
          engine = loaded
          VoiceTyping.watcher?.evaluate()
          apply()
        }
      } catch (e: Throwable) {
        Log.e(TAG, "Model load failed", e)
        main.post {
          loadError = e.message ?: e.toString()
          apply()
        }
      }
      // Then get the AI clean-up model ready (slower, so speech works first).
      TextPolisher.prepare(this) { main.post { apply() } }
    }.start()
  }

  private val polishQueue = Executors.newSingleThreadExecutor()
  private var lastChunk: String? = null
  private var lastChunkAt = 0L

  /** A phrase was recognised: type it now, then swap in the cleaned-up version when ready. */
  private fun onPhrase(raw: String) {
    val watcher = VoiceTyping.watcher ?: return
    if (watcher.insert(raw) == null) return
    if (!VoiceTyping.isPolishOn(this) || !TextPolisher.isReady) return
    polishQueue.execute {
      // If you paused mid-sentence a moment ago, clean the previous phrase together with
      // this one so they can be joined back into one sentence.
      val target = runOnMain {
        val text = VoiceTyping.watcher?.currentText() ?: return@runOnMain null
        val previous = lastChunk
        val recent = SystemClock.uptimeMillis() - lastChunkAt < JOIN_WINDOW_MS
        val joined = previous?.let { if (it.endsWith(" ")) it + raw else "$it $raw" }
        when {
          previous != null && joined != null && recent && previous.length < 300 && text.contains(joined) -> joined
          text.contains(raw) -> raw
          else -> null
        }
      } ?: return@execute
      val cleaned = TextPolisher.polish(target)
      main.post {
        val result = if (cleaned != null && cleaned != target &&
          VoiceTyping.watcher?.replaceLast(target, cleaned) == true
        ) cleaned else target
        lastChunk = result
        lastChunkAt = SystemClock.uptimeMillis()
      }
    }
  }

  private fun <T> runOnMain(block: () -> T): T {
    val task = FutureTask(block)
    main.post(task)
    return task.get()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_TOGGLE -> VoiceTyping.setEnabled(this, !VoiceTyping.isEnabled(this))
      ACTION_QUIT -> {
        stopSelf()
        return START_NOT_STICKY
      }
      else -> VoiceTyping.watcher?.evaluate()
    }
    apply()
    return START_STICKY
  }

  override fun onDestroy() {
    VoiceTyping.service = null
    unregisterReceiver(screenOff)
    engine?.release()
    engine = null
    polishQueue.shutdown()
    super.onDestroy()
  }

  /** Called by the watcher: listen now, or don't. */
  fun setWanted(listen: Boolean) {
    wanted = listen
    apply()
  }

  private fun apply() {
    val e = engine
    val listen = wanted && VoiceTyping.isEnabled(this) && e != null &&
      checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    if (listen) e!!.start() else e?.stop()
    status = when {
      loadError != null -> "Speech model failed to load: $loadError"
      e == null -> "Loading speech model…"
      !VoiceTyping.isEnabled(this) -> "Turned off. Tap Turn on to listen in text boxes again."
      listen -> "Listening… speak now"
      VoiceTyping.watcher?.isTypingPaused == true -> "Paused while you type"
      else -> "Ready. Tap any text box and start speaking."
    } + if (VoiceTyping.isPolishOn(this)) "\n" + TextPolisher.state else ""
    refreshNotification()
  }

  fun refreshNotification() {
    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
  }

  private fun goForeground() {
    val notification = buildNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun buildNotification(): Notification {
    val enabled = VoiceTyping.isEnabled(this)
    val open = PendingIntent.getActivity(
      this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )
    val toggle = PendingIntent.getService(
      this, 1, Intent(this, VoiceService::class.java).setAction(ACTION_TOGGLE),
      PendingIntent.FLAG_IMMUTABLE,
    )
    val quit = PendingIntent.getService(
      this, 2, Intent(this, VoiceService::class.java).setAction(ACTION_QUIT),
      PendingIntent.FLAG_IMMUTABLE,
    )
    return Notification.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notify)
      .setContentTitle(if (enabled) "Auto voice typing is on" else "Auto voice typing is off")
      .setContentText(status)
      .setStyle(Notification.BigTextStyle().bigText(status))
      .setContentIntent(open)
      .setOngoing(true)
      .addAction(Notification.Action.Builder(null, if (enabled) "Turn off" else "Turn on", toggle).build())
      .addAction(Notification.Action.Builder(null, "Quit", quit).build())
      .build()
  }

  companion object {
    private const val TAG = "VoiceService"
    const val CHANNEL_ID = "voice"
    const val NOTIFICATION_ID = 1
    const val ACTION_TOGGLE = "toggle"
    const val ACTION_QUIT = "quit"
    const val ACTION_START = "start"
    /** Phrases closer together than this may be cleaned up together. */
    private const val JOIN_WINDOW_MS = 4000L

    fun createChannel(context: Context) {
      val channel = NotificationChannel(CHANNEL_ID, "Voice typing", NotificationManager.IMPORTANCE_LOW)
      context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Must be called while the app is on screen (or from a notification tap). */
    fun start(context: Context) {
      context.startForegroundService(
        Intent(context, VoiceService::class.java).setAction(ACTION_START),
      )
    }
  }
}
