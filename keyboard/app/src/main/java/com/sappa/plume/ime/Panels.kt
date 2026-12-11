package com.sappa.plume.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.sappa.plume.R
import com.sappa.plume.data.ClipStore
import com.sappa.plume.data.Emoji
import com.sappa.plume.data.KbTheme

internal fun View.dpf(v: Float) = v * resources.displayMetrics.density
internal fun View.dpi(v: Float) = (v * resources.displayMetrics.density).toInt()

internal fun roundBg(color: Int, radius: Float, ripple: Int? = null): android.graphics.drawable.Drawable {
    val shape = GradientDrawable().apply { setColor(color); cornerRadius = radius }
    return if (ripple != null) RippleDrawable(ColorStateList.valueOf(ripple), shape, null) else shape
}

internal fun iconView(ctx: Context, res: Int, tint: Int, sizePx: Int, padPx: Int): ImageView =
    ImageView(ctx).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(tint)
        layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        setPadding(padPx, padPx, padPx, padPx)
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

/** Repeats [action] while the view is held (used for delete buttons in panels). */
@SuppressLint("ClickableViewAccessibility")
internal fun View.repeatWhileHeld(action: () -> Unit) {
    val h = Handler(Looper.getMainLooper())
    val r = object : Runnable { override fun run() { action(); h.postDelayed(this, 60) } }
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { v.isPressed = true; action(); h.postDelayed(r, 400) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.isPressed = false; h.removeCallbacks(r) }
        }
        true
    }
}

// ---------------------------------------------------------------------------------------------
// Emoji
// ---------------------------------------------------------------------------------------------

@SuppressLint("ViewConstructor")
class EmojiPanel(context: Context, private val theme: KbTheme, private val onEmoji: (String) -> Unit,
                 private val onDelete: () -> Unit, private val onAbc: () -> Unit,
                 private val onSearch: () -> Unit = {}) : LinearLayout(context) {

    private val grid = GridView(context)
    private var current: List<String> = emptyList()
    private val tabs = ArrayList<ImageView>()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = current.size
        override fun getItem(position: Int) = current[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val tv = (convertView as? TextView) ?: TextView(context).apply {
                textSize = 26f; gravity = Gravity.CENTER
                layoutParams = android.widget.AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(48f))
            }
            tv.text = current[position]
            return tv
        }
    }


    init {
        orientation = VERTICAL
        setBackgroundColor(theme.bg)
        grid.numColumns = GridView.AUTO_FIT
        grid.columnWidth = dpi(44f)
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.verticalSpacing = dpi(2f)
        grid.setPadding(dpi(6f), dpi(4f), dpi(6f), dpi(4f))
        grid.clipToPadding = false
        grid.selector = roundBg(0, dpf(10f), ColorUtils.setAlphaComponent(theme.text, 40))
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, pos, _ ->
            val e = current[pos]
            Emoji.addRecent(context, e)
            onEmoji(e)
        }
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(6f), 0, dpi(6f), dpi(4f))
        }
        val abc = TextView(context).apply {
            text = "ABC"; setTextColor(theme.textFn); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = 14f; gravity = Gravity.CENTER
            background = roundBg(theme.keyFn, dpf(8f), theme.keyPressed)
            setOnClickListener { onAbc() }
        }
        bar.addView(abc, LayoutParams(dpi(58f), dpi(40f)))
        val tabRow = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // Search: type a word ("cake", "happy") on the keys and pick from matching emoji.
        tabRow.addView(iconView(context, R.drawable.ic_search, theme.accent, dpi(40f), dpi(9f)).apply {
            background = roundBg(0, dpf(20f), ColorUtils.setAlphaComponent(theme.text, 40))
            contentDescription = "Search emoji"
            setOnClickListener { onSearch() }
        })
        val scroller = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(tabRow) }
        // Direct references (looking icons up by name lets the release build strip them).
        val iconRes = mapOf(
            "ic_sentiment_satisfied" to R.drawable.ic_sentiment_satisfied, "ic_emoji_people" to R.drawable.ic_emoji_people,
            "ic_emoji_nature" to R.drawable.ic_emoji_nature, "ic_emoji_food_beverage" to R.drawable.ic_emoji_food_beverage,
            "ic_emoji_events" to R.drawable.ic_emoji_events, "ic_emoji_transportation" to R.drawable.ic_emoji_transportation,
            "ic_emoji_objects" to R.drawable.ic_emoji_objects, "ic_emoji_symbols" to R.drawable.ic_emoji_symbols,
            "ic_flag" to R.drawable.ic_flag,
        )
        val cats = listOf("recent" to R.drawable.ic_history) + Emoji.categories.map {
            it.id to (iconRes[it.icon] ?: R.drawable.ic_sentiment_satisfied)
        }
        cats.forEach { (id, res) ->
            val iv = iconView(context, res, theme.textFn, dpi(40f), dpi(9f))
            iv.background = roundBg(0, dpf(20f), ColorUtils.setAlphaComponent(theme.text, 40))
            iv.setOnClickListener { select(id) }
            iv.tag = id
            tabs += iv
            tabRow.addView(iv)
        }
        bar.addView(scroller, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dpi(4f); marginEnd = dpi(4f) })
        val del = iconView(context, R.drawable.ic_backspace, theme.textFn, dpi(40f), dpi(9f)).apply {
            layoutParams = LayoutParams(dpi(58f), dpi(40f))
            background = roundBg(theme.keyFn, dpf(8f), theme.keyPressed)
            repeatWhileHeld(onDelete)
        }
        bar.addView(del)
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, dpi(48f)))
        select(if (Emoji.recents(context).isNotEmpty()) "recent" else "smileys")
    }

    private fun select(id: String) {
        current = if (id == "recent") Emoji.recents(context) else Emoji.categories.first { it.id == id }.items
        tabs.forEach {
            val on = it.tag == id
            it.imageTintList = ColorStateList.valueOf(if (on) theme.accent else theme.textFn)
        }
        adapter.notifyDataSetChanged()
        grid.setSelection(0)
    }

}

