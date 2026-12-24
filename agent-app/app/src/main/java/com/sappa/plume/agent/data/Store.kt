package com.sappa.plume.agent.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Settings, "my words" and the command log. All of it stays in the app's private storage. */
object Store {
    data class Entry(val time: Long, val said: String, val result: String, val understood: Boolean)
    /** Saying [phrase] means [meaning]: another name, a whole command, or a link. */
    data class MyWord(val phrase: String, val meaning: String)
    enum class Speech { AUTO, PHONE, BUILT_IN }

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("agent", Context.MODE_PRIVATE)
        wakeOn = prefs.getBoolean("wakeOn", false)
        wakePhrase = prefs.getString("wakePhrase", DEFAULT_WAKE)!!
        speech = runCatching { Speech.valueOf(prefs.getString("speech", "AUTO")!!) }.getOrDefault(Speech.AUTO)
        language = prefs.getString("language", "en-IN")!!
        voiceConfirm = prefs.getBoolean("voiceConfirm", true)
        micButton = prefs.getBoolean("micButton", true)
        micRight = prefs.getBoolean("micRight", true)
        micHeight = prefs.getFloat("micHeight", 0.6f)
        brainGpu = prefs.getBoolean("brainGpu", false)
        brainTrying = prefs.getBoolean("brainTrying", false)
        words = array("words").map { MyWord(it.getString("p"), it.getString("m")) }
        log = array("log").map { Entry(it.getLong("t"), it.getString("s"), it.getString("r"), it.getBoolean("u")) }
    }

    var wakeOn by mutableStateOf(false); private set
    var wakePhrase by mutableStateOf(DEFAULT_WAKE); private set
    var speech by mutableStateOf(Speech.AUTO); private set
    /** BCP 47 tag for the phone's own recogniser. The built-in one is English only. */
    var language by mutableStateOf("en-IN"); private set
    /** Whether "yes" or "cancel" can be spoken on a confirmation card. */
    var voiceConfirm by mutableStateOf(true); private set
    /** The mic button on top of other apps, and where it was dragged to: which side, and how far down (0..1). */
    var micButton by mutableStateOf(true); private set
    var micRight = true; private set
    var micHeight = 0.6f; private set
    /** Smart mode on the graphics chip: faster on some phones, unsupported on others. */
    var brainGpu by mutableStateOf(false); private set
    /** Set while the graphics chip is starting, so that a crash there is noticed next time. */
    var brainTrying = false; private set
    var words by mutableStateOf(emptyList<MyWord>()); private set
    var log by mutableStateOf(emptyList<Entry>()); private set

    fun updateWakeOn(v: Boolean) { wakeOn = v; prefs.edit().putBoolean("wakeOn", v).apply() }
    fun updateWakePhrase(v: String) { wakePhrase = v; prefs.edit().putString("wakePhrase", v).apply() }
    fun updateSpeech(v: Speech) { speech = v; prefs.edit().putString("speech", v.name).apply() }
    fun updateLanguage(v: String) { language = v; prefs.edit().putString("language", v).apply() }
    fun updateMicButton(v: Boolean) { micButton = v; prefs.edit().putBoolean("micButton", v).apply() }
    fun updateMicPlace(right: Boolean, height: Float) { micRight = right; micHeight = height; prefs.edit().putBoolean("micRight", right).putFloat("micHeight", height).apply() }
    fun updateBrainGpu(v: Boolean) { brainGpu = v; prefs.edit().putBoolean("brainGpu", v).apply() }
    // Written at once: the app may crash right after.
    fun updateBrainTrying(v: Boolean) { brainTrying = v; prefs.edit().putBoolean("brainTrying", v).commit() }
    fun updateVoiceConfirm(v: Boolean) { voiceConfirm = v; prefs.edit().putBoolean("voiceConfirm", v).apply() }

    fun updateWords(v: List<MyWord>) {
        words = v
        save("words", v.map { JSONObject().put("p", it.phrase).put("m", it.meaning) })
    }

    fun addLog(said: String, result: String, understood: Boolean = true) {
        log = (listOf(Entry(System.currentTimeMillis(), said, result, understood)) + log).take(200)
        save("log", log.map { JSONObject().put("t", it.time).put("s", it.said).put("r", it.result).put("u", it.understood) })
    }

    fun clearLog() { log = emptyList(); prefs.edit().remove("log").apply() }

    private fun save(key: String, items: List<JSONObject>) = prefs.edit().putString(key, JSONArray(items).toString()).apply()
    private fun array(key: String): List<JSONObject> = runCatching {
        val a = JSONArray(prefs.getString(key, "[]"))
        List(a.length()) { a.getJSONObject(it) }
    }.getOrDefault(emptyList())

    const val DEFAULT_WAKE = "Hey Plume"
}
