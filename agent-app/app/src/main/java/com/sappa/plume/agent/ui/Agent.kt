package com.sappa.plume.agent.ui

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sappa.plume.agent.act.Actions
import com.sappa.plume.agent.act.Apps
import com.sappa.plume.agent.act.Contact
import com.sappa.plume.agent.act.Contacts
import com.sappa.plume.agent.act.Meaning
import com.sappa.plume.agent.brain.Brain
import com.sappa.plume.agent.control.ControlService
import com.sappa.plume.agent.core.Command
import com.sappa.plume.agent.core.OpenResolver
import com.sappa.plume.agent.core.Parser
import com.sappa.plume.agent.core.Target
import com.sappa.plume.agent.core.Text
import com.sappa.plume.agent.data.Store
import com.sappa.plume.agent.speech.Engines
import com.sappa.plume.agent.speech.SpeechEngine
import com.sappa.plume.agent.speech.SpeechEngine.Problem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One conversation: listen, understand, ask when needed, act. Lives as long as the listening sheet. */
class Agent(private val context: Context, private val scope: CoroutineScope, private val close: () -> Unit) {
    data class Option(val title: String, val detail: String, val pick: () -> Unit)

    sealed interface State {
        data class Listening(val prompt: String, val hint: String) : State
        data object Working : State
        /** Nothing has happened yet; [go] runs only from the button or a spoken yes. */
        data class Confirm(val kind: Kind, val name: String, val number: String, val message: String?, val others: List<Option>, val direct: Boolean) : State
        data class Choose(val title: String, val options: List<Option>) : State
        data class Done(val text: String, val ok: Boolean) : State
    }
    enum class Kind { CALL, SMS, WHATSAPP }

    var state by mutableStateOf<State>(State.Listening(ASK, "")); private set
    var heard by mutableStateOf(""); private set
    var level by mutableFloatStateOf(0f); private set
    var engineName by mutableStateOf(""); private set
    /** True while the microphone is on, also behind a confirmation card. */
    var micOn by mutableStateOf(false); private set
    var draft by mutableStateOf("")

    private val apps = Apps(context)
    private val actions = Actions(context, apps)
    private var engine: SpeechEngine? = null
    private var starting: Job? = null
    private val contacts = scope.async(Dispatchers.IO) { runCatching { Contacts.load(context) }.getOrDefault(emptyList()) }
    private val appList = scope.async(Dispatchers.IO) { apps.all }
    private var said = ""
    private var shownAt = 0L
    /** What to do with the next sentence instead of treating it as a new command. */
    private var answer: ((String) -> Unit)? = null

    // ---- Listening ----

    fun listen(prompt: String = ASK, hint: String = "", then: ((String) -> Unit)? = null) {
        answer = then
        heard = ""
        state = State.Listening(prompt, hint)
        record(object : SpeechEngine.Listener {
            override fun onLevel(level: Float) { this@Agent.level = level }
            override fun onPartial(text: String) { heard = text }
            override fun onFinal(text: String) = onHeard(listOf(text))
            override fun onHeard(texts: List<String>) {
                micOff()
                // Dictated words are taken as they are.
                if (answer != null || texts.size < 2) { submit(texts.first()); return }
                scope.launch { val people = contacts.await(); submit(withContext(Dispatchers.IO) { Meaning(apps, people).best(texts) }) }
            }
            override fun onError(problem: Problem) {
                micOff()
                if (problem == Problem.LANGUAGE_MISSING) { Engines.markMissing(Store.language); swapEngine(); listen(prompt, hint, then); return }
                state = State.Done(when (problem) {
                    Problem.NOTHING_HEARD -> "I didn't hear anything"
                    Problem.MIC_BUSY -> "The microphone is in use by another app"
                    Problem.NO_PERMISSION -> "Allow the microphone for Plume Agent in Settings"
                    else -> "Speech recognition stopped working. Try again"
                }, false)
            }
        })
    }

