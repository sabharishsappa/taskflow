package com.example

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists the auto-listening and AI clean-up preferences in private SharedPreferences.
 * Everything runs on the phone, so there is no API key or model choice to store.
 */
class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAutoListenEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_LISTEN, true)

    fun setAutoListenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_LISTEN, enabled).apply()
    }

    /** Whether each phrase is tidied up by the offline AI model after it is typed. */
    fun isPolishEnabled(): Boolean = prefs.getBoolean(KEY_POLISH, true)

    fun setPolishEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_POLISH, enabled).apply()
    }

    fun getSpeechModelId(): String =
        prefs.getString(KEY_SPEECH_MODEL, SpeechModels.DEFAULT_ID) ?: SpeechModels.DEFAULT_ID

    fun setSpeechModelId(id: String) {
        prefs.edit().putString(KEY_SPEECH_MODEL, id).apply()
    }

    /** Language for Whisper models: "en", "hi", or "" to detect automatically. */
    fun getWhisperLanguage(): String = prefs.getString(KEY_WHISPER_LANGUAGE, "en") ?: "en"

    fun setWhisperLanguage(language: String) {
        prefs.edit().putString(KEY_WHISPER_LANGUAGE, language).apply()
    }

    companion object {
        private const val PREFS_NAME = "voxtype_prefs"
        private const val KEY_AUTO_LISTEN = "auto_listen_enabled"
        private const val KEY_POLISH = "ai_cleanup_enabled"
        private const val KEY_SPEECH_MODEL = "speech_model_id"
        private const val KEY_WHISPER_LANGUAGE = "whisper_language"

        const val CLEANUP_MODEL_LABEL = "Qwen 2.5 1.5B Instruct"
    }
}
