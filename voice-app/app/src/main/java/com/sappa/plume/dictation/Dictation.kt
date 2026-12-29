package com.sappa.plume.dictation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.widget.Toast
import com.sappa.plume.ai.AiMode
import com.sappa.plume.ai.Cloud
import com.sappa.plume.ai.Provider
import com.sappa.plume.ai.Style
import com.sappa.plume.data.History
import com.sappa.plume.data.Prefs
import com.sappa.plume.voice.MicPermissionActivity
import com.sappa.plume.voice.Recorder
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
 * Voice typing with your own API key: the phone only records. Each phrase (cut at your pauses) is
 * sent to the speech service, formatted by AI (punctuation, lists, paragraphs) and typed into the
 * text box. Phrases are handled one at a time, in order.
 */
object Dictation {
    enum class State { IDLE, LOADING, LISTENING }

    private const val TAG = "PlumeVoice"
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()
    /** A phrase is being sent or formatted. */
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    /** The last thing typed (for the app's screen and "Copy last dictation"). */
    private val _session = MutableStateFlow("")
    val session: StateFlow<String> = _session.asStateFlow()

    /** Supplies the text box to type into; set by the accessibility service. */
    @Volatile var targetProvider: (() -> TextTarget?)? = null
    private fun target(): TextTarget? = try { targetProvider?.invoke() } catch (t: Throwable) { null }

