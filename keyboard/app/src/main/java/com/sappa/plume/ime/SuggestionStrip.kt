package com.sappa.plume.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.text.TextPaint
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.sappa.plume.R
import com.sappa.plume.data.KbTheme
import kotlin.math.roundToInt

/**
 * The row above the keys. Shows word suggestions while typing, otherwise a toolbar.
 * The mic sits at the right end in both states.
 */
@SuppressLint("ViewConstructor")
class SuggestionStrip(context: Context) : View(context) {

    enum class Tool { FIX, CLIPBOARD, TEXT_EDIT, ONE_HANDED, THEMES, SETTINGS, HIDE, EMOJI, FLOAT, LANG, AUTO_MIC }

    interface Listener {
        fun onSuggestion(index: Int, word: String)
        fun onTool(tool: Tool)
        fun onMic()
        fun onBack()
        fun onPasteChip(text: String)
        fun onSuggestionLongPress(word: String)
        fun onMicLongPress()
        fun onActionChip()
    }

    var listener: Listener? = null
    var theme: KbTheme = KbTheme.PEARL
        set(v) { field = v; invalidate() }
    var showMic = true
        set(v) { field = v; invalidate() }

    /** While true the mic pulses to show audio is being captured; the rest of the strip works as usual. */
    var listening = false
        set(v) {
            if (field == v) return
            field = v
            if (v) blinkStart = android.os.SystemClock.uptimeMillis() else level = 0f
            invalidate()
        }
    private var level = 0f
    private var chipRight = 0f
    private var toolsLeft = 0f
    fun setLevel(v: Float) { level = v.coerceIn(0f, 1f) }
    // The pulse is timed from the clock, not a ValueAnimator: animators freeze when the phone's
    // animations are off (battery saver, "Remove animations"), which left the mic recording but still.
    private var blinkStart = 0L
    private val blinkPhase: Float get() {
        if (!listening) return 0f
        val t = ((android.os.SystemClock.uptimeMillis() - blinkStart) % 2200L) / 1100f
        val x = if (t > 1f) 2f - t else t
        return ((1f - kotlin.math.cos(Math.PI * x)) / 2f).toFloat()
    }

    /** Short name of the typing language on the language button (EN, हि, తె). */
    var langLabel = "EN"
        set(v) { field = v; invalidate() }
    /** Whether the mic starts by itself when a text box opens (shown on the auto-mic button). */
    var autoMicOn = false
        set(v) { field = v; invalidate() }

    /** Suggestions: left, centre, right. [boldIndex] marks the autocorrect choice. */
    private var words: List<String> = emptyList()
    private var boldIndex = -1
    private var mode = Mode.TOOLBAR
    private var panelTitle = ""
    private var pasteChip: String? = null
    private var voiceText: String? = null

    private enum class Mode { TOOLBAR, SUGGESTIONS, PANEL, VOICE }

