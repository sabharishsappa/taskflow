package com.sappa.plume.dictation

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import com.sappa.plume.ai.AiEngine
import com.sappa.plume.ai.AiMode
import com.sappa.plume.ai.AiModels
import com.sappa.plume.ai.CloudAi
import com.sappa.plume.data.History
import com.sappa.plume.data.Prefs
import com.sappa.plume.voice.CloudEngine
import com.sappa.plume.voice.Languages
import com.sappa.plume.voice.MicPermissionActivity
import com.sappa.plume.voice.OfflineEngine
import com.sappa.plume.voice.Rechecker
import com.sappa.plume.voice.SpeechModel
import com.sappa.plume.voice.SpeechModels
import com.sappa.plume.voice.StreamingEngine
import com.sappa.plume.voice.VoiceInput
import com.sappa.plume.voice.VoiceText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

/** Where dictated text goes: the text box in another app (through the accessibility service). */
interface TextTarget {
    /** Short label of the app that owns the text box. */
    val appName: String
    /** Text just before the cursor (up to 64 characters), or null if the app doesn't share it. */
    fun before(): CharSequence?
    /** Types [text] at the cursor. Returns where it starts in the box, -2 if typed at an unknown place, -1 if it failed. */
    fun insert(text: String, allowPaste: Boolean = true): Int
    /** Replaces [old] that starts at [start] (or its last occurrence) with [new]. */
    fun replace(start: Int, old: String, new: String): Boolean
    /** The selected text, or all the text in the box, with where it starts. */
    fun selectedOrAll(): Pair<Int, String>?
}

/**
 * The voice engine of Plume Voice, shared by the floating bubble, the quick settings tile and the
 * app itself. It is a port of Plume Keyboard's voice typing: live on-phone models (Kroko, Nemotron),
 * phrase models (Parakeet, Whisper, Moonshine...), the phone's speech service, or cloud voice with
 * the user's key; each finished sentence can be re-checked by a stronger model and polished by AI.
 */
object Dictation {
    enum class State { IDLE, LOADING, LISTENING }

    private const val TAG = "PlumeVoice"
    private val main = Handler(Looper.getMainLooper())
    private val engineWorker = Executors.newSingleThreadExecutor()
    private val aiWorker = Executors.newSingleThreadExecutor()

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()
    /** Words being spoken right now (live models and the phone's speech service). */
    private val _live = MutableStateFlow("")
    val live: StateFlow<String> = _live.asStateFlow()
    /** Everything said in this session. Shown with a Copy button when there's no text box. */
    private val _session = MutableStateFlow("")
    val session: StateFlow<String> = _session.asStateFlow()
    /** Re-checking, polishing or a cloud request is running. */
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    /** A short note for the user (shown in the bubble's caption, then cleared). */
    private val _note = MutableStateFlow<String?>(null)
    val note: StateFlow<String?> = _note.asStateFlow()
    private val _language = MutableStateFlow("")
    val language: StateFlow<String> = _language.asStateFlow()

    /** Supplies the text box to type into; set by the accessibility service. */
    @Volatile var targetProvider: (() -> TextTarget?)? = null
    private fun target(): TextTarget? = try { targetProvider?.invoke() } catch (t: Throwable) { null }

