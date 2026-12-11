package com.sappa.plume.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.sappa.plume.R
import com.sappa.plume.data.KbTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ShiftState { OFF, ON, LOCKED }

/**
 * The key area. Draws with plain Canvas calls (no child views) so typing stays fast, and reports
 * presses to [listener]. Key previews and long-press popups are drawn by [overlay] so they can
 * rise above the top row.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val overlay: PreviewHost) : View(context) {

    interface Listener {
        fun onPress(key: Key)
        fun onKey(key: Key, override: String?)
        fun onSpaceCursor(steps: Int)
        fun onSpaceLongPress()
        fun onDeleteSwipe(words: Int)
        fun onDeleteSwipeEnd(commit: Boolean)
        fun onOneHanded(action: OneHandedAction)
        /** Swipe typing: the finger traced [path] across the letters; [keys] gives each letter's centre. */
        fun onGlide(path: List<android.graphics.PointF>, keys: Map<Char, android.graphics.PointF>, keyWidth: Float) {}
    }

    enum class OneHandedAction { SWAP, EXIT }

    /** Something that can draw floating previews above the keys (the keyboard's root view). */
    interface PreviewHost {
        fun showPreview(bubble: RectF?, label: String?, popup: Popup?)
        fun keyAreaOffset(child: View): Pair<Float, Float>
    }

    class Popup(val cells: List<RectF>, val labels: List<String>, var selected: Int)

    private class Box(val key: Key, val rect: RectF)

    var listener: Listener? = null
    var theme: KbTheme = KbTheme.PEARL
        set(v) { field = v; invalidate() }
    var keyBorders = true
    var popupOnPress = true
    var longPressMs = 300L
    var heightScale = 1f
    /** "rounded", "square" or "round". */
    var keyShape = "rounded"
    var textScale = 1f
        set(v) { field = v; requestLayout() }
    var oneHanded = "off"
        set(v) { field = v; requestLayout(); computeBoxes() }
    var spaceLabel = "English"
    /** Swipe (glide) typing on the letter layout. */
    var glideEnabled = true

    private val trail = ArrayList<android.graphics.PointF>()
    private var trailAlpha = 0f
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fadeTrail = object : Runnable {
        override fun run() {
            trailAlpha -= 0.12f
            if (trailAlpha <= 0f) { trailAlpha = 0f; trail.clear() } else mainHandler.postDelayed(this, 16)
            invalidate()
        }
    }

    var layout: Layout = Layouts.alpha(false, true, true, FieldKind.TEXT)
        set(v) { field = v; computeBoxes(); requestLayout(); invalidate() }
    var shift = ShiftState.OFF
        set(v) { if (field != v) { field = v; invalidate() } }
    var enterIcon: Int = R.drawable.ic_keyboard_return
        set(v) { field = v; invalidate() }

    private val boxes = ArrayList<Box>()
    private val dp = resources.displayMetrics.density
    private fun dp(v: Float) = v * dp
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val fnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val icons = HashMap<Int, Drawable>()
    private fun icon(res: Int): Drawable = icons.getOrPut(res) { ContextCompat.getDrawable(context, res)!!.mutate() }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val touchSlop = dp(9f)
    private val sideWidthFraction = 0.16f

    // ---- Geometry ----

    private fun rowHeight(row: KeyRow): Float {
        val base = when (layout.kind) {
            Layout.Kind.NUMPAD, Layout.Kind.PHONE -> 56f
            else -> if (layout.kind == Layout.Kind.ALPHA && row.keys.size == 10 && row.keys[0].label == "1") 44f else 54f
        }
        return dp(base) * heightScale
    }

    private val padTop get() = dp(5f)
    private val padBottom get() = dp(6f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = padTop + padBottom + layout.rows.sumOf { rowHeight(it).toDouble() }.toFloat()
        setMeasuredDimension(w, h.roundToInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = computeBoxes()

    private fun keyArea(): Pair<Float, Float> {
        val w = width.toFloat()
        return when (oneHanded) {
            "left" -> 0f to w * (1 - sideWidthFraction)
            "right" -> w * sideWidthFraction to w
            else -> 0f to w
        }
    }

    private fun computeBoxes() {
        boxes.clear()
        if (width == 0) return
        val (areaL, areaR) = keyArea()
        val side = dp(3f)
        val usable = areaR - areaL - side * 2
        var y = padTop
        for (row in layout.rows) {
            val units = row.keys.sumOf { it.width.toDouble() }.toFloat() + row.sidePad * 2
            val unitW = usable / max(units, 10f).let { if (units < 10f) 10f else units }
            val totalRowW = (row.keys.sumOf { it.width.toDouble() }.toFloat()) * unitW
            var x = areaL + side + (usable - totalRowW) / 2f
            val rh = rowHeight(row)
            for (k in row.keys) {
                val kw = k.width * unitW
                boxes += Box(k, RectF(x, y, x + kw, y + rh))
                x += kw
            }
            y += rh
        }
    }

    // ---- Drawing ----

    private val tmp = RectF()

    override fun onDraw(canvas: Canvas) {
        val t = theme
        val gapX = dp(3f)
        val gapY = dp(4.5f)
        val radius = when (keyShape) { "square" -> dp(3f); "round" -> dp(20f); else -> dp(8.5f) }
        textPaint.textSize = sp(23f) * min(1.12f, max(0.9f, heightScale)) * textScale
        fnTextPaint.textSize = sp(15f)
        hintPaint.textSize = sp(10.5f)
        val upper = shift != ShiftState.OFF && layout.kind == Layout.Kind.ALPHA

        for (b in boxes) {
            val k = b.key
            tmp.set(b.rect.left + gapX, b.rect.top + gapY, b.rect.right - gapX, b.rect.bottom - gapY)
            val pressed = pressedKeys.contains(k)
            val fn = k.isFunctional
            val isEnter = k.type == KeyType.ENTER
            val bg = when {
                isEnter && pressed -> ColorUtils.blendARGB(t.accent, if (t.dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), 0.18f)
                isEnter -> t.accent
                pressed -> t.keyPressed
                k.type == KeyType.SHIFT && shift == ShiftState.LOCKED -> ColorUtils.blendARGB(t.keyFn, t.accent, 0.35f)
                fn -> t.keyFn
                else -> t.key
            }
            val drawBg = keyBorders || isEnter || pressed
            // Pill-shaped ?123 / ABC and Enter on the bottom row (unless square keys were chosen).
            val pill = keyShape != "square" && layout.kind != Layout.Kind.NUMPAD && layout.kind != Layout.Kind.PHONE &&
                (isEnter || k.type == KeyType.TO_SYMBOLS || k.type == KeyType.TO_ALPHA)
            val kr = if (pill) min(tmp.height(), tmp.width()) / 2f else radius
            if (drawBg) {
                if (keyBorders && Color.alpha(t.shadow) > 0) {
                    keyPaint.color = t.shadow
                    canvas.drawRoundRect(tmp.left, tmp.top + dp(1.2f), tmp.right, tmp.bottom + dp(1.2f), kr, kr, keyPaint)
                }
                keyPaint.color = bg
                if (isEnter && !keyBorders) {
                    // Borderless themes still get a round accent pill for Enter.
                    val r = min(tmp.height(), tmp.width()) / 2f
                    canvas.drawRoundRect(tmp, r, r, keyPaint)
                } else canvas.drawRoundRect(tmp, kr, kr, keyPaint)
            }

            val cx = tmp.centerX(); val cy = tmp.centerY()
            val fg = if (isEnter) t.onAccent else if (fn) t.textFn else t.text
            when (k.type) {
                KeyType.SHIFT -> drawIcon(canvas, when (shift) {
                    ShiftState.OFF -> R.drawable.ic_shift
                    ShiftState.ON -> R.drawable.ic_shift_on
                    ShiftState.LOCKED -> R.drawable.ic_caps_lock
                }, cx, cy, if (shift == ShiftState.LOCKED) t.accent else fg, 23f)
                KeyType.DELETE -> drawIcon(canvas, R.drawable.ic_backspace, cx, cy, fg, 22f)
                KeyType.ENTER -> drawIcon(canvas, enterIcon, cx, cy, fg, 23f)
                KeyType.EMOJI -> drawIcon(canvas, R.drawable.ic_sentiment_satisfied, cx, cy, fg, 22f)
                KeyType.LANG -> drawIcon(canvas, R.drawable.ic_language, cx, cy, fg, 22f)
                KeyType.SPACE -> {
                    if (layout.kind == Layout.Kind.ALPHA && spaceLabel.isNotEmpty()) {
                        hintPaint.color = t.hint; hintPaint.textSize = sp(12.5f)
                        canvas.drawText(spaceLabel, cx, cy - (hintPaint.ascent() + hintPaint.descent()) / 2, hintPaint)
                        hintPaint.textSize = sp(10.5f)
                    } else if (layout.kind == Layout.Kind.NUMPAD || layout.kind == Layout.Kind.PHONE) {
                        drawIcon(canvas, R.drawable.ic_space_bar, cx, cy, fg, 22f)
                    }
                }
                KeyType.TO_SYMBOLS, KeyType.TO_ALPHA, KeyType.TO_MORE -> {
                    fnTextPaint.color = fg
                    canvas.drawText(k.label, cx, cy - (fnTextPaint.ascent() + fnTextPaint.descent()) / 2, fnTextPaint)
                }
                else -> {
                    val label = if (upper && k.label.length == 1) k.label.uppercase() else k.label
                    val p = if (label.length > 2) fnTextPaint else textPaint
                    p.color = fg
                    canvas.drawText(label, cx, cy - (p.ascent() + p.descent()) / 2, p)
                    k.hint?.let { h ->
                        hintPaint.color = t.hint
                        canvas.drawText(h, tmp.right - dp(8f), tmp.top + dp(13f), hintPaint)
                    }
                }
            }
        }

        // One-handed side controls.
        if (oneHanded != "off") {
            val (areaL, areaR) = keyArea()
            val sideL = if (oneHanded == "left") areaR else 0f
            val sideR = if (oneHanded == "left") width.toFloat() else areaL
            val scx = (sideL + sideR) / 2
            drawIcon(canvas, R.drawable.ic_swap_horiz, scx, height * 0.33f, t.textFn, 26f)
            drawIcon(canvas, R.drawable.ic_open_with, scx, height * 0.66f, t.textFn, 24f)
        }
        if (trail.size > 1 && trailAlpha > 0f) {
            trailPaint.color = t.accent
            trailPaint.alpha = (trailAlpha * 200).toInt()
            trailPaint.strokeWidth = dp(5f)
            val path = android.graphics.Path()
            path.moveTo(trail[0].x, trail[0].y)
            for (k in 1 until trail.size) path.lineTo(trail[k].x, trail[k].y)
            canvas.drawPath(path, trailPaint)
        }
    }

    private fun drawIcon(canvas: Canvas, res: Int, cx: Float, cy: Float, color: Int, sizeDp: Float) {
        val d = icon(res)
        val s = (dp(sizeDp) / 2).roundToInt()
        d.setBounds(cx.roundToInt() - s, cy.roundToInt() - s, cx.roundToInt() + s, cy.roundToInt() + s)
        d.setTint(color)
        d.draw(canvas)
    }

    // ---- Touch ----

    private enum class Mode { NORMAL, POPUP, SPACE_DRAG, DELETE_SWIPE, CONSUMED, GLIDE }

    private inner class Ptr(val id: Int, var box: Box?, val downX: Float, val downY: Float) {
        var mode = Mode.NORMAL
        var popup: Popup? = null
        var lastSteps = 0
        var lastWords = 0
        var lastX = downX
        var lastY = downY
        val longPress = Runnable { onLongPress(this) }
        val repeat = object : Runnable {
            var count = 0
            override fun run() {
                if (mode != Mode.NORMAL) return
                box?.let { listener?.onKey(it.key, null) }
                count++
                mainHandler.postDelayed(this, if (count > 12) 35 else 65)
            }
        }
    }

    private val pointers = LinkedHashMap<Int, Ptr>()
    private val pressedKeys = HashSet<Key>()

    /**
     * For the tap being delivered to onKey: how far the finger was from the centre of each letter key,
     * in key widths. Used to rank words by where the finger actually landed (touch-aware correction).
     */
    var lastTap: Map<Char, Float>? = null
        private set

    private fun letterDistances(x: Float, y: Float): Map<Char, Float> {
        val out = HashMap<Char, Float>(32)
        for (b in boxes) {
            val t = b.key.text
            if (b.key.type != KeyType.CHAR || t.length != 1 || !t[0].isLetter()) continue
            val dx = (x - b.rect.centerX()) / b.rect.width()
            val dy = (y - b.rect.centerY()) / b.rect.height()
            val d = kotlin.math.sqrt(dx * dx + dy * dy)
            if (d < 1.6f) out[t[0].lowercaseChar()] = d
        }
        return out
    }

    private fun boxAt(x: Float, y: Float): Box? {
        if (boxes.isEmpty()) return null
        var best: Box? = null
        var bestDist = Float.MAX_VALUE
        for (b in boxes) {
            if (b.rect.contains(x, y)) return b
            val dx = max(0f, max(b.rect.left - x, x - b.rect.right))
            val dy = max(0f, max(b.rect.top - y, y - b.rect.bottom))
            val d = dx * dx + dy * dy
            if (d < bestDist) { bestDist = d; best = b }
        }
        return if (bestDist < dp(30f) * dp(30f)) best else null
    }

    private fun inSideArea(x: Float): Boolean {
        if (oneHanded == "off") return false
        val (l, r) = keyArea()
        return x < l || x > r
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i); val y = e.getY(i)
                if (inSideArea(x)) {
                    if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                        listener?.onOneHanded(if (y < height / 2f) OneHandedAction.SWAP else OneHandedAction.EXIT)
                    }
                    return true
                }
                // Fast typing: a new finger finishes the key held by the previous one.
                for (p in pointers.values.toList()) {
                    if (p.mode == Mode.NORMAL && p.box?.key?.let { it.type == KeyType.CHAR || it.type == KeyType.TEXT } == true) {
                        release(p, commit = true)
                        pointers.remove(p.id)
                    }
                }
                val p = Ptr(e.getPointerId(i), boxAt(x, y), x, y)
                pointers[p.id] = p
                press(p)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val p = pointers[e.getPointerId(i)] ?: continue
                    p.lastX = e.getX(i); p.lastY = e.getY(i)
                    move(p, e.getX(i), e.getY(i))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                pointers.remove(id)?.let { release(it, commit = true) }
            }
            MotionEvent.ACTION_CANCEL -> {
                pointers.values.forEach { release(it, commit = false) }
                pointers.clear()
            }
        }
        return true
    }

    private fun press(p: Ptr) {
        val b = p.box ?: return
        val k = b.key
        pressedKeys += k
        invalidate()
        listener?.onPress(k)
        when (k.type) {
            KeyType.CHAR, KeyType.TEXT -> {
                if (popupOnPress) showBubble(b)
                if (k.popup.isNotEmpty() || k.hint != null) mainHandler.postDelayed(p.longPress, longPressMs)
            }
            KeyType.DELETE -> {
                listener?.onKey(k, null)
                mainHandler.postDelayed(p.repeat, 380)
            }
            KeyType.SHIFT -> listener?.onKey(k, null)
            KeyType.SPACE -> mainHandler.postDelayed(p.longPress, 550)
            else -> Unit
        }
    }

    private fun move(p: Ptr, x: Float, y: Float) {
        val b = p.box ?: return
        val dx = x - p.downX
        when (p.mode) {
            Mode.POPUP -> {
                val pop = p.popup ?: return
                val (ox, _) = overlay.keyAreaOffset(this)
                val rx = x + ox
                var idx = pop.cells.indexOfFirst { rx >= it.left && rx < it.right }
                if (idx < 0) idx = if (rx < pop.cells.first().left) 0 else pop.cells.lastIndex
                if (idx != pop.selected) { pop.selected = idx; overlay.showPreview(null, null, pop) }
            }
            Mode.SPACE_DRAG -> {
                val steps = (dx / dp(11f)).toInt()
                if (steps != p.lastSteps) { listener?.onSpaceCursor(steps - p.lastSteps); p.lastSteps = steps }
            }
            Mode.DELETE_SWIPE -> {
                val words = max(0, (-dx / dp(26f)).toInt())
                if (words != p.lastWords) { p.lastWords = words; listener?.onDeleteSwipe(words) }
            }
            Mode.NORMAL -> when (b.key.type) {
                KeyType.SPACE -> if (abs(dx) > touchSlop * 1.3f) {
                    mainHandler.removeCallbacks(p.longPress); p.mode = Mode.SPACE_DRAG
                    p.lastSteps = 0
                }
                KeyType.DELETE -> if (dx < -touchSlop * 2.2f) {
                    mainHandler.removeCallbacks(p.repeat); p.mode = Mode.DELETE_SWIPE; p.lastWords = 0
                    listener?.onDeleteSwipe(0)
                }
                KeyType.CHAR, KeyType.TEXT -> if (glideEnabled && layout.kind == Layout.Kind.ALPHA && pointers.size == 1 &&
                    isLetterKey(b.key) && kotlin.math.hypot(x - p.downX, y - p.downY) > b.rect.width() * 0.9f &&
                    boxAt(x, y).let { it == null || it !== b }) {
                    // Swipe typing starts once the finger travels most of a key away and has left the key
                    // it started on, so a slightly sliding tap still types a letter.
                    mainHandler.removeCallbacks(p.longPress)
                    pressedKeys -= b.key
                    p.mode = Mode.GLIDE
                    overlay.showPreview(null, null, null)
                    mainHandler.removeCallbacks(fadeTrail)
                    trail.clear(); trail += android.graphics.PointF(p.downX, p.downY); trail += android.graphics.PointF(x, y)
                    trailAlpha = 1f
                    invalidate()
                } else {
                    val now = boxAt(x, y)
                    if (now != null && now !== b && (now.key.type == KeyType.CHAR || now.key.type == KeyType.TEXT)) {
                        // Slide to a neighbouring key: the key under the finger is typed on release.
                        mainHandler.removeCallbacks(p.longPress)
                        pressedKeys -= b.key
                        p.box = now
                        pressedKeys += now.key
                        if (popupOnPress) showBubble(now)
                        if (now.key.popup.isNotEmpty() || now.key.hint != null) mainHandler.postDelayed(p.longPress, longPressMs)
                        invalidate()
                    }
                }
                else -> Unit
            }
            Mode.CONSUMED -> Unit
            Mode.GLIDE -> {
                val last = trail.lastOrNull()
                if (last == null || kotlin.math.hypot(x - last.x, y - last.y) > dp(2f)) { trail += android.graphics.PointF(x, y); invalidate() }
            }
        }
    }

    private fun isLetterKey(k: Key) = k.type == KeyType.CHAR && k.text.length == 1 && k.text[0].isLetter()

    private fun letterCentres(): Map<Char, android.graphics.PointF> {
        val m = HashMap<Char, android.graphics.PointF>(32)
        for (b in boxes) if (isLetterKey(b.key)) m[b.key.text[0].lowercaseChar()] = android.graphics.PointF(b.rect.centerX(), b.rect.centerY())
        return m
    }

    private fun release(p: Ptr, commit: Boolean) {
        mainHandler.removeCallbacks(p.longPress)
        mainHandler.removeCallbacks(p.repeat)
        val b = p.box
        if (b != null) {
            pressedKeys -= b.key
            val k = b.key
            if (commit) when (p.mode) {
                Mode.POPUP -> p.popup?.let { pop -> listener?.onKey(k, pop.labels.getOrNull(pop.selected)) }
                Mode.DELETE_SWIPE -> listener?.onDeleteSwipeEnd(true)
                Mode.SPACE_DRAG, Mode.CONSUMED -> Unit
                Mode.GLIDE -> {
                    val w = boxes.firstOrNull { isLetterKey(it.key) }?.rect?.width() ?: dp(36f)
                    listener?.onGlide(ArrayList(trail), letterCentres(), w)
                }
                Mode.NORMAL -> when (k.type) {
                    KeyType.DELETE, KeyType.SHIFT -> Unit
                    else -> {
                        lastTap = if (k.type == KeyType.CHAR && k.text.length == 1 && k.text[0].isLetter()) letterDistances(p.lastX, p.lastY) else null
                        listener?.onKey(k, null)
                        lastTap = null
                    }
                }
            } else if (p.mode == Mode.DELETE_SWIPE) listener?.onDeleteSwipeEnd(false)
        }
        if (p.mode == Mode.GLIDE) mainHandler.postDelayed(fadeTrail, 60)
        if (pointers.values.none { it !== p && it.mode == Mode.POPUP }) overlay.showPreview(null, null, null)
        invalidate()
    }

    private fun showBubble(b: Box) {
        val (ox, oy) = overlay.keyAreaOffset(this)
        val upper = shift != ShiftState.OFF && layout.kind == Layout.Kind.ALPHA
        val label = if (upper) b.key.label.uppercase() else b.key.label
        val w = b.rect.width() - dp(6f)
        val h = b.rect.height() * 1.12f
        val left = b.rect.left + dp(3f) + ox
        val bottom = b.rect.top + dp(2f) + oy
        val top = max(0f, bottom - h)
        overlay.showPreview(RectF(left, top, left + w, top + h), label, null)
    }

    private fun onLongPress(p: Ptr) {
        val b = p.box ?: return
        val k = b.key
        if (k.type == KeyType.SPACE) {
            p.mode = Mode.CONSUMED
            listener?.onSpaceLongPress()
            return
        }
        val upper = shift != ShiftState.OFF && layout.kind == Layout.Kind.ALPHA
        val options = (listOfNotNull(k.hint) + k.popup).map { if (upper) it.uppercase() else it }
        if (options.isEmpty()) return
        listener?.onPress(k)
        val (ox, oy) = overlay.keyAreaOffset(this)
        val cellW = max(b.rect.width() - dp(4f), dp(34f))
        val cellH = b.rect.height() - dp(4f)
        val total = cellW * options.size
        val (areaL, areaR) = keyArea()
        var left = b.rect.centerX() - cellW / 2
        if (left + total > areaR - dp(2f)) left = areaR - dp(2f) - total
        if (left < areaL + dp(2f)) left = areaL + dp(2f)
        val top = max(dp(2f), b.rect.top - cellH - dp(6f) + oy)
        val cells = options.indices.map { i ->
            RectF(left + ox + i * cellW, top, left + ox + (i + 1) * cellW, top + cellH)
        }
        p.popup = Popup(cells, options, 0)
        p.mode = Mode.POPUP
        overlay.showPreview(null, null, p.popup)
    }

    fun cancelAll() {
        pointers.values.forEach { mainHandler.removeCallbacks(it.longPress); mainHandler.removeCallbacks(it.repeat) }
        pointers.clear(); pressedKeys.clear()
        overlay.showPreview(null, null, null)
        invalidate()
    }
}

private object Color { fun alpha(c: Int) = c ushr 24 }