    private fun record(l: SpeechEngine.Listener) {
        starting?.cancel()
        engine?.cancel()
        micOn = true
        starting = scope.launch {
            val e = engine ?: Engines.pick(context, names())?.also { engine = it }
            if (e == null) {
                micOn = false
                state = State.Done("Your phone's own speech service has no offline ${languageName(Store.language)}. Download it, or choose Automatic, in Plume Agent's speech settings", false)
                return@launch
            }
            engineName = e.name
            e.start(l)
        }
    }

    private suspend fun names() = Store.words.map { it.phrase } + contacts.await().take(120).map { it.name } + appList.await().map { it.label }

    private fun micOff() { micOn = false; level = 0f }
    private fun swapEngine() { engine?.release(); engine = null }

    /** Use what was heard so far, without waiting for a pause. */
    fun finishSpeaking() { engine?.finish() }

    fun stop() {
        starting?.cancel()
        engine?.cancel()
        micOff()
    }

    fun release() { stop(); engine?.release(); engine = null }

    // ---- Understanding ----

    fun submit(text: String) {
        heard = text
        val a = answer
        answer = null
        if (a != null) {
            if (Text.norm(text) in Parser.CANCEL) finish("Cancelled", true) else a(text)
            return
        }
        said = text
        state = State.Working
        scope.launch {
            val people = contacts.await()
            appList.await()
            val whole = myWord(text)
            if (whole != null && "://" in whole) { report(actions.link(whole)); return@launch }
            val command = Meaning(apps, people).parse(whole ?: text)
            withContext(Dispatchers.Main) { run(command, people) }
        }
    }

    private fun myWord(spoken: String) = Meaning.myWord(spoken)

    private fun run(c: Command, people: List<Contact>) {
        when (c) {
            is Command.Call -> person(c.who, people, "call") { name, numbers -> confirm(Kind.CALL, name, numbers, null) }
            is Command.Message -> message(c, people)
            is Command.Open -> open(c)
            is Command.Play -> if (hands != null) inside(listOf(c)) else {
                val r = actions.play(c)
                report(if (r.done) r.copy(text = r.text + ". To play it by voice too, turn on \"Act inside apps\"") else r)
            }
            is Command.Search -> search(c)
            is Command.Steps -> inside(c.steps)
            is Command.Tap, is Command.TapNth, is Command.TypeText, is Command.Scroll, is Command.Press -> inside(listOf(c))
            is Command.Media -> report(actions.media(c.key))
            is Command.Volume -> report(actions.volume(c.by))
            is Command.Navigate -> report(actions.navigate(c.place))
            is Command.Timer -> report(actions.timer(c.seconds))
            is Command.Alarm -> report(actions.alarm(c.hour, c.minute))
            is Command.Torch -> report(actions.torch(c.on))
            is Command.Cancel -> { hands?.stop(); finish("Cancelled", true) }
            is Command.Unknown -> unknown(c.text)
        }
    }

    private val hands get() = ControlService.instance
    private val smart get() = hands != null && Brain.ready

    /** Smart mode: the on-device model works out the steps. */
    private fun reach(goal: String) {
        val h = hands ?: return
        stop()
        close()
        h.reach(goal) { r -> Store.addLog(goal, r.text, r.done) }
    }

    /** "a wireless mouse on amazon under 700": too much for a plain search. */
    private fun elaborate(q: String): Boolean {
        val k = Text.norm(q).split(' ')
        return k.size > 4 && k.indices.any { i -> k[i] in setOf("on", "in", "from") && i + 2 < k.size && apps.all.any { a -> Text.norm(a.label).substringBefore(' ') == k[i + 1] } }
    }

    private fun search(c: Command.Search) {
        if (smart && c.app == null && elaborate(c.query)) { reach(said); return }
        // Straight to the results where the app allows it; otherwise through its own search box.
        val app = c.app
        if (hands != null && (app == null || actions.directSearch(app) == null)) inside(listOf(c)) else report(actions.search(c))
    }