    private lateinit var app: Context
    private lateinit var prefs: Prefs
    private var recorder: Recorder? = null
    @Volatile private var pending = 0
    private var lastSpeech = 0L
    private var sessionApp = ""
    @Volatile private var lastUndo: Triple<Int, String, String>? = null

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        prefs = Prefs(app)
        History.init(app)
    }

    val isActive get() = _state.value != State.IDLE

    fun toggle(context: Context) { if (isActive) stop() else start(context) }

    /** A short message (a toast: the bubble itself stays clean). */
    fun say(text: String) {
        if (!::app.isInitialized) return
        main.post { Toast.makeText(app, text, Toast.LENGTH_SHORT).show() }
    }

    private fun speechKey() = prefs.key(prefs.sttProvider)

    /** True when speech to text is set up (a key for the chosen service). */
    fun ready(context: Context): Boolean { init(context); return speechKey().isNotBlank() }

    // ------------------------------------------------------------------------------------------

    fun start(context: Context) {
        init(context)
        if (isActive) return
        if (app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            app.startActivity(Intent(app, MicPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (speechKey().isBlank()) {
            say("Add your ${prefs.sttProvider.label} API key in Plume Voice")
            openApp(); return
        }
        sessionApp = target()?.appName.orEmpty()
        _session.value = ""
        lastSpeech = SystemClock.elapsedRealtime()
        val r = recorder ?: Recorder(
            pauseMs = { prefs.pauseMs },
            onPhrase = { pcm -> main.post { onPhrase(pcm) } },
            onLevel = { l -> _level.value = l },
            onSpeech = { main.post { lastSpeech = SystemClock.elapsedRealtime() } },
            onFailure = { main.post { say("The microphone is busy or unavailable"); stop() } },
        ).also { recorder = it }
        r.start()
        _state.value = State.LISTENING
        Log.d(TAG, "dictation started in '$sessionApp'")
        feedback(true)
        main.removeCallbacks(watchdog)
        main.postDelayed(watchdog, 1000)
    }

    fun stop() {
        if (!isActive) return
        Log.d(TAG, "dictation stopped")
        recorder?.stop()
        _state.value = State.IDLE
        _level.value = 0f
        main.removeCallbacks(watchdog)
        feedback(false)
        // Save once the last phrase has been typed.
        worker.execute { main.post { saveSession() } }
    }

    private fun saveSession() {
        if (isActive || pending > 0) return
        if (prefs.saveHistory) History.add(app, _session.value, sessionApp)
    }

    /** Stops after [Prefs.autoStopSec] seconds without speech. */
    private val watchdog = object : Runnable {
        override fun run() {
            if (!isActive) return
            val limit = prefs.autoStopSec
            if (limit > 0 && pending == 0 && SystemClock.elapsedRealtime() - lastSpeech > limit * 1000L) { stop(); return }
            main.postDelayed(this, 1000)
        }
    }

    // ------------------------------------------------------------------------------------------
    // A finished phrase: speech to text, formatting, typing
    // ------------------------------------------------------------------------------------------

    private fun style() = Style(prefs.language, prefs.script, prefs.vocabulary)

    private fun onPhrase(pcm: ShortArray) {
        lastSpeech = SystemClock.elapsedRealtime()
        pending++; _busy.value = true
        val stt = prefs.sttProvider
        val sttKey = prefs.key(stt)
        val sttModel = prefs.sttModel(stt)
        val formatOn = prefs.formatOn
        val fp = prefs.formatProvider.let { if (prefs.key(it).isBlank()) stt else it }
        val fKey = prefs.key(fp)
        val fModel = prefs.textModel(fp)
        val style = style()
        val before = (target()?.before()?.toString() ?: _session.value.takeLast(64))
        worker.execute {
            var text = ""
            var error: String? = null
            try {
                val wav = Cloud.wav(pcm)
                // Gemini can hear and format in one request when it also does the formatting.
                val together = formatOn && stt == Provider.GEMINI && fp == Provider.GEMINI
                text = Cloud.transcribe(stt, sttKey, sttModel, wav, style, before, together)
                if (text.isNotBlank() && formatOn && !together && fKey.isNotBlank()) {
                    text = try { Cloud.format(fp, fKey, fModel, text, style, before).ifBlank { text } }
                    catch (e: Exception) { Log.w(TAG, "format: ${e.message}"); text }
                }
            } catch (e: Exception) {
                error = e.message ?: "didn't work"
            }
            val out = text
            val err = error
            main.post {
                pending--; _busy.value = pending > 0
                if (err != null) say("${stt.label}: $err")
                else if (out.isNotBlank() && !isNoise(out)) type(out)
                if (!isActive && pending == 0) saveSession()
            }
        }
    }

    /** Whisper sometimes "hears" these in silence or noise. */
    private fun isNoise(t: String): Boolean {
        val s = t.trim().trim('.', '!', ' ').lowercase()
        return s.isEmpty() || s in setOf("you", "thank you", "thanks for watching", "thank you for watching", "bye", "uh", "um", "hmm")
    }

    /** Adds a space or a line break so the phrase joins the text before it. */
    private fun fit(text: String, before: CharSequence?): String {
        val t = text.trim('\u0020')
        if (t.isEmpty()) return ""
        val prev = before?.toString().orEmpty()
        val needsSpace = prev.isNotEmpty() && !prev.last().isWhitespace() && t.first() !in ".,?!;:)\n"
        return (if (needsSpace) " " else "") + t
    }

    private fun type(text: String) {
        val t = target()
        val s = _session.value
        _session.value = s + fit(text, s)
        if (t == null) {
            copy(text); say("No text box: copied to the clipboard")
            return
        }
        val out = fit(text, t.before())
        if (t.insert(out) == -1) { copy(text); say("Couldn't type here: copied to the clipboard") }
    }

    private fun copy(text: String) {
        app.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Plume Voice", text))
    }

    /** Copies the last dictation (long-press menu). */
    fun copyLast(): Boolean {
        val last = _session.value.ifBlank { History.items.value.firstOrNull()?.text.orEmpty() }
        if (last.isBlank()) return false
        copy(last); return true
    }

    // ------------------------------------------------------------------------------------------
    // Magic wand: rewrite the text box
    // ------------------------------------------------------------------------------------------

    private fun textProvider(): Provider? {
        val p = prefs.formatProvider
        return when {
            prefs.key(p).isNotBlank() -> p
            prefs.key(prefs.sttProvider).isNotBlank() -> prefs.sttProvider
            else -> null
        }
    }

    fun rewriteBox(context: Context, mode: AiMode) {
        init(context)
        val p = textProvider() ?: run { say("Add an API key in Plume Voice first"); openApp(); return }
        val t = target() ?: run { say("Tap a text box first"); return }
        val (start, text) = t.selectedOrAll() ?: run { say("This text box is empty"); return }
        if (text.isBlank()) { say("This text box is empty"); return }
        pending++; _busy.value = true
        val key = prefs.key(p); val model = prefs.textModel(p)
        worker.execute {
            val out = try { Cloud.rewrite(p, key, model, text, mode) } catch (e: Exception) { say("${p.label}: ${e.message}"); null }
            main.post {
                pending--; _busy.value = pending > 0
                when {
                    out.isNullOrBlank() -> {}
                    out.trim() == text.trim() -> say("Looks good already")
                    t.replace(start, text, out) -> lastUndo = Triple(start, out, text)
                    else -> say("The text changed meanwhile")
                }
            }
        }
    }

    val canUndo get() = lastUndo != null

    fun undo() {
        val (start, now, before) = lastUndo ?: return
        lastUndo = null
        if (target()?.replace(start, now, before) != true) say("Couldn't undo")
    }

    // ------------------------------------------------------------------------------------------

    private fun feedback(on: Boolean) {
        if (prefs.haptics) runCatching {
            app.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(if (on) 28L else 18L, 120))
        }
    }

    fun openApp() {
        val i = Intent(app, com.sappa.plume.settings.SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { app.startActivity(i) }
    }

    /** Frees the recorder (when the service ends). */
    fun release() {
        stop()
        recorder = null
    }
}
