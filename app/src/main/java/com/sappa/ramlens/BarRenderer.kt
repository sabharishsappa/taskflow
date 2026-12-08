package com.sappa.ramlens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Draws the horizontal segmented RAM bar. Shared by the notification (as a bitmap) and the in-app view. */
object BarRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, rect: RectF, segments: List<Segment>, total: Long, availColor: Int, gapPx: Float) {
        if (total <= 0) return
        val r = rect.height() / 2f
        val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        paint.color = availColor
        canvas.drawRect(rect, paint)
        var x = rect.left
        val w = rect.width()
        for ((i, s) in segments.withIndex()) {
            if (s.bytes <= 0) continue
            val sw = (s.bytes.toDouble() / total * w).toFloat()
            if (sw < 0.5f) { x += sw; continue }
            paint.color = s.color
            val right = (x + sw).coerceAtMost(rect.right)
            // A hairline gap separates neighbouring segments without hiding small ones.
            val gap = if (i < segments.size - 1 && sw > gapPx * 3) gapPx else 0f
            canvas.drawRect(x, rect.top, right - gap, rect.bottom, paint)
            x = right
        }
        canvas.restore()
    }

    fun bitmap(widthPx: Int, heightPx: Int, segments: List<Segment>, total: Long, availColor: Int, gapPx: Float): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx.coerceAtLeast(10), heightPx.coerceAtLeast(4), Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat()), segments, total, availColor, gapPx)
        return bmp
    }

    /** Status-bar icon showing the usage percentage as digits. Android tints it to match the status bar. */
    fun percentIcon(sizePx: Int, percent: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
        }
        val text = percent.coerceIn(0, 100).toString()
        p.textSize = sizePx * (if (text.length >= 3) 0.62f else 0.84f)
        val fm = p.fontMetrics
        val y = sizePx / 2f - (fm.ascent + fm.descent) / 2f
        c.drawText(text, sizePx / 2f, y, p)
        return bmp
    }
}
