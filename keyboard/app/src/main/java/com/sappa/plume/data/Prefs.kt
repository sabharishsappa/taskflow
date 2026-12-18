package com.sappa.plume.data

import android.content.Context
import android.content.SharedPreferences

/** All user settings live in one SharedPreferences file so the keyboard can read them synchronously. */
class Prefs(context: Context) {
    val sp: SharedPreferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun b(key: String, def: Boolean) = sp.getBoolean(key, def)
    private fun i(key: String, def: Int) = sp.getInt(key, def)
    private fun s(key: String, def: String) = sp.getString(key, def) ?: def

    // Appearance
    val theme get() = s(THEME, "system")
    val keyBorders get() = b(KEY_BORDERS, true)
    val keyHeightPct get() = i(KEY_HEIGHT, 100)
    val numberRow get() = b(NUMBER_ROW, false)
    val symbolHints get() = b(SYMBOL_HINTS, true)
    val showEmojiKey get() = b(EMOJI_KEY, true)
    val oneHanded get() = s(ONE_HANDED, "off")
    /** "rounded", "square" or "round" keys. */
    val keyShape get() = s(KEY_SHAPE, "rounded")
    val keyTextPct get() = i(KEY_TEXT, 100)
    val floating get() = b(FLOATING, false)
    val floatX get() = i(FLOAT_X, 0)
    val floatLift get() = i(FLOAT_LIFT, 24)
    val floatWidthPct get() = i(FLOAT_WIDTH, 88)
    // Custom theme
    val customDark get() = b(CUSTOM_DARK, false)
    val customKey get() = i(CUSTOM_KEY, 0xFFFFFFFF.toInt())
    val customAccent get() = i(CUSTOM_ACCENT, 0xFF4F5BD5.toInt())
    val customBg get() = i(CUSTOM_BG, 0xFFE9ECF2.toInt())
    val bgImage get() = b(BG_IMAGE, false)
    val bgDim get() = i(BG_DIM, 25)
    /** Toolbar buttons, in order. */
    val toolbar get() = s(TOOLBAR, DEFAULT_TOOLBAR).split(',').filter { it.isNotEmpty() }

    // Keys
    val popupOnPress get() = b(POPUP_ON_PRESS, true)
    val longPressMs get() = i(LONG_PRESS_MS, 300)

    // Sound & vibration
    val vibrate get() = b(VIBRATE, true)
    val vibrateStrength get() = i(VIBRATE_STRENGTH, 35)
    val sound get() = b(SOUND, false)
    val soundVolume get() = i(SOUND_VOLUME, 40)

    // Text correction
    val autoCap get() = b(AUTO_CAP, true)
    val suggestions get() = b(SUGGESTIONS, true)
    val nextWord get() = b(NEXT_WORD, true)
    val autoCorrect get() = b(AUTO_CORRECT, true)
    val doubleSpacePeriod get() = b(DOUBLE_SPACE, true)
    val learnWords get() = b(LEARN_WORDS, true)
    val emojiSuggest get() = b(EMOJI_SUGGEST, true)
    /** Typing languages turned on: "en", "hi" (Hindi from English letters), "te" (Telugu from English letters). */
    val languages get() = s(LANGUAGES, "en").split(',').filter { it in setOf("en", "hi", "te") }.ifEmpty { listOf("en") }
    val currentLanguage get() = s(CURRENT_LANG, "en").takeIf { it in languages } ?: languages.first()

    // AI correction
    val aiModel get() = s(AI_MODEL, com.sappa.plume.ai.AiModels.DEFAULT_ID)
    val aiVoiceTidy get() = b(AI_VOICE_TIDY, true)
    val aiCloud get() = b(AI_CLOUD, false)
    /** Which model fixes spoken sentences (and the wand): "phone" or "cloud". */
    val voiceFixer get() = if (aiCloud) "cloud" else "phone"
    val aiProvider get() = com.sappa.plume.ai.CloudProvider.of(s(AI_PROVIDER, "CLAUDE"))
    /** API key for a cloud provider (stored only on this phone). */
    fun cloudKey(p: com.sappa.plume.ai.CloudProvider) = s(if (p == com.sappa.plume.ai.CloudProvider.CLAUDE) AI_CLOUD_KEY else "key_${p.name.lowercase()}", "")
    val aiCloudKey get() = cloudKey(aiProvider)
    val aiCloudModel get() = s("model_${aiProvider.name.lowercase()}", aiProvider.textModel)
    val voiceCloud get() = b(VOICE_CLOUD, false)
    val voiceProvider get() = com.sappa.plume.ai.CloudProvider.of(s(VOICE_PROVIDER, "GEMINI"))
    val voiceRecheck get() = b(VOICE_RECHECK, true)
    val aiFixButton get() = b(AI_FIX_BUTTON, true)

    // Clipboard
    val clipboardHistory get() = b(CLIPBOARD, true)

    // Voice typing
    val voiceEnabled get() = b(VOICE_ENABLED, true)
    val voiceAutoStart get() = b(VOICE_AUTO_START, false)
    val glide get() = b(GLIDE, true)
    /** "offline" = open-source model on the phone, "online" = the phone's speech service. */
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
        const val THEME = "theme"
        const val KEY_BORDERS = "key_borders"
        const val KEY_HEIGHT = "key_height"
        const val NUMBER_ROW = "number_row"
        const val SYMBOL_HINTS = "symbol_hints"
        const val EMOJI_KEY = "emoji_key"
        const val ONE_HANDED = "one_handed"
        const val KEY_SHAPE = "key_shape"
        const val KEY_TEXT = "key_text"
        const val FLOATING = "floating"
        const val FLOAT_X = "float_x"
        const val FLOAT_LIFT = "float_lift"
        const val FLOAT_WIDTH = "float_width"
        const val CUSTOM_DARK = "custom_dark"
        const val CUSTOM_KEY = "custom_key"
        const val CUSTOM_ACCENT = "custom_accent"
        const val CUSTOM_BG = "custom_bg"
        const val BG_IMAGE = "bg_image"
        const val BG_DIM = "bg_dim"
        const val TOOLBAR = "toolbar"
        const val DEFAULT_TOOLBAR = "FIX,CLIPBOARD,TEXT_EDIT,ONE_HANDED,THEMES,SETTINGS,AUTO_MIC"
        const val POPUP_ON_PRESS = "popup_on_press"
        const val LONG_PRESS_MS = "long_press_ms"
        const val VIBRATE = "vibrate"
        const val VIBRATE_STRENGTH = "vibrate_strength"
        const val SOUND = "sound"
        const val SOUND_VOLUME = "sound_volume"
        const val AUTO_CAP = "auto_cap"
        const val SUGGESTIONS = "suggestions"
        const val NEXT_WORD = "next_word"
        const val AUTO_CORRECT = "auto_correct"
        const val DOUBLE_SPACE = "double_space"
        const val LEARN_WORDS = "learn_words"
        const val EMOJI_SUGGEST = "emoji_suggest"
        const val LANGUAGES = "languages"
        const val CURRENT_LANG = "current_lang"
        const val CLIPBOARD = "clipboard_history"
        const val AI_MODEL = "ai_model"
        const val AI_CLOUD = "ai_cloud"
        const val VOICE_FIXER = "voice_fixer"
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
        const val GLIDE = "glide_typing"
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
    }
}
