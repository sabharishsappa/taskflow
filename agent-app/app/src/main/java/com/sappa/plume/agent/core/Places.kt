package com.sappa.plume.agent.core

/** Well-known websites and Android settings pages, by the names people say. */
object Places {
    const val AI_MODE_URL = "https://www.google.com/search?udm=50"
    val AI_MODE_NAMES = setOf("google ai mode", "ai mode", "google ai model", "ai model", "google ai", "google ai mod", "google a i mode", "google a i model", "google ai models", "google mode")

    /** Site name to address. Names are matched loosely, so "quick buzz" finds Cricbuzz. */
    val sites: Map<String, String> = """
        Cricbuzz=www.cricbuzz.com|ESPN Cricinfo=www.espncricinfo.com|Google=www.google.com|YouTube=m.youtube.com|Gmail=mail.google.com
        Facebook=m.facebook.com|Instagram=www.instagram.com|Twitter=x.com|LinkedIn=www.linkedin.com|Reddit=www.reddit.com|Pinterest=www.pinterest.com
        Quora=www.quora.com|Wikipedia=en.m.wikipedia.org|Telugu Wikipedia=te.m.wikipedia.org|GitHub=github.com|Stack Overflow=stackoverflow.com
        Amazon=www.amazon.in|Flipkart=www.flipkart.com|Myntra=www.myntra.com|Meesho=www.meesho.com|Ajio=www.ajio.com|Nykaa=www.nykaa.com
        Swiggy=www.swiggy.com|Zomato=www.zomato.com|Blinkit=blinkit.com|BigBasket=www.bigbasket.com|Zepto=www.zeptonow.com
        IRCTC=www.irctc.co.in|RedBus=www.redbus.in|MakeMyTrip=www.makemytrip.com|Goibibo=www.goibibo.com|BookMyShow=in.bookmyshow.com
        Eenadu=www.eenadu.net|Sakshi=www.sakshi.com|Andhra Jyothy=www.andhrajyothy.com|TV9 Telugu=tv9telugu.com|NTV Telugu=ntvtelugu.com|Great Andhra=www.greatandhra.com
        NDTV=www.ndtv.com|Times of India=timesofindia.indiatimes.com|The Hindu=www.thehindu.com|Hindustan Times=www.hindustantimes.com|Moneycontrol=www.moneycontrol.com
        Google News=news.google.com|Google Maps=maps.google.com|Google Drive=drive.google.com|Google Translate=translate.google.com|Google Photos=photos.google.com
        Gemini=gemini.google.com|ChatGPT=chatgpt.com|Claude=claude.ai|Perplexity=www.perplexity.ai
        Netflix=www.netflix.com|Hotstar=www.hotstar.com|Prime Video=www.primevideo.com|Spotify=open.spotify.com|JioSaavn=www.jiosaavn.com|Gaana=gaana.com
        DigiLocker=www.digilocker.gov.in|UIDAI Aadhaar=uidai.gov.in|MeeSeva=ts.meeseva.telangana.gov.in|Income Tax=www.incometax.gov.in|EPFO=www.epfindia.gov.in
        Naukri=www.naukri.com|Indeed=in.indeed.com|OLX=www.olx.in|Justdial=www.justdial.com|W3Schools=www.w3schools.com|Speedtest=www.speedtest.net
    """.trimIndent().split('\n', '|').filter { '=' in it }.associate { it.substringBefore('=').trim() to "https://" + it.substringAfter('=').trim() }

    class SettingsPage(val label: String, val action: String, vararg val names: String)