// ---------------------------------------------------------------------------------------------
// Clipboard
// ---------------------------------------------------------------------------------------------

@SuppressLint("ViewConstructor")
class ClipboardPanel(context: Context, private val theme: KbTheme, private val enabled: Boolean,
                     private val onPaste: (String) -> Unit) : FrameLayout(context) {
    private val store = ClipStore.get(context)
    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dpi(8f), dpi(6f), dpi(8f), dpi(8f)) }

    init {
        setBackgroundColor(theme.bg)
        addView(ScrollView(context).apply { addView(list); isVerticalScrollBarEnabled = false })
        refresh()
    }

    private fun refresh() {
        list.removeAllViews()
        val items = store.all()
        if (!enabled || items.isEmpty()) {
            list.addView(TextView(context).apply {
                text = if (!enabled) "Clipboard history is off. Turn it on in Plume settings → Clipboard."
                else "Text you copy will appear here.\nPin items to keep them."
                setTextColor(theme.hint); textSize = 15f; gravity = Gravity.CENTER
                setPadding(dpi(24f), dpi(48f), dpi(24f), dpi(24f))
            })
            return
        }
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(context).apply {
            text = "Tap to paste"; setTextColor(theme.hint); textSize = 13f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(context).apply {
            text = "Clear"; setTextColor(theme.accent); textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dpi(12f), dpi(8f), dpi(12f), dpi(8f))
            background = roundBg(0, dpf(14f), ColorUtils.setAlphaComponent(theme.text, 40))
            setOnClickListener { store.clear(); refresh() }
        })
        list.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dpi(4f) })
        for (c in items) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = roundBg(theme.key, dpf(12f), theme.keyPressed)
                setPadding(dpi(14f), dpi(6f), dpi(4f), dpi(6f))
                setOnClickListener { onPaste(c.text) }
            }
            row.addView(TextView(context).apply {
                text = c.text; maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                setTextColor(theme.text); textSize = 15f
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(iconView(context, R.drawable.ic_push_pin, if (c.pinned) theme.accent else theme.hint, dpi(38f), dpi(9f)).apply {
                background = roundBg(0, dpf(19f), ColorUtils.setAlphaComponent(theme.text, 40))
                setOnClickListener { store.togglePin(c); refresh() }
            })
            row.addView(iconView(context, R.drawable.ic_delete_outline, theme.hint, dpi(38f), dpi(9f)).apply {
                background = roundBg(0, dpf(19f), ColorUtils.setAlphaComponent(theme.text, 40))
                setOnClickListener { store.remove(c); refresh() }
            })
            list.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dpi(6f) })
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Text editing (cursor keys, selection, copy/paste)
// ---------------------------------------------------------------------------------------------

