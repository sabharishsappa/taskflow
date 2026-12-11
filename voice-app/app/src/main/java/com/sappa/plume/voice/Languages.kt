package com.sappa.plume.voice

import java.util.Locale

object Languages {
    /** BCP-47 tag to display name. "" means the phone's language. */
    val all: List<Pair<String, String>> = listOf(
        "" to "Phone language",
        "en-US" to "English (US)", "en-IN" to "English (India)", "en-GB" to "English (UK)",
        "en-AU" to "English (Australia)", "en-CA" to "English (Canada)",
        "hi-IN" to "हिन्दी Hindi", "te-IN" to "తెలుగు Telugu", "ta-IN" to "தமிழ் Tamil",
        "kn-IN" to "ಕನ್ನಡ Kannada", "ml-IN" to "മലയാളം Malayalam", "mr-IN" to "मराठी Marathi",
        "bn-IN" to "বাংলা Bengali", "gu-IN" to "ગુજરાતી Gujarati", "pa-IN" to "ਪੰਜਾਬੀ Punjabi",
        "ur-IN" to "اردو Urdu", "es-ES" to "Español", "es-US" to "Español (EE. UU.)",
        "fr-FR" to "Français", "de-DE" to "Deutsch", "it-IT" to "Italiano", "pt-BR" to "Português (Brasil)",
        "nl-NL" to "Nederlands", "ru-RU" to "Русский", "ar-SA" to "العربية", "tr-TR" to "Türkçe",
        "ja-JP" to "日本語", "ko-KR" to "한국어", "zh-CN" to "中文 (简体)", "id-ID" to "Bahasa Indonesia",
    )

    fun name(tag: String): String = all.firstOrNull { it.first == tag }?.second
        ?: Locale.forLanguageTag(tag).displayName

    /** Short label for the voice panel chip. */
    fun chip(tag: String): String {
        if (tag.isEmpty()) {
            val l = Locale.getDefault()
            return l.getDisplayLanguage(l).replaceFirstChar { it.uppercase() } +
                (if (l.country.isNotEmpty()) " (${l.country})" else "")
        }
        return name(tag)
    }
}
