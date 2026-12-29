package com.sappa.plume.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.sqrt

/**
 * Records 16 kHz mono audio while you speak and cuts it into phrases at your pauses, with a light
 * loudness check (no speech model on the phone). Each finished phrase goes to [onPhrase].
 * The microphone is open only between [start] and [stop].
 */
class Recorder(
    private val pauseMs: () -> Int,
    private val onPhrase: (ShortArray) -> Unit,
    private val onLevel: (Float) -> Unit,
    private val onSpeech: () -> Unit,
    private val onFailure: () -> Unit,
) {
    @Volatile private var running = false
    private var thread: Thread? = null

    val isRunning get() = running

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        thread?.let { if (it.isAlive) runCatching { it.join(600) } }
        running = true
        thread = Thread({ loop() }, "plume-recorder").apply { start() }
    }

    /** Stops listening; the phrase being spoken is still sent. */
    fun stop() { running = false }

    @SuppressLint("MissingPermission")
    private fun loop() {
        val rate = 16000
        val frame = 320 // 20 ms
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, frame * 2 * 10))
        } catch (t: Throwable) { null }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) { running = false; rec?.release(); onFailure(); return }
        try { rec.startRecording() } catch (t: Throwable) { running = false; rec.release(); onFailure(); return }
        if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) { running = false; rec.release(); onFailure(); return }

        val buf = ShortArray(frame)
        val preRoll = 15 // frames (300 ms) kept before speech starts
        val ring = ArrayDeque<ShortArray>()
        var phrase = ShortArray(rate * 4); var len = 0
        var inSpeech = false
        var speechFrames = 0
        var silentFrames = 0
        var floor = 0.004f
        var frames = 0
        var lastLevelAt = 0L
        val maxLen = rate * 28 // cut very long phrases (keeps each request small)

        fun append(a: ShortArray) {
            if (len + a.size > phrase.size) phrase = phrase.copyOf(maxOf(phrase.size * 2, len + a.size))
            System.arraycopy(a, 0, phrase, len, a.size); len += a.size
        }
        fun finish() {
            if (speechFrames >= 12 && len > 0) onPhrase(phrase.copyOf(len)) // at least ~240 ms of speech
            len = 0; inSpeech = false; speechFrames = 0; silentFrames = 0
        }

        try {
            while (running) {
                val n = rec.read(buf, 0, frame)
                if (n <= 0) { if (n < 0) break else continue }
                frames++
                var sum = 0.0
                for (i in 0 until n) { val v = buf[i] / 32768.0; sum += v * v }
                val rms = sqrt(sum / n).toFloat()
                val loud = rms > maxOf(floor * 3.2f, 0.006f)
                if (!loud || frames < 10) floor = if (frames < 10) maxOf(floor * 0.5f + rms * 0.5f, 0.0015f) else floor * 0.97f + rms * 0.03f
                val now = System.currentTimeMillis()
                if (now - lastLevelAt > 100) { lastLevelAt = now; onLevel(((rms - floor) * 18f).coerceIn(0f, 1f)) }

                val copy = buf.copyOf(n)
                if (!inSpeech) {
                    ring.addLast(copy); if (ring.size > preRoll) ring.removeFirst()
                    if (loud && frames > 10) {
                        inSpeech = true; speechFrames = 1; silentFrames = 0
                        ring.forEach { append(it) }; ring.clear()
                        onSpeech()
                    }
                } else {
                    append(copy)
                    if (loud) { speechFrames++; silentFrames = 0; if (speechFrames % 25 == 0) onSpeech() }
                    else silentFrames++
                    if (silentFrames * 20 >= pauseMs() || len >= maxLen) finish()
                }
            }
            if (inSpeech) finish()
        } finally {
            runCatching { rec.stop() }
            rec.release()
            onLevel(0f)
        }
    }
}
