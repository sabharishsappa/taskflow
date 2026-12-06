package com.example

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import kotlin.math.hypot

/**
 * Foreground microphone service (foregroundServiceType="microphone") that hosts:
 * 1. The draggable TYPE_APPLICATION_OVERLAY floating status/toggle pill.
 * 2. Offline speech recognition via [SpeechEngine] (Moonshine + voice activity detection).
 * 3. Optional offline AI clean-up of each phrase via [TextPolisher] (Qwen 2.5 1.5B, llama.cpp).
 * Nothing leaves the phone.
 */
class VoiceForegroundService : Service(), DictationStateManager.ForegroundServiceBridge {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var prefsManager: PrefsManager
    @Volatile
    private var engine: SpeechEngine? = null
    private val polishQueue = Executors.newSingleThreadExecutor()
    private var lastChunk: String? = null
    private var lastChunkAt = 0L
    private lateinit var windowManager: WindowManager
    private lateinit var notificationManager: NotificationManager

    private var overlayView: LinearLayout? = null
    private var overlayDot: View? = null
    private var overlayIcon: ImageView? = null
    private var overlayLabel: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    @Volatile
    private var autoListenEnabled: Boolean = true

    @Volatile
    private var isPausedForTyping: Boolean = false


    override fun onCreate() {
        super.onCreate()
        prefsManager = PrefsManager(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        autoListenEnabled = prefsManager.isAutoListenEnabled()
        DictationStateManager.updateAutoListenEnabled(autoListenEnabled)

        loadOfflineModels()

        createNotificationChannel()
    }

    @Volatile
    private var loadGeneration = 0

    /** Loads the chosen speech model, then (first time only) the AI clean-up model. */
    private fun loadOfflineModels() {
        loadSpeechModel {
            TextPolisher.prepare(this) {
                DictationStateManager.updateCleanupStatus(TextPolisher.state)
            }
        }
    }

    private fun loadSpeechModel(afterwards: () -> Unit = {}) {
        val generation = ++loadGeneration
        val model = SpeechModels.byId(prefsManager.getSpeechModelId()).let {
            if (SpeechModels.isInstalled(this, it)) it else SpeechModels.byId(SpeechModels.DEFAULT_ID)
        }
        val language = prefsManager.getWhisperLanguage()
        DictationStateManager.updateEngineStatus("Loading ${model.name}…")
        Thread {
            try {
                val loaded = SpeechEngine(
                    this,
                    model,
                    language,
                    onText = { text -> serviceScope.launch { onPhrase(text) } },
                    onLevel = { level -> DictationStateManager.updateRmsLevel(level) },
                )
                serviceScope.launch {
                    if (generation != loadGeneration) {
                        Thread { loaded.release() }.start()
                        return@launch
                    }
                    engine = loaded
                    DictationStateManager.updateEngineStatus("${model.name} ready")
                    if (autoListenEnabled && !isPausedForTyping &&
                        DictationStateManager.isEditableNodeFocusedNow()
                    ) {
                        beginListening()
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Speech model failed to load", e)
                DictationStateManager.updateEngineStatus("${model.name} failed to load: ${e.message}")
                DictationStateManager.recordError("${model.name} failed to load: ${e.message}")
            }
            afterwards()
        }.start()
    }

    override fun reloadSpeechModel() {
        serviceScope.launch {
            val old = engine
            engine = null
            old?.stop()
            if (old != null) Thread { old.release() }.start()
            if (autoListenEnabled) updateServiceStatus(DictationStatus.STANDBY)
            loadSpeechModel()
        }
    }

    /** A phrase was recognised: type it now, then swap in the cleaned-up version when ready. */
    private fun onPhrase(raw: String) {
        if (!autoListenEnabled || isPausedForTyping) return
        if (DictationStateManager.dispatchInsertText(raw) == null) return
        DictationStateManager.recordTranscript(raw)
        if (!prefsManager.isPolishEnabled() || !TextPolisher.isReady) return
        polishQueue.execute {
            // If you paused mid-sentence a moment ago, clean the previous phrase together
            // with this one so they can be joined back into one sentence.
            val target = runOnMain {
                val text = DictationStateManager.currentFieldText() ?: return@runOnMain null
                val previous = lastChunk
                val recent = SystemClock.uptimeMillis() - lastChunkAt < JOIN_WINDOW_MS
                val joined = previous?.let { if (it.endsWith(" ")) it + raw else "$it $raw" }
                when {
                    previous != null && joined != null && recent && previous.length < 300 &&
                        text.contains(joined) -> joined
                    text.contains(raw) -> raw
                    else -> null
                }
            } ?: return@execute
            val cleaned = TextPolisher.polish(target)
            serviceScope.launch {
                val result = if (cleaned != null && cleaned != target &&
                    DictationStateManager.replaceLastOccurrence(target, cleaned)
                ) {
                    DictationStateManager.recordTranscript(cleaned)
                    cleaned
                } else {
                    target
                }
                lastChunk = result
                lastChunkAt = SystemClock.uptimeMillis()
            }
        }
    }

    private fun <T> runOnMain(block: () -> T): T {
        val task = FutureTask(block)
        Handler(Looper.getMainLooper()).post(task)
        return task.get()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!hasMicrophonePermission()) {
            DictationStateManager.recordError("RECORD_AUDIO permission is required to start the service.")
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundWithMicrophoneType()
        DictationStateManager.registerForegroundService(this)

        showFloatingOverlayIfPermitted()

        if (!autoListenEnabled) {
            updateServiceStatus(DictationStatus.DEACTIVATED)
        } else if (DictationStateManager.isEditableNodeFocusedNow()) {
            beginListening()
        } else {
            updateServiceStatus(DictationStatus.STANDBY)
        }

        return START_STICKY
    }

    private fun startForegroundWithMicrophoneType() {
        val notification = buildNotification(DictationStateManager.status.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onEditableFieldFocused() {
        serviceScope.launch {
            if (!autoListenEnabled) {
                // Strictly do NOT start recording when auto-listening is OFF
                engine?.stop()
                updateServiceStatus(DictationStatus.DEACTIVATED)
                return@launch
            }
            isPausedForTyping = false
            beginListening()
        }
    }

    override fun onEditableFieldBlurred() {
        serviceScope.launch {
            isPausedForTyping = false
            engine?.stop()
            if (!autoListenEnabled) {
                updateServiceStatus(DictationStatus.DEACTIVATED)
            } else {
                updateServiceStatus(DictationStatus.STANDBY)
            }
        }
    }

    override fun onManualTypingDetected() {
        serviceScope.launch {
            isPausedForTyping = true
            // Immediately pause/cancel recording and discard the partial clip
            engine?.stop()

            if (autoListenEnabled) {
                updateServiceStatus(DictationStatus.PAUSED_TYPING)
            } else {
                updateServiceStatus(DictationStatus.DEACTIVATED)
            }
        }
    }

    override fun onTypingDebounceElapsed() {
        serviceScope.launch {
            isPausedForTyping = false
            if (!autoListenEnabled) {
                updateServiceStatus(DictationStatus.DEACTIVATED)
                return@launch
            }
            if (DictationStateManager.isEditableNodeFocusedNow()) {
                beginListening()
            } else {
                updateServiceStatus(DictationStatus.STANDBY)
            }
        }
    }

    override fun setAutoListenEnabled(enabled: Boolean) {
        serviceScope.launch {
            applyAutoListenToggle(enabled)
        }
    }

    private fun toggleAutoListenFromOverlay() {
        applyAutoListenToggle(!autoListenEnabled)
    }

    private fun applyAutoListenToggle(enabled: Boolean) {
        autoListenEnabled = enabled
        prefsManager.setAutoListenEnabled(enabled)
        DictationStateManager.updateAutoListenEnabled(enabled)

        if (!enabled) {
            isPausedForTyping = false
            engine?.stop()
            updateServiceStatus(DictationStatus.DEACTIVATED)
        } else {
            isPausedForTyping = false
            if (DictationStateManager.isEditableNodeFocusedNow()) {
                beginListening()
            } else {
                updateServiceStatus(DictationStatus.STANDBY)
            }
        }
    }

    private fun beginListening() {
        if (!autoListenEnabled) return
        if (!hasMicrophonePermission()) {
            DictationStateManager.recordError("Microphone permission revoked.")
            updateServiceStatus(DictationStatus.DEACTIVATED)
            return
        }
        val speech = engine
        if (speech == null) {
            // Still loading; listening starts as soon as the model is ready.
            updateServiceStatus(DictationStatus.STANDBY)
            return
        }
        updateServiceStatus(DictationStatus.LISTENING)
        speech.start()
    }

    private fun updateServiceStatus(status: DictationStatus) {
        DictationStateManager.updateStatus(status)
        updateOverlayVisuals(status)
        try {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(status))
        } catch (_: Exception) {
        }
    }

    private fun showFloatingOverlayIfPermitted() {
        if (overlayView != null) return
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW not granted; floating toggle overlay skipped.")
            return
        }

        val density = resources.displayMetrics.density
        val padH = (12 * density).toInt()
        val padV = (8 * density).toInt()
        val dotSize = (10 * density).toInt()
        val iconSize = (18 * density).toInt()
        val gap = (7 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            elevation = 10f * density
            contentDescription = "VoxType Auto-Listen Toggle"
        }

        val dotView = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                marginEnd = gap
            }
        }

        val iconView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                marginEnd = (5 * density).toInt()
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        val labelView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            letterSpacing = 0.04f
        }

        container.addView(dotView)
        container.addView(iconView)
        container.addView(labelView)

        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenWidth - (132 * density).toInt()).coerceAtLeast(16)
            y = (screenHeight * 0.30f).toInt()
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var isDragging = false