@SuppressLint("ViewConstructor")
class TextEditPanel(context: Context, private val theme: KbTheme, private val onAction: (Action) -> Unit) : LinearLayout(context) {
    enum class Action { LEFT, RIGHT, UP, DOWN, SELECT, SELECT_ALL, COPY, CUT, PASTE, HOME, END, DELETE, UNDO, REDO }

    private var selecting = false
    private lateinit var selectBtn: TextView

    init {
        orientation = HORIZONTAL
        setBackgroundColor(theme.bg)
        setPadding(dpi(6f), dpi(6f), dpi(6f), dpi(8f))

        val pad = LinearLayout(context).apply { orientation = VERTICAL }
        fun row(vararg views: View) = LinearLayout(context).apply {
            orientation = HORIZONTAL
            views.forEach { addView(it, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { setMargins(dpi(3f), dpi(3f), dpi(3f), dpi(3f)) }) }
        }
        // Undo / redo sit beside the up arrow.
        val space = iconViewKey(R.drawable.ic_undo).apply { setOnClickListener { onAction(Action.UNDO) }; contentDescription = "Undo" }
        val space2 = iconViewKey(R.drawable.ic_redo).apply { setOnClickListener { onAction(Action.REDO) }; contentDescription = "Redo" }
        selectBtn = textKey("Select", fn = false) { selecting = !selecting; updateSelect(); onAction(Action.SELECT) }
        pad.addView(row(space, iconKey(R.drawable.ic_keyboard_arrow_up, Action.UP), space2), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        pad.addView(row(iconKey(R.drawable.ic_keyboard_arrow_left, Action.LEFT), selectBtn,
            iconKey(R.drawable.ic_keyboard_arrow_right, Action.RIGHT)), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        pad.addView(row(textKey("Home") { onAction(Action.HOME) }, iconKey(R.drawable.ic_keyboard_arrow_down, Action.DOWN),
            textKey("End") { onAction(Action.END) }), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(pad, LayoutParams(0, LayoutParams.MATCH_PARENT, 3f))

        val side = LinearLayout(context).apply { orientation = VERTICAL }
        listOf(
            Triple("Select all", R.drawable.ic_select_all, Action.SELECT_ALL),
            Triple("Copy", R.drawable.ic_content_copy, Action.COPY),
            Triple("Cut", R.drawable.ic_content_cut, Action.CUT),
            Triple("Paste", R.drawable.ic_content_paste, Action.PASTE),
        ).forEach { (label, res, a) ->
            side.addView(actionKey(label, res) { onAction(a) },
                LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply { setMargins(dpi(3f), dpi(3f), dpi(3f), dpi(3f)) })
        }
        val del = iconViewKey(R.drawable.ic_backspace).apply { repeatWhileHeld { onAction(Action.DELETE) } }
        side.addView(del, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply { setMargins(dpi(3f), dpi(3f), dpi(3f), dpi(3f)) })
        addView(side, LayoutParams(0, LayoutParams.MATCH_PARENT, 1.6f))
    }

    private fun updateSelect() {
        selectBtn.background = roundBg(if (selecting) theme.accent else theme.key, dpf(10f), theme.keyPressed)
        selectBtn.setTextColor(if (selecting) theme.onAccent else theme.text)
    }

    private fun textKey(label: String, fn: Boolean = true, click: () -> Unit) = TextView(context).apply {
        text = label; gravity = Gravity.CENTER; textSize = 15f
        setTextColor(if (fn) theme.textFn else theme.text)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        background = roundBg(if (fn) theme.keyFn else theme.key, dpf(10f), theme.keyPressed)
        setOnClickListener { click() }
    }

    private fun iconViewKey(res: Int) = ImageView(context).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(theme.text)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        background = roundBg(theme.key, dpf(10f), theme.keyPressed)
    }

    private fun iconKey(res: Int, a: Action) = iconViewKey(res).apply { repeatWhileHeld { onAction(a) } }

    private fun actionKey(label: String, res: Int, click: () -> Unit) = LinearLayout(context).apply {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dpi(12f), 0, dpi(8f), 0)
        background = roundBg(theme.keyFn, dpf(10f), theme.keyPressed)
        addView(iconView(context, res, theme.textFn, dpi(22f), 0))
        addView(TextView(context).apply {
            text = label; textSize = 14f; setTextColor(theme.textFn); setPadding(dpi(10f), 0, 0, 0)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        })
        setOnClickListener { click() }
    }

    val isSelecting get() = selecting
}

internal fun sp(view: View, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, view.resources.displayMetrics)
