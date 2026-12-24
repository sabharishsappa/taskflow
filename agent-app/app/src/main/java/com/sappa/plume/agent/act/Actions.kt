package com.sappa.plume.agent.act

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.app.SearchManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.PhoneNumberUtils
import android.telephony.SmsManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.sappa.plume.agent.core.App
import com.sappa.plume.agent.core.Command
import com.sappa.plume.agent.core.MediaKey
import com.sappa.plume.agent.core.OpenResolver
import com.sappa.plume.agent.core.Target
import com.sappa.plume.agent.core.Text

/** Carries out commands. Each function returns what to tell the user; [Result.done] false means it didn't happen. */
class Actions(private val context: Context, private val apps: Apps) {
    data class Result(val done: Boolean, val text: String)

    private fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    private fun enc(s: String) = Uri.encode(s)
    private fun view(url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))

    // ---- Calls and messages: only ever called after the user confirmed ----

    fun call(name: String, number: String): Result {
        val uri = Uri.fromParts("tel", number, null)
        @Suppress("DEPRECATION")
        val direct = has(Manifest.permission.CALL_PHONE) && !PhoneNumberUtils.isEmergencyNumber(number)
        // Android lets only the phone app itself place emergency calls, so those open the dialler.
        return if (direct && apps.start(Intent(Intent.ACTION_CALL, uri))) Result(true, "Calling $name")
        else if (apps.start(Intent(Intent.ACTION_DIAL, uri))) Result(true, "Opened the dialler with $name's number. Press call there")
        else Result(false, "This phone has no app that can make calls")
    }

    fun canSendSms() = has(Manifest.permission.SEND_SMS) && context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /** Sends in the background; [onSent] reports whether the phone really sent it. */
    fun sendSms(number: String, text: String, onSent: (Boolean) -> Unit) {
        val action = context.packageName + ".SMS_SENT." + System.nanoTime()
        val sms = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
        val parts = sms.divideMessage(text)
        var left = parts.size
        var ok = true
        ContextCompat.registerReceiver(context.applicationContext, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (resultCode != Activity.RESULT_OK) ok = false
                if (--left == 0) { c.unregisterReceiver(this); onSent(ok) }
            }
        }, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        val sent = parts.indices.map {
            PendingIntent.getBroadcast(context, it, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        }
        sms.sendMultipartTextMessage(number, null, parts, ArrayList(sent), null)
    }

    fun smsDraft(name: String, number: String, text: String): Result =
        if (apps.start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", text))) Result(true, "Message to $name is ready. Press Send there")
        else Result(false, "This phone has no messages app")

    fun whatsAppDraft(name: String, number: String, text: String): Result {
        val i = view("https://wa.me/${Contacts.international(context, number)}?text=${enc(text)}")
        val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { apps.installed(it) } ?: return Result(false, "WhatsApp isn't installed")
        return if (apps.start(i.setPackage(pkg))) Result(true, "WhatsApp message to $name is ready. Press Send there") else Result(false, "WhatsApp didn't open")
    }

    // ---- Open anything ----

    fun open(t: Target): Result = when (t) {
        is Target.OpenApp -> ok(apps.open(t.app), "Opened ${t.app.label}", "${t.app.label} didn't open")
        is Target.OpenPlace -> if (apps.open(t.place)) Result(true, "Opened ${t.place.label} in ${t.place.appLabel}")
            else Result(apps.open(App(t.place.appLabel, t.place.pkg)), "Opened ${t.place.appLabel}. It didn't let me go straight to ${t.place.label}")
        is Target.AppOnly -> ok(apps.open(t.app), "Opened ${t.app.label}. It has no direct way in to \"${t.missing}\"", "${t.app.label} didn't open")
        is Target.OpenSettings -> ok(apps.start(Intent(t.page.action)) || apps.start(Intent(Settings.ACTION_SETTINGS)), "Opened ${t.page.label}", "Settings didn't open")
        is Target.AppInfo -> ok(apps.start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", t.app.pkg, null))), "Opened the settings page for ${t.app.label}", "Settings didn't open")
        is Target.Website -> web(t.url, t.label, t.browser)
        is Target.WebSearch -> web("https://www.google.com/search?q=" + enc(t.query), "a search for \"${t.query}\"", t.browser)
        is Target.Choose, is Target.NotFound -> Result(false, "")
    }

    private fun ok(done: Boolean, yes: String, no: String) = Result(done, if (done) yes else no)

    private fun web(url: String, label: String, browser: String?): Result {
        if (browser != null) {
            val pkg = BROWSERS.entries.firstOrNull { (name, _) -> Text.similarity(name, browser) >= 0.8 }?.value?.firstOrNull { apps.installed(it) }
                ?: OpenResolver(apps.all) { emptyList() }.apps(browser).firstOrNull()?.item?.pkg
            if (pkg != null && apps.start(view(url).setPackage(pkg))) return Result(true, "Opened $label in ${apps.all.firstOrNull { it.pkg == pkg }?.label ?: browser}")
            return if (apps.start(browserIntent(url))) Result(true, "$browser isn't on this phone, so I opened $label in your usual browser") else Result(false, "No browser found")
        }
        return if (apps.start(browserIntent(url)) || apps.start(view(url))) Result(true, "Opened $label") else Result(false, "No browser found")
    }

    /** A website was asked for, so open the browser even when an app would claim the link. */
    private fun browserIntent(url: String): Intent {
        return view(url).apply { browserPackage()?.let { setPackage(it) } }
    }

    private fun browserPackage(): String? {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return context.packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" }
    }

    fun link(uri: String): Result = ok(apps.start(view(uri)), "Opened $uri", "No app on this phone opens $uri")

    // ---- Search and play ----

    fun search(c: Command.Search): Result {
        val q = c.query
        val app = c.app ?: return web("https://www.google.com/search?q=" + enc(q), "a search for \"$q\"", null)
        val name = Text.norm(app).replace(" ", "")
        fun yes(where: String) = Result(true, "Searched $where for \"$q\"")
        when {
            name in setOf("youtube", "yt") || Text.similarity(app, "youtube") > 0.8 -> return youtube(q)
            "play" in name && "store" in name || name == "googleplay" -> if (apps.start(view("market://search?q=" + enc(q)))) return yes("the Play Store")
            "map" in name -> if (apps.start(view("geo:0,0?q=" + enc(q)))) return yes("Maps")
            name == "spotify" -> if (apps.start(view("spotify:search:" + enc(q)))) return yes("Spotify")
            name == "amazon" -> if (apps.start(view("https://www.amazon.in/s?k=" + enc(q)))) return yes("Amazon")
            name == "flipkart" -> if (apps.start(view("https://www.flipkart.com/search?q=" + enc(q)))) return yes("Flipkart")
            name in setOf("chrome", "firefox", "brave", "edge", "opera") -> return web("https://www.google.com/search?q=" + enc(q), "a search for \"$q\"", app)
            name in setOf("google", "web", "theweb", "internet") -> return search(c.copy(app = null))
        }
        val found = OpenResolver(apps.all) { emptyList() }.apps(app).firstOrNull()?.item
            ?: return Result(false, "I couldn't find an app called $app")
        for (action in listOf(Intent.ACTION_SEARCH, MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH, Intent.ACTION_WEB_SEARCH)) {
            val i = Intent(action).setPackage(found.pkg).putExtra(SearchManager.QUERY, q)
            if (apps.start(i)) return yes(found.label)
        }
        return ok(apps.open(found), "Opened ${found.label}. It doesn't let other apps search it, so please type \"$q\" there", "${found.label} didn't open")
    }

    private fun youtube(q: String): Result =
        if (apps.start(Intent(Intent.ACTION_SEARCH).setPackage(YOUTUBE).putExtra("query", q))) Result(true, "Searched YouTube for \"$q\". Tap the video you want")
        else web("https://m.youtube.com/results?search_query=" + enc(q), "YouTube results for \"$q\"", null)

    fun play(c: Command.Play): Result {
        val app = c.app
        if (app == null || Text.similarity(app, "youtube") > 0.8) return youtube(c.query)
        val found = OpenResolver(apps.all) { emptyList() }.apps(app).firstOrNull()?.item ?: return Result(false, "I couldn't find an app called $app")
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(found.pkg)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, c.query)
        return if (apps.start(i)) Result(true, "Asked ${found.label} to play \"${c.query}\"") else search(Command.Search(c.query, app))
    }

    /** Package of an app that takes a search directly, so its screen doesn't have to be used. */
    fun directSearch(app: String): String? {
        val name = Text.norm(app).replace(" ", "")
        return when {
            name == "yt" || Text.similarity(app, "youtube") > 0.8 -> YOUTUBE
            "play" in name && "store" in name || name == "googleplay" -> "com.android.vending"
            "map" in name -> "com.google.android.apps.maps"
            name == "spotify" -> "com.spotify.music"
            name in setOf("google", "web", "theweb", "internet") -> browserPackage()
            name in setOf("chrome", "firefox", "brave", "edge", "opera") -> BROWSERS[name]?.firstOrNull { apps.installed(it) }
            else -> null
        }?.takeIf { apps.installed(it) }
    }

    /** With one of these in front, "search for X" means a web search. */
    fun notSearchable(): Set<String> {
        // The settings app has a stand-in home screen, but searching inside settings makes sense.
        val home = context.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "com.android.settings" }
        return BROWSERS.values.flatten().toSet() + setOfNotNull(home, browserPackage(), "com.android.systemui", "com.google.android.googlequicksearchbox")
    }

    // ---- Small things ----

    fun media(k: MediaKey): Result {
        val am = context.getSystemService(AudioManager::class.java)
        val code = when (k) {
            MediaKey.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY; MediaKey.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaKey.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT; MediaKey.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return Result(true, when (k) { MediaKey.PLAY -> "Playing"; MediaKey.PAUSE -> "Paused"; MediaKey.NEXT -> "Next"; MediaKey.PREVIOUS -> "Previous" })
    }

    fun volume(by: Int): Result {
        val am = context.getSystemService(AudioManager::class.java)
        if (by == 0) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
        else repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (by > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }
        return Result(true, if (by == 0) "Muted" else if (by > 0) "Volume up" else "Volume down")
    }

    fun navigate(place: String): Result = ok(apps.start(view("google.navigation:q=" + enc(place))) || apps.start(view("geo:0,0?q=" + enc(place))), "Opened directions to $place", "No maps app found")

    fun timer(seconds: Int): Result = ok(apps.start(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true)),
        "Timer set for ${duration(seconds)}", "No clock app found")

    fun alarm(h: Int, m: Int): Result = ok(apps.start(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m).putExtra(AlarmClock.EXTRA_SKIP_UI, true)),
        "Alarm set for %d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "am" else "pm"), "No clock app found")

    private fun duration(s: Int) = listOf(s / 3600 to "hour", s % 3600 / 60 to "minute", s % 60 to "second").filter { it.first > 0 }.joinToString(" ") { (n, u) -> "$n $u${if (n == 1) "" else "s"}" }

    fun torch(on: Boolean): Result = try {
        val cm = context.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (id == null) Result(false, "This phone has no torch") else { cm.setTorchMode(id, on); Result(true, if (on) "Torch on" else "Torch off") }
    } catch (e: Exception) { Result(false, "The torch is in use by the camera") }

    companion object {
        const val YOUTUBE = "com.google.android.youtube"
        private val BROWSERS = mapOf(
            "chrome" to listOf("com.android.chrome", "com.chrome.beta"), "google chrome" to listOf("com.android.chrome"),
            "firefox" to listOf("org.mozilla.firefox", "org.mozilla.firefox_beta"), "brave" to listOf("com.brave.browser"),
            "edge" to listOf("com.microsoft.emmx"), "microsoft edge" to listOf("com.microsoft.emmx"), "opera" to listOf("com.opera.browser", "com.opera.mini.native"),
            "samsung internet" to listOf("com.sec.android.app.sbrowser"), "duckduckgo" to listOf("com.duckduckgo.mobile.android"),
        )
    }
}
