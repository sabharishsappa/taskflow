package com.sappa.plume.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import com.sappa.plume.data.KbTheme

/** Vertical stack (strip + key area) that also draws key previews and long-press popups on top. */
@SuppressLint("ViewConstructor")
class KeyboardRoot(context: Context, var theme: KbTheme) : LinearLayout(context), KeyboardView.PreviewHost {

    private var bubble: RectF? = null
    private var bubbleLabel: String? = null
    private var popup: KeyboardView.Popup? = null

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val hidePreview = Runnable { bubble = null; bubbleLabel = null; invalidate() }

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
    }

    override fun showPreview(bubble: RectF?, label: String?, popup: KeyboardView.Popup?) {
        removeCallbacks(hidePreview)
        if (bubble == null && popup == null) {
            this.popup = null
            // Keep the bubble a moment so quick taps still flash a preview.
            postDelayed(hidePreview, 70)
            invalidate()
            return
        }
        if (popup != null) { this.popup = popup; this.bubble = null } else { this.bubble = bubble; bubbleLabel = label }
        invalidate()
    }

    override fun keyAreaOffset(child: View): Pair<Float, Float> {
        var x = 0f; var y = 0f
        var v: View = child
        while (v !== this) {
            x += v.left; y += v.top
            v = v.parent as? View ?: break
        }
        return x to y
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val t = theme
        bubble?.let { r ->
            paint.color = ColorUtils.setAlphaComponent(0xFF000000.toInt(), if (t.dark) 90 else 40)
            canvas.drawRoundRect(r.left, r.top + 2 * d, r.right, r.bottom + 2 * d, 10 * d, 10 * d, paint)
            paint.color = t.preview
            canvas.drawRoundRect(r, 10 * d, 10 * d, paint)
            text.color = t.text
            text.textSize = minOf(r.height() * 0.55f, 34 * d)
            canvas.drawText(bubbleLabel ?: "", r.centerX(), r.centerY() - (text.ascent() + text.descent()) / 2, text)
        }
        popup?.let { p ->
            val first = p.cells.first(); val last = p.cells.last()
            val bounds = RectF(first.left - 4 * d, first.top - 4 * d, last.right + 4 * d, last.bottom + 4 * d)
            paint.color = ColorUtils.setAlphaComponent(0xFF000000.toInt(), if (t.dark) 110 else 50)
            canvas.drawRoundRect(bounds.left, bounds.top + 3 * d, bounds.right, bounds.bottom + 3 * d, 14 * d, 14 * d, paint)
            paint.color = t.preview
            canvas.drawRoundRect(bounds, 14 * d, 14 * d, paint)
            p.cells.forEachIndexed { i, c ->
                val sel = i == p.selected
                if (sel) {
                    paint.color = t.accent
                    canvas.drawRoundRect(c.left + 2 * d, c.top + 2 * d, c.right - 2 * d, c.bottom - 2 * d, 10 * d, 10 * d, paint)
                }
                val label = p.labels[i]
                text.color = if (sel) t.onAccent else t.text
                text.textSize = if (label.length > 2) 15 * d else minOf(c.height() * 0.48f, 26 * d)
                canvas.drawText(label, c.centerX(), c.centerY() - (text.ascent() + text.descent()) / 2, text)
            }
        }
    }
}
