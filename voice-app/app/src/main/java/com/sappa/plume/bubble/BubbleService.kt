package com.sappa.plume.bubble

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import com.sappa.plume.ai.AiMode
import com.sappa.plume.data.Prefs
import com.sappa.plume.dictation.Dictation
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The small mic that appears while the keyboard is open in a text box. As an accessibility service
 * it can tell which box is active and type into it, and draw the mic over other apps.
 *
 * Light by design: it only wakes up on focus and window changes (no timers, no screen walks),
 * looks at the focused box only, and ignores password boxes.
 */
class BubbleService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val main = Handler(Looper.getMainLooper())
    private var scope = MainScope()
    private lateinit var prefs: Prefs
    private lateinit var wm: WindowManager
    private val dp get() = resources.displayMetrics.density

    private var bubble: BubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var menu: View? = null

    private var target: NodeTarget? = null
    private var targetPkg = ""
    private var imeTop = Int.MAX_VALUE
    /** The box from the last focus event (some apps don't answer findFocus). */
    private var focused: AccessibilityNodeInfo? = null
    private var focusedPkg = ""
    private var hiddenFor: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = Prefs(this)
        wm = getSystemService(WindowManager::class.java)
        Dictation.init(this)
        Dictation.targetProvider = { target ?: run { check(); target } }
        prefs.sp.registerOnSharedPreferenceChangeListener(this)
        scope.cancel(); scope = MainScope()
        scope.launch {
            Dictation.state.collect { s ->
                bubble?.state = s
                bubble?.alpha = 1f
                if (s == Dictation.State.IDLE) main.postDelayed({ refresh() }, 600)
            }
        }
        scope.launch { Dictation.level.collect { bubble?.setLevel(it) } }
        scope.launch { Dictation.busy.collect { bubble?.busy = it } }
        if (prefs.bubbleOn) MicService.startFromApp(this)
        check()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean { teardown(); return super.onUnbind(intent) }

    override fun onDestroy() { teardown(); super.onDestroy() }

    private fun teardown() {
        if (instance === this) instance = null
        Dictation.stop()
        Dictation.targetProvider = null
        if (::prefs.isInitialized) prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
        scope.cancel()
        main.removeCallbacksAndMessages(null)
        removeBubble()
    }

    override fun onInterrupt() {}

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        when (key) {
            Prefs.BUBBLE_ON -> refresh()
            Prefs.BUBBLE_SIZE -> { removeBubble(); refresh() }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Which text box is active (event driven only)
    // ------------------------------------------------------------------------------------------

    private val checkLater = Runnable { check() }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (!::prefs.isInitialized) return
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
            val src = try { e.source } catch (t: Throwable) { null }
            if (src != null && src.isEditable) { focused = src; focusedPkg = e.packageName?.toString().orEmpty() }
        }
        main.removeCallbacks(checkLater)
        main.postDelayed(checkLater, 180)
    }

    /** Finds the keyboard and the focused text box, then shows or hides the mic. */
    private fun check() {
        if (!::prefs.isInitialized) return
        val ws = try { windows } catch (t: Throwable) { emptyList<AccessibilityWindowInfo>() }
        var ime = Int.MAX_VALUE
        val r = Rect()
        for (w in ws) if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) { w.getBoundsInScreen(r); ime = minOf(ime, r.top) }
        imeTop = ime

        var found: AccessibilityNodeInfo? = null
        var pkg = ""
        if (ime != Int.MAX_VALUE) {
            val root = try { rootInActiveWindow } catch (t: Throwable) { null }
            val f = try { root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) } catch (t: Throwable) { null }
            if (f != null && f.isEditable) { found = f; pkg = f.packageName?.toString() ?: root?.packageName?.toString().orEmpty() }
            if (found == null) {
                val h = focused
                if (h != null && runCatching { h.refresh() && h.isFocused && h.isEditable }.getOrDefault(false)) { found = h; pkg = focusedPkg }
            }
        }
        // Never in password boxes.
        if (found != null && found.isPassword) found = null

        if (found == null) {
            // Keyboard closed or no text box: hide the mic, and stop listening.
            if (Dictation.isActive) Dictation.stop()
            target = null; targetPkg = ""
        } else {
            if (Dictation.isActive && targetPkg.isNotEmpty() && pkg != targetPkg) Dictation.stop() // switched app
            if (target?.sameAs(found) != true) {
                target = NodeTarget(this, found, appLabel(pkg))
                targetPkg = pkg
            }
            if (hiddenFor != null && hiddenFor != pkg) hiddenFor = null
        }
        refresh()
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    // ------------------------------------------------------------------------------------------
    // The mic
    // ------------------------------------------------------------------------------------------

    private fun shouldShow(): Boolean {
        if (!prefs.bubbleOn || target == null || imeTop == Int.MAX_VALUE) return false
        if (targetPkg == packageName && !Dictation.isActive) return true
        if (hiddenFor != null && hiddenFor == targetPkg) return false
        return getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != true
    }

    private fun refresh() {
        if (shouldShow()) { addBubble(); place() } else removeBubble()
    }

    private fun overlayParams(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private val sizePx get() = ((prefs.bubbleSize + 20) * dp).toInt()
    private val screenW get() = resources.displayMetrics.widthPixels
    private val screenH get() = resources.displayMetrics.heightPixels

    private fun addBubble() {
        if (bubble != null) return
        val v = BubbleView(this)
        v.state = Dictation.state.value
        v.contentDescription = "Plume Voice microphone"
        val p = overlayParams(sizePx, sizePx)
        p.x = if (prefs.bubbleX >= 0) prefs.bubbleX.coerceIn(0, screenW - sizePx) else screenW - sizePx
        p.y = if (prefs.bubbleY >= 0) prefs.bubbleY.coerceIn(0, screenH - sizePx) else screenH / 2
        v.setOnTouchListener(Touch())
        try { wm.addView(v, p) } catch (e: Exception) { return }
        bubble = v; bubbleParams = p
    }

    private fun removeBubble() {
        dismissMenu()
        bubble?.let { runCatching { wm.removeView(it) } }; bubble = null
    }

    /** Keeps the mic just above the keyboard. */
    private fun place() {
        val v = bubble ?: return
        val p = bubbleParams ?: return
        val saved = if (prefs.bubbleY >= 0) prefs.bubbleY else p.y
        val lift = if (imeTop < screenH) imeTop - sizePx - (4 * dp).toInt() else Int.MAX_VALUE
        val y = minOf(saved, lift).coerceAtLeast((24 * dp).toInt())
        if (y != p.y) { p.y = y; runCatching { wm.updateViewLayout(v, p) } }
    }

    private inner class Touch : View.OnTouchListener {
        private var downX = 0f; private var downY = 0f
        private var startX = 0; private var startY = 0
        private var dragging = false
        private var longPressed = false
        private val slop = ViewConfiguration.get(this@BubbleService).scaledTouchSlop * 1.5f
        private val longPress = Runnable {
            longPressed = true
            bubble?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            showMenu()
        }

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val p = bubbleParams ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y
                    dragging = false; longPressed = false
                    main.postDelayed(longPress, 450L)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) { dragging = true; main.removeCallbacks(longPress); dismissMenu() }
                    if (dragging) {
                        p.x = (startX + dx).toInt().coerceIn(-sizePx / 3, screenW - sizePx * 2 / 3)
                        p.y = (startY + dy).toInt().coerceIn(0, screenH - sizePx)
                        runCatching { wm.updateViewLayout(v, p) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPress)
                    when {
                        dragging -> snap(v, p)
                        longPressed || e.actionMasked == MotionEvent.ACTION_CANCEL -> {}
                        else -> { dismissMenu(); MicService.ensure(this@BubbleService, toggle = true) }
                    }
                }
                MotionEvent.ACTION_OUTSIDE -> {}
            }
            return true
        }
    }

    /** Slides the mic to the nearest side and remembers where it is. */
    private fun snap(v: View, p: WindowManager.LayoutParams) {
        val toX = if (p.x + sizePx / 2 < screenW / 2) 0 else screenW - sizePx
        ValueAnimator.ofInt(p.x, toX).apply {
            duration = 200; interpolator = DecelerateInterpolator()
            addUpdateListener { p.x = it.animatedValue as Int; runCatching { wm.updateViewLayout(v, p) } }
            start()
        }
        prefs.put(Prefs.BUBBLE_X, toX)
        prefs.put(Prefs.BUBBLE_Y, p.y)
    }

    // ------------------------------------------------------------------------------------------
    // Long-press menu
    // ------------------------------------------------------------------------------------------

    private fun showMenu() {
        dismissMenu()
        val dark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val fg = if (dark) Color.WHITE else 0xFF1B1B25.toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
            background = GradientDrawable().apply { cornerRadius = 18 * dp; setColor(if (dark) 0xF0262633.toInt() else 0xF8FFFFFF.toInt()) }
            elevation = 8 * dp
        }
        fun item(label: String, action: () -> Unit) {
            card.addView(TextView(this).apply {
                text = label; setTextColor(fg); textSize = 15f
                setPadding((14 * dp).toInt(), (10 * dp).toInt(), (22 * dp).toInt(), (10 * dp).toInt())
                setOnClickListener { dismissMenu(); action() }
            })
        }
        listOf(AiMode.FIX, AiMode.FORMAL, AiMode.FRIENDLY, AiMode.SHORTER).forEach { m -> item("✨ ${m.label}") { Dictation.rewriteBox(this, m) } }
        if (Dictation.canUndo) item("↩ Undo") { Dictation.undo() }
        item("Copy last dictation") { if (!Dictation.copyLast()) Dictation.say("Nothing dictated yet") }
        item("Hide in this app") { hiddenFor = targetPkg; removeBubble() }
        item("Plume Voice settings") { Dictation.openApp() }

        val w = (210 * dp).toInt()
        val p = overlayParams(w, WindowManager.LayoutParams.WRAP_CONTENT)
        val bp = bubbleParams
        p.x = if (bp != null && bp.x > screenW / 2) (bp.x - w + sizePx).coerceAtLeast(0) else (bp?.x ?: 0)
        p.y = ((bp?.y ?: screenH / 2) - (300 * dp).toInt()).coerceAtLeast((24 * dp).toInt())
        card.setOnTouchListener { _, ev -> if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) dismissMenu(); false }
        try { wm.addView(card, p); menu = card } catch (_: Exception) {}
    }

    private fun dismissMenu() {
        menu?.let { runCatching { wm.removeView(it) } }; menu = null
    }

    companion object {
        @Volatile var instance: BubbleService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val enabled = android.provider.Settings.Secure.getString(context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return enabled.split(':').any { it.startsWith(context.packageName + "/") }
        }
    }
}
