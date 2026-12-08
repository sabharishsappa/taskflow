package com.sappa.ramlens.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.sappa.ramlens.BarRenderer
import com.sappa.ramlens.Fmt
import com.sappa.ramlens.Segment

/** In-app version of the segmented RAM bar, drawn with the same renderer as the notification. */
class SegmentBarView(context: Context, private val heightDp: Float = 18f) : View(context) {
    private var segments: List<Segment> = emptyList()
    private var total = 0L
    private var availColor = 0
    private val rect = RectF()

    fun set(segments: List<Segment>, total: Long, availColor: Int) {
        this.segments = segments; this.total = total; this.availColor = availColor
        contentDescription = segments.joinToString { "${it.label} ${Fmt.mb(it.bytes)}" }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (heightDp * resources.displayMetrics.density).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    override fun onDraw(canvas: Canvas) {
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        BarRenderer.draw(canvas, rect, segments, total, availColor, 2f * resources.displayMetrics.density)
    }
}

/** 24-hour activity histogram for "which part of the day" insights. */
class HourChartView(
    context: Context,
    private val pal: Pal,
    private val barColor: Int = pal.accent,
    private val emptyColor: Int = pal.surface2,
    labelColor: Int = pal.text3,
) : View(context) {
    private var values = LongArray(24)
    private var highlight = -1
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = labelColor
        textSize = 10.5f * context.resources.displayMetrics.scaledDensity
    }
    private val r = RectF()

    fun set(values: LongArray) {
        this.values = values
        highlight = if (values.any { it > 0 }) values.indices.maxByOrNull { values[it] } ?: -1 else -1
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (150 * resources.displayMetrics.density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val labelH = 18 * d
        val chartH = height - labelH
        val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
        val slot = width / 24f
        val bw = slot * 0.62f
        for (h in 0 until 24) {
            val cx = slot * h + slot / 2
            val frac = values[h].toFloat() / max
            val bh = (chartH - 4 * d) * frac
            r.set(cx - bw / 2, chartH - bh.coerceAtLeast(3 * d), cx + bw / 2, chartH)
            bar.color = when {
                values[h] == 0L -> emptyColor
                h == highlight -> barColor
                else -> (barColor and 0x00FFFFFF) or 0x80000000.toInt()
            }
            canvas.drawRoundRect(r, bw / 2.5f, bw / 2.5f, bar)
            if (h % 6 == 0) canvas.drawText(Fmt.hourShort(h), cx, height - 3 * d, txt)
        }
    }
}

/** Compact 24-cell strip showing when in the day a single app is used. */
class HeatStripView(context: Context, private val pal: Pal, private val color: Int) : View(context) {
    private var values = LongArray(24)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    fun set(values: LongArray) { this.values = values; invalidate() }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (8 * resources.displayMetrics.density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
        val slot = width / 24f
        val gap = 1.5f * resources.displayMetrics.density
        for (h in 0 until 24) {
            val f = values[h].toFloat() / max
            p.color = if (values[h] == 0L) pal.surface2 else {
                val a = (60 + 195 * f).toInt().coerceIn(0, 255)
                (color and 0x00FFFFFF) or (a shl 24)
            }
            r.set(slot * h, 0f, slot * (h + 1) - gap, height.toFloat())
            canvas.drawRoundRect(r, gap * 1.5f, gap * 1.5f, p)
        }
    }
}
