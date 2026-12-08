package com.sappa.plume.ime

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.sappa.plume.R
import com.sappa.plume.data.KbTheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Full-height voice typing panel: animated mic, status line, language chip, delete and back. */
@SuppressLint("ViewConstructor")
class VoicePanel(context: Context, private val theme: KbTheme) : View(context) {

    interface Listener {
        fun onMicToggle()
        fun onVoiceBack()
        fun onVoiceDelete()
        fun onLanguageChip()
        fun onVoiceSettings()
    }

    var listener: Listener? = null
    var status = "Speak now"
        set(v) { field = v; invalidate() }
    var language = "English"
        set(v) { field = v; invalidate() }
    var listening = false
        set(v) { field = v; if (v) anim.start() else { anim.cancel(); level = 0f }; invalidate() }

    private var level = 0f
    private var smooth = 0f
    private var phase = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1600; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; smooth += (level - smooth) * 0.25f; invalidate() }
    }

    fun setLevel(rmsDb: Float) { level = ((rmsDb + 2f) / 12f).coerceIn(0f, 1f) }

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val icons = HashMap<Int, Drawable>()
    private fun icon(res: Int) = icons.getOrPut(res) { ContextCompat.getDrawable(context, res)!!.mutate() }

    private val micRect = RectF(); private val backRect = RectF(); private val delRect = RectF()
    private val chipRect = RectF(); private val gearRect = RectF()
    private var pressed: RectF? = null

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); anim.cancel() }

    override fun onDraw(c: Canvas) {
        val t = theme
        c.drawColor(t.bg)
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2
        val cy = h * 0.47f
        val r = min(dp(38f), h * 0.17f)

        // Status line.
        tp.textSize = dp(17f); tp.color = t.text; tp.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val s = TextUtils.ellipsize(status, tp, w - dp(96f), TextUtils.TruncateAt.END).toString()
        c.drawText(s, cx, dp(34f), tp)

        // Pulsing rings.
        if (listening) {
            for (i in 0 until 3) {
                val ph = (phase + i / 3f) % 1f
                val rr = r + dp(10f) + ph * dp(34f) * (0.5f + smooth)
                p.color = ColorUtils.setAlphaComponent(t.accent, ((1 - ph) * 70).roundToInt())
                c.drawCircle(cx, cy, rr, p)
            }
            p.color = ColorUtils.setAlphaComponent(t.accent, 60)
            c.drawCircle(cx, cy, r + dp(6f) + smooth * dp(18f), p)
        }
        p.color = if (listening) t.accent else t.keyFn
        c.drawCircle(cx, cy, r, p)
        drawIcon(c, if (listening) R.drawable.ic_mic else R.drawable.ic_mic_none, cx, cy,
            if (listening) t.onAccent else t.text, r * 0.9f)
        micRect.set(cx - r - dp(12f), cy - r - dp(12f), cx + r + dp(12f), cy + r + dp(12f))

        tp.textSize = dp(13f); tp.color = t.hint; tp.typeface = Typeface.DEFAULT
        c.drawText(if (listening) "Tap to pause" else "Tap to speak", cx, cy + r + dp(30f), tp)

        // Bottom row: back to keyboard, language chip, delete.
        val by = h - dp(32f)
        backRect.set(dp(10f), by - dp(22f), dp(66f), by + dp(22f))
        delRect.set(w - dp(66f), by - dp(22f), w - dp(10f), by + dp(22f))
        roundKey(c, backRect, t.keyFn); drawIcon(c, R.drawable.ic_keyboard, backRect.centerX(), by, t.textFn, dp(24f))
        roundKey(c, delRect, t.keyFn); drawIcon(c, R.drawable.ic_backspace, delRect.centerX(), by, t.textFn, dp(22f))

        tp.textSize = dp(14f); tp.color = t.text; tp.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val chipW = max(dp(120f), tp.measureText(language) + dp(56f))
        chipRect.set(cx - chipW / 2, by - dp(18f), cx + chipW / 2, by + dp(18f))
        p.color = if (pressed === chipRect) t.keyPressed else t.key
        c.drawRoundRect(chipRect, dp(18f), dp(18f), p)
        drawIcon(c, R.drawable.ic_language, chipRect.left + dp(20f), by, t.accent, dp(18f))
        c.drawText(language, chipRect.centerX() + dp(10f), by - (tp.ascent() + tp.descent()) / 2, tp)

        gearRect.set(w - dp(52f), dp(8f), w - dp(8f), dp(52f))
        if (pressed === gearRect) { p.color = t.keyPressed; c.drawCircle(gearRect.centerX(), gearRect.centerY(), dp(20f), p) }
        drawIcon(c, R.drawable.ic_tune, gearRect.centerX(), gearRect.centerY(), t.hint, dp(22f))
    }

    private fun roundKey(c: Canvas, r: RectF, color: Int) {
        p.color = if (pressed === r) theme.keyPressed else color
        c.drawRoundRect(r, dp(10f), dp(10f), p)
    }

    private fun drawIcon(c: Canvas, res: Int, cx: Float, cy: Float, color: Int, size: Float) {
        val dr = icon(res); val s = (size / 2).roundToInt()
        dr.setBounds(cx.roundToInt() - s, cy.roundToInt() - s, cx.roundToInt() + s, cy.roundToInt() + s)
        dr.setTint(color); dr.draw(c)
    }

    private val repeat = object : Runnable {
        override fun run() { listener?.onVoiceDelete(); postDelayed(this, 60) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val hit = listOf(micRect, backRect, delRect, chipRect, gearRect).firstOrNull { it.contains(e.x, e.y) }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = hit; invalidate()
                if (hit === delRect) { listener?.onVoiceDelete(); postDelayed(repeat, 400) }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(repeat)
                val was = pressed; pressed = null; invalidate()
                if (was != null && was === hit) when (hit) {
                    micRect -> listener?.onMicToggle()
                    backRect -> listener?.onVoiceBack()
                    chipRect -> listener?.onLanguageChip()
                    gearRect -> listener?.onVoiceSettings()
                }
            }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(repeat); pressed = null; invalidate() }
        }
        return true
    }
}
