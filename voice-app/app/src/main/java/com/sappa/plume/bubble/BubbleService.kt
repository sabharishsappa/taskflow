package com.sappa.plume.bubble

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.sappa.plume.ai.AiMode
import com.sappa.plume.data.History
import com.sappa.plume.data.Prefs
import com.sappa.plume.dictation.Dictation
import com.sappa.plume.voice.Languages
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The floating mic bubble. As an accessibility service it can see which text box is active in any
 * app and type into it, and it can draw the bubble over other apps without any extra permission.
 * It doesn't read or keep anything else on the screen.
 */
class BubbleService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val main = Handler(Looper.getMainLooper())
    private var scope = MainScope()
    private lateinit var prefs: Prefs
    private lateinit var wm: WindowManager
    private val dp get() = resources.displayMetrics.density

    private var bubble: BubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var caption: TextView? = null
    private var captionParams: WindowManager.LayoutParams? = null
    private var menu: View? = null

    private var target: NodeTarget? = null
    private var targetPkg = ""
    private var imeTop = Int.MAX_VALUE
    private var hiddenFor: String? = null
    private var lastFocusKey: Int = 0
    private var lostSince = 0L
    /** The editable box from the last focus event (some apps, such as Compose ones, don't answer findFocus). */
    private var focusedHint: AccessibilityNodeInfo? = null
    private var focusedHintPkg = ""

    /** Looks for a focused editable box by walking the window's nodes (bounded). */
    private fun findFocusedEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < 500) {
            val n = queue.removeFirst(); seen++
            if (n.isEditable && n.isFocused && !n.isPassword) return n
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        android.util.Log.i("PlumeVoice", "accessibility service connected")
        instance = this
        prefs = Prefs(this)
        wm = getSystemService(WindowManager::class.java)
        Dictation.init(this)
        Dictation.targetProvider = { target ?: run { scan(); target } }
        prefs.sp.registerOnSharedPreferenceChangeListener(this)
        scope.cancel(); scope = MainScope()
        scope.launch {
            Dictation.state.collect { s ->
                bubble?.state = s
                if (s != Dictation.State.IDLE) { scan(); refreshVisibility() } else main.postDelayed({ refreshVisibility() }, 1500)
                updateCaption()
            }
        }
        scope.launch { Dictation.level.collect { bubble?.setLevel(it) } }
        scope.launch { Dictation.busy.collect { bubble?.busy = it; updateCaption() } }
        scope.launch { combine(Dictation.live, Dictation.note, Dictation.session) { a, b, c -> Triple(a, b, c) }.collect { updateCaption() } }
        if (prefs.bubbleOn) MicService.startFromApp(this)
        scan(); refreshVisibility()
        main.postDelayed(poll, 1200)
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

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
            Prefs.BUBBLE_ON, Prefs.BUBBLE_SHOW -> refreshVisibility()
            Prefs.BUBBLE_SIZE, Prefs.BUBBLE_OPACITY, "bubble_reset" -> { removeBubble(); refreshVisibility() }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Which text box is active
    // ------------------------------------------------------------------------------------------

    private val scanLater = Runnable { scan(); refreshVisibility() }

    /** Some apps don't report focus changes; check about once a second while the bubble is on. */
    private val poll = object : Runnable {
        override fun run() {
            if (instance !== this@BubbleService) return
            if (prefs.bubbleOn && getSystemService(android.os.PowerManager::class.java)?.isInteractive != false) { scan(); refreshVisibility() }
            main.postDelayed(this, if (Dictation.isActive) 1000 else 2000)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (e.packageName == packageName && e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED || e.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            val src = try { e.source } catch (t: Throwable) { null }
            if (src != null && src.isEditable && !src.isPassword) { focusedHint = src; focusedHintPkg = e.packageName?.toString().orEmpty() }
        }
        main.removeCallbacks(scanLater)
        main.postDelayed(scanLater, 200)
    }

    /** Finds the focused editable text box and where the on-screen keyboard is. */
    private fun scan() {
        val ws = try { windows } catch (t: Throwable) { emptyList<AccessibilityWindowInfo>() }
        var ime = Int.MAX_VALUE
        var found: AccessibilityNodeInfo? = null
        var pkg = ""
        val r = Rect()
        for (w in ws) {
            if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) { w.getBoundsInScreen(r); ime = minOf(ime, r.top) }
        }
        // Light path: with the keyboard closed there is nothing to show (unless listening or "always").
        if (ime == Int.MAX_VALUE && !Dictation.isActive && prefs.bubbleShow != "always") {
            imeTop = ime; lastFocusKey = 0
            target = null; targetPkg = ""
            return
        }
        for (w in ws) {
            if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD || w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val root = try { w.root } catch (t: Throwable) { null } ?: continue
            val f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable && !it.isPassword }
            if (f != null) { found = f; pkg = root.packageName?.toString().orEmpty(); break }
        }
        // The current box is still focused: nothing more to look for.
        val current = target
        if (found == null && current != null && current.stillFocused()) { found = current.node; pkg = targetPkg }
        if (found == null) {
            val h = focusedHint
            if (h != null && runCatching { h.refresh() && h.isFocused && h.isEditable }.getOrDefault(false)) { found = h; pkg = focusedHintPkg }
        }
        if (found == null && ime != Int.MAX_VALUE) {
            // Last resort for apps that don't answer findFocus (some Compose apps): a bounded walk of the active window.
            val root = try { rootInActiveWindow } catch (t: Throwable) { null }
            val f = root?.let { findFocusedEditable(it) }
            if (f != null) { found = f; pkg = root.packageName?.toString().orEmpty() }
        }
        imeTop = ime
        if (pkg != targetPkg && hiddenFor != null && hiddenFor != pkg) hiddenFor = null
        if (found == null) {
            if (Dictation.isActive && Dictation.startedInTextBox) {
                // You left the text box: stop listening shortly after (a short grace period covers screen changes).
                if (lostSince == 0L) lostSince = android.os.SystemClock.elapsedRealtime()
                else if (android.os.SystemClock.elapsedRealtime() - lostSince > 1500) { lostSince = 0L; Dictation.stop() }
            }
            if (!Dictation.isActive) { target = null; targetPkg = "" }
            return
        }
        lostSince = 0L
        if (Dictation.isActive && Dictation.startedInTextBox && targetPkg.isNotEmpty() && pkg != targetPkg) {
            Dictation.stop() // moved to another app
        }
        if (target?.sameAs(found) != true) {
            target = NodeTarget(this, found, appLabel(pkg))
            targetPkg = pkg
        }
        // Auto-listen (setting): start once each time the keyboard opens in a text box. Off: only on a tap.
        val key = found.hashCode()
        if (ime == Int.MAX_VALUE) lastFocusKey = 0
        else if (key != lastFocusKey) {
            lastFocusKey = key
            if (prefs.bubbleOn && prefs.voiceAutoStart && !Dictation.isActive && pkg != packageName && hiddenFor != pkg) {
                main.postDelayed({ if (prefs.voiceAutoStart && !Dictation.isActive && target != null && keyboardOpen) MicService.ensure(this, toggle = true) }, 350)
            }
        }
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    // ------------------------------------------------------------------------------------------
    // Bubble window
    // ------------------------------------------------------------------------------------------

    private fun shouldShow(): Boolean {
        if (!prefs.bubbleOn) return false
        if (Dictation.isActive) return true
        if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return false
        if (hiddenFor != null && hiddenFor == targetPkg) return false
        return prefs.bubbleShow == "always" || (target != null && keyboardOpen)
    }

    private val keyboardOpen get() = imeTop < screenH

    private fun refreshVisibility() {
        if (!::prefs.isInitialized) return
        val show = shouldShow()
        if (show != (bubble != null)) android.util.Log.d("PlumeVoice", "bubble: show=$show on=${prefs.bubbleOn} target=${target != null} shown=${bubble != null}")
        if (show) { addBubble(); place() } else if (!Dictation.isActive) removeBubble()
    }

    private fun overlayParams(w: Int, h: Int, touchable: Boolean = true) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private val sizePx get() = ((prefs.bubbleSize + 20) * dp).toInt()
    private val screenW get() = resources.displayMetrics.widthPixels
    private val screenH get() = resources.displayMetrics.heightPixels

    private fun addBubble() {
        if (bubble != null) return
        val v = BubbleView(this)
        v.state = Dictation.state.value
        v.alpha = prefs.bubbleOpacity / 100f
        v.contentDescription = "Plume Voice microphone"
        val p = overlayParams(sizePx, sizePx)
        p.x = if (prefs.bubbleX >= 0) prefs.bubbleX.coerceIn(0, screenW - sizePx) else screenW - sizePx
        p.y = if (prefs.bubbleY >= 0) prefs.bubbleY.coerceIn(0, screenH - sizePx) else (screenH * 0.42f).toInt()
        v.setOnTouchListener(BubbleTouch())
        try { wm.addView(v, p) } catch (e: Exception) { android.util.Log.e("PlumeVoice", "couldn't show the bubble", e); return }
        bubble = v; bubbleParams = p
        v.scaleX = 0.6f; v.scaleY = 0.6f
        v.animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun removeBubble() {
        dismissMenu()
        caption?.let { runCatching { wm.removeView(it) } }; caption = null
        bubble?.let { runCatching { wm.removeView(it) } }; bubble = null
    }

    /** Keeps the bubble above the keyboard while it is showing. */
    private fun place() {
        val v = bubble ?: return
        val p = bubbleParams ?: return
        val saved = if (prefs.bubbleY >= 0) prefs.bubbleY else p.y
        val lift = if (imeTop < screenH) imeTop - sizePx - (6 * dp).toInt() else Int.MAX_VALUE
        val y = minOf(saved, lift).coerceAtLeast((24 * dp).toInt())
        if (y != p.y) { p.y = y; runCatching { wm.updateViewLayout(v, p) } }
        v.alpha = if (Dictation.isActive) 1f else prefs.bubbleOpacity / 100f
        placeCaption()
    }

    private inner class BubbleTouch : View.OnTouchListener {
        private var downX = 0f; private var downY = 0f
        private var startX = 0; private var startY = 0
        private var dragging = false
        private var longPressed = false
        private var holdStarted = false
        private val slop = ViewConfiguration.get(this@BubbleService).scaledTouchSlop * 1.5f
        private val longPress = Runnable {
            longPressed = true
            if (prefs.bubbleMode == "hold") { holdStarted = true; MicService.ensure(this@BubbleService, toggle = !Dictation.isActive) }
            else { bubble?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); showMenu() }
        }

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val p = bubbleParams ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y
                    dragging = false; longPressed = false; holdStarted = false
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start()
                    main.postDelayed(longPress, if (prefs.bubbleMode == "hold") 220L else 450L)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!dragging && !holdStarted && (abs(dx) > slop || abs(dy) > slop)) {
                        dragging = true; main.removeCallbacks(longPress); dismissMenu()
                    }
                    if (dragging) {
                        p.x = (startX + dx).toInt().coerceIn(-sizePx / 3, screenW - sizePx * 2 / 3)
                        p.y = (startY + dy).toInt().coerceIn(0, screenH - sizePx)
                        runCatching { wm.updateViewLayout(v, p) }
                        placeCaption()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPress)
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    when {
                        dragging -> snap(v, p)
                        holdStarted -> if (Dictation.isActive) Dictation.stop()
                        longPressed -> {}
                        e.actionMasked == MotionEvent.ACTION_CANCEL -> {}
                        prefs.bubbleMode == "hold" -> if (Dictation.isActive) Dictation.stop() else showMenu()
                        else -> { dismissMenu(); MicService.ensure(this@BubbleService, toggle = true) }
                    }
                }
            }
            return true
        }
    }

    /** Slides the bubble to the nearest side of the screen and remembers where it is. */
    private fun snap(v: View, p: WindowManager.LayoutParams) {
        val toX = if (p.x + sizePx / 2 < screenW / 2) 0 else screenW - sizePx
        val from = p.x
        ValueAnimator.ofInt(from, toX).apply {
            duration = 220; interpolator = DecelerateInterpolator()
            addUpdateListener { p.x = it.animatedValue as Int; runCatching { wm.updateViewLayout(v, p) }; placeCaption() }
            start()
        }
        prefs.put(Prefs.BUBBLE_X, toX)
        prefs.put(Prefs.BUBBLE_Y, p.y)
    }

    // ------------------------------------------------------------------------------------------
    // Caption: live words, notes, and the dictation when there's no text box
    // ------------------------------------------------------------------------------------------

    private val night get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun updateCaption() {
        if (!::prefs.isInitialized) return
        val note = Dictation.note.value
        val live = Dictation.live.value
        val active = Dictation.isActive
        val text = when {
            note != null -> note
            !prefs.bubbleCaption && !(active && target == null && !Dictation.startedInTextBox) -> null
            live.isNotEmpty() -> live
            active && target == null && !Dictation.startedInTextBox && Dictation.session.value.isNotEmpty() -> Dictation.session.value.takeLast(160) + "\nTap to copy"
            else -> null
        }
        if (text == null || bubble == null) {
            caption?.let { c -> c.animate().alpha(0f).setDuration(150).withEndAction { runCatching { wm.removeView(c) } }.start() }
            caption = null
            return
        }
        val c = caption ?: TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.START
            maxWidth = (screenW * 0.68f).toInt()
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
            background = GradientDrawable().apply { cornerRadius = 18 * dp; setColor(0xE61B1D2A.toInt()) }
            elevation = 6 * dp
            setOnClickListener { copySession() }
            val p = overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
            alpha = 0f
            try { wm.addView(this, p) } catch (e: Exception) { return }
            animate().alpha(1f).setDuration(150).start()
            captionParams = p
            caption = this
        }
        c.text = text
        placeCaption()
    }

    private fun placeCaption() {
        val c = caption ?: return
        val p = captionParams ?: return
        val b = bubbleParams ?: return
        val onRight = b.x + sizePx / 2 > screenW / 2
        p.gravity = Gravity.TOP or (if (onRight) Gravity.END else Gravity.START)
        p.x = if (onRight) screenW - b.x - (4 * dp).toInt() else b.x + sizePx - (4 * dp).toInt()
        p.y = b.y + (12 * dp).toInt()
        runCatching { wm.updateViewLayout(c, p) }
    }

    private fun copySession() {
        val text = Dictation.session.value.ifEmpty { History.items.value.firstOrNull()?.text.orEmpty() }
        if (text.isEmpty()) return
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Plume Voice", text))
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------------------------------
    // Long-press menu: magic wand, language, undo, copy, settings
    // ------------------------------------------------------------------------------------------

    private fun showMenu() {
        dismissMenu()
        val b = bubbleParams ?: return
        val fg = if (night) Color.WHITE else 0xFF1B1D2A.toInt()
        val sub = if (night) 0xFFB9BECC.toInt() else 0xFF5A6070.toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt())
            background = GradientDrawable().apply { cornerRadius = 24 * dp; setColor(if (night) 0xF2202330.toInt() else 0xFAFFFFFF.toInt()) }
            elevation = 10 * dp
        }
        fun label(t: String) = TextView(this).apply {
            text = t; textSize = 12.5f; setTextColor(0xFF6A5AE0.toInt()); typeface = Typeface.DEFAULT_BOLD
            setPadding((8 * dp).toInt(), (2 * dp).toInt(), 0, (6 * dp).toInt())
        }
        fun chip(t: String, onClick: () -> Unit) = TextView(this).apply {
            text = t; textSize = 14f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            setPadding((14 * dp).toInt(), (9 * dp).toInt(), (14 * dp).toInt(), (9 * dp).toInt())
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF6A5AE0.toInt(), 0xFF2F80ED.toInt())).apply { cornerRadius = 50 * dp }
            setOnClickListener { dismissMenu(); onClick() }
        }
        fun row(t: String, s: String? = null, onClick: () -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
            addView(TextView(context).apply { text = t; textSize = 15.5f; setTextColor(fg) })
            if (s != null) addView(TextView(context).apply { text = s; textSize = 12.5f; setTextColor(sub) })
            background = GradientDrawable().apply { cornerRadius = 14 * dp; setColor(Color.TRANSPARENT) }
            isClickable = true
            setOnClickListener { dismissMenu(); onClick() }
        }
        card.addView(label("MAGIC WAND · ${if (target == null) "tap a text box first" else "rewrites the text box"}"))
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (m in listOf(AiMode.FIX, AiMode.REPHRASE, AiMode.FORMAL, AiMode.FRIENDLY, AiMode.SHORTER)) {
            chips.addView(chip(m.label) { Dictation.rewriteBox(this, m) }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (6 * dp).toInt() })
        }
        card.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) })
        card.addView(View(this), LinearLayout.LayoutParams(-1, (8 * dp).toInt()))
        if (Dictation.canUndo) card.addView(row("Undo AI change") { Dictation.undo() })
        val l2 = prefs.voiceLanguage2
        card.addView(row("Language: ${Languages.chip(Dictation.language.value.ifEmpty { prefs.voiceLanguage })}",
            if (l2.isNotEmpty()) "Tap to switch to ${Languages.chip(if (Dictation.language.value == l2) prefs.voiceLanguage else l2)}" else "Add a second language in Voice settings") {
            if (l2.isEmpty()) Dictation.openApp("voice") else Dictation.switchLanguage()
        })
        card.addView(row("Copy last dictation") { copySession() })
        card.addView(row("Hide for now", "Comes back in the next app") { hiddenFor = targetPkg.ifEmpty { "-" }; if (Dictation.isActive) Dictation.stop(); removeBubble() })
        card.addView(row("Plume Voice settings") { Dictation.openApp() })

        val w = (screenW * 0.8f).toInt().coerceAtMost((340 * dp).toInt())
        val p = overlayParams(w, WindowManager.LayoutParams.WRAP_CONTENT).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            val onRight = b.x + sizePx / 2 > screenW / 2
            gravity = Gravity.TOP or (if (onRight) Gravity.END else Gravity.START)
            x = (12 * dp).toInt()
            y = (b.y - (120 * dp).toInt()).coerceIn((40 * dp).toInt(), (screenH - 420 * dp).toInt().coerceAtLeast((40 * dp).toInt()))
        }
        val holder = FrameLayout(this).apply {
            addView(card)
            setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { dismissMenu(); true } else false }
            alpha = 0f; translationY = 12 * dp
        }
        try { wm.addView(holder, p) } catch (e: Exception) { return }
        holder.animate().alpha(1f).translationY(0f).setDuration(160).setInterpolator(DecelerateInterpolator()).start()
        menu = holder
    }

    private fun dismissMenu() {
        menu?.let { runCatching { wm.removeView(it) } }
        menu = null
    }

    companion object {
        @Volatile var instance: BubbleService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val am = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            if (am?.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                    ?.any { it.resolveInfo?.serviceInfo?.packageName == context.packageName } == true) return true
            val enabled = android.provider.Settings.Secure.getString(context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return enabled.split(':').any { it.startsWith(context.packageName + "/") }
        }
    }
}