    val settings = listOf(
        SettingsPage("Settings", "android.settings.SETTINGS", "settings", "setting", "phone settings", "main settings", "android settings", "system settings"),
        SettingsPage("Wi-Fi settings", "android.settings.WIFI_SETTINGS", "wifi", "wi fi", "wireless"),
        SettingsPage("Bluetooth settings", "android.settings.BLUETOOTH_SETTINGS", "bluetooth", "blue tooth"),
        SettingsPage("Mobile network settings", "android.settings.NETWORK_OPERATOR_SETTINGS", "mobile network", "sim", "sim card", "network"),
        SettingsPage("Data usage", "android.settings.DATA_USAGE_SETTINGS", "data usage", "mobile data", "data"),
        SettingsPage("Aeroplane mode", "android.settings.AIRPLANE_MODE_SETTINGS", "airplane mode", "aeroplane mode", "flight mode", "airplane"),
        SettingsPage("Hotspot settings", "android.settings.TETHER_SETTINGS", "hotspot", "hot spot", "tethering"),
        SettingsPage("Location settings", "android.settings.LOCATION_SOURCE_SETTINGS", "location", "gps"),
        SettingsPage("Display settings", "android.settings.DISPLAY_SETTINGS", "display", "brightness", "screen", "dark mode"),
        SettingsPage("Sound settings", "android.settings.SOUND_SETTINGS", "sound", "volume", "ringtone", "audio"),
        SettingsPage("Battery settings", "android.intent.action.POWER_USAGE_SUMMARY", "battery", "battery usage", "power"),
        SettingsPage("Battery saver", "android.settings.BATTERY_SAVER_SETTINGS", "battery saver", "power saver", "power saving"),
        SettingsPage("Storage settings", "android.settings.INTERNAL_STORAGE_SETTINGS", "storage", "memory"),
        SettingsPage("Apps list", "android.settings.APPLICATION_SETTINGS", "apps", "app", "applications", "installed apps"),
        SettingsPage("Notification settings", "android.settings.NOTIFICATION_SETTINGS", "notification", "notifications"),
        SettingsPage("Language settings", "android.settings.LOCALE_SETTINGS", "language", "languages"),
        SettingsPage("Keyboard settings", "android.settings.INPUT_METHOD_SETTINGS", "keyboard", "keyboards"),
        SettingsPage("Date and time settings", "android.settings.DATE_SETTINGS", "date", "time", "date and time"),
        SettingsPage("Security settings", "android.settings.SECURITY_SETTINGS", "security", "fingerprint", "screen lock", "lock screen"),
        SettingsPage("Privacy settings", "android.settings.PRIVACY_SETTINGS", "privacy"),
        SettingsPage("Accessibility settings", "android.settings.ACCESSIBILITY_SETTINGS", "accessibility"),
        SettingsPage("Accounts", "android.settings.SYNC_SETTINGS", "accounts", "account", "sync"),
        SettingsPage("NFC settings", "android.settings.NFC_SETTINGS", "nfc"),
        SettingsPage("Developer options", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS", "developer", "developer options"),
        SettingsPage("Default apps", "android.settings.MANAGE_DEFAULT_APPS_SETTINGS", "default apps", "default app"),
        SettingsPage("Do not disturb", "android.settings.ZEN_MODE_PRIORITY_SETTINGS", "do not disturb", "dnd"),
        SettingsPage("About phone", "android.settings.DEVICE_INFO_SETTINGS", "about phone", "about", "software update", "system update", "phone info"),
        SettingsPage("Cast settings", "android.settings.CAST_SETTINGS", "cast", "screen cast"),
        SettingsPage("Wallpaper", "android.intent.action.SET_WALLPAPER", "wallpaper"),
    )

    /** How speech recognisers tend to write app names they don't know. Keyed by the app's name in lower case. */
    val heardAs: Map<String, List<String>> = mapOf(
        "phonepe" to listOf("phone pay", "phone pe", "phone based", "phone bay", "phone page", "phone paid", "phone pai", "fone pay", "ponpe"),
        "cricbuzz" to listOf("quick buzz", "cricket buzz", "crick bus", "crick buzz", "risbuzz"),
        "whatsapp" to listOf("whats up", "whats app", "what sap"),
        "whatsapp business" to listOf("business whatsapp", "whats app business"),
        "youtube" to listOf("you tube", "u tube", "yutyub"),
        "google pay" to listOf("gpay", "g pay", "google bay"),
        "gpay" to listOf("google pay", "g pay"),
        "paytm" to listOf("pay tm", "pay t m", "patym"),
        "swiggy" to listOf("sweegy", "swigi", "swiggie", "squiggy"),
        "zomato" to listOf("tomato", "somato"),
        "jiohotstar" to listOf("hotstar", "hot star", "jio hotstar"),
        "blinkit" to listOf("blink it", "blanket"),
        "zepto" to listOf("septo", "zep to"),
        "play store" to listOf("google play", "google play store", "playstore"),
        "phone" to listOf("dialer", "dialler"),
        "messages" to listOf("sms", "message"),
        "clock" to listOf("alarm", "alarms"),
        "photos" to listOf("gallery", "google photos"),
        "camera" to listOf("cam"),
        "x" to listOf("twitter"),
        "irctc rail connect" to listOf("irctc", "i r c t c"),
    )

    /** Words that mean the same thing when they name a place inside an app. */
    private val same = listOf(
        setOf("scan", "scanner", "scaner", "qr", "qrcode", "scanqr", "scanning"),
        setOf("pay", "payment", "payments", "send", "transfer"),
        setOf("new", "compose", "create", "add", "write"),
        setOf("search", "find", "explore"),
        setOf("history", "transactions", "passbook", "activity"),
        setOf("chat", "message", "messages", "chats", "dm"),
        setOf("photo", "picture", "selfie", "camera"),
        setOf("song", "songs", "music"),
        setOf("incognito", "private"),
        setOf("video", "videos"),
        setOf("order", "orders"),
    )
    private val filler = setOf("the", "a", "an", "page", "screen", "code", "tab", "my", "option", "section", "in", "of", "and", "to", "for", "on")

    fun isScan(place: String) = Text.norm(place).split(' ').any { it in same[0] }

    /** 0 to 1: does an app's own shortcut [label] name the [spoken] place? */
    fun placeScore(spoken: String, label: String): Double {
        val said = Text.norm(spoken).split(' ').filter { it.isNotEmpty() && it !in filler }
        val has = Text.norm(label.replace(Regex("([a-z])([A-Z])"), "$1 $2").replace('_', ' ')).split(' ').filter { it.isNotEmpty() && it !in filler }
        if (said.isEmpty() || has.isEmpty()) return 0.0
        fun alike(a: String, b: String) = when {
            a == b -> 1.0
            same.any { a in it && b in it } -> 0.95
            else -> Text.similarity(a, b).takeIf { it >= 0.8 } ?: 0.0
        }
        val hit = said.sumOf { s -> has.maxOf { alike(s, it) } } / said.size
        // Of two labels that both fit, the one with fewer other words wins.
        val extra = has.count { h -> said.none { alike(it, h) > 0 } }
        return hit * (1 - 0.04 * extra.coerceAtMost(5))
    }
}
