package com.sappa.ramlens.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.sappa.ramlens.Prefs

/** Colour palette for one theme. */
class Pal(
    val dark: Boolean,
    val bg: Int, val surface: Int, val surface2: Int,
    val text: Int, val text2: Int, val text3: Int,
    val accent: Int, val accentSoft: Int, val divider: Int, val avail: Int,
    val good: Int, val warn: Int, val bad: Int,
    val accent2: Int,
    val heroGradient: IntArray,
    val insightGradient: IntArray,
    val warmGradient: IntArray,
) {
    companion object {
        val LIGHT = Pal(
            false, 0xFFF5F6F8.toInt(), 0xFFFFFFFF.toInt(), 0xFFF0F2F5.toInt(),
            0xFF0E1116.toInt(), 0xFF5A6170.toInt(), 0xFF8C93A0.toInt(),
            0xFF4F6BED.toInt(), 0x1A4F6BED, 0xFFE8EAEF.toInt(), 0xFFE4E7EC.toInt(),
            0xFF16A34A.toInt(), 0xFFD97706.toInt(), 0xFFDC2626.toInt(),
            0xFF8B5CF6.toInt(),
            intArrayOf(0xFF4F6BED.toInt(), 0xFF7C4DFF.toInt(), 0xFFC04FD8.toInt()),
            intArrayOf(0xFF06B6D4.toInt(), 0xFF3B82F6.toInt(), 0xFF6366F1.toInt()),
            intArrayOf(0xFFF97316.toInt(), 0xFFEC4899.toInt()),
        )
        val DARK = Pal(
            true, 0xFF0A0C0F.toInt(), 0xFF14171C.toInt(), 0xFF1B1F26.toInt(),
            0xFFF3F4F6.toInt(), 0xFFA6ACB8.toInt(), 0xFF6E7582.toInt(),
            0xFF8DA2FF.toInt(), 0x268DA2FF, 0xFF242932.toInt(), 0xFF3A404A.toInt(),
            0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFF87171.toInt(),
            0xFFB18CFF.toInt(),
            intArrayOf(0xFF3B4FD8.toInt(), 0xFF6236E0.toInt(), 0xFF9C35B8.toInt()),
            intArrayOf(0xFF0891B2.toInt(), 0xFF2563EB.toInt(), 0xFF4F46E5.toInt()),
            intArrayOf(0xFFEA580C.toInt(), 0xFFDB2777.toInt()),
        )

        fun resolve(context: Context, prefs: Prefs): Pal = when (prefs.theme) {
            1 -> LIGHT
            2 -> DARK
            else -> if ((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES) DARK else LIGHT
        }
    }
}

/** Small view-building toolkit, so the UI needs no extra libraries. */
class Kit(val ctx: Context, val p: Pal) {
    val d = ctx.resources.displayMetrics.density
    fun dp(v: Float): Int = (v * d + 0.5f).toInt()
    fun dp(v: Int): Int = dp(v.toFloat())

    val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val light: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    fun text(s: CharSequence, sp: Float = 15f, color: Int = p.text, face: Typeface = regular, lines: Int = 0): TextView =
        TextView(ctx).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            typeface = face
            fontFeatureSettings = "tnum"
            includeFontPadding = true
            if (lines > 0) { maxLines = lines; ellipsize = TextUtils.TruncateAt.END }
        }

    fun label(s: String): TextView = text(s.uppercase(), 11.5f, p.text3, medium).apply {
        letterSpacing = 0.08f
    }

    fun vbox(): LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    fun hbox(): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    }

    fun rounded(color: Int, radiusDp: Float, strokeColor: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radiusDp).toFloat()
        if (strokeColor != 0) setStroke(dp(1f).coerceAtLeast(1), strokeColor)
    }

    fun ripple(content: Drawable?, radiusDp: Float = 16f): Drawable =
        RippleDrawable(ColorStateList.valueOf(if (p.dark) 0x22FFFFFF else 0x14000000), content, rounded(0xFFFFFFFF.toInt(), radiusDp))

    fun card(): LinearLayout = vbox().apply {
        background = rounded(p.surface, 20f, if (p.dark) p.divider else 0)
        setPadding(dp(18), dp(18), dp(18), dp(18))
        elevation = if (p.dark) 0f else dp(1).toFloat()
    }

    fun gradient(colors: IntArray, radiusDp: Float): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = dp(radiusDp).toFloat() }

    /** Hero card with a rich gradient and white text. */
    fun gradientCard(colors: IntArray): LinearLayout = vbox().apply {
        background = gradient(colors, 26f)
        setPadding(dp(20), dp(20), dp(20), dp(20))
        elevation = dp(if (p.dark) 0 else 6).toFloat()
        applyShadowTint(colors.last())
    }

    private fun View.applyShadowTint(c: Int) {
        if (android.os.Build.VERSION.SDK_INT >= 28) { outlineSpotShadowColor = c; outlineAmbientShadowColor = c }
    }

    fun tint(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    /** Coloured rounded-square icon badge. */
    fun badge(iconRes: Int, color: Int, sizeDp: Int = 30): View {
        val f = FrameLayout(ctx)
        f.background = rounded(tint(color, if (p.dark) 0x33 else 0x1F), 10f)
        val pad = dp(sizeDp / 5)
        f.setPadding(pad, pad, pad, pad)
        f.addView(ImageView(ctx).apply {
            setImageResource(iconRes); imageTintList = ColorStateList.valueOf(color)
        }, FrameLayout.LayoutParams(-1, -1))
        f.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { marginEnd = dp(12) }
        return f
    }

    fun cardTitle(title: String, iconRes: Int, color: Int): LinearLayout = hbox().apply {
        addView(badge(iconRes, color, 30))
        addView(text(title, 15.5f, p.text, medium))
    }

    /** Colourful stat tile: tinted background, coloured label, large value. */
    fun tile(labelText: String, value: String, color: Int): LinearLayout = vbox().apply {
        background = rounded(tint(color, if (p.dark) 0x2E else 0x1A), 18f)
        setPadding(dp(14), dp(12), dp(14), dp(14))
        addView(hbox().apply {
            addView(View(ctx).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
            }, LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginEnd = dp(6) })
            addView(text(labelText, 12f, color, medium))
        })
        addView(text(value, 19f, p.text, medium), lp(top = 6))
    }

    fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
           top: Int = 0, bottom: Int = 0, start: Int = 0, end: Int = 0, weight: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top); bottomMargin = dp(bottom); marginStart = dp(start); marginEnd = dp(end) }

    fun weightLp(): LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

    fun divider(): View = View(ctx).apply {
        setBackgroundColor(p.divider)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1)).apply {
            topMargin = dp(12); bottomMargin = dp(12)
        }
    }

    fun dot(color: Int, sizeDp: Int = 9): View = View(ctx).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { marginEnd = dp(10) }
    }

    fun chip(s: String, fg: Int, bg: Int): TextView = text(s, 11f, fg, medium).apply {
        background = rounded(bg, 8f)
        setPadding(dp(7), dp(2), dp(7), dp(2))
    }

    fun button(s: String, primary: Boolean = true, onClick: () -> Unit): TextView = text(s, 14f, if (primary) 0xFFFFFFFF.toInt() else p.accent, medium).apply {
        gravity = Gravity.CENTER
        background = ripple(if (primary) gradient(intArrayOf(p.accent, p.accent2), 14f) else rounded(p.accentSoft, 14f), 14f)
        setPadding(dp(16), dp(11), dp(16), dp(11))
        isClickable = true
        setOnClickListener { onClick() }
    }

    fun icon(res: Int, tint: Int, sizeDp: Int = 22): ImageView = ImageView(ctx).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    fun appIcon(d: Drawable?, sizeDp: Int = 38): View {
        val f = FrameLayout(ctx)
        f.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { marginEnd = dp(14) }
        if (d != null) {
            f.addView(ImageView(ctx).apply { setImageDrawable(d) }, FrameLayout.LayoutParams(-1, -1))
        } else {
            f.background = rounded(p.surface2, 10f)
            f.addView(ImageView(ctx).apply {
                setImageResource(com.sappa.ramlens.R.drawable.ic_stat_ram)
                imageTintList = ColorStateList.valueOf(p.text3)
                setPadding(dp(8), dp(8), dp(8), dp(8))
            }, FrameLayout.LayoutParams(-1, -1))
        }
        return f
    }

    fun switch(checked: Boolean, onChange: (Boolean) -> Unit): Switch = Switch(ctx).apply {
        isChecked = checked
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(states, intArrayOf(p.accent, if (p.dark) 0xFF9AA1AD.toInt() else 0xFFFFFFFF.toInt()))
        trackTintList = ColorStateList(states, intArrayOf(p.accent, if (p.dark) 0xFF3A404A.toInt() else 0xFFB9C0CB.toInt()))
        setOnCheckedChangeListener { _, b -> onChange(b) }
    }

    /** A segmented two-to-four option toggle. */
    fun segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit): LinearLayout {
        val box = hbox().apply {
            background = rounded(p.surface2, 14f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        options.forEachIndexed { i, s ->
            val t = text(s, 13.5f, if (i == selected) p.text else p.text2, if (i == selected) medium else regular).apply {
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(8), dp(10), dp(8))
                if (i == selected) {
                    background = gradient(intArrayOf(p.accent, p.accent2), 11f)
                    setTextColor(0xFFFFFFFF.toInt())
                    elevation = if (p.dark) 0f else dp(2).toFloat()
                }
                setOnClickListener { if (i != selected) onSelect(i) }
            }
            box.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        return box
    }

    fun stat(labelText: String, value: String, valueColor: Int = p.text): LinearLayout = vbox().apply {
        addView(text(labelText, 12f, p.text3, medium))
        addView(text(value, 17f, valueColor, medium), lp(top = 3))
    }
}
