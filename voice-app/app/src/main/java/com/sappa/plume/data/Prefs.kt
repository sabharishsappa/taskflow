package com.sappa.plume.data

import android.content.Context
import android.content.SharedPreferences
import com.sappa.plume.ai.Provider

/** All settings, in one small file. API keys stay on this phone (and in your export, if you choose). */
class Prefs(context: Context) {
    val sp: SharedPreferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun b(key: String, def: Boolean) = sp.getBoolean(key, def)
    private fun i(key: String, def: Int) = sp.getInt(key, def)
    private fun s(key: String, def: String) = sp.getString(key, def) ?: def

    val bubbleOn get() = b(BUBBLE_ON, true)
    val bubbleSize get() = i(BUBBLE_SIZE, 40)
    val bubbleX get() = i(BUBBLE_X, -1)
    val bubbleY get() = i(BUBBLE_Y, -1)

    /** Speech to text. */
    val sttProvider get() = Provider.of(s(STT_PROVIDER, Provider.GROQ.name), Provider.GROQ).takeIf { it.sttModel != null } ?: Provider.GROQ
    fun sttModel(p: Provider = sttProvider) = s("stt_model_${p.id}", "").ifBlank { p.sttModel.orEmpty() }

    /** AI formatting after speech to text. */
    val formatOn get() = b(FORMAT_ON, true)
    /** "same" = the speech provider (when it can), or a named provider. */
    val formatProvider: Provider get() {
        val v = s(FORMAT_PROVIDER, "same")
        return if (v == "same") sttProvider else Provider.of(v, sttProvider)
    }
    fun textModel(p: Provider) = s("text_model_${p.id}", "").ifBlank { p.textModel }

    fun key(p: Provider) = s(p.keyPref, "").trim()

    /** "" = detect automatically, or a language code such as "te" or "en". */
    val language get() = s(LANGUAGE, "")
    /** How Telugu (and other Indian languages) are written: "native" script or "latin" letters. */
    val script get() = s(SCRIPT, "native")
    /** Pause (ms) that ends a phrase and sends it. */
    val pauseMs get() = i(PAUSE_MS, 900)
    /** Stop listening after this many seconds of silence (0 = never). */
    val autoStopSec get() = i(AUTO_STOP, 20)
    val haptics get() = b(HAPTICS, true)
    val insertMethod get() = s(INSERT_METHOD, "auto")
    val saveHistory get() = b(SAVE_HISTORY, true)
    /** Words the speech API should know (names, terms), comma separated. */
    val vocabulary get() = s(VOCABULARY, "")

    fun put(key: String, value: Any) {
        val e = sp.edit()
        when (value) {
            is Boolean -> e.putBoolean(key, value)
            is Int -> e.putInt(key, value)
            is Long -> e.putLong(key, value)
            else -> e.putString(key, value.toString())
        }
        e.apply()
    }

    companion object {
        const val FILE = "plume_settings"
        const val BUBBLE_ON = "bubble_on"
        const val BUBBLE_SIZE = "bubble_size"
        const val BUBBLE_X = "bubble_x"
        const val BUBBLE_Y = "bubble_y"
        const val STT_PROVIDER = "stt_provider"
        const val FORMAT_ON = "format_on"
        const val FORMAT_PROVIDER = "format_provider"
        const val LANGUAGE = "language"
        const val SCRIPT = "script"
        const val PAUSE_MS = "pause_ms"
        const val AUTO_STOP = "auto_stop_sec"
        const val HAPTICS = "voice_haptic"
        const val INSERT_METHOD = "insert_method"
        const val SAVE_HISTORY = "save_history"
        const val VOCABULARY = "vocabulary"
        /** Not exported: they belong to this phone's screen. */
        val LOCAL_ONLY = setOf(BUBBLE_X, BUBBLE_Y)
    }
}
