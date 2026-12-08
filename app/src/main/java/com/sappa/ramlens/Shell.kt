package com.sappa.ramlens

import java.util.concurrent.TimeUnit

/** Runs a local system command (only `dumpsys`) and streams its output. Nothing leaves the device. */
object Shell {
    class Result(val ok: Boolean, val error: String?)

    fun run(cmd: List<String>, timeoutMs: Long = 10_000, onLine: (String) -> Unit): Result {
        val p = try {
            ProcessBuilder(cmd).redirectErrorStream(true).start()
        } catch (e: Exception) {
            return Result(false, e.message ?: "Could not start ${cmd.first()}")
        }
        val watchdog = Thread {
            try {
                if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) p.destroy()
            } catch (_: InterruptedException) {
            }
        }
        watchdog.isDaemon = true
        watchdog.start()
        var denied: String? = null
        var lines = 0
        try {
            p.inputStream.bufferedReader().useLines { seq ->
                for (l in seq) {
                    lines++
                    if (lines < 5 && (l.contains("Permission Denial") || l.contains("Can't find service"))) denied = l.trim()
                    onLine(l)
                }
            }
        } catch (e: Exception) {
            return Result(false, e.message)
        } finally {
            watchdog.interrupt()
            p.destroy()
        }
        if (denied != null) return Result(false, denied)
        if (lines == 0) return Result(false, "No output")
        return Result(true, null)
    }
}
