package com.sappa.plume.agent.assistant

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sappa.plume.agent.R
import com.sappa.plume.agent.act.Actions
import com.sappa.plume.agent.act.Apps
import com.sappa.plume.agent.act.Contacts
import com.sappa.plume.agent.act.Meaning
import com.sappa.plume.agent.control.ControlService
import com.sappa.plume.agent.core.Command
import com.sappa.plume.agent.core.LiveFilter
import com.sappa.plume.agent.core.MediaKey
import com.sappa.plume.agent.core.OpenResolver
import com.sappa.plume.agent.core.Parser
import com.sappa.plume.agent.core.Text
import com.sappa.plume.agent.data.Store
import com.sappa.plume.agent.speech.BundledEngine
import com.sappa.plume.agent.speech.Engines
import com.sappa.plume.agent.speech.SpeechEngine
import com.sappa.plume.agent.speech.SpeechEngine.Problem
import com.sappa.plume.agent.ui.AgentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Live listening: from one tap on the floating button to the next, every command heard is carried out,
 * without opening the sheet. The language model is never loaded here.
 *
 * The microphone is let go while the sheet is open, during calls and in payment and bank apps. Listening
 * ends when the screen goes off, or when nothing was asked for ten minutes.
 */
class LiveService : Service() {
    private val scope = MainScope()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var audio: AudioManager
    private val apps by lazy { Apps(this) }
    private val actions by lazy { Actions(this, apps) }
    private val people = scope.async(Dispatchers.IO, kotlinx.coroutines.CoroutineStart.LAZY) { runCatching { Contacts.load(this@LiveService) }.getOrDefault(emptyList()) }
    private var engine: SpeechEngine? = null
    private var listening: Job? = null
    private var failures = 0
    /** Why the microphone is off for the moment. */
    private val holds = mutableSetOf<String>()
    private val queue = ArrayDeque<Pair<String, Command>>()
    private var lastUse = SystemClock.elapsedRealtime()

