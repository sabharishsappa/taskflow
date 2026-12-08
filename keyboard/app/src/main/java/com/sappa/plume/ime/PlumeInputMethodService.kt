package com.sappa.plume.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.view.WindowCompat
import com.sappa.plume.R
import com.sappa.plume.data.ClipStore
import com.sappa.plume.data.Dictionary
import com.sappa.plume.data.KbTheme
import com.sappa.plume.data.Prefs
import com.sappa.plume.settings.SettingsActivity
import com.sappa.plume.voice.Languages
import com.sappa.plume.voice.MicPermissionActivity
import com.sappa.plume.voice.VoiceInput
import com.sappa.plume.voice.VoiceText

class PlumeInputMethodService : InputMethodService(),
    KeyboardView.Listener, SuggestionStrip.Listener, VoicePanel.Listener, VoiceInput.Callback {

    private lateinit var prefs: Prefs
    private lateinit var dict: Dictionary
    private lateinit var clips: ClipStore
    private lateinit var voice: VoiceInput
    private var theme: KbTheme = KbTheme.PEARL

    private var root: KeyboardRoot? = null
    private lateinit var strip: SuggestionStrip
    private lateinit var kb: KeyboardView
    private lateinit var content: FrameLayout
    private var voicePanel: VoicePanel? = null

    private enum class Panel { KEYS, EMOJI, CLIPBOARD, TEXT_EDIT, VOICE }
    private var panel = Panel.KEYS

    // Text field state
    private var fieldKind = FieldKind.TEXT
    private var suggestionsAllowed = true
    private var autoCapAllowed = true
    private var numericField: Layout.Kind? = null
    private var enterAction = EditorInfo.IME_ACTION_NONE
    private var selStart = 0
    private var selEnd = 0

    // Typing state
    private val composing = StringBuilder()
    private var shift = ShiftState.OFF
    private var lastShiftTap = 0L
    private var lastSpaceAt = 0L
    private var pickedSuggestion = false
    private var lastAutoCorrect: Pair<String, String>? = null
    private var displayed: List<String> = emptyList() // actual words behind the strip slots

    // Delete swipe
    private var swipeAnchor = -1
    private var swipeBefore = ""
    private var swipeChars = 0

    // Voice
    private var voiceLang = ""
    private var voiceBefore: CharSequence? = null
    private var hasVoiceComposing = false

    private var viewDirty = true
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != Prefs.ONE_HANDED && key != "emoji_recents") viewDirty = true
    }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!prefs.clipboardHistory) return@OnPrimaryClipChangedListener
        runCatching {
            val cm = getSystemService(ClipboardManager::class.java)
            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            if (!text.isNullOrBlank()) {
                clips.add(text)
                if (panel == Panel.KEYS && composing.isEmpty()) showToolbar()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        dict = Dictionary.get(this).also { it.loadAsync() }
        clips = ClipStore.get(this)
        voice = VoiceInput(this, prefs, this)
        prefs.sp.registerOnSharedPreferenceChangeListener(prefListener)
        runCatching { getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipListener) }
    }

    override fun onDestroy() {
        prefs.sp.unregisterOnSharedPreferenceChangeListener(prefListener)
        runCatching { getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipListener) }
        voice.destroy()
        dict.saveIfNeeded()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode() = false

    // ------------------------------------------------------------------------------------------
    // View
    // ------------------------------------------------------------------------------------------

    override fun onCreateInputView(): View {
        theme = KbTheme.resolve(this, prefs.theme)
        val r = KeyboardRoot(this, theme)
        r.setBackgroundColor(theme.bg)
        strip = SuggestionStrip(this).also { it.theme = theme; it.listener = this; it.showMic = prefs.voiceEnabled }
        kb = KeyboardView(this, r).also {
            it.theme = theme
            it.listener = this
            it.keyBorders = prefs.keyBorders
            it.popupOnPress = prefs.popupOnPress
            it.longPressMs = prefs.longPressMs.toLong()
            it.heightScale = prefs.keyHeightPct / 100f
            it.oneHanded = prefs.oneHanded
        }
        content = FrameLayout(this)
        content.addView(kb, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        r.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        r.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        r.setOnApplyWindowInsetsListener { v, insets ->
            val bottom = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            else @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            v.setPadding(0, 0, 0, bottom)
            insets
        }
        root = r
        panel = Panel.KEYS
        viewDirty = false
        return r
    }

    private fun styleNavBar() {
        val w = window?.window ?: return
        runCatching {
            @Suppress("DEPRECATION")
            w.navigationBarColor = theme.bg
            root?.let { WindowCompat.getInsetsController(w, it).isAppearanceLightNavigationBars = !theme.dark }
        }
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (viewDirty || root == null) setInputView(onCreateInputView())
        readField(info)
        selStart = info.initialSelStart; selEnd = info.initialSelEnd
        composing.setLength(0)
        pickedSuggestion = false
        lastAutoCorrect = null
        if (panel != Panel.KEYS) showPanel(Panel.KEYS)
        kb.layout = baseLayout()
        kb.enterIcon = enterIconFor(info)
        kb.spaceLabel = "English"
        updateShift()
        showToolbar()
        styleNavBar()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        if (voice.listening) voice.cancel()
        if (::kb.isInitialized) kb.cancelAll()
        dict.saveIfNeeded()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        composing.setLength(0)
    }

    private fun readField(info: EditorInfo) {
        val cls = info.inputType and InputType.TYPE_MASK_CLASS
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        val flags = info.inputType and InputType.TYPE_MASK_FLAGS
        numericField = when (cls) {
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_DATETIME -> Layout.Kind.NUMPAD
            InputType.TYPE_CLASS_PHONE -> Layout.Kind.PHONE
            else -> null
        }
        fieldKind = when (variation) {
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> FieldKind.EMAIL
            InputType.TYPE_TEXT_VARIATION_URI -> FieldKind.URL
            else -> FieldKind.TEXT
        }
        val password = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        suggestionsAllowed = cls == InputType.TYPE_CLASS_TEXT && !password && fieldKind == FieldKind.TEXT &&
            (flags and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0 && prefs.suggestions
        autoCapAllowed = cls == InputType.TYPE_CLASS_TEXT && !password && fieldKind == FieldKind.TEXT
        enterAction = if ((info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 ||
            (cls == InputType.TYPE_CLASS_TEXT && (flags and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0 &&
                (info.imeOptions and EditorInfo.IME_MASK_ACTION) in listOf(EditorInfo.IME_ACTION_NONE, EditorInfo.IME_ACTION_UNSPECIFIED))
        ) EditorInfo.IME_ACTION_NONE else info.imeOptions and EditorInfo.IME_MASK_ACTION
    }

    private fun enterIconFor(info: EditorInfo): Int = when (enterAction) {
        EditorInfo.IME_ACTION_SEARCH -> R.drawable.ic_search
        EditorInfo.IME_ACTION_SEND -> R.drawable.ic_send
        EditorInfo.IME_ACTION_GO -> R.drawable.ic_arrow_forward
        EditorInfo.IME_ACTION_NEXT -> R.drawable.ic_keyboard_tab
        EditorInfo.IME_ACTION_DONE -> R.drawable.ic_check
        EditorInfo.IME_ACTION_PREVIOUS -> R.drawable.ic_chevron_left
        else -> R.drawable.ic_keyboard_return
    }

    private fun baseLayout(): Layout = when (numericField) {
        Layout.Kind.NUMPAD -> Layouts.numpad(false)
        Layout.Kind.PHONE -> Layouts.numpad(true)
        else -> Layouts.alpha(prefs.numberRow, prefs.symbolHints, prefs.showEmojiKey, fieldKind)
    }

    private fun showPanel(p: Panel) {
        if (!::content.isInitialized) return
        val keyHeight = kb.height.takeIf { it > 0 } ?: kb.measuredHeight
        if (panel == Panel.VOICE && p != Panel.VOICE) {
            if (voice.listening) voice.cancel()
            finishVoiceComposing()
        }
        panel = p
        // Remove previous panel views, keep the key view.
        for (i in content.childCount - 1 downTo 0) {
            val c = content.getChildAt(i)
            if (c !== kb) content.removeViewAt(i)
        }
        voicePanel = null
        if (p == Panel.KEYS) {
            kb.visibility = View.VISIBLE
            updateSuggestions()
            return
        }
        // Panels keep the keyboard's exact height (key view stays laid out but invisible).
        kb.visibility = View.INVISIBLE
        kb.cancelAll()
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keyHeight)
        val view: View = when (p) {
            Panel.EMOJI -> { strip.showPanel("Emoji"); EmojiPanel(this, theme, { commitPlain(it) }, { deleteOne() }, { showPanel(Panel.KEYS) }) }
            Panel.CLIPBOARD -> { strip.showPanel("Clipboard"); ClipboardPanel(this, theme, prefs.clipboardHistory) { commitPlain(it) } }
            Panel.TEXT_EDIT -> { strip.showPanel("Text editing"); TextEditPanel(this, theme) { onEditAction(it) } }
            Panel.VOICE -> VoicePanel(this, theme).also { vp ->
                vp.listener = this; voicePanel = vp
                vp.language = Languages.chip(voiceLang)
                strip.showVoice("")
            }
            Panel.KEYS -> error("unreachable")
        }
        content.addView(view, lp)
    }

    // ------------------------------------------------------------------------------------------
    // Feedback
    // ------------------------------------------------------------------------------------------

    private val vibrator by lazy { getSystemService(Vibrator::class.java) }
    private val audio by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    private fun feedback(key: Key?) {
        if (prefs.vibrate) runCatching {
            val v = vibrator ?: return@runCatching
            val s = prefs.vibrateStrength
            if (v.hasAmplitudeControl()) {
                v.vibrate(VibrationEffect.createOneShot((6 + s / 6).toLong(), (s * 2.55f).toInt().coerceIn(1, 255)))
            } else if (Build.VERSION.SDK_INT >= 29) {
                v.vibrate(VibrationEffect.createPredefined(when {
                    s < 34 -> VibrationEffect.EFFECT_TICK
                    s < 67 -> VibrationEffect.EFFECT_CLICK
                    else -> VibrationEffect.EFFECT_HEAVY_CLICK
                }))
            } else v.vibrate(VibrationEffect.createOneShot((8 + s / 5).toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
        }
        if (prefs.sound) {
            val fx = when (key?.type) {
                KeyType.DELETE -> AudioManager.FX_KEYPRESS_DELETE
                KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeyType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            audio.playSoundEffect(fx, prefs.soundVolume / 100f)
        }
    }

    // ------------------------------------------------------------------------------------------
    // Keys
    // ------------------------------------------------------------------------------------------

    override fun onPress(key: Key) = feedback(key)

    override fun onKey(key: Key, override: String?) {
        val ic = currentInputConnection ?: return
        if (key.type != KeyType.DELETE) lastAutoCorrectArmed = false
        when (key.type) {
            KeyType.CHAR, KeyType.TEXT -> {
                val upper = shift != ShiftState.OFF && kb.layout.kind == Layout.Kind.ALPHA
                val raw = override ?: key.text
                val text = if (upper && override == null) raw.uppercase() else raw
                typeText(text)
                if (shift == ShiftState.ON && kb.layout.kind == Layout.Kind.ALPHA) { shift = ShiftState.OFF; kb.shift = shift }
            }
            KeyType.SPACE -> onSpace()
            KeyType.DELETE -> onDelete()
            KeyType.SHIFT -> {
                val now = SystemClock.uptimeMillis()
                shift = when (shift) {
                    ShiftState.OFF -> ShiftState.ON
                    ShiftState.ON -> if (now - lastShiftTap < 350) ShiftState.LOCKED else ShiftState.OFF
                    ShiftState.LOCKED -> ShiftState.OFF
                }
                lastShiftTap = now
                kb.shift = shift
            }
            KeyType.ENTER -> {
                commitComposing(autocorrect = false)
                if (enterAction != EditorInfo.IME_ACTION_NONE) ic.performEditorAction(enterAction)
                else sendKeyChar('\n')
                pickedSuggestion = false
                updateShift(); updateSuggestions()
            }
            KeyType.TO_SYMBOLS -> { kb.layout = Layouts.symbols(prefs.showEmojiKey, fieldKind) }
            KeyType.TO_MORE -> { kb.layout = Layouts.moreSymbols(prefs.showEmojiKey, fieldKind) }
            KeyType.TO_ALPHA -> { kb.layout = baseLayout(); updateShift() }
            KeyType.EMOJI -> { commitComposing(false); showPanel(Panel.EMOJI) }
        }
    }

    private var lastAutoCorrectArmed = false

    private fun isWordChar(s: String) = s.length == 1 && (s[0].isLetter() || (s[0] == '\'' && composing.isNotEmpty()))

    private fun typeText(text: String) {
        val ic = currentInputConnection ?: return
        if (suggestionsAllowed && isWordChar(text)) {
            composing.append(text)
            ic.setComposingText(composing, 1)
            pickedSuggestion = false
            updateSuggestions()
            return
        }
        val isPunct = text.length == 1 && text[0] in ".,!?;:)"
        commitComposing(autocorrect = isPunct)
        if (isPunct && pickedSuggestion) {
            // "word " + "." -> "word. "
            val before = ic.getTextBeforeCursor(1, 0)
            if (before == " ") ic.deleteSurroundingText(1, 0)
            ic.commitText(text + if (text != ")") " " else "", 1)
        } else {
            ic.commitText(text, 1)
        }
        pickedSuggestion = false
        updateShift()
        updateSuggestions()
    }

    private fun commitPlain(text: String) {
        val ic = currentInputConnection ?: return
        commitComposing(false)
        ic.commitText(text, 1)
        pickedSuggestion = false
        updateShift()
    }

    private fun onSpace() {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val hadWord = composing.isNotEmpty()
        commitComposing(autocorrect = true)
        val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        if (!hadWord && prefs.doubleSpacePeriod && now - lastSpaceAt < 700 && before.length == 2 &&
            before[1] == ' ' && before[0].isLetterOrDigit()
        ) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
        } else if (pickedSuggestion && before.endsWith(" ")) {
            // A suggestion already added the space.
        } else {
            ic.commitText(" ", 1)
        }
        pickedSuggestion = false
        lastSpaceAt = now
        if (kb.layout.kind == Layout.Kind.SYMBOLS || kb.layout.kind == Layout.Kind.MORE_SYMBOLS) kb.layout = baseLayout()
        updateShift()
        updateSuggestions()
    }

    private fun onDelete() {
        val ic = currentInputConnection ?: return
        val ac = lastAutoCorrect
        if (lastAutoCorrectArmed && ac != null) {
            // Undo the last autocorrection and remember the user's word.
            val (original, corrected) = ac
            val before = ic.getTextBeforeCursor(corrected.length + 1, 0)?.toString()
            if (before == "$corrected ") {
                ic.deleteSurroundingText(corrected.length + 1, 0)
                ic.commitText(original, 1)
                dict.learn(original); dict.learn(original)
                lastAutoCorrect = null; lastAutoCorrectArmed = false
                updateSuggestions()
                return
            }
        }
        lastAutoCorrectArmed = false
        pickedSuggestion = false
        if (composing.isNotEmpty()) {
            composing.setLength(composing.length - 1)
            if (composing.isEmpty()) ic.commitText("", 1) else ic.setComposingText(composing, 1)
            updateSuggestions()
            updateShift()
            return
        }
        deleteOne()
    }

    private fun deleteOne() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty()) { commitComposing(false) }
        if (selStart != selEnd) ic.commitText("", 1) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        updateShift()
    }

    private fun commitComposing(autocorrect: Boolean) {
        if (composing.isEmpty()) return
        val ic = currentInputConnection ?: return
        val typed = composing.toString()
        var out = typed
        if (autocorrect && suggestionsAllowed && prefs.autoCorrect) {
            val best = dict.suggest(typed, 3).firstOrNull { it.isCorrection }
            if (best != null && !best.word.equals(typed, ignoreCase = false)) {
                out = best.word
                lastAutoCorrect = typed to out
                lastAutoCorrectArmed = true
            }
        }
        if (suggestionsAllowed && (out == "i" || out.startsWith("i'"))) out = "I" + out.substring(1)
        ic.commitText(out, 1)
        if (prefs.learnWords && suggestionsAllowed) dict.learn(out)
        composing.setLength(0)
    }

    private fun updateShift() {
        if (!::kb.isInitialized) return
        if (shift == ShiftState.LOCKED || kb.layout.kind != Layout.Kind.ALPHA) return
        val ic = currentInputConnection
        val info = currentInputEditorInfo
        val caps = prefs.autoCap && autoCapAllowed && ic != null && info != null &&
            ic.getCursorCapsMode(info.inputType or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0
        shift = if (caps) ShiftState.ON else ShiftState.OFF
        kb.shift = shift
    }

    // ------------------------------------------------------------------------------------------
    // Suggestions
    // ------------------------------------------------------------------------------------------

    private fun showToolbar() {
        if (!::strip.isInitialized) return
        val latest = clips.latest()
        val chip = if (prefs.clipboardHistory && latest != null &&
            System.currentTimeMillis() - latest.time < 90_000) latest.text else null
        strip.showToolbar(chip)
    }

    private fun updateSuggestions() {
        if (!::strip.isInitialized || panel != Panel.KEYS) return
        if (!suggestionsAllowed || composing.isEmpty()) { displayed = emptyList(); showToolbar(); return }
        val typed = composing.toString()
        val list = dict.suggest(typed, 3)
        val correction = if (prefs.autoCorrect) list.firstOrNull { it.isCorrection && it.word != typed } else null
        val shownText: List<String>
        val bold: Int
        if (correction != null) {
            val other = list.firstOrNull { it.word != correction.word && it.word != typed }?.word
            displayed = listOfNotNull(typed, correction.word, other)
            shownText = listOfNotNull("“$typed”", correction.word, other)
            bold = 1
        } else {
            val others = list.map { it.word }.filter { it != typed }
            displayed = listOfNotNull(others.getOrNull(0), typed, others.getOrNull(1)).let {
                if (others.isEmpty()) listOf("", typed, "") else it
            }
            if (others.size == 1) displayed = listOf(others[0], typed, "")
            shownText = displayed
            bold = -1
        }
        strip.showSuggestions(shownText, bold)
    }

    override fun onSuggestion(index: Int, word: String) {
        val ic = currentInputConnection ?: return
        val actual = displayed.getOrNull(index)?.takeIf { it.isNotEmpty() } ?: return
        feedback(null)
        ic.commitText("$actual ", 1)
        if (prefs.learnWords && suggestionsAllowed) dict.learn(actual)
        composing.setLength(0)
        pickedSuggestion = true
        lastAutoCorrect = null
        updateShift()
        updateSuggestions()
    }

    override fun onSuggestionLongPress(word: String) {
        val w = word.trim('“', '”')
        dict.forget(w)
        Toast.makeText(this, "Removed “$w” from learned words", Toast.LENGTH_SHORT).show()
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
                                   candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selStart = newSelStart; selEnd = newSelEnd
        if (swipeAnchor >= 0 || hasVoiceComposing) return
        if (composing.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            // The cursor moved away from the word being typed.
            composing.setLength(0)
            currentInputConnection?.finishComposingText()
            updateSuggestions()
        }
        if (composing.isEmpty() && (newSelStart != oldSelStart)) updateShift()
    }

    // ------------------------------------------------------------------------------------------
    // Gestures
    // ------------------------------------------------------------------------------------------

    override fun onSpaceCursor(steps: Int) {
        if (composing.isNotEmpty()) { commitComposing(false); updateSuggestions() }
        val code = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(kotlin.math.abs(steps)) { sendDownUpKeyEvents(code) }
        feedback(null)
    }

    override fun onSpaceLongPress() {
        feedback(null)
        getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
    }

    override fun onDeleteSwipe(words: Int) {
        val ic = currentInputConnection ?: return
        if (swipeAnchor < 0) {
            commitComposing(false)
            ic.finishComposingText()
            swipeAnchor = selEnd
            swipeBefore = ic.getTextBeforeCursor(800, 0)?.toString().orEmpty()
        }
        var i = swipeBefore.length
        repeat(words) {
            while (i > 0 && swipeBefore[i - 1].isWhitespace()) i--
            while (i > 0 && !swipeBefore[i - 1].isWhitespace()) i--
        }
        val chars = swipeBefore.length - i
        if (chars != swipeChars) {
            swipeChars = chars
            ic.setSelection(swipeAnchor - chars, swipeAnchor)
            feedback(null)
        }
    }

    override fun onDeleteSwipeEnd(commit: Boolean) {
        val ic = currentInputConnection
        if (ic != null && swipeAnchor >= 0) {
            if (commit && swipeChars > 0) ic.commitText("", 1) else ic.setSelection(swipeAnchor, swipeAnchor)
        }
        swipeAnchor = -1; swipeChars = 0; swipeBefore = ""
        updateShift(); updateSuggestions()
    }

    override fun onOneHanded(action: KeyboardView.OneHandedAction) {
        feedback(null)
        val mode = when (action) {
            KeyboardView.OneHandedAction.SWAP -> if (kb.oneHanded == "left") "right" else "left"
            KeyboardView.OneHandedAction.EXIT -> "off"
        }
        kb.oneHanded = mode
        prefs.put(Prefs.ONE_HANDED, mode)
    }

    // ------------------------------------------------------------------------------------------
    // Strip / toolbar
    // ------------------------------------------------------------------------------------------

    override fun onTool(tool: SuggestionStrip.Tool) {
        feedback(null)
        when (tool) {
            SuggestionStrip.Tool.CLIPBOARD -> showPanel(Panel.CLIPBOARD)
            SuggestionStrip.Tool.TEXT_EDIT -> showPanel(Panel.TEXT_EDIT)
            SuggestionStrip.Tool.ONE_HANDED -> {
                val mode = if (kb.oneHanded == "off") "right" else "off"
                kb.oneHanded = mode; prefs.put(Prefs.ONE_HANDED, mode)
            }
            SuggestionStrip.Tool.THEMES -> openSettings("themes")
            SuggestionStrip.Tool.SETTINGS -> openSettings(null)
            SuggestionStrip.Tool.HIDE -> requestHideSelf(0)
        }
    }

    override fun onBack() { feedback(null); showPanel(Panel.KEYS) }

    override fun onPasteChip(text: String) { feedback(null); commitPlain(text); showToolbar() }

    private fun openSettings(page: String?) {
        val i = Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (page != null) i.putExtra(SettingsActivity.EXTRA_PAGE, page)
        startActivity(i)
    }

    private fun onEditAction(a: TextEditPanel.Action) {
        val ic = currentInputConnection ?: return
        feedback(null)
        commitComposing(false)
        val selecting = (content.getChildAt(content.childCount - 1) as? TextEditPanel)?.isSelecting == true
        fun key(code: Int) {
            val meta = if (selecting) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
            val t = SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0, meta))
            ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0, meta))
        }
        when (a) {
            TextEditPanel.Action.LEFT -> key(KeyEvent.KEYCODE_DPAD_LEFT)
            TextEditPanel.Action.RIGHT -> key(KeyEvent.KEYCODE_DPAD_RIGHT)
            TextEditPanel.Action.UP -> key(KeyEvent.KEYCODE_DPAD_UP)
            TextEditPanel.Action.DOWN -> key(KeyEvent.KEYCODE_DPAD_DOWN)
            TextEditPanel.Action.HOME -> key(KeyEvent.KEYCODE_MOVE_HOME)
            TextEditPanel.Action.END -> key(KeyEvent.KEYCODE_MOVE_END)
            TextEditPanel.Action.SELECT -> Unit
            TextEditPanel.Action.SELECT_ALL -> ic.performContextMenuAction(android.R.id.selectAll)
            TextEditPanel.Action.COPY -> ic.performContextMenuAction(android.R.id.copy)
            TextEditPanel.Action.CUT -> ic.performContextMenuAction(android.R.id.cut)
            TextEditPanel.Action.PASTE -> ic.performContextMenuAction(android.R.id.paste)
            TextEditPanel.Action.DELETE -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
    }

    // ------------------------------------------------------------------------------------------
    // Voice typing
    // ------------------------------------------------------------------------------------------

    override fun onMic() {
        feedback(null)
        if (panel == Panel.VOICE) { onMicToggle(); return }
        if (!voice.hasPermission()) {
            startActivity(Intent(this, MicPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (!voice.isAvailable()) {
            Toast.makeText(this, "No speech service found. Turn on Speech Recognition & Synthesis or the Google app.", Toast.LENGTH_LONG).show()
            return
        }
        commitComposing(false)
        updateSuggestions()
        voiceLang = prefs.voiceLanguage
        showPanel(Panel.VOICE)
        startListening()
    }

    private fun startListening() {
        voicePanel?.status = "Starting…"
        voicePanel?.language = Languages.chip(voiceLang)
        if (prefs.voiceHaptics) feedback(null)
        voice.start(voiceLang)
    }

    private fun finishVoiceComposing() {
        if (hasVoiceComposing) currentInputConnection?.finishComposingText()
        hasVoiceComposing = false
    }

    override fun onMicToggle() {
        if (voice.listening) {
            voice.stop()
            voicePanel?.status = "Paused"
        } else startListening()
        if (prefs.voiceHaptics) feedback(null)
    }

    override fun onVoiceBack() { feedback(null); showPanel(Panel.KEYS); updateShift() }

    override fun onVoiceDelete() {
        feedback(null)
        finishVoiceComposing()
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    }

    override fun onLanguageChip() {
        feedback(null)
        val l1 = prefs.voiceLanguage
        val l2 = prefs.voiceLanguage2
        if (l2.isEmpty() || l2 == l1) { openSettings("voice"); return }
        voiceLang = if (voiceLang == l1) l2 else l1
        voicePanel?.language = Languages.chip(voiceLang)
        if (voice.listening) voice.cancel()
        finishVoiceComposing()
        startListening()
    }

    override fun onVoiceSettings() { feedback(null); openSettings("voice") }

    override fun onReady() {
        voiceBefore = currentInputConnection?.getTextBeforeCursor(64, 0)
        voicePanel?.listening = true
        voicePanel?.status = "Speak now"
        strip.showVoice("")
    }

    override fun onSpeechStart() { voicePanel?.status = "Listening…" }

    override fun onLevel(rmsDb: Float) { voicePanel?.setLevel(rmsDb) }

    override fun onPartial(text: String) {
        strip.showVoice(text)
        if (!prefs.voiceLivePreview) return
        val ic = currentInputConnection ?: return
        val out = VoiceText.process(text, voiceBefore, prefs.voiceSpokenPunctuation, prefs.voiceAutoFormat)
        hasVoiceComposing = true
        ic.setComposingText(out, 1)
    }

    override fun onFinal(text: String) {
        val ic = currentInputConnection ?: return
        val out = VoiceText.process(text, voiceBefore, prefs.voiceSpokenPunctuation, prefs.voiceAutoFormat)
        ic.commitText(out, 1)
        hasVoiceComposing = false
        voiceBefore = ic.getTextBeforeCursor(64, 0)
        strip.showVoice(text)
        if (prefs.voiceContinuous) voicePanel?.status = "Listening…"
    }

    override fun onError(message: String, fatal: Boolean) {
        finishVoiceComposing()
        voicePanel?.status = message
    }

    override fun onEnd() {
        finishVoiceComposing()
        voicePanel?.listening = false
        voicePanel?.let { if (it.status == "Listening…" || it.status == "Speak now" || it.status == "Starting…") it.status = "Tap the mic to keep talking" }
    }
}
