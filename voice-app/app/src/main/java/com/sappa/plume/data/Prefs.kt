package com.sappa.plume.data

import android.content.Context
import android.content.SharedPreferences

/** All user settings live in one SharedPreferences file (the same file Plume Keyboard used, so an upgrade keeps them). */
class Prefs(context: Context) {
    val sp: SharedPreferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun b(key: String, def: Boolean) = sp.getBoolean(key, def)
    private fun i(key: String, def: Int) = sp.getInt(key, def)
    private fun s(key: String, def: String) = sp.getString(key, def) ?: def

    // AI correction
    val aiModel get() = s(AI_MODEL, "qwen2.5-1.5b")
    val aiVoiceTidy get() = b(AI_VOICE_TIDY, true)
    val aiCloud get() = b(AI_CLOUD, false)
    val aiProvider get() = com.sappa.plume.ai.CloudProvider.of(s(AI_PROVIDER, "CLAUDE"))
    /** API key for a cloud provider (stored only on this phone). */
    fun cloudKey(p: com.sappa.plume.ai.CloudProvider) = s(if (p == com.sappa.plume.ai.CloudProvider.CLAUDE) AI_CLOUD_KEY else "key_${p.name.lowercase()}", "")
    val aiCloudKey get() = cloudKey(aiProvider)
    val aiCloudModel get() = s("model_${aiProvider.name.lowercase()}", aiProvider.textModel)
    val voiceCloud get() = b(VOICE_CLOUD, false)
    val voiceProvider get() = com.sappa.plume.ai.CloudProvider.of(s(VOICE_PROVIDER, "GEMINI"))
    val voiceRecheck get() = b(VOICE_RECHECK, true)
    val aiFixButton get() = b(AI_FIX_BUTTON, true)

    // Voice typing
    val voiceEnabled get() = b(VOICE_ENABLED, true)
    val voiceAutoStart get() = b(VOICE_AUTO_START, false)
    /** "offline" = open-source model on the phone, "online" = the phone's speech service, "cloud" = cloud voice with your key. */
    val voiceEngine get() = s(VOICE_ENGINE, "offline")
    val voiceModel get() = s(VOICE_MODEL, com.sappa.plume.voice.SpeechModels.DEFAULT_ID)
    val voiceLanguage get() = s(VOICE_LANG, "")
    val voiceLanguage2 get() = s(VOICE_LANG2, "")
    val voicePreferOffline get() = b(VOICE_OFFLINE, false)
    val voiceLivePreview get() = b(VOICE_LIVE, true)
    val voiceSpokenPunctuation get() = b(VOICE_PUNCT, true)
    val voiceAutoPunctuation get() = b(VOICE_AUTO_PUNCT, true)
    val voiceAutoFormat get() = b(VOICE_FORMAT, true)
    val voiceMaskOffensive get() = b(VOICE_MASK, false)
    val voiceContinuous get() = b(VOICE_CONTINUOUS, true)
    val voiceSilenceMs get() = i(VOICE_SILENCE, 2000)
    val voiceHaptics get() = b(VOICE_HAPTIC, true)

    // Floating bubble
    val bubbleOn get() = b(BUBBLE_ON, true)
    /** "typing" = only while a text box is active, "always" = on every screen. */
    val bubbleShow get() = s(BUBBLE_SHOW, "typing")
    val bubbleSize get() = i(BUBBLE_SIZE, 60)
    val bubbleOpacity get() = i(BUBBLE_OPACITY, 100)
    /** "tap" = tap to start and stop, "hold" = hold to talk. */
    val bubbleMode get() = s(BUBBLE_MODE, "tap")
    val bubbleX get() = i(BUBBLE_X, -1)
    val bubbleY get() = i(BUBBLE_Y, -1)
    val bubbleCaption get() = b(BUBBLE_CAPTION, false)
    /** Stop listening after this many seconds without speech (0 = never). */
    val autoStopSec get() = i(AUTO_STOP, 8)
    /** "instant" = type each phrase at once and improve it in place, "improved" = type the improved phrase. */
    val insertMode get() = s(INSERT_MODE, "improved")
    /** "auto", "type" (set the text) or "paste" (through the clipboard). */
    val insertMethod get() = s(INSERT_METHOD, "auto")
    val saveHistory get() = b(SAVE_HISTORY, true)
    val sounds get() = b(SOUNDS, false)

    fun put(key: String, value: Any) {
        val e = sp.edit()
        when (value) {
            is Boolean -> e.putBoolean(key, value)
            is Int -> e.putInt(key, value)
            is String -> e.putString(key, value)
            else -> error("Unsupported pref type")
        }
        e.apply()
    }

    companion object {
        const val FILE = "plume_settings"
        const val AI_MODEL = "ai_model"
        const val AI_CLOUD = "ai_cloud"
        const val AI_CLOUD_KEY = "ai_cloud_key"
        const val AI_CLOUD_MODEL = "ai_cloud_model"
        const val AI_PROVIDER = "ai_provider"
        const val VOICE_CLOUD = "voice_cloud"
        const val VOICE_PROVIDER = "voice_provider"
        const val VOICE_RECHECK = "voice_recheck"
        const val AI_VOICE_TIDY = "ai_voice_polish"
        const val AI_FIX_BUTTON = "ai_fix_button"
        const val VOICE_ENABLED = "voice_enabled"
        const val VOICE_AUTO_START = "voice_auto_start"
        const val VOICE_ENGINE = "voice_engine"
        const val VOICE_MODEL = "voice_model"
        const val VOICE_LANG = "voice_lang"
        const val VOICE_LANG2 = "voice_lang2"
        const val VOICE_OFFLINE = "voice_offline"
        const val VOICE_LIVE = "voice_live"
        const val VOICE_PUNCT = "voice_punct"
        const val VOICE_AUTO_PUNCT = "voice_auto_punct"
        const val VOICE_FORMAT = "voice_format"
        const val VOICE_MASK = "voice_mask"
        const val VOICE_CONTINUOUS = "voice_continuous"
        const val VOICE_SILENCE = "voice_silence"
        const val VOICE_HAPTIC = "voice_haptic"
        const val BUBBLE_ON = "bubble_on"
        const val BUBBLE_SHOW = "bubble_show"
        const val BUBBLE_SIZE = "bubble_size"
        const val BUBBLE_OPACITY = "bubble_opacity"
        const val BUBBLE_MODE = "bubble_mode"
        const val BUBBLE_X = "bubble_x"
        const val BUBBLE_Y = "bubble_y"
        const val BUBBLE_CAPTION = "bubble_caption"
        const val AUTO_STOP = "auto_stop_sec"
        const val INSERT_MODE = "insert_mode"
        const val INSERT_METHOD = "insert_method"
        const val SAVE_HISTORY = "save_history"
        const val SOUNDS = "voice_sounds"
        /** Keys that only describe this phone's screen and are not carried over by import. */
        val LOCAL_ONLY = setOf(BUBBLE_X, BUBBLE_Y, "bubble_reset")
    }
}
