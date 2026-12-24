package com.sappa.plume.agent.assistant

import android.Manifest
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
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sappa.plume.agent.R
import com.sappa.plume.agent.data.Store
import com.sappa.plume.agent.speech.BundledEngine
import com.sappa.plume.agent.speech.TestAudio
import com.sappa.plume.agent.speech.WakeDetector
import com.sappa.plume.agent.ui.AgentActivity
import com.sappa.plume.agent.ui.HomeActivity
import kotlin.concurrent.thread

/**
 * Listens for the wake phrase with the small detector. The microphone is let go whenever the screen
 * is off or locked, battery saver is on, a call is going on, or another app is recording.
 */
class WakeService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var audio: AudioManager
    @Volatile private var run = 0
    private var worker: Thread? = null
    @Volatile private var session = 0

    private val changes = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = update() }
    private val recordings = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) = update()
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
        ContextCompat.registerReceiver(this, changes, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }, ContextCompat.RECEIVER_EXPORTED)
        audio.registerAudioRecordingCallback(recordings, main)
        instance = this
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(this, 1, notification("Say \"${Store.wakePhrase}\""), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } catch (e: Exception) {
            // Android refuses the microphone to a service it restarted while the app was in the background.
            Log.w(TAG, "Wake phrase could not start", e)
            status = "Android didn't allow it to start. Open Plume Agent once"
            stopSelf()
            return START_NOT_STICKY
        }
        if (i?.action == ACTION_OFF) { Store.updateWakeOn(false); stopSelf(); return START_NOT_STICKY }
        stopListening()
        update()
        return START_STICKY
    }

    /** Null when it may listen, otherwise why not. */
    private fun blocked(): String? {
        val power = getSystemService(PowerManager::class.java)
        return when {
            !power.isInteractive -> "Paused while the screen is off"
            getSystemService(KeyguardManager::class.java).isKeyguardLocked -> "Paused while the phone is locked"
            power.isPowerSaveMode -> "Paused by battery saver"
            sheetOpen || liveOn -> "Paused while you are speaking a command"
            audio.mode != AudioManager.MODE_NORMAL -> "Paused during a call"
            audio.activeRecordingConfigurations.any { it.clientAudioSessionId != session } -> "Paused while another app uses the microphone"
            else -> null
        }
    }

    private fun update() {
        main.removeCallbacks(retry)
        val why = blocked()
        if (why == null) startListening() else {
            stopListening()
            // Leaving a call or unlocking isn't always announced, so look again now and then while the screen is on.
            if (getSystemService(PowerManager::class.java).isInteractive && !sheetOpen && !liveOn) main.postDelayed(retry, 3000)
        }
        show(why ?: "Listening for \"${Store.wakePhrase}\"")
    }

    private val retry = Runnable { update() }

    private fun show(text: String) {
        if (text == status) return
        status = text
        Log.i(TAG, "wake: $text")
        getSystemService(NotificationManager::class.java).notify(1, notification(text))
    }

    private fun stopListening() { run++; session = 0 }

    private fun startListening() {
        if (session != 0) return
        val record: AudioRecord = BundledEngine.openMic() ?: run { main.postDelayed(retry, 5000); return }
        session = record.audioSessionId
        val my = ++run
        val before = worker
        worker = thread(name = "agent-wake") {
            before?.join()
            var detector: WakeDetector? = null
            try {
                detector = WakeDetector(this, Store.wakePhrase)
                record.startRecording()
                val buf = ShortArray(BundledEngine.RATE / 10)
                var chunks = 0
                while (run == my) {
                    // Android doesn't announce the start of a call to this app, so look every two seconds.
                    if (++chunks % 20 == 0 && audio.mode != AudioManager.MODE_NORMAL) main.post { update() }
                    val n = record.read(buf, 0, buf.size)
                    if (n <= 0) { if (n < 0) break else continue }
                    TestAudio.fill(buf, n)
                    if (detector.accept(FloatArray(n) { buf[it] / 32768f })) { main.post { if (run == my) woken() }; break }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Wake detector failed", e)
                main.post { show("Can't listen for \"${Store.wakePhrase}\". Try another phrase") }
            } finally {
                runCatching { record.stop() }
                record.release()
                detector?.let { Log.i(TAG, "wake: heard ${it.heard / 16000}s, checked ${it.decoded / 16000}s"); it.release() }
            }
        }
    }

    private fun woken() {
        Log.i(TAG, "wake: phrase heard")
        stopListening()
        runCatching { getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE)) }
        AgentInteractionService.wake()
        // If the sheet doesn't come up for some reason, go back to listening.
        main.postDelayed({ update() }, 2500)
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val speak = PendingIntent.getActivity(this, 2, AgentActivity.intent(this), PendingIntent.FLAG_IMMUTABLE)
        val off = PendingIntent.getService(this, 3, Intent(this, WakeService::class.java).setAction(ACTION_OFF), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_mic).setContentTitle("Plume Agent").setContentText(text)
            .setContentIntent(open).setOngoing(true).setSilent(true).setShowWhen(false).setColor(0xFF4F5BD5.toInt())
            .addAction(0, "Speak now", speak).addAction(0, "Turn off", off).build()
    }

    override fun onDestroy() {
        instance = null
        stopListening()
        main.removeCallbacksAndMessages(null)
        unregisterReceiver(changes)
        audio.unregisterAudioRecordingCallback(recordings)
        status = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PlumeAgent"
        private const val CHANNEL = "wake"
        private const val ACTION_OFF = "off"
        private var instance: WakeService? = null
        private var sheetOpen = false
        private var liveOn = false

        /** What the wake phrase is doing now; null when it is off. */
        var status by mutableStateOf<String?>(null); private set

        fun createChannel(c: Context) = c.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Wake phrase", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })

        /** Starts, restarts or stops the service to match the settings. */
        fun sync(c: Context) {
            val i = Intent(c, WakeService::class.java)
            val mic = ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (Store.wakeOn && mic && AgentInteractionService.isAssistant(c)) {
                try { ContextCompat.startForegroundService(c, i) } catch (e: Exception) { Log.w(TAG, "Wake service not started", e) }
            } else c.stopService(i)
        }

        /** The listening sheet needs the microphone for itself. */
        fun sheet(open: Boolean) { sheetOpen = open; instance?.update() }

        /** Live listening hears everything already. */
        fun live(on: Boolean) { liveOn = on; instance?.update() }
    }
}
