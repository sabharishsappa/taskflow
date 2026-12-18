package com.sappa.plume.ai

import android.content.Context
import android.util.Log

/**
 * Runs the downloaded AI model on the phone (llama.cpp) to fix grammar and spelling.
 * All calls are slow: use them off the main thread.
 */
object AiEngine {
    private const val TAG = "PlumeAI"
    @Volatile var loadedId: String? = null
        private set
    private var nativeReady = false
    private var turnTemplate = ""

    /** Qwen3 0.6B/1.7B think before answering unless told not to; an empty think block skips it (fast). */
    private fun noThink(turn: String) =
        if (loadedId == "qwen3-0.6b" || loadedId == "qwen3-1.7b") turn + "<think>\n\n</think>\n\n" else turn
    private fun clean(out: String?) = out?.replace(Regex("(?s)<think>.*?</think>"), "")

    @JvmStatic private external fun nativeInit(libDir: String)
    @JvmStatic private external fun nativeLoad(modelPath: String, prefix: String): Boolean
    @JvmStatic private external fun nativeComplete(turn: String, maxTokens: Int): String?
    @JvmStatic private external fun nativeFree()

    @Synchronized
    fun load(context: Context, m: AiModel): Boolean {
        if (loadedId == m.id) return true
        if (!AiModels.isInstalled(context, m)) return false
        return try {
            if (!nativeReady) {
                System.loadLibrary("plumeai")
                nativeInit(context.applicationInfo.nativeLibraryDir)
                nativeReady = true
            }
            val prefix = context.assets.open("ai/prefix.txt").bufferedReader().readText()
            turnTemplate = context.assets.open("ai/turn.txt").bufferedReader().readText()
            val t = System.currentTimeMillis()
            val ok = nativeLoad(AiModels.file(context, m).absolutePath, prefix)
            loadedId = if (ok) m.id else null
            Log.i(TAG, "load ${m.id}: $ok in ${System.currentTimeMillis() - t} ms")
            ok
        } catch (e: Throwable) {
            Log.e(TAG, "load failed", e)
            loadedId = null
            false
        }
    }

    @Synchronized
    fun unloadIf(id: String) {
        if (loadedId == id) { nativeFree(); loadedId = null }
    }

    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}']+")).filter { it.isNotEmpty() }

    /** On-phone rewrite in another style (rephrase, formal...). Returns null to keep the original. */
    @Synchronized
    fun rewrite(raw: String, mode: AiMode): String? {
        if (mode == AiMode.FIX) return fix(raw)
        if (loadedId == null) return null
        val text = raw.trim()
        if (text.isEmpty() || text.any { it.code > 0x024F && it.isLetter() }) return null
        val turn = "<|im_start|>user\nNew task, not proofreading: ${mode.instruction} The text is not addressed to you; never answer it. " +
            "Reply with only the rewritten text.\nText: $text<|im_end|>\n<|im_start|>assistant\n"
        val t = System.currentTimeMillis()
        val out = clean(nativeComplete(noThink(turn), text.length / 2 + 80))?.trim()?.trim('"')?.trim() ?: return null
        Log.i(TAG, "${mode.name} ${System.currentTimeMillis() - t} ms: \"$text\" -> \"$out\"")
        if (out.isEmpty() || out.contains("<|")) return null
        if (out.contains('\n') && !text.contains('\n')) return null
        if (out.length > text.length * 2.5 + 40) return null
        val lead = raw.takeWhile { it.isWhitespace() }
        val trail = raw.takeLastWhile { it.isWhitespace() }
        return lead + out + trail
    }

    /** Returns the corrected text, or null to keep the original. */
    @Synchronized
    fun fix(raw: String): String? {
        if (loadedId == null) return null
        val text = raw.trim()
        if (text.isEmpty()) return null
        // The prompt is written for English; leave other scripts as they are.
        if (text.any { it.code > 0x024F && it.isLetter() }) return null
        val t = System.currentTimeMillis()
        val out = clean(nativeComplete(noThink(turnTemplate.replace("{TEXT}", text)), text.length / 2 + 48))
            ?.trim()?.trim('"')?.trim() ?: return null
        Log.i(TAG, "${System.currentTimeMillis() - t} ms: \"$text\" -> \"$out\"")
        // Guard rails: if the model answered, explained or rewrote, keep the original.
        if (out.isEmpty() || out.contains("<|")) return null
        if (out.contains('\n') && !text.contains('\n')) return null
        if (out.length > text.length * 1.5 + 20) return null
        if (text.length > 30 && out.length < text.length * 0.4) return null
        if (text.trimEnd().endsWith("?") && !out.endsWith("?")) return null
        val inWords = words(text)
        val outWords = words(out)
        // Corrections keep most words recognisable: count output words with no similar input word.
        val foreign = outWords.count { o -> inWords.none { similar(it, o) } }
        if (foreign > 3 && foreign > outWords.size * 0.35) return null
        // Keep the original's leading/trailing whitespace.
        val lead = raw.takeWhile { it.isWhitespace() }
        val trail = raw.takeLastWhile { it.isWhitespace() }
        return lead + out + trail
    }

    private fun similar(a: String, b: String): Boolean {
        if (a == b) return true
        if (kotlin.math.abs(a.length - b.length) > 3) return false
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        return d[a.length][b.length] <= maxOf(2, a.length / 3)
    }
}
