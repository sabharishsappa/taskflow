package com.sappa.plume.agent.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sappa.plume.agent.BuildConfig
import com.sappa.plume.agent.act.Actions
import com.sappa.plume.agent.act.Apps
import com.sappa.plume.agent.brain.Brain
import com.sappa.plume.agent.core.App
import com.sappa.plume.agent.core.Command
import com.sappa.plume.agent.core.Direction
import com.sappa.plume.agent.core.Key
import com.sappa.plume.agent.core.OpenResolver
import com.sappa.plume.agent.core.Planner
import com.sappa.plume.agent.core.Screen
import com.sappa.plume.agent.core.Target
import com.sappa.plume.agent.core.Text
import com.sappa.plume.agent.core.UiNode
import com.sappa.plume.agent.data.Store
import com.sappa.plume.agent.assistant.LiveService
import com.sappa.plume.agent.ui.AgentActivity
import com.sappa.plume.agent.ui.LiveActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Acts inside other apps: finds a button or box by its label and taps or types. It looks at the
 * screen only while carrying out a command, keeps nothing it reads, and the app has no internet
 * access to send it with. Payment and bank apps, and any screen asking for a PIN, are left alone.
 */
class ControlService : AccessibilityService() {
    private val scope = MainScope()
    private val apps by lazy { Apps(this) }
    private val actions by lazy { Actions(this, apps) }
    private var job: Job? = null
    private var bar: LinearLayout? = null

    override fun onServiceConnected() { super.onServiceConnected(); instance = this; on = true; updateMic() }
    override fun onUnbind(i: android.content.Intent?): Boolean { gone(); return super.onUnbind(i) }
    override fun onDestroy() { gone(); scope.cancel(); super.onDestroy() }
    private fun gone() { if (instance === this) { instance = null; on = false }; hideBar(); mic.remove() }

