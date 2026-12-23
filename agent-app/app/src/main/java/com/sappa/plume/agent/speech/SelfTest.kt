package com.sappa.plume.agent.speech

import android.content.Context
import com.sappa.plume.agent.data.Store
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Runs both built-in models on a recording that ships with the app, to show that they work here and how hard this phone works. */
object SelfTest {
    data class Result(val wake: Boolean, val wakeLoad: Int, val text: String, val loadMs: Long, val decodeMs: Long, val audioMs: Long)

    fun run(context: Context): Result {
        val all = context.assets.open("test.pcm").use { it.readBytes() }
        val s = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val pcm = FloatArray(s.remaining()) { s[it] / 32768f }

        val d = WakeDetector(context, Store.DEFAULT_WAKE)
        var woke = false
        val cpu0 = android.os.SystemClock.elapsedRealtimeNanos()
        pcm.asList().chunked(BundledEngine.RATE / 10).forEach { if (d.accept(it.toFloatArray())) woke = true }
        val wakeMs = (android.os.SystemClock.elapsedRealtimeNanos() - cpu0) / 1_000_000
        d.release()

        val t0 = android.os.SystemClock.elapsedRealtime()
        val r = BundledEngine.create(context)
        val t1 = android.os.SystemClock.elapsedRealtime()
        val stream = r.createStream("PhonePe/Cricbuzz/WhatsApp")
        stream.acceptWaveform(pcm, BundledEngine.RATE)
        val text = BundledEngine.finish(r, stream)
        val t2 = android.os.SystemClock.elapsedRealtime()
        stream.release(); r.release()
        val audioMs = pcm.size * 1000L / BundledEngine.RATE
        return Result(woke, (wakeMs * 100 / audioMs).toInt(), text, t1 - t0, t2 - t1, audioMs)
    }
}
