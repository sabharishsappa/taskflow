package com.sappa.plume.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.util.Log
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
import java.util.concurrent.Executors
import com.sappa.plume.R
import com.sappa.plume.ai.AiEngine
import com.sappa.plume.ai.AiModels
import com.sappa.plume.data.ClipStore
import com.sappa.plume.data.Dictionary
import com.sappa.plume.data.Emoji
import com.sappa.plume.data.EmojiSearch
import com.sappa.plume.data.Shortcuts
import com.sappa.plume.data.Translit
import com.sappa.plume.data.TypingLanguages
import com.sappa.plume.data.KbTheme
import com.sappa.plume.data.Prefs
import com.sappa.plume.settings.SettingsActivity
import com.sappa.plume.voice.Languages
import com.sappa.plume.voice.MicPermissionActivity
import com.sappa.plume.voice.OfflineEngine
import com.sappa.plume.voice.SpeechModel
import com.sappa.plume.voice.SpeechModels
import com.sappa.plume.voice.StreamingEngine
import com.sappa.plume.voice.Rechecker
import com.sappa.plume.ai.AiMode
import com.sappa.plume.ai.CloudAi
import com.sappa.plume.voice.VoiceInput
import com.sappa.plume.voice.VoiceText

class PlumeInputMethodService : InputMethodService(),
    KeyboardView.Listener, SuggestionStrip.Listener, VoiceInput.Callback {

    private lateinit var prefs: Prefs
    private lateinit var dict: Dictionary
    private lateinit var clips: ClipStore
    private lateinit var voice: VoiceInput
    private var theme: KbTheme = KbTheme.PEARL

    private var root: KeyboardRoot? = null
    private lateinit var strip: SuggestionStrip
    private lateinit var kb: KeyboardView
    private lateinit var content: FrameLayout

    private enum class Panel { KEYS, EMOJI, CLIPBOARD, TEXT_EDIT }
    private var panel = Panel.KEYS

    // Text field state
    private var fieldKind = FieldKind.TEXT
    private var suggestionsAllowed = true
    /** Autocorrect is off in fields that ask for no suggestions (names, codes), but suggestions still show. */
    private var autoCorrectAllowed = true
    /** The word being composed came from swipe typing (no autocorrect; delete removes it whole). */
    private var glidedWord = false
    private var autoCapAllowed = true
    private var textFieldForVoice = false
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
    private var listening = false
    private var usingOffline = false
    private var offline: OfflineEngine? = null
    private var live: StreamingEngine? = null
    /** Live voice words currently shown (underlined) in the text field, and how many spoken words of
     *  the current phrase are already fixed in place because the user typed in between. */
    private var voiceLive = ""
    private var voiceLiveWords = 0
    private var voiceSkipWords = 0
    private val voiceWorker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private var viewDirty = true
    /** The app asked for no learning (incognito browser tabs, private fields). */
    private var incognito = false
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != Prefs.ONE_HANDED && key != "emoji_recents" && key?.startsWith("voice") != true &&
            key != Prefs.AI_MODEL && key != Prefs.AI_VOICE_TIDY && key != Prefs.CURRENT_LANG &&
            key != Prefs.FLOAT_X && key != Prefs.FLOAT_LIFT && key?.startsWith("ai_") != true &&
            key?.startsWith("cloud") != true && key != "toolbar_v2") viewDirty = true
        if (key == Prefs.AI_FIX_BUTTON) viewDirty = true
        if (key == Prefs.LANGUAGES) TypingLanguages.preload(this, prefs.languages)
        if (key == Prefs.VOICE_ENABLED) viewDirty = true
    }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!prefs.clipboardHistory) return@OnPrimaryClipChangedListener
        runCatching {
            val cm = getSystemService(ClipboardManager::class.java)
            val clip = cm.primaryClip
            // Never keep passwords or codes copied from password managers, or anything copied in incognito.
            val sensitive = clip?.description?.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
            val text = clip?.getItemAt(0)?.coerceToText(this)?.toString()
            if (!text.isNullOrBlank() && !sensitive && !incognito) {
                clips.add(text)
                if (panel == Panel.KEYS && composing.isEmpty()) showToolbar()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        SpeechModels.init(this); AiModels.init(this)
        dict = Dictionary.get(this).also { it.loadAsync() }
        Thread({ EmojiSearch.forWord(this, "pizza") }, "emoji-index").apply { priority = Thread.MIN_PRIORITY }.start()
        TypingLanguages.preload(this, prefs.languages)
        // Toolbars saved before 1.12 get the new auto-mic button once.
        if (!prefs.sp.getBoolean("toolbar_v2", false)) {
            prefs.sp.getString(Prefs.TOOLBAR, null)?.let { saved ->
                val add = listOf("AUTO_MIC").filter { it !in saved.split(',') }
                if (add.isNotEmpty()) prefs.put(Prefs.TOOLBAR, (saved.split(',') + add).joinToString(","))
            }
            prefs.put("toolbar_v2", true)
        }
        clips = ClipStore.get(this)
        voice = VoiceInput(this, prefs, this)
        prefs.sp.registerOnSharedPreferenceChangeListener(prefListener)
        runCatching { getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipListener) }
    }

    override fun onDestroy() {
        prefs.sp.unregisterOnSharedPreferenceChangeListener(prefListener)
        runCatching { getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipListener) }
        voice.destroy()
        val engine = offline; offline = null
        val liveEngine = live; live = null
        voiceWorker.execute { engine?.release(); liveEngine?.release() }
        voiceWorker.shutdown()
        main.removeCallbacks(voiceIdleRelease)
        runCatching { feedbackThread.quitSafely() }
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
        // Custom theme photo behind the keys: the strip goes see-through so the photo shows.
        val photo = if (prefs.theme == "custom" && prefs.bgImage) backgroundPhoto() else null
        r.bgImage = photo; r.bgDim = prefs.bgDim
        strip = SuggestionStrip(this).also {
            it.theme = if (photo != null) theme.copy(strip = 0) else theme
            it.listener = this; it.showMic = prefs.voiceEnabled; it.listening = listening
            it.showFix = prefs.aiFixButton
            it.setTools(prefs.toolbar)
            it.autoMicOn = prefs.voiceAutoStart
        }
        kb = KeyboardView(this, r).also {
            it.theme = theme
            it.listener = this
            it.keyBorders = prefs.keyBorders
            it.popupOnPress = prefs.popupOnPress
            it.glideEnabled = prefs.glide && translitScript == null
            it.longPressMs = prefs.longPressMs.toLong()
            it.heightScale = prefs.keyHeightPct / 100f
            it.oneHanded = if (prefs.floating) "off" else prefs.oneHanded
            it.keyShape = prefs.keyShape
            it.textScale = prefs.keyTextPct / 100f
        }
        content = FrameLayout(this)
        content.addView(kb, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        r.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        r.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root = r
        panel = Panel.KEYS
        viewDirty = false
        floatCard = null
        // Keep room for the system's hide/switch buttons even before the first insets arrive.
        if (Build.VERSION.SDK_INT >= 35 && !prefs.floating) r.setPadding(0, 0, 0, minNavStrip())
        if (prefs.floating) return floatingFrame(r)
        r.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, 0, 0, navStripHeight(insets))
            insets
        }
        return r
    }

    // ------------------------------------------------------------------------------------------
    // Floating keyboard: a smaller rounded card you can drag anywhere along the bottom of the screen.
    // The app underneath is not resized, and touches outside the card reach the app.
    // ------------------------------------------------------------------------------------------

    private var floatCard: View? = null
    private var floatFrame: FrameLayout? = null

    private fun floatingFrame(card: KeyboardRoot): View {
        val d = resources.displayMetrics.density
        val frame = FrameLayout(this)
        // Drag handle on top of the card.
        val handle = object : View(this) {
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: android.graphics.Canvas) {
                p.color = androidx.core.graphics.ColorUtils.setAlphaComponent(theme.stripText, 110)
                val w = 36 * d; val h = 4 * d
                c.drawRoundRect(width / 2f - w / 2, height / 2f - h / 2, width / 2f + w / 2, height / 2f + h / 2, h, h, p)
            }
        }
        card.addView(handle, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (18 * d).toInt()))
        card.background = android.graphics.drawable.GradientDrawable().apply { setColor(theme.bg); cornerRadius = 22 * d }
        card.clipToOutline = true
        card.elevation = 14 * d
        val screenW = resources.displayMetrics.widthPixels
        val cardW = (screenW * prefs.floatWidthPct / 100f).toInt().coerceAtMost((520 * d).toInt())
        val lp = FrameLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL)
        lp.bottomMargin = (prefs.floatLift * d).toInt()
        frame.addView(card, lp)
        val maxX = (screenW - cardW) / 2f
        card.translationX = (prefs.floatX * d).coerceIn(-maxX, maxX)
        var downX = 0f; var downY = 0f; var startTx = 0f; var startLift = 0
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startTx = card.translationX; startLift = lp.bottomMargin }
                android.view.MotionEvent.ACTION_MOVE -> {
                    card.translationX = (startTx + e.rawX - downX).coerceIn(-maxX, maxX)
                    val maxLift = (resources.displayMetrics.heightPixels * 0.45f).toInt()
                    lp.bottomMargin = (startLift - (e.rawY - downY)).toInt().coerceIn(0, maxLift)
                    card.layoutParams = lp
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    prefs.put(Prefs.FLOAT_X, (card.translationX / d).toInt())
                    prefs.put(Prefs.FLOAT_LIFT, (lp.bottomMargin / d).toInt())
                }
            }
            true
        }
        frame.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, 0, 0, navStripHeight(insets))
            insets
        }
        floatCard = card; floatFrame = frame
        return frame
    }

    override fun onComputeInsets(outInsets: InputMethodService.Insets) {
        super.onComputeInsets(outInsets)
        val card = floatCard ?: return
        val frame = floatFrame ?: return
        if (!card.isAttachedToWindow || frame.height == 0) return
        // Don't push the app up, and let touches outside the card through.
        val loc = IntArray(2); card.getLocationInWindow(loc)
        val frameLoc = IntArray(2); frame.getLocationInWindow(frameLoc)
        val bottomOfWindow = frameLoc[1] + frame.height
        outInsets.contentTopInsets = bottomOfWindow
        outInsets.visibleTopInsets = bottomOfWindow
        outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(loc[0], loc[1], loc[0] + card.width, loc[1] + card.height)
    }

    companion object { const val BG_FILE = "kb_background.jpg" }

    // The background photo is decoded once (at screen width, not full camera size) and kept until the
    // file changes, instead of being decoded again every time the keyboard is rebuilt.
    private var bgPhoto: android.graphics.Bitmap? = null
    private var bgPhotoStamp = 0L
    private fun backgroundPhoto(): android.graphics.Bitmap? = runCatching {
        val f = java.io.File(filesDir, BG_FILE)
        if (!f.exists()) return@runCatching null
        val stamp = f.lastModified() xor f.length()
        bgPhoto?.takeIf { stamp == bgPhotoStamp }?.let { return@runCatching it }
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(f.path, bounds)
        val target = resources.displayMetrics.widthPixels.coerceAtLeast(720)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= target) sample *= 2
        val bmp = android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
        bgPhoto = bmp; bgPhotoStamp = stamp
        bmp
    }.getOrNull()

    /**
     * Height of the strip under the keys where Android draws its own hide-keyboard arrow and
     * switch-keyboard button. Some phones report no inset there and the buttons land on top of
     * ?123 and Enter, so keep at least 44 dp free.
     */
    private fun navStripHeight(insets: WindowInsets): Int {
        val d = resources.displayMetrics.density
        if (Build.VERSION.SDK_INT < 30) {
            @Suppress("DEPRECATION") return insets.systemWindowInsetBottom
        }
        val reported = maxOf(
            insets.getInsets(WindowInsets.Type.navigationBars()).bottom,
            insets.getInsets(WindowInsets.Type.tappableElement()).bottom,
            insets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom,
        )
        // Android 15+ draws keyboards edge to edge, behind the system's hide/switch buttons. Older
        // versions place the keyboard above them already, so no extra room is needed there.
        if (Build.VERSION.SDK_INT < 35) return reported
        return maxOf(reported, minNavStrip())
    }

    private fun minNavStrip(): Int {
        val d = resources.displayMetrics.density
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val sys = if (id != 0) runCatching { resources.getDimensionPixelSize(id) }.getOrDefault(0) else 0
        return maxOf(sys, (44 * d).toInt())
    }

    private fun styleNavBar() {
        val w = window?.window ?: return
        runCatching {
            @Suppress("DEPRECATION")
            w.navigationBarColor = if (floatCard != null) 0 else theme.bg
            root?.let { WindowCompat.getInsetsController(w, it).isAppearanceLightNavigationBars = !theme.dark }
        }
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (viewDirty || root == null) setInputView(onCreateInputView())
        readField(info)
        selStart = info.initialSelStart; selEnd = info.initialSelEnd
        composing.setLength(0)
        prevWordKnown = false
        pickedSuggestion = false
        lastAutoCorrect = null
        emojiQuery = null
        if (panel != Panel.KEYS) showPanel(Panel.KEYS)
        kb.layout = baseLayout()
        kb.enterIcon = enterIconFor(info)
        applyLanguage()
        updateShift()
        showToolbar()
        styleNavBar()
        glidedWord = false
        main.removeCallbacks(micWatchdog); main.postDelayed(micWatchdog, 700)
        // Auto-start voice: listen as soon as a text box is opened (setting), otherwise only on a mic tap.
        if (prefs.voiceEnabled && prefs.voiceAutoStart && textFieldForVoice && !listening && voice.hasPermission()) {
            main.postDelayed({ if (!listening && isInputViewShown && prefs.voiceAutoStart) onMic() }, 350)
        }
        ensureFixerModel()
        // Get the offline voice model ready in the background, so the first mic tap starts at once.
        main.removeCallbacks(voicePreload); main.postDelayed(voicePreload, 600)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        main.removeCallbacks(micWatchdog)
        main.removeCallbacks(voicePreload)
        stopVoice()
        fixVoiceLive()
        voiceSkipWords = 0
        // Words still arriving from the stopped mic belong to the old text box: what was shown stays,
        // nothing is typed again (this used to repeat the last phrase).
        voiceField = ""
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
        // Many apps mark ordinary text boxes "no suggestions" or "visible password"; like Gboard, still suggest there.
        // Incognito tabs and private fields ask keyboards not to learn from what is typed.
        incognito = (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        val realPassword = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        suggestionsAllowed = cls == InputType.TYPE_CLASS_TEXT && !realPassword && fieldKind == FieldKind.TEXT && prefs.suggestions
        autoCorrectAllowed = suggestionsAllowed && !password && (flags and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0
        textFieldForVoice = cls == InputType.TYPE_CLASS_TEXT && !password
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
        else -> Layouts.alpha(prefs.numberRow, prefs.symbolHints, prefs.showEmojiKey, fieldKind, prefs.languages.size > 1)
    }

    private fun showPanel(p: Panel) {
        if (!::content.isInitialized) return
        val keyHeight = kb.height.takeIf { it > 0 } ?: kb.measuredHeight
        panel = p
        if (p != Panel.KEYS) emojiQuery = null
        // Remove previous panel views, keep the key view.
        for (i in content.childCount - 1 downTo 0) {
            val c = content.getChildAt(i)
            if (c !== kb) content.removeViewAt(i)
        }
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
            Panel.EMOJI -> { strip.showPanel("Emoji"); EmojiPanel(this, theme, { commitPlain(it) }, { deleteOne() }, { showPanel(Panel.KEYS) }, { startEmojiSearch() }) }
            Panel.CLIPBOARD -> { strip.showPanel("Clipboard"); ClipboardPanel(this, theme, prefs.clipboardHistory) { commitPlain(it) } }
            Panel.TEXT_EDIT -> { strip.showPanel("Text editing"); TextEditPanel(this, theme) { onEditAction(it) } }
            Panel.KEYS -> error("unreachable")
        }
        content.addView(view, lp)
    }

    // ------------------------------------------------------------------------------------------
    // Feedback
    // ------------------------------------------------------------------------------------------

    private val vibrator by lazy { getSystemService(Vibrator::class.java) }
    private val audio by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    // Vibration and key sounds are calls into the system that can take a few milliseconds; they run on
    // their own thread so the key press is never held up. The vibration pattern is made once per strength.
    private val feedbackThread by lazy {
        android.os.HandlerThread("plume-feedback", android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }
    }
    private val feedbackHandler by lazy { Handler(feedbackThread.looper) }
    private var hapticStrength = -1
    private var hapticEffect: VibrationEffect? = null
    private fun hapticFor(s: Int): VibrationEffect? {
        if (s == hapticStrength) return hapticEffect
        val v = vibrator ?: return null
        hapticEffect = runCatching {
            if (v.hasAmplitudeControl()) VibrationEffect.createOneShot((6 + s / 6).toLong(), (s * 2.55f).toInt().coerceIn(1, 255))
            else if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(when {
                s < 34 -> VibrationEffect.EFFECT_TICK
                s < 67 -> VibrationEffect.EFFECT_CLICK
                else -> VibrationEffect.EFFECT_HEAVY_CLICK
            })
            else VibrationEffect.createOneShot((8 + s / 5).toLong(), VibrationEffect.DEFAULT_AMPLITUDE)
        }.getOrNull()
        hapticStrength = s
        return hapticEffect
    }

    private fun feedback(key: Key?) {
        if (prefs.vibrate) {
            val effect = hapticFor(prefs.vibrateStrength)
            val v = vibrator
            if (effect != null && v != null) feedbackHandler.post { runCatching { v.vibrate(effect) } }
        }
        if (prefs.sound) {
            val fx = when (key?.type) {
                KeyType.DELETE -> AudioManager.FX_KEYPRESS_DELETE
                KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeyType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            val vol = prefs.soundVolume / 100f
            feedbackHandler.post { runCatching { audio.playSoundEffect(fx, vol) } }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Keys
    // ------------------------------------------------------------------------------------------

    override fun onPress(key: Key) = feedback(key)

    override fun onKey(key: Key, override: String?) {
        val ic = currentInputConnection ?: return
        if (emojiQuery != null && onEmojiSearchKey(key, override)) return
        fixVoiceLive()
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
            KeyType.LANG -> switchLanguage()
        }
    }

    private var lastAutoCorrectArmed = false

    private fun isWordChar(s: String) = s.length == 1 && (s[0].isLetter() || (s[0] == '\'' && composing.isNotEmpty()))

    private fun typeText(text: String) {
        val ic = currentInputConnection ?: return
        if (glidedWord && composing.isNotEmpty() && isWordChar(text)) {
            commitComposing(false); ic.commitText(" ", 1)
        }
        if (suggestionsAllowed && isWordChar(text)) {
            if (composing.isEmpty()) touchTrail.clear()
            while (touchTrail.size > composing.length) touchTrail.removeAt(touchTrail.size - 1)
            while (touchTrail.size < composing.length) touchTrail.add(null)
            touchTrail.add(if (text.length == 1) kb.lastTap else null)
            if (composing.isEmpty()) prevWordKnown = false // a new word: look up the word before it once
            composing.append(text)
            ic.setComposingText(composingView(), 1)
            pickedSuggestion = false
            updateSuggestionsSoon()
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
        if (glidedWord && composing.isNotEmpty()) {
            composing.setLength(0); glidedWord = false
            ic.commitText("", 1)
            updateSuggestions(); updateShift()
            return
        }
        if (composing.isNotEmpty()) {
            composing.setLength(composing.length - 1)
            if (composing.isEmpty()) ic.commitText("", 1) else ic.setComposingText(composingView(), 1)
            updateSuggestionsSoon()
            if (composing.isEmpty()) updateShift() // inside a word the shift state doesn't change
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
        val script = translitScript
        if (script != null && !glidedWord) {
            ic.commitText(translitChoice(script, typed), 1)
            composing.setLength(0); touchTrail.clear(); glidedWord = false
            return
        }
        val prev = if (typed.isNotEmpty() && typed == composing.toString()) previousWordForComposing() else previousWord(typed.length)
        prevWordKnown = false
        if (autocorrect && autoCorrectAllowed && prefs.autoCorrect && !glidedWord) {
            val best = dict.suggest(typed, 3, prev, trailFor(typed)).firstOrNull { it.isCorrection }
            if (best != null && !best.word.equals(typed, ignoreCase = false)) {
                out = best.word
                lastAutoCorrect = typed to out
                lastAutoCorrectArmed = true
            }
        }
        if (suggestionsAllowed && (out == "i" || out.startsWith("i'"))) out = "I" + out.substring(1)
        ic.commitText(out, 1)
        if (prefs.learnWords && suggestionsAllowed && !incognito) { dict.learn(out); prev?.takeIf { it.isNotEmpty() }?.let { dict.learnPair(it, out) } }
        composing.setLength(0)
        touchTrail.clear()
        glidedWord = false
    }

    /** Where the finger landed for each letter of the word being typed (touch-aware correction). */
    private val touchTrail = ArrayList<Map<Char, Float>?>()

    private fun trailFor(typed: String): List<Map<Char, Float>?>? =
        if (touchTrail.size == typed.length) touchTrail else null

    /** The word before the word being typed, asked from the app once per word (each ask waits on the app). */
    private var prevWordKnown = false
    private var prevWordValue: String? = null
    private fun previousWordForComposing(): String? {
        if (composing.isEmpty()) return previousWord(0)
        if (!prevWordKnown) { prevWordValue = previousWord(composing.length); prevWordKnown = true }
        return prevWordValue
    }

    /** The word before the cursor (skipping [skip] chars of the word being typed); null at a sentence start. */
    private fun previousWord(skip: Int): String? {
        val before = currentInputConnection?.getTextBeforeCursor(60 + skip, 0)?.toString() ?: return null
        val t = before.dropLast(skip).trimEnd(' ')
        if (t.isEmpty() || t.last() in ".?!\n") return null
        if (!t.last().isLetter() && t.last() != '\'') return ""
        return t.takeLastWhile { it.isLetter() || it == '\'' }
    }

    private fun updateShift() {
        if (!::kb.isInitialized) return
        if (shift == ShiftState.LOCKED || kb.layout.kind != Layout.Kind.ALPHA) return
        if (translitScript != null) { shift = ShiftState.OFF; kb.shift = shift; return }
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
        showingAiChoices = false
        if (!::strip.isInitialized) return
        val latest = clips.latest()
        val chip = if (prefs.clipboardHistory && latest != null &&
            System.currentTimeMillis() - latest.time < 90_000) latest.text else null
        strip.showToolbar(chip)
    }

    // Suggestions are worked out after the key press has been drawn, and only once for a burst of
    // fast key presses: the letter never waits for the suggestion list.
    private var suggestionsPending = false
    private val suggestionsRun = Runnable { if (suggestionsPending) { suggestionsPending = false; updateSuggestions() } }
    private val suggestionsFrame = android.view.Choreographer.FrameCallback { main.post(suggestionsRun) }
    private fun updateSuggestionsSoon() {
        if (suggestionsPending) return
        suggestionsPending = true
        android.view.Choreographer.getInstance().postFrameCallback(suggestionsFrame)
    }

    private fun updateSuggestions() {
        if (suggestionsPending) {
            suggestionsPending = false
            android.view.Choreographer.getInstance().removeFrameCallback(suggestionsFrame)
            main.removeCallbacks(suggestionsRun)
        }
        showingAiChoices = false
        if (!::strip.isInitialized || panel != Panel.KEYS) return
        emojiQuery?.let { showEmojiResults(it.toString()); return }
        shortcutShown = false; emojiSlot = -1
        if (!suggestionsAllowed) { displayed = emptyList(); showToolbar(); return }
        val script = translitScript
        if (script != null) {
            if (composing.isEmpty()) { displayed = emptyList(); showToolbar(); return }
            val typed = composing.toString()
            val cands = TypingLanguages.candidates(this, script, typed)
            val choice = translitChoice(script, typed)
            // Script spellings first, the English letters as typed last (for mixed typing).
            displayed = (cands.take(3) + typed).distinct()
            strip.showSuggestions(displayed, displayed.indexOf(choice))
            return
        }
        if (composing.isEmpty()) { showPredictions(); return }
        val typed = composing.toString()
        val list = dict.suggest(typed, 3, previousWordForComposing(), trailFor(typed))
        val correction = if (prefs.autoCorrect && autoCorrectAllowed) list.firstOrNull { it.isCorrection && it.word != typed } else null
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
        var shown = shownText
        var boldIdx = bold
        // Text shortcut ("omw" -> "On my way!") takes the first slot.
        Shortcuts.expand(this, typed)?.let { phrase ->
            val rest = displayed.filter { it.isNotEmpty() && it != phrase }
            displayed = listOf(phrase) + rest.take(2)
            shown = listOf(phrase) + shown.filter { it.isNotEmpty() && it != phrase }.take(2)
            shortcutShown = true; boldIdx = 0
        }
        // A matching emoji in one extra slot at the end.
        if (prefs.emojiSuggest && !shortcutShown) EmojiSearch.forWord(this, typed)?.let { e ->
            displayed = displayed + e; shown = shown + e; emojiSlot = displayed.size - 1
        }
        strip.showSuggestions(shown, boldIdx)
    }

    // ------------------------------------------------------------------------------------------
    // Shortcuts and emoji
    // ------------------------------------------------------------------------------------------

    // ------------------------------------------------------------------------------------------
    // Typing languages: Hindi / Telugu from English letters
    // ------------------------------------------------------------------------------------------

    private var language = TypingLanguages.all[0]
    /** Script to type in, or null for English (also null in fields without suggestions). */
    private val translitScript: Translit.Script? get() = if (suggestionsAllowed && emojiQuery == null) language.script else null

    /** Next typing language (English, Hindi, Telugu…). With only English on, Hindi is turned on. */
    private fun switchLanguage() {
        commitComposing(autocorrect = true)
        var langs = prefs.languages
        if (langs.size == 1) {
            langs = TypingLanguages.all.map { it.id }.filter { it in langs || it == "hi" }
            prefs.put(Prefs.LANGUAGES, langs.joinToString(","))
            toast("Hindi turned on. Add Telugu in Settings → Languages")
        }
        val next = langs[(langs.indexOf(prefs.currentLanguage) + 1) % langs.size]
        prefs.put(Prefs.CURRENT_LANG, next)
        applyLanguage()
        updateShift(); updateSuggestions()
    }

    private fun applyLanguage() {
        language = TypingLanguages.byId(prefs.currentLanguage)
        if (!::kb.isInitialized) return
        kb.spaceLabel = if (prefs.languages.size > 1 || language.script != null) language.spaceLabel else "English"
        kb.glideEnabled = prefs.glide && translitScript == null
        kb.invalidate()
        if (::strip.isInitialized) strip.langLabel = when (language.id) { "hi" -> "हि"; "te" -> "తె"; else -> "EN" }
    }

    /** What the word being typed shows as in the text field: the script spelling while typing Hindi/Telugu. */
    private fun composingView(): CharSequence {
        val script = translitScript ?: return composing
        return translitChoice(script, composing.toString())
    }

    /** The spelling space will type: a known Hindi/Telugu word, else a common English word as typed
     *  (mixed typing: "phone", "ok"), else the phonetic spelling. */
    private fun translitChoice(script: Translit.Script, latin: String): String {
        TypingLanguages.picked(this, script, latin)?.let { return it }
        val cands = TypingLanguages.candidates(this, script, latin)
        val best = cands.firstOrNull() ?: return latin
        if (best == latin) return latin
        if (TypingLanguages.isWord(this, script, best)) return best
        // Only everyday English words stay English ("phone", "ok"); rarer ones like "namaste" convert.
        if (latin.length > 1 && (dict.frequency(latin) ?: 0) >= 40) return latin
        return best
    }

    private var shortcutShown = false
    private var emojiSlot = -1
    /** Non-null while searching emoji: letters typed on the keys go into this query, not the app. */
    private var emojiQuery: StringBuilder? = null

    private fun startEmojiSearch() {
        commitComposing(false)
        showPanel(Panel.KEYS)
        emojiQuery = StringBuilder()
        kb.layout = Layouts.alpha(prefs.numberRow, prefs.symbolHints, prefs.showEmojiKey, fieldKind, prefs.languages.size > 1)
        shift = ShiftState.OFF; kb.shift = shift
        updateSuggestions()
    }

    private fun showEmojiResults(q: String) {
        val results = if (q.isBlank()) Emoji.recents(this).take(5) else EmojiSearch.search(this, q, 5)
        displayed = listOf("") + results
        val label = if (q.isEmpty()) "🔍 Search" else "$q|"
        strip.showSuggestions(listOf(label) + results.ifEmpty { listOf("No match") }, 0)
    }

    /** Keys while searching emoji. Returns false for keys that work as usual (switching layouts). */
    private fun onEmojiSearchKey(key: Key, override: String?): Boolean {
        val q = emojiQuery ?: return false
        when (key.type) {
            KeyType.CHAR, KeyType.TEXT -> { if (q.length < 30) q.append((override ?: key.text).lowercase()) }
            KeyType.SPACE -> if (q.isNotEmpty() && !q.endsWith(" ")) q.append(' ')
            KeyType.DELETE -> if (q.isNotEmpty()) q.setLength(q.length - 1)
            KeyType.ENTER, KeyType.EMOJI -> { emojiQuery = null; showPanel(Panel.EMOJI); return true }
            KeyType.SHIFT -> return true
            else -> return false
        }
        updateSuggestions()
        return true
    }

    /** Next-word prediction: after a space, suggest the words most likely to come next. */
    private fun showPredictions() {
        val ic = currentInputConnection
        val before = ic?.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        if (!prefs.nextWord || voiceLive.isNotEmpty() || before.isEmpty() || !before.endsWith(" ")) {
            displayed = emptyList(); showToolbar(); return
        }
        val prev = previousWord(0)
        if (prev == "") { displayed = emptyList(); showToolbar(); return }
        val words = dict.predict(prev, 3).map {
            if (prev == null || (shift != ShiftState.OFF && kb.layout.kind == Layout.Kind.ALPHA)) it.replaceFirstChar { c -> c.uppercase() } else it
        }
        if (words.isEmpty()) { displayed = emptyList(); showToolbar(); return }
        // Best guess in the middle, like the typed word when suggesting.
        displayed = listOfNotNull(words.getOrNull(1), words[0], words.getOrNull(2))
        strip.showSuggestions(displayed, 1)
    }

    /** Magic-wand menu above the keys: pick how the AI should rewrite the text. */
    private val aiChoices = listOf(AiMode.FIX, AiMode.REPHRASE, AiMode.FORMAL, AiMode.SHORTER)
    private var showingAiChoices = false

    private fun showAiChoices() {
        if (aiBusy) return
        if (!cloudReady && !AiModels.isInstalled(this, AiModels.byId(prefs.aiModel))) {
            toast("Download an AI model or turn on cloud AI first")
            openSettings("ai"); return
        }
        showingAiChoices = true
        displayed = emptyList()
        strip.showSuggestions(aiChoices.map { it.label }, 0)
    }

    override fun onSuggestion(index: Int, word: String) {
        if (showingAiChoices) {
            showingAiChoices = false
            aiChoices.getOrNull(index)?.let { feedback(null); fixText(it) }
            return
        }
        val ic = currentInputConnection ?: return
        if (emojiQuery != null) {
            feedback(null)
            if (index == 0) { emojiQuery = null; showPanel(Panel.EMOJI); return }
            val e = displayed.getOrNull(index)?.takeIf { it.isNotEmpty() } ?: return
            Emoji.addRecent(this, e)
            ic.commitText(e, 1)
            return
        }
        val actual = displayed.getOrNull(index)?.takeIf { it.isNotEmpty() } ?: return
        feedback(null)
        if (index == emojiSlot) {
            // Keep the word and add the emoji after it.
            commitComposing(false)
            ic.commitText(" $actual ", 1)
            Emoji.addRecent(this, actual)
            pickedSuggestion = true; lastAutoCorrect = null
            updateShift(); updateSuggestions()
            return
        }
        translitScript?.let { script ->
            if (composing.isNotEmpty()) {
                val latin = composing.toString()
                if (!incognito && (index != 0 || actual == latin)) TypingLanguages.remember(this, script, latin, actual)
                ic.commitText("$actual ", 1)
                composing.setLength(0); touchTrail.clear(); glidedWord = false
                pickedSuggestion = true; lastAutoCorrect = null
                updateShift(); updateSuggestions()
                return
            }
        }
        if (shortcutShown && index == 0) {
            ic.commitText("$actual ", 1)
            composing.setLength(0); touchTrail.clear(); glidedWord = false
            pickedSuggestion = true; lastAutoCorrect = null
            updateShift(); updateSuggestions()
            return
        }
        val prev = previousWord(composing.length)
        ic.commitText("$actual ", 1)
        if (prefs.learnWords && suggestionsAllowed && !incognito) { dict.learn(actual); prev?.takeIf { it.isNotEmpty() }?.let { dict.learnPair(it, actual) } }
        composing.setLength(0)
        pickedSuggestion = true
        lastAutoCorrect = null
        updateShift()
        updateSuggestions()
    }

    override fun onSuggestionLongPress(word: String) {
        val w = word.trim('“', '”')
        if (emojiQuery != null || w.any { !it.isLetter() && it != '\'' }) return
        dict.forget(w)
        Toast.makeText(this, "Removed “$w” from learned words", Toast.LENGTH_SHORT).show()
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
                                   candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selStart = newSelStart; selEnd = newSelEnd
        if (swipeAnchor >= 0) return
        if (voiceLive.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd) &&
            SystemClock.uptimeMillis() - voiceEditAt > 400) {
            // Reports that come right after the keyboard's own voice edits are about an older state of
            // the text, not a cursor move by you; acting on them split phrases and repeated words.
            // A later report without live words means this app drops them: show them above the keys.
            if (candidatesEnd < 0) noLiveField = voiceField
            fixVoiceLive()
        }
        if (composing.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            // The cursor moved away from the word being typed.
            composing.setLength(0); prevWordKnown = false
            currentInputConnection?.finishComposingText()
            updateSuggestions()
        }
        if (composing.isEmpty() && (newSelStart != oldSelStart)) updateShift()
    }

    // ------------------------------------------------------------------------------------------
    // Gestures
    // ------------------------------------------------------------------------------------------

    override fun onGlide(path: List<android.graphics.PointF>, keys: Map<Char, android.graphics.PointF>, keyWidth: Float) {
        val ic = currentInputConnection ?: return
        if (emojiQuery != null) return
        fixVoiceLive()
        // Finish the previous word and add a space, as Gboard does between swiped words.
        val hadWord = composing.isNotEmpty()
        // One batch, so the app reports a single cursor update and the new word stays composing.
        ic.beginBatchEdit()
        commitComposing(autocorrect = !glidedWord && hadWord)
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val prev = previousWord(0).takeIf { it != "" }
        val words = dict.glide(path, keys, keyWidth, prev, 4)
        if (words.isEmpty()) { ic.endBatchEdit(); feedback(null); return }
        if (before.isNotEmpty() && !before[0].isWhitespace() && before[0] !in "([\"'") ic.commitText(" ", 1)
        val upper = shift != ShiftState.OFF && kb.layout.kind == Layout.Kind.ALPHA
        fun cased(w: String) = when {
            shift == ShiftState.LOCKED -> w.uppercase()
            upper -> w.replaceFirstChar { it.uppercase() }
            else -> Dictionary.matchCase(w, w)
        }
        val best = cased(words[0])
        composing.setLength(0); composing.append(best)
        touchTrail.clear()
        glidedWord = true
        ic.setComposingText(composing, 1)
        ic.endBatchEdit()
        pickedSuggestion = false
        if (shift == ShiftState.ON) { shift = ShiftState.OFF; kb.shift = shift }
        // Alternatives in the strip: tap one to swap it in.
        val alts = words.drop(1).map { cased(it) }
        displayed = listOfNotNull(alts.getOrNull(0), best, alts.getOrNull(1))
        if (::strip.isInitialized && panel == Panel.KEYS) strip.showSuggestions(displayed, displayed.indexOf(best))
    }

    override fun onSpaceCursor(steps: Int) {
        fixVoiceLive()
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
            fixVoiceLive()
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
            SuggestionStrip.Tool.FIX -> showAiChoices()
            SuggestionStrip.Tool.CLIPBOARD -> showPanel(Panel.CLIPBOARD)
            SuggestionStrip.Tool.TEXT_EDIT -> showPanel(Panel.TEXT_EDIT)
            SuggestionStrip.Tool.ONE_HANDED -> {
                val mode = if (kb.oneHanded == "off") "right" else "off"
                kb.oneHanded = mode; prefs.put(Prefs.ONE_HANDED, mode)
            }
            SuggestionStrip.Tool.THEMES -> openSettings("themes")
            SuggestionStrip.Tool.EMOJI -> { commitComposing(false); showPanel(Panel.EMOJI) }
            SuggestionStrip.Tool.LANG -> switchLanguage()
            SuggestionStrip.Tool.AUTO_MIC -> {
                val on = !prefs.voiceAutoStart
                prefs.put(Prefs.VOICE_AUTO_START, on)
                strip.autoMicOn = on
                toast(if (on) "Auto-mic on: the mic starts when you open a text box" else "Auto-mic off: tap the mic to talk")
            }
            SuggestionStrip.Tool.FLOAT -> {
                prefs.put(Prefs.FLOATING, !prefs.floating)
                setInputView(onCreateInputView())
                onStartInputView(currentInputEditorInfo ?: return, true)
            }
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
            TextEditPanel.Action.UNDO, TextEditPanel.Action.REDO -> {
                // Ctrl+Z / Ctrl+Shift+Z: the app's own undo history (works in most text boxes and browsers).
                var meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
                if (a == TextEditPanel.Action.REDO) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
                val t = SystemClock.uptimeMillis()
                ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_Z, 0, meta))
                ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_Z, 0, meta))
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Voice typing. The keyboard stays usable; only the mic icon pulses while audio is captured.
    // ------------------------------------------------------------------------------------------

    override fun onMic() {
        feedback(null)
        if (listening) { stopVoice(); return }
        if (!voice.hasPermission()) {
            startActivity(Intent(this, MicPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (voiceLang.isEmpty() || (voiceLang != prefs.voiceLanguage && voiceLang != prefs.voiceLanguage2)) {
            voiceLang = prefs.voiceLanguage
        }
        val model = SpeechModels.byId(prefs.voiceModel)
        val wantOffline = prefs.voiceEngine == "offline"
        usingOffline = when {
            wantOffline && SpeechModels.isInstalled(this, model) -> true
            wantOffline && voice.isAvailable() -> {
                toast("Using online voice. Download ${model.name} in Voice typing settings to type offline")
                false
            }
            wantOffline -> { toast("Download a speech model in Voice typing settings"); openSettings("voice"); return }
            voice.isAvailable() -> false
            SpeechModels.isInstalled(this, model) -> { toast("Online voice not available, using ${model.name}"); true }
            else -> { toast("No speech service found. Download an offline model in Voice typing settings"); openSettings("voice"); return }
        }
        listening = true
        strip.listening = true
        main.removeCallbacks(voiceIdleRelease)
        listenStartedAt = android.os.SystemClock.uptimeMillis()
        // Right after a stop the last phrase of that session may still arrive; it needs the words
        // already in the text skipped, or they are typed twice.
        if (listenStartedAt - stoppedAt > 2000) voiceSkipWords = 0
        voiceField = fieldKey()
        if (prefs.voiceHaptics) feedback(null)
        if (usingOffline) startOffline(model) else voice.start(voiceLang)
    }

    /** The text box voice typing started in; late results for another box are dropped. */
    private var voiceField = ""
    /** When the keyboard last changed the text for voice (to tell its own edits from cursor moves). */
    private var voiceEditAt = 0L
    /** A text box that drops live (underlined) words; live words are shown above the keys there. */
    private var noLiveField = ""
    private fun fieldKey(): String {
        val i = currentInputEditorInfo ?: return "none"
        // Not the input type: apps change it while you write (multi-line, send button), which made the
        // keyboard drop everything still being heard.
        return "${i.packageName}|${i.fieldId}"
    }
    private fun voiceFieldOk() = voiceField.isNotEmpty() && voiceField == fieldKey()

    /** Speech models being loaded right now (so a second mic tap doesn't load and start a second copy). */
    private val loadingModels = HashSet<String>()

    private fun offlineLanguage(model: SpeechModel) =
        if (model.multilingual) voiceLang.substringBefore('-') else ""

    private fun startOffline(model: SpeechModel) {
        if (model.isStreaming) { startLive(model); return }
        val lang = offlineLanguage(model)
        val current = offline
        if (current != null && current.model.id == model.id && current.language == lang) {
            current.start { main.post { onMicFailure() } }
            return
        }
        if (!loadingModels.add("offline:" + model.id + ":" + lang)) return // already loading; it starts when ready
        offline = null
        main.postDelayed({ if (listening && offline == null) toast("Loading ${model.name}…") }, 700)
        voiceWorker.execute {
            current?.release()
            val engine = try {
                OfflineEngine(applicationContext, model, lang,
                    onText = { t -> main.post { commitVoice(t) } },
                    onLevel = { l -> main.post { heardAudio(); if (::strip.isInitialized) strip.setLevel(l) } })
            } catch (t: Throwable) {
                main.post { loadingModels.remove("offline:" + model.id + ":" + lang); toast("Couldn't load ${model.name}. Try downloading it again"); stopVoice() }
                return@execute
            }
            main.post {
                loadingModels.remove("offline:" + model.id + ":" + lang)
                val old = offline
                if (old != null && old !== engine) { old.stop(); voiceWorker.execute { old.release() } }
                offline = engine
                if (listening && usingOffline) engine.start { main.post { onMicFailure() } }
            }
        }
    }

    private fun startLive(model: SpeechModel) {
        val current = live
        if (current != null && current.model.id == model.id) {
            current.start { main.post { onMicFailure() } }
            return
        }
        if (!loadingModels.add("live:" + model.id)) return // already loading; it starts when ready
        live = null
        main.postDelayed({ if (listening && live == null) toast("Loading ${model.name}…") }, 700)
        voiceWorker.execute {
            current?.release()
            val engine = try {
                StreamingEngine(applicationContext, model,
                    onPartial = { t -> main.post { showVoicePartial(t) } },
                    onFinal = { t, pcm -> main.post { onVoiceFinal(t, pcm) } },
                    onLevel = { l -> main.post { heardAudio(); if (::strip.isInitialized) strip.setLevel(l) } })
            } catch (t: Throwable) {
                Log.e("PlumeOffline", "Couldn't load ${model.id}", t)
                main.post { loadingModels.remove("live:" + model.id); toast("Couldn't load ${model.name}. Try downloading it again"); stopVoice() }
                return@execute
            }
            main.post {
                loadingModels.remove("live:" + model.id)
                // Never leave an older copy recording in the background.
                val old = live
                if (old != null && old !== engine) { old.stop(); voiceWorker.execute { old.release() } }
                live = engine
                if (listening && usingOffline) engine.start { main.post { onMicFailure() } }
            }
        }
    }

    /** The on-phone fixing model downloads by itself (once, on Wi-Fi) when it is the chosen fixer. */
    private var fixerChecked = false
    private fun ensureFixerModel() {
        if (fixerChecked || !prefs.voiceEnabled) return
        fixerChecked = true
        if (prefs.voiceFixer == "cloud" && prefs.aiCloudKey.isNotBlank()) return
        if (AiModels.isInstalled(this, AiModels.byId(prefs.aiModel))) return
        val cm = getSystemService(android.net.ConnectivityManager::class.java) ?: return
        if (cm.activeNetwork == null || cm.isActiveNetworkMetered) { fixerChecked = false; return }
        AiModels.downloadAsync(this, AiModels.byId(prefs.aiModel))
        toast("Downloading the sentence-fixing model in the background")
    }

    // --- Voice model preload and release --------------------------------------------------------
    // The same model, settings and engine as a mic tap; only loaded a little earlier. It is let go
    // after 10 minutes without the mic, or at once when Android is short of memory.
    private val voicePreload = Runnable {
        if (listening || !isInputViewShown || !prefs.voiceEnabled || prefs.voiceEngine != "offline") return@Runnable
        val model = SpeechModels.byId(prefs.voiceModel)
        if (!SpeechModels.isInstalled(this, model)) return@Runnable
        if (voiceLang.isEmpty() || (voiceLang != prefs.voiceLanguage && voiceLang != prefs.voiceLanguage2)) voiceLang = prefs.voiceLanguage
        if (model.isStreaming) {
            if (live?.model?.id == model.id) { scheduleVoiceRelease(); return@Runnable }
        } else {
            val o = offline
            if (o != null && o.model.id == model.id && o.language == offlineLanguage(model)) { scheduleVoiceRelease(); return@Runnable }
        }
        startOffline(model) // not listening, so this only loads the model
        scheduleVoiceRelease()
    }

    private val voiceIdleRelease = Runnable { releaseVoiceModels() }
    private fun scheduleVoiceRelease() {
        main.removeCallbacks(voiceIdleRelease)
        main.postDelayed(voiceIdleRelease, 10 * 60_000L)
    }

    private fun releaseVoiceModels() {
        // Never while listening or loading, and not right after a stop: the engine's audio thread
        // may still be finishing the last words, and freeing it under that thread crashes the keyboard.
        if (listening || loadingModels.isNotEmpty()) { scheduleVoiceRelease(); return }
        if (android.os.SystemClock.uptimeMillis() - stoppedAt < 5000) {
            main.removeCallbacks(voiceIdleRelease); main.postDelayed(voiceIdleRelease, 5000); return
        }
        val o = offline; val l = live
        if (o == null && l == null) return
        offline = null; live = null
        voiceWorker.execute { runCatching { o?.release() }; runCatching { l?.release() } }
        Log.i("PlumeVoice", "Voice model released to free memory")
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        @Suppress("DEPRECATION")
        // Only when the phone is really short of memory. (UI_HIDDEN comes every time the keyboard hides;
        // releasing then made every mic tap reload the model.)
        if ((level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) && !listening) releaseVoiceModels()
    }

    /** Words of the phrase being spoken that are not yet fixed in the text. */
    private fun unfixedWords(text: String): Pair<String, Int> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return words.drop(voiceSkipWords).joinToString(" ") to words.size
    }

    private fun textBeforeVoice(ic: android.view.inputmethod.InputConnection): CharSequence? {
        val before = ic.getTextBeforeCursor(64 + voiceLive.length, 0) ?: return null
        return if (voiceLive.isNotEmpty() && before.endsWith(voiceLive)) before.subSequence(0, before.length - voiceLive.length) else before
    }

    /** Live words while speaking: shown underlined in the text field, replaced as recognition improves. */
    private fun showVoicePartial(text: String) {
        if (!listening || !prefs.voiceLivePreview || !voiceFieldOk()) return
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty() || swipeAnchor >= 0 || noLiveField == voiceField) {
            // The user is in the middle of typing a word; show the words above the keys for now.
            if (panel == Panel.KEYS) strip.showVoice(unfixedWords(text).first)
            return
        }
        val (rest, total) = unfixedWords(text)
        if (rest.isEmpty()) return
        val out = VoiceText.process(rest, textBeforeVoice(ic), prefs.voiceSpokenPunctuation, prefs.voiceAutoFormat, prefs.voiceAutoPunctuation)
        if (out.isBlank()) return
        voiceEditAt = SystemClock.uptimeMillis()
        ic.setComposingText(out, 1)
        voiceLive = out
        voiceLiveWords = total
        if (strip.isVoice) updateSuggestions()
    }

    /** The phrase is finished (the speaker paused): put its final words in place. */
    private fun onVoiceFinal(text: String, pcm: FloatArray? = null) {
        if (!voiceFieldOk()) { voiceSkipWords = 0; return }
        val (rest, _) = unfixedWords(text)
        val wholePhrase = voiceSkipWords == 0
        voiceSkipWords = 0
        val ic = currentInputConnection
        if (voiceLive.isNotEmpty() && ic != null) {
            val out = if (rest.isEmpty()) "" else
                VoiceText.process(rest, textBeforeVoice(ic), prefs.voiceSpokenPunctuation, prefs.voiceAutoFormat, prefs.voiceAutoPunctuation)
            voiceEditAt = SystemClock.uptimeMillis()
            ic.setComposingText(out, 1)
            ic.finishComposingText()
            voiceLive = ""; voiceLiveWords = 0
            pickedSuggestion = false
            updateShift()
            updateSuggestions()
            if (out.isNotBlank()) polishLater(out, if (wholePhrase) pcm else null)
        } else if (rest.isNotEmpty()) {
            insertVoice(rest)?.let { polishLater(it, if (wholePhrase) pcm else null) }
        }
        flushSwaps() // a gap between phrases: put in corrections that are ready
    }

    /** The user typed or moved the cursor while speaking: keep the live words as they are. */
    private fun fixVoiceLive() {
        if (voiceLive.isEmpty()) return
        currentInputConnection?.finishComposingText()
        voiceLive = ""
        voiceSkipWords = voiceLiveWords
    }

    private fun onMicFailure() {
        toast("The microphone is busy or unavailable")
        stopVoice()
    }

    private fun stopVoice() {
        if (!listening) return
        listening = false
        if (::strip.isInitialized) { strip.listening = false; if (strip.isVoice) updateSuggestions() }
        offline?.stop()
        live?.stop()
        voice.stop() // always: the phone's recognizer can still be capturing after a late error said it ended
        stoppedAt = android.os.SystemClock.uptimeMillis()
        scheduleVoiceRelease()
        if (prefs.voiceHaptics) feedback(null)
    }

    // --- Mic watchdog --------------------------------------------------------------------------
    // The mic button must always match what the microphone is really doing. Audio levels arrive only
    // while audio is captured, so if they arrive while the button shows "not listening" (a late
    // "ended" from the phone's recognizer, an engine that started after a stop), show it again: the
    // user can see it and tap to stop it. Audio for a text box that is no longer open is stopped.
    private var lastAudioAt = 0L
    private var listenStartedAt = 0L
    private var staleChecks = 0
    private var stoppedAt = 0L

    private fun heardAudio() {
        val now = android.os.SystemClock.uptimeMillis()
        lastAudioAt = now
        if (listening || now - stoppedAt < 1500) return
        main.removeCallbacks(micWatchdog); main.post(micWatchdog)
    }

    private fun reallyRecording(): Boolean =
        offline?.isListening == true || live?.isListening == true ||
            android.os.SystemClock.uptimeMillis() - lastAudioAt < 900

    private val micWatchdog = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            val now = android.os.SystemClock.uptimeMillis()
            if (!listening && now - stoppedAt >= 1500 && reallyRecording()) {
                if (isInputViewShown && voiceField.isNotEmpty() && voiceField == fieldKey()) {
                    Log.w("PlumeVoice", "Mic was recording without showing it; showing it again")
                    listening = true
                    usingOffline = offline?.isListening == true || live?.isListening == true
                    if (::strip.isInitialized) strip.listening = true
                } else {
                    Log.w("PlumeVoice", "Mic was recording for a closed text box; stopping it")
                    offline?.stop(); live?.stop(); voice.cancel()
                    stoppedAt = now
                }
            }
            if (listening && usingOffline && loadingModels.isEmpty() && now - listenStartedAt > 4000 &&
                offline?.isListening != true && live?.isListening != true) {
                if (++staleChecks >= 2) {
                    Log.w("PlumeVoice", "Mic showed listening but nothing was recording; reset")
                    staleChecks = 0; stopVoice()
                }
            } else staleChecks = 0
            if (isInputViewShown) main.postDelayed(this, 700)
        }
    }

    /** Insert a recognised phrase at the cursor, even if the user is typing at the same time. */
    private fun commitVoice(text: String) {
        if (!voiceFieldOk()) return
        insertVoice(text)?.let { polishLater(it) }
    }

    private fun insertVoice(text: String): String? {
        val ic = currentInputConnection ?: return null
        commitComposing(false)
        val out = VoiceText.process(text, ic.getTextBeforeCursor(64, 0), prefs.voiceSpokenPunctuation, prefs.voiceAutoFormat, prefs.voiceAutoPunctuation)
        if (out.isBlank()) return null
        ic.commitText(out, 1)
        pickedSuggestion = false
        updateShift()
        updateSuggestions()
        return out
    }

    /** Absolute cursor position in the field, or -1 if the app doesn't share its text. */
    private fun cursorAndText(ic: android.view.inputmethod.InputConnection): Pair<Int, CharSequence>? {
        val et = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest().apply { hintMaxChars = 20000 }, 0) ?: return null
        // Only when the app gives the whole text: positions are then the same in the text and the field.
        if (et.text == null || et.selectionStart < 0 || et.startOffset != 0) return null
        return et.selectionStart to et.text
    }

    /**
     * Gboard-style refresh: after a spoken phrase is in the text, the AI model polishes it in the
     * background and swaps the better version in place. Speaking and typing carry on meanwhile;
     * if the phrase was edited in the meantime it is left alone.
     */
    private val cloudReady get() = prefs.voiceFixer == "cloud" && prefs.aiCloudKey.isNotBlank()

    /** Rewrites [text] with cloud AI when it is set up, otherwise the on-phone model. Worker thread only. */
    private fun aiRewrite(text: String, mode: AiMode): String? {
        if (cloudReady) {
            try {
                return CloudAi.rewrite(prefs.aiProvider, prefs.aiCloudKey, prefs.aiCloudModel, text, mode).takeIf { it.isNotBlank() }
            } catch (e: Exception) {
                Log.w("PlumeCloud", "cloud rewrite failed: ${e.message}")
                lastCloudError = e.message
            }
        }
        val model = AiModels.byId(prefs.aiModel)
        if (!AiModels.isInstalled(this, model) || !AiEngine.load(applicationContext, model)) return null
        return AiEngine.rewrite(text, mode)
    }

    @Volatile private var lastCloudError: String? = null
    private var rechecker: Rechecker? = null

    private val cloudVoiceReady get() = prefs.voiceCloud && prefs.voiceProvider.voiceModel != null &&
        prefs.cloudKey(prefs.voiceProvider).isNotBlank()

    /** Re-recognise a finished spoken phrase: in the cloud if set up, else with a stronger on-phone model (worker thread). */
    private fun recheck(pcm: FloatArray): String? {
        if (pcm.size < 8000) return null
        if (cloudVoiceReady) {
            try {
                val p = prefs.voiceProvider
                return CloudAi.transcribe(p, prefs.cloudKey(p), "", pcm).takeIf { it.any { c -> c.isLetterOrDigit() } }
            } catch (e: Exception) {
                Log.w("PlumeCloud", "cloud voice failed: ${e.message}")
                main.post { toast("Cloud voice: ${e.message}. Kept the on-phone result") }
            }
        }
        if (!prefs.voiceRecheck) return null
        val m = Rechecker.pick(this) ?: return null
        if (rechecker?.model?.id != m.id) {
            rechecker?.release(); rechecker = null
            rechecker = try { Rechecker(applicationContext, m) } catch (t: Throwable) { Log.e("PlumeOffline", "re-check load", t); return null }
        }
        return rechecker?.recognise(pcm)
    }

    private fun polishLater(inserted: String, pcm: FloatArray? = null) {
        // Fixing every spoken sentence is always on; the only choice is phone model or cloud API.
        val aiOn = cloudReady || AiModels.isInstalled(this, AiModels.byId(prefs.aiModel))
        val recheckOn = pcm != null && (cloudVoiceReady || (prefs.voiceRecheck && Rechecker.pick(this) != null))
        if (aiOn) scheduleLineFix()
        if (!recheckOn) return
        val ic = currentInputConnection ?: return
        val body = inserted.trim()
        if (!body.any { it.isLetter() }) return
        val around = ic.getTextBeforeCursor(64 + inserted.length, 0)?.toString() ?: return
        if (!around.trimEnd().endsWith(body)) return
        val before = around.trimEnd().dropLast(body.length)
        val start = inserted.length - inserted.trimEnd().length // spaces typed after the phrase
        aiWorker.execute {
            var better = body
            var label = ""
            if (recheckOn) {
                recheck(pcm!!)?.let { heard ->
                    val p = VoiceText.process(heard, before, prefs.voiceSpokenPunctuation, prefs.voiceAutoFormat, prefs.voiceAutoPunctuation).trim()
                    if (p.isNotEmpty() && p != body) { better = p; label = if (cloudVoiceReady) "Improved by cloud voice" else "Improved by re-check" }
                }
            }
            if (better != body) main.post { swapPolished(start, body, better, 0, label); scheduleLineFix() }
        }
    }

    // --- Automatic fix of the whole message after each pause ---------------------------------------
    // The speech service hands over short pieces at every pause ("hi how are", "you doing today"); a
    // piece on its own can't be punctuated or rephrased properly, so the model saw nothing to fix.
    // Like the Fix button (which worked), the whole message before the cursor is fixed, half a second
    // after the latest piece, and swapped in the next moment no live words are showing.
    private var lastLineFixed = ""
    private val lineFix = Runnable { runLineFix() }
    private fun scheduleLineFix() {
        main.removeCallbacks(lineFix)
        main.postDelayed(lineFix, 500)
    }

    private fun runLineFix() {
        val ic = currentInputConnection ?: return
        if (composing.isNotEmpty() || voiceLive.isNotEmpty()) { main.postDelayed(lineFix, 300); return }
        val before = ic.getTextBeforeCursor(500, 0)?.toString() ?: return
        var line = before.substring(before.lastIndexOf('\n') + 1)
        if (line.length >= 500) line = line.substring(line.indexOf(' ').coerceAtLeast(0))
        val original = line.trim()
        if (original.split(' ').size < 2 || !original.any { it.isLetter() } || original == lastLineFixed) return
        aiWorker.execute {
            val t = SystemClock.uptimeMillis()
            val fixed = aiRewrite(original, AiMode.FIX)?.trim()
            Log.i("PlumeAI", "auto fix ${SystemClock.uptimeMillis() - t} ms: \"$original\" -> \"$fixed\"")
            main.post {
                if (fixed.isNullOrEmpty() || fixed == original) { lastLineFixed = original; return@post }
                lastLineFixed = fixed
                pendingSwaps += PendingSwap(original, fixed, "Fixed by AI", SystemClock.uptimeMillis())
                flushSwaps()
            }
        }
    }

    /** Corrected phrases waiting for a moment with no live words, to be swapped in. */
    private class PendingSwap(val body: String, val fixed: String, val label: String, val at: Long)
    private val pendingSwaps = ArrayList<PendingSwap>()

    private fun swapPolished(start: Int, body: String, fixed: String, attempt: Int, label: String = "Polished by AI") {
        pendingSwaps += PendingSwap(body, fixed, label, SystemClock.uptimeMillis())
        flushSwaps()
    }

    /**
     * Swaps corrected phrases in. Only text before the cursor is touched, and the cursor is never moved
     * (some apps ignore cursor moves, which used to leave a second copy): the phrase and anything said
     * after it are deleted back from the cursor and typed again with the correction. Runs in the gaps
     * between live phrases, so corrections also land while you keep talking.
     */
    private fun flushSwaps() {
        main.removeCallbacks(flushSwapsLater)
        if (pendingSwaps.isEmpty()) return
        val ic = currentInputConnection ?: run { pendingSwaps.clear(); return }
        if (composing.isNotEmpty() || voiceLive.isNotEmpty() || swipeAnchor >= 0 ||
            ic.getSelectedText(0)?.isNotEmpty() == true) {
            pendingSwaps.removeAll { SystemClock.uptimeMillis() - it.at > 30_000 }
            if (pendingSwaps.isNotEmpty()) main.postDelayed(flushSwapsLater, 250)
            return
        }
        val tail = ic.getTextBeforeCursor(600, 0)?.toString() ?: run { pendingSwaps.clear(); return }
        var text = tail
        var cut = tail.length // from here to the end is re-typed
        var applied: PendingSwap? = null
        for (sw in pendingSwaps) {
            val i = text.lastIndexOf(sw.body)
            if (i < 0) continue // edited or gone: leave it as it is
            text = text.substring(0, i) + sw.fixed + text.substring(i + sw.body.length)
            cut = minOf(cut, i)
            applied = sw
        }
        pendingSwaps.clear()
        if (applied == null) return
        val oldTail = tail.substring(cut)
        val newTail = text.substring(cut)
        if (oldTail == newTail) return
        ic.beginBatchEdit()
        ic.deleteSurroundingText(oldTail.length, 0)
        ic.commitText(newTail, 1)
        ic.endBatchEdit()
        Log.i("PlumeAI", "corrected in place (${applied.label})")
        if (panel == Panel.KEYS && composing.isEmpty()) {
            lastPolish = Triple(0, applied.fixed, applied.body)
            strip.showAction("${applied.label} · tap to undo")
            val f = applied.fixed
            main.postDelayed({ if (lastPolish?.second == f && composing.isEmpty()) { lastPolish = null; if (strip.isAction) showToolbar() } }, 5000)
        }
    }
    private val flushSwapsLater = Runnable { flushSwaps() }

    private var lastPolish: Triple<Int, String, String>? = null

    override fun onMicLongPress() {
        feedback(null)
        val l1 = prefs.voiceLanguage
        val l2 = prefs.voiceLanguage2
        if (l2.isEmpty() || l2 == l1) { openSettings("voice"); return }
        voiceLang = if (voiceLang == l2) l1 else l2
        toast("Voice language: ${Languages.chip(voiceLang)}")
        if (listening) {
            if (usingOffline) {
                offline?.stop(); live?.stop()
                startOffline(SpeechModels.byId(prefs.voiceModel))
            } else { voice.cancel(); voice.start(voiceLang) }
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // Online (phone speech service) callbacks.
    override fun onReady() {}
    override fun onSpeechStart() {}
    override fun onLevel(rmsDb: Float) { heardAudio(); if (::strip.isInitialized) strip.setLevel(((rmsDb + 2f) / 12f)) }

    override fun onPartial(text: String) = showVoicePartial(text)

    override fun onFinal(text: String) {
        if (voiceLive.isNotEmpty() || voiceSkipWords > 0) onVoiceFinal(text) else commitVoice(text)
    }

    override fun onError(message: String, fatal: Boolean) {
        if (fatal || !prefs.voiceContinuous) toast(message)
    }

    override fun onEnd() {
        if (!usingOffline) { fixVoiceLive(); voiceSkipWords = 0 }
        if (listening && !usingOffline) {
            listening = false
            stoppedAt = android.os.SystemClock.uptimeMillis()
            strip.listening = false
            if (strip.isVoice) updateSuggestions()
        }
    }

    // ------------------------------------------------------------------------------------------
    // AI correction: fix grammar and spelling of the current sentence/paragraph or the selection.
    // ------------------------------------------------------------------------------------------

    private val aiWorker = Executors.newSingleThreadExecutor()
    private var aiBusy = false
    private var lastFix: Pair<String, String>? = null // corrected to original

    private fun fixText(mode: AiMode = AiMode.FIX) {
        val ic = currentInputConnection ?: return
        if (aiBusy) return
        val model = AiModels.byId(prefs.aiModel)
        val cloud = cloudReady
        if (!cloud && !AiModels.isInstalled(this, model)) {
            toast("Download an AI correction model first")
            openSettings("ai")
            return
        }
        commitComposing(false)
        val selected = ic.getSelectedText(0)?.toString()
        val original: String
        val fromSelection: Boolean
        if (!selected.isNullOrBlank()) {
            original = selected; fromSelection = true
        } else {
            val before = ic.getTextBeforeCursor(600, 0)?.toString().orEmpty()
            original = before.substring(before.lastIndexOf('\n') + 1)
            fromSelection = false
        }
        if (original.isBlank()) { toast("Type something first, then tap the wand"); showToolbar(); return }
        aiBusy = true
        val working = if (mode == AiMode.FIX) "Fixing grammar & spelling…" else "${mode.label}…"
        strip.showVoice(if (cloud || AiEngine.loadedId == model.id) working else "Loading ${model.name}…")
        strip.listening = listening
        lastCloudError = null
        aiWorker.execute {
            val fixed = aiRewrite(original, mode)
            val loaded = cloud || AiEngine.loadedId == model.id
            val cloudErr = lastCloudError
            main.post {
                aiBusy = false
                if (cloudErr != null) toast("Cloud AI: $cloudErr. Used the on-phone model")
                applyFix(original, fixed, fromSelection, loaded)
            }
        }
    }


    private fun applyFix(original: String, fixed: String?, fromSelection: Boolean, loaded: Boolean) {
        val ic = currentInputConnection
        if (ic == null) { showToolbar(); return }
        when {
            !loaded -> { toast("Couldn't load the AI model. Try downloading it again"); showToolbar(); return }
            fixed == null || fixed == original -> { toast("Looks good, nothing to fix"); showToolbar(); return }
        }
        val still = if (fromSelection) ic.getSelectedText(0)?.toString()
        else ic.getTextBeforeCursor(original.length, 0)?.toString()
        if (still != original) { toast("Text changed while fixing; tap fix again"); showToolbar(); return }
        ic.beginBatchEdit()
        if (!fromSelection) ic.deleteSurroundingText(original.length, 0)
        ic.commitText(fixed!!, 1)
        ic.endBatchEdit()
        lastFix = fixed to original
        strip.showAction("Fixed · tap to undo")
        main.postDelayed({ if (lastFix?.first == fixed && composing.isEmpty()) { lastFix = null; showToolbar() } }, 6000)
        updateShift()
    }

    override fun onActionChip() {
        val ic = currentInputConnection ?: return
        lastPolish?.let { (_, fixed, body) ->
            feedback(null)
            lastPolish = null
            val tail = ic.getTextBeforeCursor(600, 0)?.toString()
            val i = tail?.lastIndexOf(fixed) ?: -1
            if (tail != null && i >= 0) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(tail.length - i, 0)
                ic.commitText(body + tail.substring(i + fixed.length), 1)
                ic.endBatchEdit()
            }
            showToolbar()
            return
        }
        val (fixed, original) = lastFix ?: return showToolbar()
        feedback(null)
        if (ic.getTextBeforeCursor(fixed.length, 0)?.toString() == fixed) {
            ic.deleteSurroundingText(fixed.length, 0)
            ic.commitText(original, 1)
        }
        lastFix = null
        showToolbar()
        updateShift()
    }
}
