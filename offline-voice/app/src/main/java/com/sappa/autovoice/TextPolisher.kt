package com.sappa.autovoice

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Offline "clean-up" step (Willow-style): a small language model (Qwen 2.5 1.5B Instruct,
 * running in llama.cpp on the phone) removes fillers and fixes grammar in each phrase.
 */
object TextPolisher {

  private const val TAG = "TextPolisher"
  private const val ASSET = "llm/model.gguf"

  @Volatile var state: String = "AI clean-up not started"
    private set
  @Volatile var isReady = false
    private set
  private var turnTemplate = ""

  @JvmStatic private external fun nativeInit(libDir: String)
  @JvmStatic private external fun nativeLoad(modelPath: String, prefix: String): Boolean
  @JvmStatic private external fun nativeComplete(turn: String, maxTokens: Int): String?
  @JvmStatic private external fun nativeFree()

  /** Slow (copies the model on first run, then loads it). Call off the main thread. */
  @Synchronized
  fun prepare(context: Context, onState: () -> Unit) {
    if (isReady) return
    try {
      val model = copyModel(context, onState)
      state = "Loading AI clean-up model…"
      onState()
      System.loadLibrary("polisher")
      nativeInit(context.applicationInfo.nativeLibraryDir)
      val prefix = context.assets.open("polish/prefix.txt").bufferedReader().readText()
      turnTemplate = context.assets.open("polish/turn.txt").bufferedReader().readText()
      if (!nativeLoad(model.absolutePath, prefix)) error("model failed to load")
      isReady = true
      state = "AI clean-up ready"
    } catch (e: Throwable) {
      Log.e(TAG, "prepare failed", e)
      state = "AI clean-up unavailable: ${e.message}"
    }
    onState()
  }

  /**
   * The model has to be a real file for llama.cpp, so it is copied out of the app once
   * (about 1 GB, takes a little while the first time).
   */
  private fun copyModel(context: Context, onState: () -> Unit): File {
    val target = File(context.filesDir, "model.gguf")
    val size = context.assets.openFd(ASSET).use { it.length }
    if (target.length() == size) return target
    val partial = File(context.filesDir, "model.gguf.part")
    context.assets.open(ASSET).use { input ->
      partial.outputStream().use { output ->
        val buffer = ByteArray(1 shl 20)
        var copied = 0L
        var lastPercent = -1
        while (true) {
          val n = input.read(buffer)
          if (n < 0) break
          output.write(buffer, 0, n)
          copied += n
          val percent = (copied * 100 / size).toInt()
          if (percent != lastPercent && percent % 5 == 0) {
            lastPercent = percent
            state = "Setting up AI clean-up (first run only): $percent%"
            onState()
          }
        }
      }
    }
    if (!partial.renameTo(target)) error("could not save the model")
    return target
  }

  private fun words(text: String): List<String> =
    text.lowercase().split(Regex("[^\\p{L}\\p{N}']+")).filter { it.isNotEmpty() }

  /** Returns the cleaned text, or null to keep what was typed. Call off the main thread. */
  @Synchronized
  fun polish(raw: String): String? {
    if (!isReady) return null
    val start = System.currentTimeMillis()
    val out = nativeComplete(turnTemplate.replace("{TEXT}", raw), raw.length / 2 + 48)
      ?.trim()?.trim('"')?.trim() ?: return null
    Log.i(TAG, "${System.currentTimeMillis() - start} ms: \"$raw\" -> \"$out\"")
    // Guard rails: if the model wandered off (answered, explained, rambled), keep the original.
    if (out.isEmpty() || out.contains("<|") || out.contains('\n')) return null
    if (out.length > raw.length * 1.4 + 20) return null
    if (raw.length > 30 && out.length < raw.length * 0.35) return null
    // A question must stay a question (the model must not answer it).
    if (raw.trimEnd().endsWith("?") && !out.endsWith("?")) return null
    // Clean-up mostly deletes words; too many new words means it answered or rewrote.
    val rawWords = words(raw).toSet()
    val outWords = words(out)
    val newWords = outWords.count { it !in rawWords && it.any { c -> c.isLetter() } }
    if (newWords > 2 && newWords > outWords.size * 0.2) return null
    return out
  }
}
