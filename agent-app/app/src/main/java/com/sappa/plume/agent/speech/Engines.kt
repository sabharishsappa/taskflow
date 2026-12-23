package com.sappa.plume.agent.speech

import android.content.Context
import android.os.Build
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.SpeechRecognizer
import com.sappa.plume.agent.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Picks the recogniser. Every choice here runs on the phone. */
object Engines {
    /** What the phone's own on-device recogniser can do. */
    data class PhoneSupport(
        val available: Boolean,
        /** Null on Android 12, which can't list them. */
        val installed: List<String>?,
        val downloadable: List<String>,
    )

    /** Set when the phone's recogniser said it lacks the language, so it isn't tried again until the app restarts. */
    private val missing = mutableSetOf<String>()
    fun markMissing(language: String) { missing += language }

    suspend fun phoneSupport(context: Context): PhoneSupport = withContext(Dispatchers.Main) {
        if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return@withContext PhoneSupport(false, null, emptyList())
        if (Build.VERSION.SDK_INT < 33) return@withContext PhoneSupport(true, null, emptyList())
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        try {
            withTimeoutOrNull(2500) {
                suspendCancellableCoroutine { c ->
                    r.checkRecognitionSupport(PhoneEngine.intent(Store.language), context.mainExecutor, object : RecognitionSupportCallback {
                        override fun onSupportResult(s: RecognitionSupport) {
                            if (c.isActive) c.resume(PhoneSupport(true, s.installedOnDeviceLanguages, s.supportedOnDeviceLanguages))
                        }
                        override fun onError(error: Int) { if (c.isActive) c.resume(PhoneSupport(true, emptyList(), emptyList())) }
                    })
                }
            } ?: PhoneSupport(true, emptyList(), emptyList())
        } finally { r.destroy() }
    }

    /** The installed language to use for [wanted]: the same one, or another kind of the same language. */
    fun installedFor(wanted: String, s: PhoneSupport): String? {
        if (!s.available) return null
        val list = s.installed ?: return wanted
        fun base(t: String) = t.substringBefore('-').substringBefore('_').lowercase()
        return list.firstOrNull { it.replace('_', '-').equals(wanted, true) } ?: list.firstOrNull { base(it) == base(wanted) }
    }

    /** Null only when the user insists on the phone's recogniser and it can't be used. */
    suspend fun pick(context: Context, names: List<String>, language: String = Store.language, choice: Store.Speech = Store.speech): SpeechEngine? {
        if (choice != Store.Speech.BUILT_IN && Build.VERSION.SDK_INT >= 31 && language !in missing) {
            val use = installedFor(language, phoneSupport(context))
            if (use != null) return withContext(Dispatchers.Main) { PhoneEngine(context, use, names) }
        }
        return if (choice == Store.Speech.PHONE) null else BundledEngine(context, names)
    }

    /** Asks the phone's speech service to fetch a language for offline use. Android shows its own prompt or progress. */
    fun download(context: Context, language: String) {
        if (Build.VERSION.SDK_INT < 33) return
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        r.triggerModelDownload(PhoneEngine.intent(language))
        android.os.Handler(context.mainLooper).postDelayed({ r.destroy() }, 5000)
    }
}
