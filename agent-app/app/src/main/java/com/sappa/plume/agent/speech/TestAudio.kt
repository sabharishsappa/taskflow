package com.sappa.plume.agent.speech

import android.content.Context
import com.sappa.plume.agent.BuildConfig
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The emulator used for testing has no working microphone, so the test build plays 16 kHz PCM
 * files into the recording instead. In the app people install, [BuildConfig.TEST_AUDIO] is false
 * and this does nothing.
 */
object TestAudio {
    private var file: File? = null
    private var seen = 0L
    private var pcm = ShortArray(0)
    private var at = 0

    fun init(c: Context) { if (BuildConfig.TEST_AUDIO) file = File(c.getExternalFilesDir(null), "say.pcm") }

    @Synchronized
    fun fill(buf: ShortArray, n: Int) {
        if (!BuildConfig.TEST_AUDIO) return
        val f = file ?: return
        if (at >= pcm.size && f.lastModified() > seen) {
            seen = f.lastModified()
            val s = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            pcm = ShortArray(s.remaining()).also { s.get(it) }
            at = 0
        }
        for (i in 0 until n) buf[i] = if (at < pcm.size) pcm[at++] else ((i * 7919) % 23 - 11).toShort()
    }
}
