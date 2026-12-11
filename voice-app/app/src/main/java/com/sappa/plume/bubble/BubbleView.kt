package com.sappa.plume.bubble

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import com.sappa.plume.R
import com.sappa.plume.dictation.Dictation

/**
 * The floating mic: a soft gradient circle. Indigo when ready, coral with a ring that follows your
 * voice while listening, and a spinning arc while a model loads or a sentence is being improved.
 */
class BubbleView(context: Context) : View(context) {
    var state = Dictation.State.IDLE
        set(v) { field = v; updateSpin(); invalidate() }
    var busy = false
        set(v) { field = v; updateSpin(); invalidate() }
    private var level = 0f
    private var shownLevel = 0f
    private var phase = 0f
    private val density = resources.displayMetrics.density
    private val pad = 10 * density

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.TRANSPARENT; setShadowLayer(8 * density, 0f, 3 * density, 0x55000000) }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Color.WHITE; strokeWidth = 2.6f * density }
    private val mic = context.getDrawable(R.drawable.ic_mic)!!.mutate()
    private val stopIcon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    private val spinner = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 1100; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }
    private val pulse = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 16_000; repeatCount = ValueAnimator.INFINITE
        addUpdateListener {
            shownLevel += (level - shownLevel) * 0.25f
            invalidate()
        }
    }

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    fun setLevel(l: Float) { level = l.coerceIn(0f, 1f) }

    private fun updateSpin() {
        val spin = state == Dictation.State.LOADING || busy
        if (spin && !spinner.isRunning) spinner.start() else if (!spin && spinner.isRunning) spinner.cancel()
        val listening = state == Dictation.State.LISTENING
        if (listening && !pulse.isRunning) pulse.start() else if (!listening && pulse.isRunning) { pulse.cancel(); shownLevel = 0f }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        spinner.cancel(); pulse.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val r = minOf(width, height) / 2f - pad
        val listening = state != Dictation.State.IDLE
        val (c1, c2) = if (listening) 0xFFFF5F6D.toInt() to 0xFFFF9A5A.toInt() else 0xFF6A5AE0.toInt() to 0xFF2F80ED.toInt()
        if (state == Dictation.State.LISTENING) {
            val grow = pad * (0.35f + shownLevel * 0.9f)
            ring.color = c1; ring.alpha = (70 + shownLevel * 120).toInt(); ring.strokeWidth = grow
            canvas.drawCircle(cx, cy, r + grow / 2f, ring)
        }
        canvas.drawCircle(cx, cy, r, shadow.apply { color = c1 })
        fill.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, c1, c2, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, fill)
        if (state == Dictation.State.LISTENING) {
            // Stop square: tap to stop.
            val s = r * 0.34f
            canvas.drawRoundRect(RectF(cx - s, cy - s, cx + s, cy + s), s * 0.3f, s * 0.3f, stopIcon)
        } else {
            val s = (r * 0.62f).toInt()
            mic.setBounds((cx - s).toInt(), (cy - s).toInt(), (cx + s).toInt(), (cy + s).toInt())
            mic.draw(canvas)
        }
        if (state == Dictation.State.LOADING || busy) {
            val a = r + 1.5f * density
            canvas.drawArc(RectF(cx - a, cy - a, cx + a, cy + a), phase, 90f, false, arc)
        }
    }
}
