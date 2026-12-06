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

    companion object {
        private const val PREFS_NAME = "voxtype_prefs"
        private const val KEY_AUTO_LISTEN = "auto_listen_enabled"
        private const val KEY_POLISH = "ai_cleanup_enabled"

        const val SPEECH_MODEL_LABEL = "Moonshine base (English)"
        const val CLEANUP_MODEL_LABEL = "Qwen 2.5 1.5B Instruct"
    }
}