    private val dp = resources.displayMetrics.density
    private fun dp(v: Float) = v * dp
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16.5f, resources.displayMetrics)
    }
    private val bold = Typeface.create("sans-serif-medium", Typeface.BOLD)
    private val normal = Typeface.create("sans-serif", Typeface.NORMAL)
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = HashMap<Int, Drawable>()
    private fun icon(res: Int) = icons.getOrPut(res) { ContextCompat.getDrawable(context, res)!!.mutate() }

    var showFix = true
        set(v) { field = v; invalidate() }
    private val icons0 = mapOf(
        Tool.FIX to R.drawable.ic_auto_fix_high,
        Tool.CLIPBOARD to R.drawable.ic_content_paste,
        Tool.TEXT_EDIT to R.drawable.ic_open_with,
        Tool.ONE_HANDED to R.drawable.ic_pan_tool,
        Tool.THEMES to R.drawable.ic_palette,
        Tool.SETTINGS to R.drawable.ic_settings,
        Tool.EMOJI to R.drawable.ic_sentiment_satisfied,
        Tool.FLOAT to R.drawable.ic_keyboard,
        Tool.LANG to R.drawable.ic_language,
        Tool.AUTO_MIC to R.drawable.ic_record_voice_over,
        Tool.HIDE to R.drawable.ic_keyboard_hide,
    )
    private var chosen: List<Pair<Tool, Int>> = icons0.entries.take(6).map { it.key to it.value }

    /** Toolbar buttons chosen in settings, in order (names of [Tool]). Settings is always kept. */
    fun setTools(names: List<String>) {
        val list = names.mapNotNull { n -> runCatching { Tool.valueOf(n) }.getOrNull() }
            .filter { it in icons0 }.distinct().toMutableList()
        if (Tool.SETTINGS !in list) list += Tool.SETTINGS
        chosen = list.map { it to icons0.getValue(it) }
        invalidate()
    }
    private val tools get() = if (showFix) chosen else chosen.filter { it.first != Tool.FIX }
    private var actionLabel: String? = null

    private var pressedSlot = -1 // 0..n suggestions, 100+ tools, 200 mic, 300 back/left, 400 chip
    private var downTime = 0L

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(46f).roundToInt())
    }

    fun showSuggestions(list: List<String>, bold: Int) {
        words = list; boldIndex = bold
        mode = if (list.isEmpty()) Mode.TOOLBAR else Mode.SUGGESTIONS
        invalidate()
    }

    fun showToolbar(chip: String?) {
        mode = Mode.TOOLBAR; words = emptyList(); pasteChip = chip; actionLabel = null; invalidate()
    }

    /** A one-tap action chip (e.g. "Undo fix") in place of the toolbar. */
    fun showAction(label: String) {
        mode = Mode.TOOLBAR; words = emptyList(); pasteChip = null; actionLabel = label; invalidate()
    }

    fun showPanel(title: String) { mode = Mode.PANEL; panelTitle = title; invalidate() }

    fun showVoice(text: String) { mode = Mode.VOICE; voiceText = text; invalidate() }

    val isVoice get() = mode == Mode.VOICE
    val isAction get() = mode == Mode.TOOLBAR && actionLabel != null

    private val micW get() = if (showMic && mode != Mode.PANEL) dp(52f) else 0f
    private val leftW get() = dp(48f)

    override fun onDraw(canvas: Canvas) {
        val t = theme
        canvas.drawColor(t.strip)
        val h = height.toFloat()
        val cy = h / 2

        when (mode) {
            Mode.SUGGESTIONS -> {
                drawIcon(canvas, R.drawable.ic_chevron_right, leftW / 2, cy, t.stripText, 24f, pressedSlot == 300)
                val area = width - leftW - micW
                val n = maxOf(3, words.size)
                val slotW = area / n
                val baseSize = paint.textSize
                if (n > 3) paint.textSize = baseSize * 0.86f
                for (i in 0 until n) {
                    val w = words.getOrNull(i) ?: continue
                    val l = leftW + i * slotW
                    if (pressedSlot == i) {
                        bg.color = ColorUtils.setAlphaComponent(t.stripText, 28)
                        canvas.drawRoundRect(RectF(l + dp(4f), dp(6f), l + slotW - dp(4f), h - dp(6f)), dp(10f), dp(10f), bg)
                    }
                    paint.typeface = if (i == boldIndex) bold else normal
                    paint.color = t.stripText
                    val txt = TextUtils.ellipsize(w, paint, slotW - dp(12f), TextUtils.TruncateAt.MIDDLE).toString()
                    canvas.drawText(txt, l + slotW / 2, cy - (paint.ascent() + paint.descent()) / 2, paint)
                    if (i < n - 1) {
                        bg.color = ColorUtils.setAlphaComponent(t.stripText, 40)
                        canvas.drawRect(l + slotW - dp(0.5f), h * 0.3f, l + slotW + dp(0.5f), h * 0.7f, bg)
                    }
                }
                paint.textSize = baseSize
            }
            Mode.TOOLBAR -> {
                val chip = actionLabel ?: pasteChip
                toolsLeft = dp(6f)
                if (chip != null) {
                    // Recently copied text: one tap pastes it.
                    paint.typeface = normal; paint.textSize = sp(14f)
                    // Small chip (at most 40% of the row); the other buttons stay next to it.
                    val maxW = (width - micW) * 0.4f
                    val label = TextUtils.ellipsize(chip.replace('\n', ' '), paint, maxW - dp(56f), TextUtils.TruncateAt.END).toString()
                    val tw = paint.measureText(label) + dp(56f)
                    val r = RectF(dp(10f), dp(7f), dp(10f) + tw, h - dp(7f))
                    bg.color = if (pressedSlot == 400) ColorUtils.blendARGB(t.key, t.accent, 0.25f) else t.key
                    canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, bg)
                    drawIcon(canvas, if (actionLabel != null) R.drawable.ic_undo else R.drawable.ic_content_paste, r.left + dp(20f), cy, t.accent, 18f, false)
                    paint.color = t.text; paint.textAlign = Paint.Align.LEFT
                    canvas.drawText(label, r.left + dp(36f), cy - (paint.ascent() + paint.descent()) / 2, paint)
                    paint.textAlign = Paint.Align.CENTER
                    paint.textSize = sp(16.5f)
                    chipRight = r.right
                    toolsLeft = r.right + dp(4f)
                }
                run {
                    val left = toolsLeft
                    val slot = minOf(dp(56f), (width - micW - left) / tools.size)
                    tools.forEachIndexed { i, (tool, res) ->
                        val cx = left + slot * i + slot / 2
                        when (tool) {
                            Tool.LANG -> {
                                // Language chip: EN / हि / తె
                                if (pressedSlot == 100 + i) { bg.color = ColorUtils.setAlphaComponent(t.stripText, 30); canvas.drawCircle(cx, cy, dp(19f), bg) }
                                bg.color = ColorUtils.setAlphaComponent(t.stripText, 60)
                                val r = RectF(cx - dp(17f), cy - dp(12f), cx + dp(17f), cy + dp(12f))
                                bg.style = Paint.Style.STROKE; bg.strokeWidth = dp(1.5f)
                                canvas.drawRoundRect(r, dp(8f), dp(8f), bg)
                                bg.style = Paint.Style.FILL
                                paint.typeface = bold; paint.color = t.stripText; paint.textSize = sp(13f)
                                canvas.drawText(langLabel, cx, cy - (paint.ascent() + paint.descent()) / 2, paint)
                                paint.textSize = sp(16.5f)
                            }
                            Tool.AUTO_MIC -> {
                                // Auto-mic chip, the same size and shape as the language chip and centred on the
                                // toolbar line: filled accent when on, outlined when off. Mic icon + "A".
                                if (pressedSlot == 100 + i) { bg.color = ColorUtils.setAlphaComponent(t.stripText, 30); canvas.drawCircle(cx, cy, dp(20f), bg) }
                                val r = RectF(cx - dp(19f), cy - dp(12f), cx + dp(19f), cy + dp(12f))
                                if (autoMicOn) {
                                    bg.color = t.accent
                                    canvas.drawRoundRect(r, dp(12f), dp(12f), bg)
                                } else {
                                    bg.color = ColorUtils.setAlphaComponent(t.stripText, 70)
                                    bg.style = Paint.Style.STROKE; bg.strokeWidth = dp(1.5f)
                                    canvas.drawRoundRect(r, dp(12f), dp(12f), bg)
                                    bg.style = Paint.Style.FILL
                                }
                                val fg = if (autoMicOn) t.onAccent else t.stripText
                                drawIcon(canvas, R.drawable.ic_mic, cx - dp(6f), cy, fg, 15f, false)
                                paint.typeface = bold; paint.textSize = sp(12f); paint.color = fg
                                canvas.drawText("A", cx + dp(8f), cy - (paint.ascent() + paint.descent()) / 2, paint)
                                paint.textSize = sp(16.5f)
                            }
                            else -> drawIcon(canvas, res, cx, cy, t.stripText, 22f, pressedSlot == 100 + i)
                        }
                    }
                }
            }
            Mode.PANEL -> {
                drawIcon(canvas, R.drawable.ic_chevron_left, leftW / 2, cy, t.stripText, 26f, pressedSlot == 300)
                paint.typeface = bold; paint.color = t.stripText; paint.textAlign = Paint.Align.LEFT
                canvas.drawText(panelTitle, leftW, cy - (paint.ascent() + paint.descent()) / 2, paint)
                paint.textAlign = Paint.Align.CENTER
            }
            Mode.VOICE -> {
                paint.typeface = normal; paint.color = t.stripText; paint.textAlign = Paint.Align.LEFT
                val txt = TextUtils.ellipsize(voiceText ?: "", paint, width - micW - dp(24f), TextUtils.TruncateAt.START).toString()
                canvas.drawText(txt, dp(16f), cy - (paint.ascent() + paint.descent()) / 2, paint)
                paint.textAlign = Paint.Align.CENTER
            }
        }

        if (micW > 0f) {
            val mx = width - micW / 2
            if (listening) {
                // Soft halo that breathes, grows with the voice level; solid accent dot with the mic.
                bg.color = ColorUtils.setAlphaComponent(t.accent, (40 + 60 * blinkPhase).toInt())
                canvas.drawCircle(mx, cy, dp(17f) + dp(5f) * blinkPhase + dp(6f) * level, bg)
                bg.color = ColorUtils.blendARGB(t.accent, t.onAccent, 0.12f * blinkPhase)
                canvas.drawCircle(mx, cy, dp(16f), bg)
                drawIcon(canvas, R.drawable.ic_mic, mx, cy, t.onAccent, 21f, false)
                // About 30 redraws a second is smooth for a slow pulse and half the work of every frame.
                postInvalidateDelayed(33)
            } else {
                drawIcon(canvas, R.drawable.ic_mic_none, mx, cy, t.stripText, 24f, pressedSlot == 200)
            }
        }
    }

    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private fun drawIcon(c: Canvas, res: Int, cx: Float, cy: Float, color: Int, size: Float, pressed: Boolean) {
        if (pressed) {
            bg.color = ColorUtils.setAlphaComponent(theme.stripText, 30)
            c.drawCircle(cx, cy, dp(19f), bg)
        }
        val d = icon(res)
        val s = (dp(size) / 2).roundToInt()
        d.setBounds(cx.roundToInt() - s, cy.roundToInt() - s, cx.roundToInt() + s, cy.roundToInt() + s)
        d.setTint(color)
        d.draw(c)
    }

    private fun slotAt(x: Float): Int {
        if (micW > 0f && x > width - micW) return 200
        return when (mode) {
            Mode.SUGGESTIONS -> if (x < leftW) 300 else { val n = maxOf(3, words.size); ((x - leftW) / ((width - leftW - micW) / n)).toInt().coerceIn(0, n - 1) }
            Mode.TOOLBAR -> if ((pasteChip != null || actionLabel != null) && x < chipRight) 400 else {
                val slot = minOf(dp(56f), (width - micW - toolsLeft) / tools.size)
                val i = ((x - toolsLeft) / slot).toInt()
                if (i in tools.indices) 100 + i else -1
            }
            Mode.PANEL -> if (x < leftW + dp(80f)) 300 else -1
            Mode.VOICE -> -1
        }
    }

    private val micLongPress = Runnable {
        if (pressedSlot == 200) { pressedSlot = -1; invalidate(); listener?.onMicLongPress() }
    }

    private val longPress = Runnable {
        val s = pressedSlot
        if (s in 0..2) words.getOrNull(s)?.let { listener?.onSuggestionLongPress(it) }
        pressedSlot = -1; invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedSlot = slotAt(e.x); downTime = e.eventTime; invalidate()
                if (pressedSlot in 0..2) postDelayed(longPress, 600)
                if (pressedSlot == 200) postDelayed(micLongPress, 500)
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress); removeCallbacks(micLongPress)
                val s = pressedSlot
                pressedSlot = -1; invalidate()
                if (s == -1 || slotAt(e.x) != s) return true
                when {
                    s == 200 -> listener?.onMic()
                    s == 300 -> if (mode == Mode.SUGGESTIONS) showToolbar(pasteChip) else listener?.onBack()
                    s == 400 -> if (actionLabel != null) listener?.onActionChip() else pasteChip?.let { listener?.onPasteChip(it) }
                    s >= 100 -> listener?.onTool(tools[s - 100].first)
                    else -> words.getOrNull(s)?.let { listener?.onSuggestion(s, it) }
                }
            }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(longPress); removeCallbacks(micLongPress); pressedSlot = -1; invalidate() }
        }
        return true
    }
}