    /** Another app came to the front. Only its name is looked at, to keep the button off payment and bank apps. */
    override fun onAccessibilityEvent(e: AccessibilityEvent?) { updateMic() }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); mic.remove(); updateMic() }

    private val mic by lazy { FloatingMic(this, onTap = ::toggleLive, onHold = {
        LiveService.instance?.stopSelf()
        startActivity(AgentActivity.intent(this))
    }) }
    /** Working on something, as opposed to showing how it went. */
    private var busy = false
    /** The listening sheet is on screen. */
    private var sheetOpen = false

    fun sheet(open: Boolean) { sheetOpen = open; updateMic() }

    /** One tap starts listening, the next one stops it. */
    private fun toggleLive() {
        val l = LiveService.instance
        if (l == null) startActivity(LiveActivity.intent(this)) else { stop(); l.stopSelf() }
    }

    fun updateMic() {
        val live = LiveService.instance
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        // Out of the way while the app works on something, as the bar at the top has Stop. When live, the button itself stops it.
        val wanted = (Store.micButton || live != null) && on && !sheetOpen && !locked && (!busy || live != null)
        val money = (wanted || live != null) && appInFront()?.let { isMoney(it) } == true
        live?.hold("sheet", sheetOpen)
        live?.hold("payment app", money)
        mic.live(live != null)
        mic.show(wanted && !money)
    }

    fun micLevel(l: Float) = mic.level(l)
    override fun onInterrupt() { job?.cancel() }

    // ---- Looking ----

    private class Snapshot(val screen: Screen, val infos: List<AccessibilityNodeInfo>)

    /** The app under this app's own sheet. */
    private fun appRoot(): AccessibilityNodeInfo? = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.sortedByDescending { it.layer }
        .firstNotNullOfOrNull { w -> w.root?.takeIf { it.packageName != null && it.packageName != packageName } }

    fun appInFront(): String? = appRoot()?.packageName?.toString()

    private fun isMoney(pkg: String) = Screen.isMoneyApp(pkg, apps.all.firstOrNull { it.pkg == pkg }?.label.orEmpty())

    private open class Stop(val why: String) : Exception(why)
    /** No app can be seen: often only for a moment, while screens change. */
    private class InTheWay : Stop("Something is in the way, such as a permission question. Answer it, then ask me again")

    private fun look(): Snapshot {
        val root = appRoot() ?: throw InTheWay()
        val pkg = root.packageName.toString()
        // Checked before anything on the screen is read.
        if (isMoney(pkg)) throw Stop("I don't read or tap anything in payment and bank apps. Please do this part yourself")
        val dm = resources.displayMetrics
        val nodes = ArrayList<UiNode>()
        val infos = ArrayList<AccessibilityNodeInfo>()
        val rect = Rect()
        fun walk(n: AccessibilityNodeInfo, parent: Int, depth: Int) {
            if (nodes.size > 2500 || depth > 60 || !n.isVisibleToUser) return
            n.getBoundsInScreen(rect)
            val i = nodes.size
            nodes += UiNode(i, parent, if (n.isPassword) "" else n.text?.toString().orEmpty(), n.contentDescription?.toString().orEmpty(), n.hintText?.toString().orEmpty(),
                n.viewIdResourceName.orEmpty(), n.className?.toString().orEmpty(), n.isClickable, n.isEditable, n.isScrollable, n.isPassword,
                if (n.isCheckable) n.isChecked else null, n.isSelected, rect.left, rect.top, rect.right, rect.bottom)
            infos += n
            for (c in 0 until n.childCount) n.getChild(c)?.let { walk(it, i, depth + 1) }
        }
        walk(root, -1, 0)
        val s = Screen(pkg, nodes, dm.widthPixels, dm.heightPixels)
        if (s.isSensitive()) throw Stop("This screen asks for a PIN, password or code, so I've stopped. Please do this part yourself")
        return Snapshot(s, infos)
    }

    /** Looks again and again until [find] finds something, as screens take a moment to load. */
    private suspend fun <T : Any> until(ms: Long, find: (Snapshot) -> T?): T? = try {
        withTimeoutOrNull(ms) {
            while (true) {
                find(lookSoon())?.let { return@withTimeoutOrNull it }
                // Things under this app's own bar don't count as visible.
                veil(true)
                delay(350)
            }
            @Suppress("UNREACHABLE_CODE") null
        }
    } finally { veil(false) }

    /** Allows a few seconds for one screen to replace another. */
    private suspend fun lookSoon(): Snapshot {
        for (i in 1..12) try { return look() } catch (e: InTheWay) { delay(300) }
        return look()
    }

    private fun veil(hidden: Boolean) { bar?.visibility = if (hidden) android.view.View.GONE else android.view.View.VISIBLE }

    private suspend fun waitForApp(pkg: String, ms: Long = 9000): Boolean = withTimeoutOrNull(ms) { while (appInFront() != pkg) delay(200); delay(700); true } ?: false

    // ---- Touching ----

    private suspend fun click(s: Snapshot, n: UiNode): Boolean {
        val target = s.screen.clickTarget(n)
        if (target != null && s.infos[target.index].performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        return touch((n.l + n.r) / 2f, (n.t + n.b) / 2f)
    }

    private suspend fun touch(x: Float, y: Float) = gesture(Path().apply { moveTo(x, y) }, 60)

    private suspend fun gesture(path: Path, ms: Long): Boolean {
        val done = CompletableDeferred<Boolean>()
        mic.passThrough(true)
        try {
            delay(60)
            val ok = dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build(), object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) { done.complete(true) }
                override fun onCancelled(g: GestureDescription?) { done.complete(false) }
            }, null)
            return ok && withTimeoutOrNull(2000) { done.await() } == true
        } finally { mic.passThrough(false) }
    }

    private fun type(s: Snapshot, n: UiNode, text: String): Boolean {
        val i = s.infos[n.index]
        i.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return i.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
    }

    private fun enter(info: AccessibilityNodeInfo): Boolean = Build.VERSION.SDK_INT >= 30 && info.refresh() && info.performAction(AccessibilityAction.ACTION_IME_ENTER.id)

    // ---- Commands ----

    /** Carries out [steps] in the app under the sheet. [then] gets the outcome. */
    fun start(steps: List<Command>, goal: String? = null, then: (Actions.Result) -> Unit) = run(then) {
        declined = false
        var last = Actions.Result(false, "Nothing to do")
        for ((i, c) in steps.withIndex()) {
            if (i > 0) delay(900)
            last = step(c)
            Log.i(TAG, "step ${i + 1}/${steps.size} ${c::class.simpleName}: ${last.done}")
            if (!last.done) { if (i > 0) last = last.copy(text = "Stopped at step ${i + 1}. ${last.text}"); break }
            if (i < steps.lastIndex) showBar(last.text)
        }
        // The quick way didn't work: let the model look at the screen, unless the user just said no.
        if (!last.done && !declined && goal != null && Brain.ready) pursue(goal) else last
    }

    /** Works towards [goal] one step at a time, with the on-device model choosing each step. */
    fun reach(goal: String, then: (Actions.Result) -> Unit) = run(then) { pursue(goal) }

    val working get() = busy
    /** A question with Yes and Stop is on screen. */
    val asking get() = answer != null
    fun answer(yes: Boolean) { answer?.complete(yes) }

    /** Runs [work], which needs nothing from the screen, and shows how it went. */
    fun quick(work: () -> Actions.Result, then: (Actions.Result) -> Unit) = run(then) { work() }

    private var note: Job? = null
    /** A few words at the top for a moment, unless something is being done. */
    fun say(text: String) {
        if (busy) return
        job?.cancel()
        note?.cancel()
        note = scope.launch { showBar(text, true); delay(2200); hideBar() }
    }

    /** Gives up whatever is being done. */
    fun stop() { answer?.complete(false); answer = null; job?.cancel(); note?.cancel(); busy = false; hideBar(); updateMic() }

    private fun run(then: (Actions.Result) -> Unit, work: suspend () -> Actions.Result) {
        job?.cancel()
        note?.cancel()
        answer = null
        busy = true
        job = scope.launch {
            showBar("Working")
            updateMic()
            val r = try {
                if (!LiveService.on) delay(350) // let the sheet slide away
                work()
            } catch (e: Stop) { Actions.Result(false, e.why) }
            if (BuildConfig.TEST_AUDIO) {
                Log.i(TAG, "RESULT ${r.done}: ${r.text}")
                if (!r.done) runCatching { look().screen.nodes.filter { it.text + it.desc + it.hint != "" || it.editable }.take(60).forEach { Log.i(TAG, "  $it") } }
            }
            then(r)
            busy = false; updateMic()
            showBar(r.text, r.done)
            // An answer to a question needs time to be read.
            delay(if (LiveService.on) 900L + r.text.length * 25 else if (!r.done) 5000 else 1800L + r.text.length * 60)
            hideBar()
        }.also { j -> j.invokeOnCompletion { scope.launch { if (job === j) { busy = false; updateMic() } } } }
    }

    // ---- Goals: the on-device model picks the steps ----

    private suspend fun pursue(goal: String): Actions.Result {
        val rules = Planner.system(apps.all.map { it.label }.distinct().sortedBy { it.lowercase() }.take(120))
        val done = mutableListOf<String>()
        /** Things that did nothing on the screen as it is now. */
        val useless = mutableSetOf<String>()
        lastOpened = null
        var before = ""
        var stuck = 0
        showBar("Thinking")
        for (i in 1..MAX_STEPS) {
            val (s, all) = settled()
            val name = apps.all.firstOrNull { it.pkg == s.screen.pkg }?.label ?: if (s.screen.pkg in actions.notSearchable()) "Home screen" else lastOpened ?: "Another app"
            val view = all.joinToString("\n")
            if (view == before && done.isNotEmpty()) {
                useless += done.last()
                done[done.lastIndex] += UNCHANGED
                stuck++
            } else { stuck = 0; useless.clear() }
            // The model would try the same thing again, so what did nothing is left out.
            val items = all.filter { it.kind == "box" || tapping(it) !in useless }
            if (stuck >= 3) return Actions.Result(false, "I'm stuck on this screen. Please carry on from here")
            before = view
            val reply = try { Brain.ask(rules, Planner.turn(goal, done, name, items)) } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "model failed", e)
                return Actions.Result(false, "The model couldn't run. Your phone may be short of memory")
            }
            if (BuildConfig.TEST_AUDIO) Log.i(TAG, "GOAL ${i}: ${Planner.turn(goal, done, name, items)}\n=> $reply".replace("\n", " | "))
            val act = Planner.read(reply)
            val (r, note) = carryOut(act, s, items, done.lastOrNull())
            if (r != null) return r
            showBar("$i. $note")
            done += note
        }
        return Actions.Result(false, "That took too many steps, so I stopped")
    }

    /** Returns a result when the goal has ended, and what was done. */
    private suspend fun carryOut(act: Planner.Act?, s: Snapshot, items: List<Planner.Item>, last: String?): Pair<Actions.Result?, String> {
        when (act) {
            null -> return null to "answer not understood"
            is Planner.Act.Done -> return Actions.Result(true, act.text.ifEmpty { "Done" }) to ""
            is Planner.Act.Fail -> return Actions.Result(false, act.text.ifEmpty { "I couldn't do that" }) to ""
            is Planner.Act.Back -> { performGlobalAction(GLOBAL_ACTION_BACK); return null to "back" }
            is Planner.Act.Scroll -> { val r = scroll(if (act.down) Direction.DOWN else Direction.UP); return null to (if (act.down) "scroll down" else "scroll up") + if (r.done) "" else " (it doesn't scroll)" }
            is Planner.Act.Open -> {
                val app = OpenResolver(apps.all) { emptyList() }.apps(act.app).firstOrNull()?.item ?: return null to "open ${act.app} (not installed)"
                // Settings comes back where it was left, which only confuses.
                if (!apps.open(app, fresh = app.pkg == "com.android.settings")) return null to "open ${app.label} (didn't open)"
                if (isMoney(app.pkg)) return Actions.Result(true, "Opened ${app.label}. I don't read or tap in payment and bank apps, so please carry on from here") to ""
                lastOpened = app.label
                waitForApp(app.pkg)
                return null to "open ${app.label}"
            }
            is Planner.Act.Tap -> {
                val it = items.getOrNull(act.n - 1) ?: return null to "tap ${act.n} (no such number)"
                val what = tapping(it)
                // Tapping a switch twice would undo it.
                if (it.state.isNotEmpty() && it.kind == "switch" && last == what) return Actions.Result(true, "${it.label.take(50)} is ${it.state}") to ""
                if (Screen.isRisky(it.label) || Screen.isRisky(it.node.idWords)) {
                    if (!ask("Tap \"${it.label.take(50)}\"?")) return Actions.Result(false, "Stopped before \"${it.label.take(50)}\"") to ""
                }
                val (now, n) = again(s, it) ?: return null to "$what (it moved)"
                click(now, n)
                return null to what
            }
            is Planner.Act.Type -> {
                val it = act.n?.let { n -> items.getOrNull(n - 1) } ?: items.firstOrNull { it.kind == "box" } ?: return null to "type (no box here)"
                var (now, n) = again(s, it) ?: return null to "type (it moved)"
                if (!n.editable) {
                    // A search button or bar that opens the real box.
                    click(now, n)
                    val f = until(4000) { x -> (x.screen.searchField() ?: x.screen.input())?.let { x to it } } ?: return null to "tap \"${it.label.take(50)}\""
                    now = f.first; n = f.second
                }
                if (!type(now, n, act.text)) return null to "type (not accepted)"
                // Enter sends in some chat apps, so it is pressed only in search boxes.
                if (now.screen.searchLike(n)) { delay(500); enter(now.infos[n.index]); delay(800) }
                return null to "type \"${act.text}\""
            }
        }
    }

    private fun tapping(it: Planner.Item) = "tap \"${it.label.take(50)}\""
    private var lastOpened: String? = null

    /** The same thing on the screen as it is now: it may have changed while the model was thinking. */
    private suspend fun again(old: Snapshot, it: Planner.Item): Pair<Snapshot, UiNode>? {
        veil(true); delay(150)
        val s = try { lookSoon() } finally { veil(false) }
        if (s.screen.pkg != old.screen.pkg) return null
        val same = s.screen.describe().filter { x -> x.label == it.label && x.kind == it.kind }
        return same.minByOrNull { x -> Math.abs(x.node.t - it.node.t) + Math.abs(x.node.l - it.node.l) }?.let { x -> s to x.node }
    }

    /** Waits until the screen stops changing, or a few seconds at most for videos and the like. */
    private suspend fun settled(): Pair<Snapshot, List<Planner.Item>> {
        veil(true)
        try {
            delay(700)
            var s = lookSoon(); var items = s.screen.describe()
            for (i in 1..7) {
                delay(400)
                val t = lookSoon(); val next = t.screen.describe()
                val calm = next.size > 1 && next.joinToString() == items.joinToString()
                s = t; items = next
                if (calm) break
            }
            return s to items
        } finally { veil(false) }
    }

    private suspend fun step(c: Command): Actions.Result = when (c) {
        is Command.Open -> open(c)
        is Command.Search -> search(c)
        is Command.Play -> play(c)
        is Command.Tap -> tap(c.label)
        is Command.TapNth -> nth(c.n)
        is Command.TypeText -> { showBar("Typing"); val s = look(); val f = s.screen.input(); result(f != null && type(s, f, c.text), "Typed \"${c.text}\"", "I can't see a box to type in") }
        is Command.Scroll -> scroll(c.to)
        is Command.Press -> press(c.key)
        is Command.Navigate -> actions.navigate(c.place)
        is Command.Timer -> actions.timer(c.seconds)
        is Command.Alarm -> actions.alarm(c.hour, c.minute)
        is Command.Torch -> actions.torch(c.on)
        is Command.Media -> actions.media(c.key)
        is Command.Volume -> actions.volume(c.by)
        else -> Actions.Result(false, "I can't do that as part of several steps")
    }

    private fun result(ok: Boolean, yes: String, no: String) = Actions.Result(ok, if (ok) yes else no)

    private suspend fun open(c: Command.Open): Actions.Result {
        val t = OpenResolver(apps.all, apps::places).resolve(c)
        return when (t) {
            is Target.AppOnly -> {
                if (!apps.open(t.app)) return Actions.Result(false, "${t.app.label} didn't open")
                if (isMoney(t.app.pkg)) return Actions.Result(true, "Opened ${t.app.label}. It has no direct way in to \"${t.missing}\", and I don't tap in payment apps")
                if (!waitForApp(t.app.pkg)) return Actions.Result(false, "${t.app.label} is taking too long to open")
                tap(t.missing, 5000).let { if (it.done) it.copy(text = "Opened ${t.missing} in ${t.app.label}") else Actions.Result(false, "Opened ${t.app.label}, but I can't see \"${t.missing}\" there") }
            }
            is Target.OpenApp -> actions.open(t).also { if (it.done) waitForApp(t.app.pkg) }
            // Not an app: perhaps something on the screen, such as a chat or a menu entry.
            is Target.NotFound, is Target.Choose -> tap(c.target).let { if (it.done) it else (t as? Target.Choose)?.options?.firstOrNull()?.let { o -> actions.open(o) } ?: Actions.Result(false, "I can't find \"${c.target}\"") }
            else -> actions.open(t).also { delay(1200) }
        }
    }

    private suspend fun tap(label: String, wait: Long = 2500): Actions.Result {
        showBar("Looking for \"$label\"")
        val (s, n) = until(wait) { s -> s.screen.find(label)?.let { s to it } } ?: return Actions.Result(false, "I can't see \"$label\" on this screen")
        val shown = listOf(n.text, n.desc, label).first { it.isNotBlank() }.take(40)
        if ((Screen.isRisky(label) || Screen.isRisky(shown)) && !ask("Tap \"$shown\"?")) return Actions.Result(false, "Not tapped")
        // The screen may have moved on while the question was open.
        val again = look()
        val now = again.screen.find(label) ?: return Actions.Result(false, "\"$label\" is no longer on this screen")
        return result(click(again, now), "Tapped \"$shown\"", "\"$shown\" didn't react").also { delay(500); s.infos.size }
    }

    private suspend fun nth(n: Int): Actions.Result {
        showBar("Looking")
        val (s, item) = until(6000) { s -> s.screen.items().let { if (n == -1) it.lastOrNull() else it.getOrNull(n - 1) }?.let { s to it } }
            ?: return Actions.Result(false, if (n == -1) "I can't see a list here" else "I can't see that many items here")
        val title = s.screen.title(item)
        if (Screen.isRisky(title) && !ask("Tap \"$title\"?")) return Actions.Result(false, "Not tapped")
        return result(click(s, item), if (title.isEmpty()) "Opened it" else "Opened \"$title\"", "It didn't react")
    }

    private suspend fun scroll(d: Direction): Actions.Result {
        val s = look()
        val sideways = d == Direction.LEFT || d == Direction.RIGHT
        val list = s.screen.scroller(sideways)
        if (list != null && !sideways) {
            val info = s.infos[list.index]
            val forward = d == Direction.DOWN || d == Direction.BOTTOM
            val act = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            val far = d == Direction.TOP || d == Direction.BOTTOM
            var moved = false
            for (i in 0 until if (far) 25 else 1) { if (!info.performAction(act)) break; moved = true; delay(if (far) 180 else 50) }
            if (moved) return Actions.Result(true, "Scrolled")
        }
        val w = s.screen.width.toFloat(); val h = s.screen.height.toFloat()
        val p = Path().apply { when (d) {
            Direction.UP, Direction.TOP -> { moveTo(w / 2, h * 0.35f); lineTo(w / 2, h * 0.75f) }
            Direction.LEFT -> { moveTo(w * 0.2f, h / 2); lineTo(w * 0.8f, h / 2) }
            Direction.RIGHT -> { moveTo(w * 0.8f, h / 2); lineTo(w * 0.2f, h / 2) }
            else -> { moveTo(w / 2, h * 0.75f); lineTo(w / 2, h * 0.35f) }
        } }
        return result(gesture(p, 250), "Scrolled", "This screen doesn't scroll")
    }

    private fun press(k: Key): Actions.Result = result(performGlobalAction(when (k) {
        Key.BACK -> GLOBAL_ACTION_BACK
        Key.HOME -> GLOBAL_ACTION_HOME
        Key.RECENTS -> GLOBAL_ACTION_RECENTS
        Key.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
        Key.QUICK_SETTINGS -> GLOBAL_ACTION_QUICK_SETTINGS
        Key.SCREENSHOT -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_TAKE_SCREENSHOT else return Actions.Result(false, "Needs Android 9 or later")
        Key.LOCK -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_LOCK_SCREEN else return Actions.Result(false, "Needs Android 9 or later")
    }), "Done", "Android didn't allow it")

    // ---- Searching and playing ----

    private suspend fun search(c: Command.Search): Actions.Result {
        val name = c.app
        if (name == null) {
            // "search for X" with an app open means in that app.
            val here = appInFront()
            return if (here == null || here in actions.notSearchable()) actions.search(c) else searchHere(c.query, apps.all.firstOrNull { it.pkg == here }?.label ?: "this app")
        }
        val pkg = actions.directSearch(name)
        if (pkg != null) { val r = actions.search(c); if (r.done) waitForApp(pkg); return r }
        val app = OpenResolver(apps.all) { emptyList() }.apps(name).firstOrNull()?.item ?: return Actions.Result(false, "I couldn't find an app called $name")
        return searchIn(app, c.query)
    }

    private suspend fun searchIn(app: App, q: String): Actions.Result {
        if (!apps.open(app)) return Actions.Result(false, "${app.label} didn't open")
        if (isMoney(app.pkg)) return Actions.Result(true, "Opened ${app.label}. I don't type or tap in payment apps")
        if (!waitForApp(app.pkg)) return Actions.Result(false, "${app.label} is taking too long to open")
        return searchHere(q, app.label)
    }

    private suspend fun searchHere(q: String, where: String): Actions.Result {
        showBar("Searching $where")
        val first = until(8000) { s -> (s.screen.searchField() ?: s.screen.searchButton())?.let { s to it } } ?: return Actions.Result(false, "I can't see a search box in $where")
        var s = first.first
        var field = first.second
        if (!field.editable) {
            click(s, field)
            val f = until(5000) { x -> x.screen.searchField()?.let { x to it } } ?: return Actions.Result(false, "$where didn't show a search box")
            s = f.first; field = f.second
        }
        s.infos[field.index].performAction(AccessibilityNodeInfo.ACTION_CLICK)
        delay(250)
        if (!type(s, field, q)) return Actions.Result(false, "$where didn't let me type")
        delay(700)
        if (!enter(s.infos[field.index])) {
            // No Enter key to press: take the suggestion that says the same thing.
            val now = look()
            val hit = now.screen.nodes.filter { !it.editable && it.t > field.t && Text.similarity(it.text, q) >= 0.8 }.minByOrNull { it.t }
            if (hit == null) return Actions.Result(true, "Typed \"$q\" in $where. Press search on the keyboard")
            click(now, hit)
        }
        return Actions.Result(true, "Searched $where for \"$q\"")
    }

    private suspend fun play(c: Command.Play): Actions.Result {
        val name = c.app ?: "YouTube"
        if (Text.similarity(name, "youtube") > 0.8) {
            val r = actions.search(Command.Search(c.query, "YouTube"))
            if (!r.done || !waitForApp(Actions.YOUTUBE)) return r
        } else {
            val r = actions.play(c.copy(app = name))
            if (r.done && r.text.startsWith("Asked")) return r
            val s = search(Command.Search(c.query, name))
            if (!s.done) return s
        }
        showBar("Choosing the first result")
        delay(1500)
        val (s, item) = until(10_000) { s -> s.screen.items().firstOrNull()?.let { s to it } } ?: return Actions.Result(true, "Searched $name for \"${c.query}\". Tap the one you want")
        val title = s.screen.title(item)
        return result(click(s, item), "Playing \"$title\"", "Searched $name for \"${c.query}\". Tap the one you want")
    }

    /** Presses Send in WhatsApp after the user confirmed, but only if the message there is the one they confirmed. */
    fun sendWhatsApp(name: String, text: String, open: () -> Actions.Result, then: (Actions.Result) -> Unit) {
        job?.cancel()
        job = scope.launch {
            busy = true; updateMic()
            val r = try {
                val opened = open()
                if (!opened.done) opened else {
                    showBar("Sending to $name")
                    val found = until(10_000) { s ->
                        val same = s.screen.pkg.startsWith("com.whatsapp") && s.screen.nodes.any { it.editable && it.text.trim() == text.trim() }
                        if (same) s.screen.nodes.firstOrNull { it.id.endsWith("/send") || Text.norm(it.desc) == "send" }?.let { s to it } else null
                    }
                    if (found == null) Actions.Result(true, "The message to $name is ready. Press Send there")
                    else { click(found.first, found.second); Actions.Result(true, "Sent to $name on WhatsApp") }
                }
            } catch (e: Stop) { Actions.Result(false, e.why) }
            then(r); busy = false; updateMic(); showBar(r.text, r.done); delay(2000); hideBar()
        }.also { j -> j.invokeOnCompletion { scope.launch { if (job === j) { busy = false; updateMic() } } } }
    }

    // ---- The small bar at the top: says what is happening, with Stop ----

    private var line: TextView? = null
    private var smallBar = false
    private var yes: Button? = null
    private var stop: Button? = null
    private var answer: CompletableDeferred<Boolean>? = null
    /** The user said no to a question, or didn't answer it. */
    private var declined = false

    private suspend fun ask(question: String): Boolean {
        val a = CompletableDeferred<Boolean>()
        answer = a
        showBar(question)
        yes?.visibility = android.view.View.VISIBLE
        val ok = withTimeoutOrNull(15_000) { a.await() } ?: false
        answer = null
        if (!ok) declined = true
        yes?.visibility = android.view.View.GONE
        return ok
    }

    private fun showBar(text: String, done: Boolean? = null) {
        val dp = resources.displayMetrics.density
        // While live it is only as wide as its words, and has buttons only for a question.
        val small = LiveService.on
        if (bar != null && small != smallBar) hideBar()
        if (bar == null) {
            smallBar = small
            fun button(t: String, click: () -> Unit) = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
                this.text = t; isAllCaps = false; setTextColor(Color.WHITE); minWidth = 0; minimumWidth = 0; textSize = 15f; setOnClickListener { click() }
            }
            val b = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding((18 * dp).toInt(), (4 * dp).toInt(), (6 * dp).toInt(), (4 * dp).toInt())
                background = GradientDrawable().apply { cornerRadius = 26 * dp; color = ColorStateList.valueOf(0xF01B1D2A.toInt()) }
            }
            line = TextView(this).apply { setTextColor(Color.WHITE); textSize = 15f; maxLines = 3 }.also { b.addView(it, if (small) LinearLayout.LayoutParams(-2, -2) else LinearLayout.LayoutParams(0, -2, 1f)) }
            if (small) { line?.maxWidth = (resources.displayMetrics.widthPixels * 0.66f).toInt(); line?.setPadding(0, (7 * dp).toInt(), (12 * dp).toInt(), (7 * dp).toInt()) }
            yes = button("Yes") { answer?.complete(true) }.also { it.visibility = android.view.View.GONE; b.addView(it) }
            stop = button("Stop") { this@ControlService.stop() }.also { b.addView(it) }
            val p = WindowManager.LayoutParams(if (small) -2 else (resources.displayMetrics.widthPixels * 0.92f).toInt(), -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT)
                .apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = (40 * dp).toInt() }
            try { getSystemService(WindowManager::class.java).addView(b, p); bar = b } catch (e: Exception) { Log.w(TAG, "No bar", e); return }
        }
        veil(false)
        line?.text = text
        stop?.text = if (done == null) "Stop" else "OK"
        stop?.visibility = if (small && answer == null) android.view.View.GONE else android.view.View.VISIBLE
    }

    private fun hideBar() { bar?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }; bar = null; line = null; yes = null; stop = null }

    companion object {
        private const val TAG = "PlumeAgent"
        private const val MAX_STEPS = 15
        private const val UNCHANGED = " (nothing changed)"
        var instance: ControlService? = null; private set
        /** Whether the user has switched it on in Android's accessibility settings. */
        var on by mutableStateOf(false); private set
    }
}