        container.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!isDragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val maxX = (resources.displayMetrics.widthPixels - view.width).coerceAtLeast(0)
                        val maxY = (resources.displayMetrics.heightPixels - view.height).coerceAtLeast(0)
                        params.x = (initialX + dx.toInt()).coerceIn(0, maxX)
                        params.y = (initialY + dy.toInt()).coerceIn(0, maxY)
                        try {
                            windowManager.updateViewLayout(container, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        view.performClick()
                        toggleAutoListenFromOverlay()
                    }
                    true
                }

                else -> false
            }
        }

        try {
            windowManager.addView(container, params)
            overlayView = container
            overlayDot = dotView
            overlayIcon = iconView
            overlayLabel = labelView
            overlayParams = params
            updateOverlayVisuals(DictationStateManager.status.value)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating overlay", e)
        }
    }

    private fun updateOverlayVisuals(status: DictationStatus) {
        val container = overlayView ?: return
        val dot = overlayDot ?: return
        val icon = overlayIcon ?: return
        val label = overlayLabel ?: return
        val density = resources.displayMetrics.density

        val (bgColor, strokeColor, dotColor, iconRes, text) = when (status) {
            DictationStatus.LISTENING -> OverlayStyle(
                bgColor = Color.parseColor("#E6062E1B"),
                strokeColor = Color.parseColor("#22C55E"),
                dotColor = Color.parseColor("#22C55E"),
                iconRes = R.drawable.ic_mic_status,
                label = "LIVE"
            )

            DictationStatus.PAUSED_TYPING -> OverlayStyle(
                bgColor = Color.parseColor("#E6332200"),
                strokeColor = Color.parseColor("#FACC15"),
                dotColor = Color.parseColor("#FACC15"),
                iconRes = R.drawable.ic_pause_status,
                label = "TYPING"
            )

            DictationStatus.PROCESSING -> OverlayStyle(
                bgColor = Color.parseColor("#E6332200"),
                strokeColor = Color.parseColor("#FACC15"),
                dotColor = Color.parseColor("#FACC15"),
                iconRes = R.drawable.ic_pause_status,
                label = "AI…"
            )

            DictationStatus.STANDBY -> OverlayStyle(
                bgColor = Color.parseColor("#E60F172A"),
                strokeColor = Color.parseColor("#16A34A"),
                dotColor = Color.parseColor("#4ADE80"),
                iconRes = R.drawable.ic_mic_status,
                label = "READY"
            )

            DictationStatus.DEACTIVATED -> OverlayStyle(
                bgColor = Color.parseColor("#E61E293B"),
                strokeColor = Color.parseColor("#EF4444"),
                dotColor = Color.parseColor("#EF4444"),
                iconRes = R.drawable.ic_mic_off_status,
                label = "OFF"
            )
        }

        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(bgColor)
            setStroke((2f * density).toInt(), strokeColor)
        }
        container.background = pillBg

        val dotBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(dotColor)
        }
        dot.background = dotBg

        icon.setImageResource(iconRes)
        icon.setColorFilter(dotColor)
        label.text = text
    }

    private fun removeFloatingOverlay() {
        val view = overlayView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
        overlayView = null
        overlayDot = null
        overlayIcon = null
        overlayLabel = null
        overlayParams = null
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(status: DictationStatus): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VoiceForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = when (status) {
            DictationStatus.LISTENING -> getString(R.string.notification_text_listening)
            DictationStatus.PAUSED_TYPING,
            DictationStatus.PROCESSING -> getString(R.string.notification_text_paused)
            DictationStatus.STANDBY -> getString(R.string.notification_text_standby)
            DictationStatus.DEACTIVATED -> getString(R.string.notification_text_deactivated)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic_status)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(R.drawable.ic_mic_off_status, "Stop", stopIntent)
            .build()
    }

    private fun hasMicrophonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        engine?.stop()
        removeFloatingOverlay()
        polishQueue.shutdown()
        engine?.release()
        engine = null
        DictationStateManager.unregisterForegroundService(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    private data class OverlayStyle(
        val bgColor: Int,
        val strokeColor: Int,
        val dotColor: Int,
        val iconRes: Int,
        val label: String,
    )

    companion object {
        private const val TAG = "VoiceForegroundSvc"
        private const val CHANNEL_ID = "voxtype_voice_service_channel"
        private const val NOTIFICATION_ID = 4041
        /** Phrases closer together than this may be cleaned up together. */
        private const val JOIN_WINDOW_MS = 4_000L
        const val ACTION_START = "com.example.action.START_VOICE_SERVICE"
        const val ACTION_STOP = "com.example.action.STOP_VOICE_SERVICE"

        fun start(context: Context) {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceForegroundService::class.java))
        }
    }
}