    private fun show(page: String) { context.startActivity(Intent(context, HomeActivity::class.java).putExtra("page", page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); close() }

    /** Hands the steps to the service that can use other apps, and gets out of its way. */
    private fun inside(steps: List<Command>) {
        val h = hands
        if (h == null) {
            Store.addLog(said, "\"Act inside apps\" is off", false)
            state = State.Choose("To do this inside apps, turn on \"Act inside apps\"", listOf(Option("Show me how", "One switch in Android's settings") {
                show("control")
            }))
            return
        }
        val sentence = said
        stop()
        close()
        h.start(steps, sentence) { r -> Store.addLog(sentence, r.text, r.done) }
    }

    private fun unknown(text: String) {
        if (smart && text.trim().contains(' ')) { reach(text); return }
        // One or two words may be a button on the screen.
        if (hands != null && text.trim().split(' ').size <= 3 && hands?.appInFront() !in actions.notSearchable()) { inside(listOf(Command.Tap(text.trim().trim('.')))); return }
        Store.addLog(said, "Not understood", false)
        state = State.Choose("I didn't understand \"$text\"", listOf(
            Option("Search the web for it", "Opens your browser") { report(actions.search(Command.Search(text, null))) },
            Option("Try again", "") { listen() },
        ) + if (Brain.ready) emptyList() else listOf(Option("Set up smart mode", "Works out the steps for requests like this") { show("smart") }))
    }

    /** Finds who is meant, asking when it isn't clear. */
    private fun person(who: String, people: List<Contact>, verb: String, then: (String, List<String>) -> Unit) {
        val name = myWord(who) ?: who
        Contacts.asNumber(name)?.let { then(it, listOf(it)); return }
        if (!Contacts.allowed(context)) { finish("Allow contacts for Plume Agent first, so I can find $name", false); return }
        val found = Contacts.find(name, people)
        val top = found.firstOrNull()
        val rivals = found.filter { top != null && top.score - it.score < 0.05 }
        when {
            top == null -> finish("No contact sounds like \"$name\"", false)
            top.score >= Contacts.SURE && rivals.size == 1 -> then(top.item.name, top.item.numbers)
            else -> {
                state = State.Choose("Who do you want to $verb? I heard \"$name\"", found.map { m -> Option(m.item.name, m.item.numbers.first()) { then(m.item.name, m.item.numbers) } })
            }
        }
    }

    private fun message(c: Command.Message, people: List<Contact>) = person(c.who, people, "message") { name, numbers ->
        val go = { text: String ->
            if (c.whatsapp && hands != null) confirm(Kind.WHATSAPP, name, numbers, text)
            else if (c.whatsapp) report(actions.whatsAppDraft(name, numbers.first(), text)) else confirm(Kind.SMS, name, numbers, text)
        }
        if (c.text != null) go(c.text) else listen("What should I say to $name?", "Say the message") { go(it) }
    }

    private fun open(c: Command.Open) {
        val meaning = myWord(c.target)
        if (meaning != null && "://" in meaning) { report(actions.link(meaning)); return }
        val target = OpenResolver(apps.all, apps::places).resolve(if (meaning != null) c.copy(target = meaning) else c)
        // "open settings and turn on dark theme" is a goal, not a name.
        if (smart && meaning == null && c.target.trim().split(' ').size > 3 && (target is Target.AppOnly || target is Target.NotFound || target is Target.Choose || target is Target.WebSearch)) { reach(said); return }
        when (target) {
            is Target.AppOnly -> if (hands != null) inside(listOf(c.copy(target = meaning ?: c.target))) else report(actions.open(target))
            is Target.Choose -> state = State.Choose("What should I open? I heard \"${c.target}\"", target.options.map { t -> Option(label(t), detail(t)) { report(actions.open(t)) } } +
                Option("Search the web", c.target) { report(actions.search(Command.Search(c.target, null))) })
            is Target.NotFound -> if (smart) reach(said) else if (hands != null && hands?.appInFront() !in actions.notSearchable()) inside(listOf(Command.Tap(target.name))) else {
                Store.addLog(said, "Nothing called \"${target.name}\"", false)
                state = State.Choose("Nothing on this phone is called \"${target.name}\"", listOf(
                    Option("Search the web for it", target.name) { report(actions.search(Command.Search(target.name, null))) }, Option("Try again", "") { listen() }))
            }
            else -> report(actions.open(target))
        }
    }

    private fun label(t: Target) = when (t) { is Target.OpenApp -> t.app.label; is Target.Website -> t.label; is Target.OpenPlace -> t.place.label; is Target.AppOnly -> t.app.label; else -> "" }
    private fun detail(t: Target) = if (t is Target.Website) "Website" else "App"

    // ---- Confirming calls and messages ----

    private fun confirm(kind: Kind, name: String, numbers: List<String>, text: String?, number: String = numbers.first()) {
        draft = text.orEmpty()
        shownAt = SystemClock.elapsedRealtime()
        val others = numbers.filter { it != number }.map { n -> Option(n, "Use this number instead") { confirm(kind, name, numbers, draft, n) } }
        state = State.Confirm(kind, name, number, text, others, kind != Kind.SMS || actions.canSendSms())
        if (Store.voiceConfirm) listenForYes()
    }

    /** Only a plain "yes" or "cancel" counts here. Anything else is ignored and the card stays. */
    private fun listenForYes(tries: Int = 2): Unit = record(object : SpeechEngine.Listener {
        override fun onLevel(level: Float) { this@Agent.level = level }
        override fun onFinal(text: String) = onHeard(listOf(text))
        override fun onHeard(texts: List<String>) {
            micOff()
            val c = state as? State.Confirm ?: return
            val said = texts.map { Text.norm(it) }
            when {
                said.any { it in Parser.CANCEL } -> finish("Cancelled", true)
                said.any { t -> t in YES || (c.kind == Kind.CALL && t in YES_CALL) || (c.kind != Kind.CALL && t in YES_SEND) } -> go()
                tries > 1 -> listenForYes(tries - 1)
            }
        }
        override fun onError(problem: Problem) = micOff()
    })

    fun go() {
        val c = state as? State.Confirm ?: return
        // A tap or key press meant for the previous screen must not place a call.
        if (SystemClock.elapsedRealtime() - shownAt < 600) return
        stop()
        when (c.kind) {
            Kind.CALL -> report(actions.call(c.name, c.number))
            Kind.WHATSAPP -> {
                val text = draft.trim()
                val h = hands
                if (text.isEmpty()) return
                if (h == null) { report(actions.whatsAppDraft(c.name, c.number, text)); return }
                val sentence = said
                h.sendWhatsApp(c.name, text, { actions.whatsAppDraft(c.name, c.number, text) }) { r -> Store.addLog(sentence, r.text, r.done) }
                close()
            }
            Kind.SMS -> {
                val text = draft.trim()
                if (text.isEmpty()) return
                if (!c.direct) { report(actions.smsDraft(c.name, c.number, text)); return }
                state = State.Working
                try {
                    actions.sendSms(c.number, text) { ok -> finish(if (ok) "Sent to ${c.name}" else "The phone couldn't send the message to ${c.name}", ok) }
                } catch (e: Exception) { finish("The phone couldn't send the message to ${c.name}", false) }
            }
        }
    }

    /** Editing the message by hand turns the microphone off. */
    fun edit(text: String) { if (micOn) stop(); draft = text }

    fun pick(o: Option) { stop(); o.pick() }

    fun cancel() {
        if (state is State.Confirm) Store.addLog(said, "Cancelled")
        stop()
        close()
    }

    // ---- Results ----

    private fun report(r: Actions.Result) = finish(r.text, r.done)

    private fun finish(text: String, ok: Boolean) {
        stop()
        if (said.isNotEmpty()) Store.addLog(said, text, ok)
        state = State.Done(text, ok)
        // On success the other app is in front already; leave the note just long enough to read.
        if (ok) scope.launch { delay(if (text.length > 45) 2600 else 1100); close() }
    }

    companion object {
        const val ASK = "What should I do?"
        private val YES = setOf("yes", "yeah", "yep", "ok", "okay", "confirm", "sure", "go ahead", "do it", "yes please", "avunu", "avnu", "sare", "haan")
        private val YES_CALL = setOf("call", "yes call", "call now", "call them", "call cheyyi")
        private val YES_SEND = setOf("send", "send it", "yes send", "yes send it", "send now", "pampu")
        fun languageName(tag: String): String = java.util.Locale.forLanguageTag(tag).getDisplayName(java.util.Locale.ENGLISH)
    }
}