    private lateinit var app: Context
    private lateinit var prefs: Prefs
    private var online: VoiceInput? = null
    private var offline: OfflineEngine? = null
    private var liveEngine: StreamingEngine? = null
    private var cloud: CloudEngine? = null
    private var rechecker: Rechecker? = null
    private var mode = "offline"
    private var lastActivity = 0L
    private var pending = 0
    private var sessionApp = ""
    @Volatile private var lastUndo: Triple<Int, String, String>? = null

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        prefs = Prefs(app)
        SpeechModels.init(app); AiModels.init(app); History.init(app)
        _language.value = prefs.voiceLanguage
    }

    val isActive get() = _state.value != State.IDLE

    fun toggle(context: Context) { if (isActive) stop() else start(context) }

    private val saidOnce = HashSet<String>()

    /** Like [say], but only the first time in this run (for "using X instead of Y" notes). */
    private fun hintOnce(text: String) { if (saidOnce.add(text)) main.post { hint(text) } }

    /** True when this session started in a text box (it then stops when you leave the box). */
    val startedInTextBox get() = sessionApp.isNotEmpty()

    /** A minor note (e.g. "Polished by AI"): only shown when the live caption is on. */
    private fun hint(text: String) { if (text.isNotEmpty() && prefs.bubbleCaption) _note.value = text.also { main.postDelayed({ if (_note.value == it) _note.value = null }, 2500) } }

    fun say(text: String?) {
        _note.value = text
        if (text != null && com.sappa.plume.bubble.BubbleService.instance == null && ::app.isInitialized) {
            android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_SHORT).show()
        }
        if (text != null) main.postDelayed({ if (_note.value == text) _note.value = null }, 3500)
    }

    // ------------------------------------------------------------------------------------------
    // Start and stop
    // ------------------------------------------------------------------------------------------

    private val cloudVoiceKey get() = prefs.cloudKey(prefs.voiceProvider)
    private val cloudVoiceReady get() = prefs.voiceProvider.voiceModel != null && cloudVoiceKey.isNotBlank()
    private val cloudAiReady get() = prefs.aiCloud && prefs.aiCloudKey.isNotBlank()

    fun start(context: Context) {
        init(context)
        if (isActive) return
        val probe = VoiceInput(app, prefs, NoCallback)
        if (!probe.hasPermission()) {
            app.startActivity(Intent(app, MicPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val lang = _language.value.takeIf { it == prefs.voiceLanguage || it == prefs.voiceLanguage2 } ?: prefs.voiceLanguage
        _language.value = lang
        val model = SpeechModels.byId(prefs.voiceModel)
        val installed = SpeechModels.isInstalled(app, model)
        mode = when (prefs.voiceEngine) {
            "cloud" -> when {
                cloudVoiceReady -> "cloud"
                installed -> { hintOnce("Cloud voice needs a ${prefs.voiceProvider.label} key. Using ${model.name}"); "offline" }
                else -> { say("Add your API key in Voice settings"); openApp("voice"); return }
            }
            "online" -> when {
                probe.isAvailable() -> "online"
                installed -> { hintOnce("No phone speech service. Using ${model.name}"); "offline" }
                cloudVoiceReady -> "cloud"
                else -> { say("Download a speech model in Voice settings"); openApp("voice"); return }
            }
            else -> when {
                installed -> "offline"
                cloudVoiceReady -> { hintOnce("${model.name} isn't downloaded. Using cloud voice"); "cloud" }
                probe.isAvailable() -> { hintOnce("${model.name} isn't downloaded. Using the phone's speech service"); "online" }
                else -> { say("Download a speech model in Voice settings"); openApp("voice"); return }
            }
        }
        _session.value = ""
        _live.value = ""
        resetLive()
        lastUndo = null
        sessionApp = target()?.appName.orEmpty()
        lastActivity = SystemClock.elapsedRealtime()
        _state.value = State.LOADING
        Log.d(TAG, "dictation started ($mode) in '$sessionApp'")
        feedback(true)
        when (mode) {
            "online" -> startOnline(lang)
            "cloud" -> startCloud()
            else -> if (model.isStreaming) startLive(model) else startPhrase(model, lang)
        }
        main.removeCallbacks(watchdog)
        main.postDelayed(watchdog, 1000)
    }

    fun stop() {
        if (!isActive) return
        Log.d(TAG, "dictation stopped")
        _state.value = State.IDLE
        _level.value = 0f
        resetLive()
        main.removeCallbacks(watchdog)
        offline?.stop(); liveEngine?.stop(); cloud?.stop()
        online?.let { if (it.listening) it.stop() }
        feedback(false)
        // Save the session once the last phrases have been typed.
        aiWorker.execute { main.post { saveSession() } }
    }

    private fun saveSession() {
        if (isActive) return
        if (prefs.saveHistory) History.add(app, _session.value, sessionApp)
        if (_live.value.isNotEmpty() && pending == 0) _live.value = ""
    }

    /** Stops after [Prefs.autoStopSec] seconds without speech. */
    private val watchdog = object : Runnable {
        override fun run() {
            if (!isActive) return
            val limit = prefs.autoStopSec
            if (limit > 0 && pending == 0 && SystemClock.elapsedRealtime() - lastActivity > limit * 1000L) {
                stop(); return
            }
            main.postDelayed(this, 1000)
        }
    }

    private fun heard() { lastActivity = SystemClock.elapsedRealtime() }

    private fun onLevel(l: Float) {
        _level.value = l
        if (l > 0.12f) heard()
    }

    private fun listening() { if (_state.value == State.LOADING) _state.value = State.LISTENING }

    private fun micFailed() {
        say("The microphone is busy or unavailable")
        stop()
    }

    private fun startOnline(lang: String) {
        val v = online ?: VoiceInput(app, prefs, object : VoiceInput.Callback {
            override fun onReady() = listening()
            override fun onSpeechStart() = heard()
            override fun onLevel(rmsDb: Float) { _level.value = ((rmsDb + 2f) / 12f).coerceIn(0f, 1f); if (rmsDb > 3f) heard() }
            override fun onPartial(text: String) = livePartial(text)
            override fun onFinal(text: String) = finalPhrase(text, null)
            override fun onError(message: String, fatal: Boolean) { if (fatal || !prefs.voiceContinuous) say(message) }
            override fun onEnd() { if (isActive && mode == "online") stop() }
        }).also { online = it }
        v.start(lang)
    }

    private fun startPhrase(model: SpeechModel, lang: String) {
        val l = if (model.multilingual) lang.substringBefore('-') else ""
        val current = offline
        if (current != null && current.model.id == model.id && current.language == l) {
            listening(); current.start { main.post { micFailed() } }; return
        }
        offline = null
        engineWorker.execute {
            current?.release()
            val e = try {
                OfflineEngine(app, model, l,
                    onText = { t -> main.post { onPhrase(t, null) } },
                    onLevel = { v -> main.post { onLevel(v) } })
            } catch (t: Throwable) {
                Log.e(TAG, "load ${model.id}", t)
                main.post { say("Couldn't load ${model.name}. Try downloading it again"); stop() }
                return@execute
            }
            main.post {
                offline = e
                if (isActive && mode == "offline") { listening(); e.start { main.post { micFailed() } } }
            }
        }
    }

    private fun startLive(model: SpeechModel) {
        val current = liveEngine
        if (current != null && current.model.id == model.id) {
            listening(); current.start { main.post { micFailed() } }; return
        }
        liveEngine = null
        engineWorker.execute {
            current?.release()
            val e = try {
                StreamingEngine(app, model,
                    onPartial = { t -> main.post { livePartial(t) } },
                    onFinal = { t, pcm -> main.post { finalPhrase(t, pcm) } },
                    onLevel = { v -> main.post { onLevel(v) } })
            } catch (t: Throwable) {
                Log.e(TAG, "load ${model.id}", t)
                main.post { say("Couldn't load ${model.name}. Try downloading it again"); stop() }
                return@execute
            }
            main.post {
                liveEngine = e
                if (isActive && mode == "offline") { listening(); e.start { main.post { micFailed() } } }
            }
        }
    }

    private fun startCloud() {
        val current = cloud
        if (current != null) { listening(); current.start { main.post { micFailed() } }; return }
        engineWorker.execute {
            val e = try {
                CloudEngine(app,
                    transcribe = { pcm -> val p = prefs.voiceProvider; CloudAi.transcribe(p, prefs.cloudKey(p), "", pcm) },
                    onText = { t -> main.post { onPhrase(t, null, fromCloud = true) } },
                    onError = { m -> main.post { say("Cloud voice: $m") } },
                    onLevel = { v -> main.post { onLevel(v) } },
                    onBusy = { b -> main.post { _busy.value = b || pending > 0; if (b) heard() } })
            } catch (t: Throwable) {
                Log.e(TAG, "cloud engine", t)
                main.post { say("Couldn't start cloud voice"); stop() }
                return@execute
            }
            main.post {
                cloud = e
                if (isActive && mode == "cloud") { listening(); e.start { main.post { micFailed() } } }
            }
        }
    }

    /** Switches between the two voice languages (long-press menu). */
    fun switchLanguage(): String {
        init(app)
        val l1 = prefs.voiceLanguage; val l2 = prefs.voiceLanguage2
        if (l2.isEmpty() || l2 == l1) { say("Pick a second language in Voice settings"); return Languages.chip(l1) }
        _language.value = if (_language.value == l2) l1 else l2
        say("Language: ${Languages.chip(_language.value)}")
        if (isActive) { stop(); main.postDelayed({ start(app) }, 300) }
        return Languages.chip(_language.value)
    }

    // ------------------------------------------------------------------------------------------
    // Finished phrases: format, improve, type
    // ------------------------------------------------------------------------------------------

    private fun recheckOn(pcm: FloatArray?) = pcm != null && pcm.size >= 8000 &&
        ((prefs.voiceCloud && cloudVoiceReady) || (prefs.voiceRecheck && Rechecker.pick(app) != null))

    private fun aiOn() = prefs.aiVoiceTidy && (cloudAiReady || AiModels.isInstalled(app, AiModels.byId(prefs.aiModel)))

    private fun proc(raw: String, before: CharSequence?) =
        VoiceText.process(raw, before, prefs.voiceSpokenPunctuation, prefs.voiceAutoFormat, prefs.voiceAutoPunctuation)

    // Live words typed into the box while speaking (like Plume Keyboard's underlined live words).
    private var liveStart = -1
    private var liveText = ""
    private var liveOff = false
    private var lastLiveAt = 0L

    private fun beforeLive(t: TextTarget): CharSequence? {
        val b = t.before() ?: return null
        return if (liveText.isNotEmpty() && b.endsWith(liveText)) b.subSequence(0, b.length - liveText.length) else b
    }

    private fun resetLive() { liveStart = -1; liveText = ""; liveOff = false }

    /** Words of the phrase being spoken right now (live models and the phone's speech service). */
    private fun livePartial(raw: String) {
        heard()
        if (!isActive) return
        val t = target()
        if (t == null || liveOff || !prefs.voiceLivePreview || prefs.insertMode != "instant" || pending > 0) {
            _live.value = raw; return
        }
        // At most ~5 updates a second into the box (each one is a full text update in the other app).
        val now = SystemClock.elapsedRealtime()
        if (liveStart >= 0 && now - lastLiveAt < 200) return
        lastLiveAt = now
        val out = proc(raw, if (liveStart >= 0) beforeLive(t) else t.before())
        if (out.isBlank()) return
        if (liveStart < 0) {
            val at = t.insert(out, allowPaste = false)
            if (at < 0) { liveOff = true; _live.value = raw; return }
            liveStart = at; liveText = out
        } else if (out != liveText) {
            if (t.replace(liveStart, liveText, out)) liveText = out
            else { liveOff = true; liveStart = -1; liveText = ""; _live.value = raw }
        }
    }

    /** The phrase is finished (the speaker paused): put its final words in place. */
    private fun finalPhrase(raw: String, pcm: FloatArray?) {
        _live.value = ""
        val t = target()
        if (liveStart >= 0 && t != null) {
            val out = if (raw.isBlank()) "" else proc(raw, beforeLive(t))
            val start = liveStart; val old = liveText
            resetLive()
            if (t.replace(start, old, out)) {
                heard()
                if (out.isBlank()) return
                addToSession(out)
                val lead = out.length - out.trimStart().length
                polish(out.trim(), start + lead, pcm)
                return
            }
        }
        resetLive()
        onPhrase(raw, pcm)
    }

    private fun addToSession(out: String) {
        val s = _session.value
        _session.value = s + VoiceText.fit(out.trim(), s.takeLast(64), false, prefs.voiceAutoFormat)
    }

    private fun onPhrase(raw: String, pcm: FloatArray?, fromCloud: Boolean = false) {
        heard()
        if (raw.isBlank()) return
        val improve = !fromCloud && (recheckOn(pcm) || aiOn())
        if (prefs.insertMode == "instant" || !improve) {
            // Keep phrases in order behind any that are still being improved.
            if (pending > 0 && prefs.insertMode != "instant") { queue(raw, pcm, improve = false); return }
            val placed = typeNow(raw) ?: return
            if (improve && placed.second >= 0) polish(placed.first.trim(), placed.second, pcm)
        } else queue(raw, pcm, improve = true)
    }

    /** Types the phrase at once, formatted for the text before the cursor (as Plume Keyboard does). */
    private fun typeNow(raw: String): Pair<String, Int>? {
        val t = target()
        val out = proc(raw, t?.before() ?: _session.value.takeLast(64))
        if (out.isBlank()) return null
        addToSession(out)
        if (t == null) return null
        val at = t.insert(out)
        if (at == -1) { say("Couldn't type here. Tap the bubble's caption to copy"); return null }
        val lead = out.length - out.trimStart().length
        return out to (if (at >= 0) at + lead else -2)
    }

    /** After the words are in, re-check and polish them in the background and swap the better version in. */
    private fun polish(body: String, start: Int, pcm: FloatArray?) {
        val recheck = recheckOn(pcm); val ai = aiOn()
        if (!recheck && !ai) return
        if (!body.any { it.isLetter() }) return
        pending++; _busy.value = true
        aiWorker.execute {
            val (better, label) = improveText(body, pcm)
            main.post {
                pending--; _busy.value = pending > 0
                if (better != body) {
                    val t = target()
                    if (t != null && t.replace(start, body, better)) {
                        _session.value = _session.value.replace(body, better)
                        hint(label)
                    }
                }
                if (!isActive && pending == 0) saveSession()
            }
        }
    }

    private fun queue(raw: String, pcm: FloatArray?, improve: Boolean) {
        val body = proc(raw, null).trim()
        if (body.isEmpty()) return
        val wasLower = raw.trim().firstOrNull()?.isLowerCase() == true
        pending++; _busy.value = true
        _live.value = body
        aiWorker.execute {
            val better = if (improve) improveText(body, pcm).first else body
            main.post {
                pending--; _busy.value = pending > 0
                if (_live.value == body) _live.value = ""
                type(better, wasLower)
                if (!isActive && pending == 0) saveSession()
            }
        }
    }

    /** Types an already formatted phrase into the text box. */
    private fun type(body: String, wasLower: Boolean): Pair<String, Int>? {
        val t = target()
        val before = t?.before() ?: _session.value.takeLast(64)
        val out = VoiceText.fit(body, before, wasLower, prefs.voiceAutoFormat)
        if (out.isBlank()) return null
        _session.value = (_session.value + VoiceText.fit(body, _session.value.takeLast(64), wasLower, prefs.voiceAutoFormat))
        if (t == null) return null
        val at = t.insert(out)
        if (at == -1) { say("Couldn't type here. Tap the bubble's caption to copy"); return null }
        val lead = out.length - out.trimStart().length
        return out to (if (at >= 0) at + lead else -2)
    }

    /** Re-check with a stronger model or cloud voice, then AI polish. Worker thread. */
    private fun improveText(body: String, pcm: FloatArray?): Pair<String, String> {
        var better = body
        var label = ""
        if (pcm != null && recheckOn(pcm)) {
            recheck(pcm)?.let { heard ->
                val p = VoiceText.process(heard, null, prefs.voiceSpokenPunctuation, prefs.voiceAutoFormat, prefs.voiceAutoPunctuation).trim()
                if (p.isNotEmpty() && p != body) { better = p; label = if (prefs.voiceCloud && cloudVoiceReady) "Improved by cloud voice" else "Improved by re-check" }
            }
        }
        if (aiOn() && better.split(' ').size >= 2) {
            aiRewrite(better, AiMode.FIX)?.trim()?.let { fixed ->
                if (fixed.isNotEmpty() && fixed != better) { better = fixed; label = "Polished by AI" }
            }
        }
        return better to label
    }

    private fun recheck(pcm: FloatArray): String? {
        if (prefs.voiceCloud && cloudVoiceReady) {
            try {
                val p = prefs.voiceProvider
                return CloudAi.transcribe(p, prefs.cloudKey(p), "", pcm).takeIf { it.any { c -> c.isLetterOrDigit() } }
            } catch (e: Exception) {
                main.post { hint("Cloud voice: ${e.message}. Kept the on-phone words") }
            }
        }
        if (!prefs.voiceRecheck) return null
        val m = Rechecker.pick(app) ?: return null
        if (rechecker?.model?.id != m.id) {
            rechecker?.release(); rechecker = null
            rechecker = try { Rechecker(app, m) } catch (t: Throwable) { Log.e(TAG, "re-check load", t); return null }
        }
        return rechecker?.recognise(pcm)
    }

    /** Cloud AI when set up, otherwise the on-phone model. Worker thread only. */
    fun aiRewrite(text: String, mode: AiMode): String? {
        if (cloudAiReady) {
            try {
                return CloudAi.rewrite(prefs.aiProvider, prefs.aiCloudKey, prefs.aiCloudModel, text, mode).takeIf { it.isNotBlank() }
            } catch (e: Exception) {
                main.post { say("Cloud AI: ${e.message}. Trying the on-phone model") }
            }
        }
        val model = AiModels.byId(prefs.aiModel)
        if (!AiModels.isInstalled(app, model) || !AiEngine.load(app, model)) return null
        return AiEngine.rewrite(text, mode)
    }

    // ------------------------------------------------------------------------------------------
    // Magic wand: rewrite the text box
    // ------------------------------------------------------------------------------------------

    fun aiAvailable(context: Context): Boolean {
        init(context)
        return cloudAiReady || AiModels.isInstalled(app, AiModels.byId(prefs.aiModel))
    }

    /** Rewrites the selected text (or the whole box) with [mode]. */
    fun rewriteBox(context: Context, mode: AiMode) {
        init(context)
        if (!aiAvailable(context)) { say("Download an AI model or add a cloud AI key first"); openApp("ai"); return }
        val t = target() ?: run { say("Tap a text box first"); return }
        val (start, text) = t.selectedOrAll() ?: run { say("This text box is empty"); return }
        if (text.isBlank()) { say("This text box is empty"); return }
        pending++; _busy.value = true
        say("${mode.label}…")
        aiWorker.execute {
            val out = aiRewrite(text, mode)
            main.post {
                pending--; _busy.value = pending > 0
                when {
                    out == null -> say("No change")
                    out.trim() == text.trim() -> say("Looks good already")
                    t.replace(start, text, out) -> { lastUndo = Triple(start, out, text); say("${mode.label} done · Undo in the menu") }
                    else -> say("The text changed meanwhile")
                }
            }
        }
    }

    val canUndo get() = lastUndo != null

    fun undo() {
        val (start, now, before) = lastUndo ?: return
        lastUndo = null
        if (target()?.replace(start, now, before) == true) say("Undone") else say("Couldn't undo")
    }

    // ------------------------------------------------------------------------------------------

    private fun feedback(on: Boolean) {
        if (prefs.voiceHaptics) runCatching {
            app.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(if (on) 28L else 18L, 120))
        }
        if (prefs.sounds) runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 45)
            tg.startTone(if (on) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_ACK, 120)
            main.postDelayed({ tg.release() }, 400)
        }
    }

    fun openApp(page: String? = null) {
        val i = Intent(app, com.sappa.plume.settings.SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (page != null) i.putExtra(com.sappa.plume.settings.SettingsActivity.EXTRA_PAGE, page)
        runCatching { app.startActivity(i) }
    }

    /** Frees the speech models (when the bubble service ends). */
    fun release() {
        stop()
        val a = offline; val b = liveEngine; val c = cloud; val r = rechecker
        offline = null; liveEngine = null; cloud = null; rechecker = null
        online?.destroy(); online = null
        engineWorker.execute { a?.release(); b?.release(); c?.release(); r?.release() }
    }

    private object NoCallback : VoiceInput.Callback {
        override fun onReady() {}
        override fun onSpeechStart() {}
        override fun onLevel(rmsDb: Float) {}
        override fun onPartial(text: String) {}
        override fun onFinal(text: String) {}
        override fun onError(message: String, fatal: Boolean) {}
        override fun onEnd() {}
    }
}
