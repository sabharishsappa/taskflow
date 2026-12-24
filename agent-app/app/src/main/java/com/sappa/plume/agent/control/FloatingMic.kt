package com.sappa.plume.agent.control

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import com.sappa.plume.agent.R
import com.sappa.plume.agent.data.Store
import kotlin.math.abs

/** The small mic button that stays on top of other apps. Tap to start or stop listening, hold for the full sheet, drag to move it. */
class FloatingMic(private val service: AccessibilityService, private val onTap: () -> Unit, private val onHold: () -> Unit) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val dp = service.resources.displayMetrics.density
    private val size = (52 * dp).toInt()
    private var view: ImageView? = null
    private var params: WindowManager.LayoutParams? = null
    /** Listening: red, and it moves with the voice. */
    private var live = false

    fun live(on: Boolean) { if (on != live) { live = on; view?.let { paint(it) } } }

    fun level(l: Float) { val v = view ?: return; if (live) { val s = 0.84f + 0.16f * l.coerceIn(0f, 1f); v.scaleX = s; v.scaleY = s } }

    /** While the app touches the screen itself, its own button must not be what it touches. */
    fun passThrough(on: Boolean) {
        val v = view ?: return
        val p = params ?: return
        p.flags = if (on) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        runCatching { wm.updateViewLayout(v, p) }
    }

    private fun paint(v: ImageView) {
        v.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (live) 0xF2E5484D.toInt() else 0xE64C5BD4.toInt()); setStroke((1.5f * dp).toInt(), if (live) 0xCCFFFFFF.toInt() else 0x66FFFFFF) }
        v.contentDescription = service.getString(if (live) R.string.stop_listening else R.string.speak_to_plume)
        v.alpha = if (live) 1f else 0.85f
        val s = if (live) 0.84f else 1f
        v.scaleX = s; v.scaleY = s
    }

    fun show(visible: Boolean) = if (visible) add() else remove()

    fun remove() { view?.let { runCatching { wm.removeView(it) } }; view = null; params = null }

    @SuppressLint("ClickableViewAccessibility")
    private fun add() {
        if (view != null) return
        val p = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT)
        p.gravity = Gravity.TOP or Gravity.START
        place(p, Store.micRight, Store.micHeight)
        val v = ImageView(service).apply {
            setImageResource(R.drawable.ic_mic)
            setColorFilter(0xFFFFFFFF.toInt())
            val pad = (13 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            paint(this)
            setOnClickListener { onTap() }
            setOnLongClickListener { onHold(); true }
        }
        val slop = ViewConfiguration.get(service).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false; var held = false
        val hold = Runnable { held = true; v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); v.performLongClick() }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false; held = false; v.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong()) }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop) { moved = true; v.removeCallbacks(hold) }
                    if (moved) { p.x = startX + (e.rawX - downX).toInt(); p.y = startY + (e.rawY - downY).toInt(); runCatching { wm.updateViewLayout(v, p) } }
                }
                MotionEvent.ACTION_CANCEL -> v.removeCallbacks(hold)
                MotionEvent.ACTION_UP -> if (held) Unit else if (!moved) { v.removeCallbacks(hold); v.performClick() } else {
                    // Rests against the nearer side.
                    val m = service.resources.displayMetrics
                    val right = p.x + size / 2 > m.widthPixels / 2
                    val height = (p.y.toFloat() / m.heightPixels).coerceIn(0.05f, 0.88f)
                    Store.updateMicPlace(right, height)
                    place(p, right, height)
                    runCatching { wm.updateViewLayout(v, p) }
                }
            }
            true
        }
        try { wm.addView(v, p); view = v; params = p } catch (e: Exception) { Log.w("PlumeAgent", "No floating button", e) }
    }

    private fun place(p: WindowManager.LayoutParams, right: Boolean, height: Float) {
        val m = service.resources.displayMetrics
        val gap = (6 * dp).toInt()
        p.x = if (right) m.widthPixels - size - gap else gap
        p.y = (m.heightPixels * height).toInt()
    }
}