    private val control get() = ControlService.instance
    private val screenOff = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = stopSelf() }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(this, 2, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } catch (e: Exception) {
            Log.w(TAG, "Live listening could not start", e)
            control?.say("Android didn't allow listening. Tap the icon again")
            stopSelf()
            return START_NOT_STICKY
        }
        if (i?.action == ACTION_OFF || control == null) { stopSelf(); return START_NOT_STICKY }
        if (instance === this) return START_NOT_STICKY
        instance = this
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_EXPORTED)
        WakeService.live(true)
        onStarted?.invoke()
        control?.updateMic()
        control?.say("Listening. Tap the icon again to stop")
        Log.i(TAG, "live: on")
        listen()
        main.postDelayed(tick, TICK)
        return START_NOT_STICKY
    }

    /** Calls aren't announced to this app, so look now and then. */
    private val tick = object : Runnable {
        override fun run() {
            hold("call", audio.mode != AudioManager.MODE_NORMAL)
            when {
                control == null || getSystemService(KeyguardManager::class.java).isKeyguardLocked -> stopSelf()
                SystemClock.elapsedRealtime() - lastUse > IDLE -> { control?.say("Stopped listening, as nothing was asked for 10 minutes"); stopSelf() }
                else -> main.postDelayed(this, TICK)
            }
        }
    }

    /** Lets go of the microphone while [on]. */
    fun hold(why: String, on: Boolean) {
        if (!(if (on) holds.add(why) else holds.remove(why))) return
        Log.i(TAG, "live: held by $holds")
        if (holds.isNotEmpty()) { listening?.cancel(); engine?.cancel(); control?.micLevel(0f) } else listen()
    }

    // ---- Listening ----

    private fun listen(wait: Long = 0) {
        listening?.cancel()
        if (holds.isNotEmpty()) return
        listening = scope.launch {
            kotlinx.coroutines.delay(wait)
            val e = engine ?: pick()?.also { engine = it }
            if (e == null) { control?.say("Your phone has no offline speech for this language. Choose Automatic in Plume Agent's speech settings"); stopSelf(); return@launch }
            e.start(ear)
        }
    }

    /** The built-in recogniser can stay on between sentences. The phone's own has to be started again each time. */
    private suspend fun pick(): SpeechEngine? {
        val names = Store.words.map { it.phrase } + people.await().take(120).map { it.name } + withContext(Dispatchers.IO) { apps.all.map { it.label } }
        return if (Store.language.startsWith("en") && Store.speech != Store.Speech.PHONE) BundledEngine(this, names, continuous = true) else Engines.pick(this, names)
    }

    private val ear = object : SpeechEngine.Listener {
        override fun onLevel(level: Float) { control?.micLevel(level) }
        override fun onPartial(text: String) { if (!audio.isMusicActive && control?.asking != true) control?.say(text) }
        override fun onFinal(text: String) = onHeard(listOf(text))
        override fun onHeard(texts: List<String>) {
            failures = 0
            Log.i(TAG, "live: heard a sentence")
            heard(texts)
            again()
        }
        override fun onError(problem: Problem) {
            when (problem) {
                Problem.NOTHING_HEARD -> again()
                Problem.LANGUAGE_MISSING -> { Engines.markMissing(Store.language); engine?.release(); engine = null; again() }
                Problem.NO_PERMISSION -> { control?.say("Allow the microphone for Plume Agent in Settings"); stopSelf() }
                else -> if (++failures > 5) {
                    control?.say(if (problem == Problem.MIC_BUSY) "Another app is using the microphone" else "Speech recognition stopped working. Tap the icon to try again")
                    stopSelf()
                } else listen(1500)
            }
        }
    }

    private fun again() { if (instance === this && (engine as? BundledEngine)?.continuous != true) listen(150) }

    // ---- Acting ----

    /** [texts] are different hearings of one sentence. */
    private fun heard(texts: List<String>) {
        val c = control ?: return stopSelf()
        val said = texts.map { Text.norm(it) }
        val music = audio.isMusicActive
        if (said.any { it in LiveFilter.END }) { c.say("Stopped listening"); stopSelf(); return }
        if (c.asking) {
            if (said.any { it in Parser.CANCEL }) c.answer(false) else if (Store.voiceConfirm && !music && said.any { it in LiveFilter.YES }) c.answer(true)
            return
        }
        if (said.any { it in Parser.CANCEL }) {
            if (c.working || queue.isNotEmpty()) { queue.clear(); c.stop(); c.say("Stopped") }
            else if ("stop" in said && music) add("Stop", Command.Media(MediaKey.PAUSE))
            return
        }
        scope.launch {
            val text = withContext(Dispatchers.IO) { Meaning(apps, people.await()).best(texts) }
            if (texts.size > 1) Log.i(TAG, "live: took hearing ${texts.indexOf(text) + 1} of ${texts.size}")
            val whole = Meaning.myWord(text)
            val command = withContext(Dispatchers.IO) {
                val m = Meaning(apps, people.await()).parse(whole ?: text)
                if (whole != null && "://" in whole) Command.Open(whole) else if (LiveFilter.accepts(m, text, music) { OpenResolver(apps.all, apps::places).resolve(it) }) m else null
            }
            when (command) {
                null -> { Log.i(TAG, "live: not a command"); if (!music) c.say("Not a command I know: \"${text.take(60)}\"") }
                // These always ask first, on the sheet.
                is Command.Call, is Command.Message -> { lastUse = SystemClock.elapsedRealtime(); c.startActivity(AgentActivity.saying(c, text)) }
                else -> add(text, command)
            }
        }
    }

    private fun add(text: String, command: Command) {
        lastUse = SystemClock.elapsedRealtime()
        if (queue.size < 3) queue += text to command
        next()
    }

    private fun next() {
        val c = control ?: return
        if (c.working) return
        val (text, command) = queue.removeFirstOrNull() ?: return
        val from = SystemClock.elapsedRealtime()
        val then = { r: Actions.Result ->
            Log.i(TAG, "live: ${command::class.simpleName} done=${r.done} in ${SystemClock.elapsedRealtime() - from} ms")
            Store.addLog(text, r.text, r.done)
            lastUse = SystemClock.elapsedRealtime()
            main.post { next() }
            Unit
        }
        if (command is Command.Open && "://" in command.target) c.quick({ actions.link(command.target) }, then)
        else c.start(if (command is Command.Steps) command.steps else listOf(command), then = then)
    }

    private fun notification(): Notification {
        val off = PendingIntent.getService(this, 5, Intent(this, LiveService::class.java).setAction(ACTION_OFF), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_mic).setContentTitle("Plume is listening").setContentText("Tap here or the icon to stop")
            .setContentIntent(off).setOngoing(true).setSilent(true).setShowWhen(false).setColor(0xFFE5484D.toInt()).addAction(0, "Stop", off).build()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        if (instance === this) {
            instance = null
            unregisterReceiver(screenOff)
            WakeService.live(false)
            Log.i(TAG, "live: off")
        }
        onStarted?.invoke()
        scope.cancel()
        engine?.release()
        engine = null
        control?.updateMic()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PlumeAgent"
        private const val CHANNEL = "live"
        private const val ACTION_OFF = "off"
        private const val TICK = 2000L
        private const val IDLE = 10 * 60_000L
        var instance: LiveService? = null; private set
        val on get() = instance != null
        /** Told when the service has the microphone, or has given up. */
        var onStarted: (() -> Unit)? = null

        fun createChannel(c: Context) = c.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Live listening", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
    }
}
