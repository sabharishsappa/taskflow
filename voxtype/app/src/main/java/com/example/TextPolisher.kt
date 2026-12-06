package com.example

import android.content.Context
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Offline "clean-up" step (Willow-style): a small language model (Qwen 2.5 1.5B Instruct,
 * running in llama.cpp on the phone) removes fillers and fixes grammar in each phrase.
 */
object TextPolisher {

  private const val TAG = "TextPolisher"
  private const val ASSET = "llm/model.gguf"

  /**
   * The model is not inside the APK (a 1.3 GB APK won't install on many phones), so it is
   * downloaded once and kept on the phone. After that everything runs offline.
   */
  const val MODEL_URL =
    "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf"
  const val MODEL_SIZE = 1_117_320_736L

  /** True when the model file still has to be downloaded. */
  @Volatile var needsDownload = false
    private set
  @Volatile var isDownloading = false
    private set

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
      val model = copyModel(context, onState) ?: run {
        needsDownload = true
        state = "AI clean-up model not downloaded yet (1.1 GB, one time)"
        onState()
        return
      }
      needsDownload = false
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
  private fun copyModel(context: Context, onState: () -> Unit): File? {
    val target = File(context.filesDir, "model.gguf")
    if (target.length() == MODEL_SIZE) return target
    val size = try {
      context.assets.openFd(ASSET).use { it.length }
    } catch (e: java.io.IOException) {
      return null // not bundled in this build: download it instead
    }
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

  /** Downloads the model once (resumes if interrupted), then loads it. Call off the main thread. */
  fun download(context: Context, onState: () -> Unit) {
    if (isDownloading || isReady) return
    isDownloading = true
    val target = File(context.filesDir, "model.gguf")
    val partial = File(context.filesDir, "model.gguf.download")
    try {
      if (target.length() != MODEL_SIZE) {
        var have = partial.length()
        if (have > MODEL_SIZE) {
          partial.delete()
          have = 0
        }
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
          instanceFollowRedirects = true
          connectTimeout = 20_000
          readTimeout = 60_000
          if (have > 0) setRequestProperty("Range", "bytes=$have-")
        }
        val code = connection.responseCode
        if (code !in listOf(200, 206)) error("download failed (HTTP $code)")
        if (code == 200) have = 0 // server ignored the resume request; start over
        connection.inputStream.use { input ->
          java.io.FileOutputStream(partial, have > 0).use { output ->
            val buffer = ByteArray(1 shl 16)
            var lastPercent = -1
            while (true) {
              val n = input.read(buffer)
              if (n < 0) break
              output.write(buffer, 0, n)
              have += n
              val percent = (have * 100 / MODEL_SIZE).toInt()
              if (percent != lastPercent) {
                lastPercent = percent
                state = "Downloading AI clean-up model: $percent% (keep the app open)"
                onState()
              }
            }
          }
        }
        connection.disconnect()
        if (partial.length() != MODEL_SIZE) error("download incomplete, tap Download to resume")
        if (!partial.renameTo(target)) error("could not save the model")
      }
      isDownloading = false
      prepare(context, onState)
    } catch (e: Throwable) {
      Log.e(TAG, "download failed", e)
      state = "AI clean-up download stopped: ${e.message}"
      onState()
    } finally {
      isDownloading = false
    }
  }

  /** Returns the cleaned text, or null to keep what was typed. Call off the main thread. */
  @Synchronized
  fun polish(raw: String): String? {
    if (!isReady) return null
    // The clean-up prompt is English-only; leave Hindi and other scripts as dictated.
    if (raw.any { it.code > 0x024F && it.isLetter() }) return null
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
