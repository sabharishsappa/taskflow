package com.sappa.plume.agent.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.provider.DocumentsContract
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon as AndroidIcon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.sappa.plume.agent.R
import com.sappa.plume.agent.act.Actions
import com.sappa.plume.agent.act.Apps
import com.sappa.plume.agent.assistant.AgentInteractionService
import com.sappa.plume.agent.assistant.WakeService
import com.sappa.plume.agent.brain.Brain
import com.sappa.plume.agent.control.ControlService
import com.sappa.plume.agent.core.App
import com.sappa.plume.agent.core.Place
import com.sappa.plume.agent.core.Target
import com.sappa.plume.agent.core.Text as Words
import com.sappa.plume.agent.core.WakeWords
import com.sappa.plume.agent.data.Store
import com.sappa.plume.agent.speech.Engines
import com.sappa.plume.agent.speech.SelfTest
import com.sappa.plume.agent.speech.WakeDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Setup, settings, "my words", places inside apps and the command log. */
class HomeActivity : ComponentActivity() {
    enum class Page(val title: String) { HOME("Plume Agent"), CONTROL("Act inside apps"), SMART("Smart mode"), WAKE("Wake phrase"), SPEECH("Speech"), WORDS("My words"), PLACES("Places inside apps"), LOG("Command log"), HELP("What you can say") }

    /** Goes up whenever permissions or the assistant setting may have changed. */
    private var fresh by mutableIntStateOf(0)
    private var page by mutableStateOf(Page.HOME)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        fresh++
        WakeService.sync(this)
        // Android shows nothing after a second refusal, so take the user to the switch itself.
        if (r.isNotEmpty() && r.values.none { it } && r.keys.none { shouldShowRequestPermissionRationale(it) }) appInfo()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        open(intent)
        setContent { AgentTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Pages() } } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); open(intent) }
    private fun open(i: Intent) { i.getStringExtra("page")?.let { p -> Page.entries.firstOrNull { it.name.equals(p, true) }?.let { page = it } } }
    override fun onResume() { super.onResume(); fresh++; WakeService.sync(this) }

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    private fun appInfo() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

    private fun chooseAssistant() {
        // Android has no pop-up for this one: the user picks it on a settings page.
        val tries = listOf(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        for (i in tries) if (runCatching { startActivity(i) }.isSuccess) return
    }

    private fun addTile() {
        if (Build.VERSION.SDK_INT >= 33) getSystemService(StatusBarManager::class.java).requestAddTileService(ComponentName(this, AgentTileService::class.java), getString(R.string.tile_label),
            AndroidIcon.createWithResource(this, R.drawable.ic_mic), mainExecutor) {}
    }

    @Composable
    private fun Pages() {
        BackHandler(page != Page.HOME) { page = Page.HOME }
        Column(Modifier.statusBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = if (page == Page.HOME) 20.dp else 6.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != Page.HOME) IconButton({ page = Page.HOME }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text(page.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            val pad = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp)
            key(page) {
                val places = if (page == Page.PLACES) rememberPlaces() else null
                var query by remember { mutableStateOf("") }
                LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (page) {
                        Page.HOME -> home()
                        Page.WAKE -> item { WakePage() }
                        Page.CONTROL -> item { ControlPage() }
                        Page.SMART -> item { SmartPage() }
                        Page.SPEECH -> item { SpeechPage() }
                        Page.WORDS -> item { WordsPage() }
                        Page.PLACES -> places(places, query) { query = it }
                        Page.LOG -> log()
                        Page.HELP -> help()
                    }
                }
            }
        }
    }

    // ---- Home ----

    private fun LazyListScope.home() {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(BrandGradient).padding(22.dp)) {
                Text("Ask for anything", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("\"Open PhonePe scanner\", \"open Cricbuzz website in Chrome\", \"call Amma\"", color = Color.White.copy(alpha = 0.9f), modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                Button({ startActivity(AgentActivity.intent(this@HomeActivity)) }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF2E37A4)), contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)) {
                    Icon(Icons.Rounded.Mic, null); Spacer(Modifier.width(8.dp)); Text("Speak", fontSize = 16.sp)
                }
            }
        }
        item {
            fresh
            Card("Set up") {
                Step("Microphone", "To hear your commands", has(Manifest.permission.RECORD_AUDIO)) { ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }
                Step("Contacts", "To find who you name. They stay on the phone", has(Manifest.permission.READ_CONTACTS)) { ask.launch(arrayOf(Manifest.permission.READ_CONTACTS)) }
                Step("Phone calls", "Always asks you before calling", has(Manifest.permission.CALL_PHONE)) { ask.launch(arrayOf(Manifest.permission.CALL_PHONE)) }
                Step("SMS (optional)", "Always asks before sending. If this is greyed out: phone Settings, Apps, Plume Agent, three dots, Allow restricted settings", has(Manifest.permission.SEND_SMS)) { ask.launch(arrayOf(Manifest.permission.SEND_SMS)) }
                Step("Default digital assistant", "Needed for the wake phrase and for places inside apps. Replaces Gemini or Google Assistant on the power button; you can switch back any time",
                    AgentInteractionService.isAssistant(this@HomeActivity)) { chooseAssistant() }
                Step("Act inside apps", "To search, tap, type and scroll in other apps when you ask", ControlService.on) { page = Page.CONTROL }
                Step("Smart mode (optional)", "Say a goal and the phone works out the steps. A 2.5 GB download, runs offline", Brain.ready) { page = Page.SMART }
            }
        }
        item {
            Card("Options") {
                Link(if (Store.wakeOn) "Wake phrase: \"${Store.wakePhrase}\"" else "Wake phrase: off", WakeService.status ?: "Start by voice, without touching the phone") { page = Page.WAKE }
                Link("Speech", when (Store.speech) { Store.Speech.AUTO -> "Automatic"; Store.Speech.PHONE -> "Phone's own, on-device only"; Store.Speech.BUILT_IN -> "Built-in" }) { page = Page.SPEECH }
                Link("My words", "Teach it your own names and phrases") { page = Page.WORDS }
                Link("Places inside apps", "See what each app lets Plume open directly") { page = Page.PLACES }
                Link("Command log", "What was heard and done") { page = Page.LOG }
                Link("What you can say", "English and Telugu examples") { page = Page.HELP }
                if (Build.VERSION.SDK_INT >= 33) Link("Add the Quick Settings tile", "Tap it from any app to speak") { addTile() }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Answer cards by voice", fontWeight = FontWeight.Medium); Small("Say \"yes\" or \"cancel\" when it asks before a call or SMS") }
                    Switch(Store.voiceConfirm, { Store.updateVoiceConfirm(it) })
                }
            }
        }
        item {
            Card("Private by design") {
                Small("This app has no internet permission, so it can't send your voice, contacts or commands anywhere. \"Act inside apps\" is off until you turn it on, and even then it stays out of payment and bank apps, so amounts and PINs are always yours to enter. Websites and apps it opens use the internet as usual.")
            }
        }
    }

    // ---- Act inside apps ----

    @Composable
    private fun ControlPage() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        fresh
        Card(if (ControlService.on) "On" else "Turn it on") {
            if (ControlService.on) Small("Try \"play Butta Bomma on YouTube\", then \"pause\" or \"scroll down\".")
            else {
                Text("1. Tap the button below")
                Text("2. Choose Plume Agent, under Downloaded or Installed apps")
                Text("3. Turn on \"Use Plume Agent\" and allow")
                Small("If it is greyed out or says \"Restricted setting\": open App info below, tap the three dots at the top, choose \"Allow restricted settings\", then try again.")
            }
            Button({ startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Open accessibility settings") }
            if (!ControlService.on) OutlinedButton({ appInfo() }) { Text("App info") }
        }
        if (ControlService.on) Card("Mic button") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Show a mic button on top of apps"); Small("Tap it once: it turns red, keeps listening and does what you say, one command after another. Tap it again to stop, or say \"stop listening\". Hold it for the larger sheet. Drag it to move it. It hides, and stops hearing, in payment and bank apps. It switches off with the screen, or after 10 minutes without a command.") }
                Switch(Store.micButton, { Store.updateMicButton(it); ControlService.instance?.updateMic() })
            }
        }
        Card("What it can see and do") {
            Small("It can read the screen and tap, type and scroll. It does so only while carrying out a command, keeps nothing it reads, and can't send it anywhere because the app has no internet permission.")
            Small("It leaves payment, bank and password apps alone, and stops at any screen that asks for a PIN, password or code. It asks you before buttons such as Send, Buy or Delete.")
            Small("Some bank apps refuse to open while any app has this access. If yours does, turn this off while you use it.")
        }
    }

    // ---- Smart mode ----

    private val pickModel = registerForActivityResult(object : ActivityResultContracts.OpenDocument() {
        // Writing is asked for only so that the downloaded copy can be deleted afterwards, if the user wants.
        override fun createIntent(context: Context, input: Array<String>) = super.createIntent(context, input).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }) { u -> if (u != null) Brain.import(u) { ok -> spare = if (ok) u else null } }
    private val saveModel = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u ->
        if (u != null) { backedUp = false; Brain.backup(u) { ok -> backedUp = ok } }
    }
    private var backedUp by mutableStateOf(false)
    private var spare by mutableStateOf<Uri?>(null)

    @Composable
    private fun SmartPage() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        fresh
        val memory = remember { Brain.memoryGb() }
        Card(if (Brain.ready) "On" else "Set it up") {
            Small("Say a goal in your own words, such as \"turn on dark theme\" or \"what did Amma say on WhatsApp\". A language model on this phone looks at the screen and picks one step at a time, until it is done.")
            if (memory < 6) Text("This phone has about $memory GB of memory. The model needs a phone with 6 GB or more, 8 GB to be comfortable, so it may not run here.", color = MaterialTheme.colorScheme.error)
            val part = Brain.copying
            when {
                part != null -> { Text("${if (Brain.backingUp) "Backing up" else "Copying the model in"}: ${(part * 100).toInt()}%. Keep this page open"); LinearProgressIndicator(progress = { part }, modifier = Modifier.fillMaxWidth()) }
                !Brain.ready -> {
                    Text("1. Download the model, 2.5 GB. Use Wi-Fi")
                    Button({ runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Brain.DOWNLOAD))) } }) { Text("Download in your browser") }
                    Text("2. When it has finished, choose the file")
                    OutlinedButton({ pickModel.launch(arrayOf("*/*")) }) { Text("Choose gemma-4-E2B-it.litertlm") }
                    Small("You need about 5 GB free while it is copied in. The downloaded copy can be deleted afterwards.")
                    Text("Have a backup?")
                    OutlinedButton({ pickModel.launch(arrayOf("*/*")) }) { Text("Restore from a backup") }
                }
                else -> {
                    if (!ControlService.on) { Text("One more switch is needed: Act inside apps."); Button({ page = Page.CONTROL }) { Text("Turn it on") } }
                    spare?.let { u ->
                        Text("The model is in place. Keep the file you chose as a backup, or delete it to free 2.5 GB.")
                        Button({ runCatching { DocumentsContract.deleteDocument(contentResolver, u) }; spare = null }) { Text("Delete that file") }
                    }
                    Text("Backup")
                    Small("Updating the app keeps the model. Uninstalling removes it, so save a copy first and restore it here afterwards, without downloading again. A copy takes 2.5 GB.")
                    if (backedUp) Text("Backed up. The file stays on your phone if you uninstall the app.")
                    OutlinedButton({ saveModel.launch("gemma-4-E2B-it.litertlm") }) { Text("Back up the model") }
                    OutlinedButton({ Brain.delete() }) { Text("Remove the model") }
                }
            }
            Brain.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        if (Brain.ready) Card("Speed") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Use the graphics chip"); Small("Faster on some phones. If it doesn't work, it switches itself off.") }
                Switch(Store.brainGpu, { Store.updateBrainGpu(it); Brain.trim() })
            }
        }
        Card("Good to know") {
            Small("It makes mistakes, so watch what it does. Tap Stop on the bar at the top at any time.")
            Small("Each step takes a few seconds. The model is loaded only for a goal and leaves memory after three minutes.")
            Small("The same limits hold: payment and bank apps and PIN screens are left alone, and it asks before buttons such as Send, Buy or Delete.")
            Small("The model is Gemma 4 E2B by Google, under the Apache 2.0 licence. What it reads stays on this phone.")
        }
    }

    // ---- Wake phrase ----

    @Composable
    private fun WakePage() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        fresh
        val mic = has(Manifest.permission.RECORD_AUDIO)
        val assistant = AgentInteractionService.isAssistant(this@HomeActivity)
        Card("Start by voice") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Listen for \"${Store.wakePhrase}\"", fontWeight = FontWeight.Medium); Small(WakeService.status ?: "Off") }
                Switch(Store.wakeOn && mic && assistant, { on ->
                    Store.updateWakeOn(on)
                    if (on && !mic) ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) else if (on && !assistant) chooseAssistant()
                    if (on && Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.RECORD_AUDIO))
                    WakeService.sync(this@HomeActivity)
                })
            }
            if (!assistant) Small("First set Plume Agent as the default digital assistant. Android only lets that app start by voice.")
        }
        var text by remember { mutableStateOf(Store.wakePhrase) }
        var note by remember { mutableStateOf("") }
        Card("Your phrase") {
            OutlinedTextField(text, { text = it; note = "" }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp))
            Small("Use two or three English words that you don't say by chance.")
            if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.primary)
            Button({
                note = WakeWords.problem(text) ?: if (WakeDetector.line(this@HomeActivity, text) == null) "Use English letters only" else {
                    Store.updateWakePhrase(text.trim()); WakeService.sync(this@HomeActivity); "Saved. Try saying it"
                }
            }, enabled = text.isNotBlank() && text.trim() != Store.wakePhrase) { Text("Save") }
        }
        Card("Battery and privacy") {
            Small("The microphone is on while the screen is on and unlocked, so Android shows its green microphone dot. It is off when the screen is off or locked, in battery saver, during calls and while another app records.")
            Small("A tiny detector checks the sound for this one phrase and forgets it. The full recogniser starts only after the phrase.")
        }
    }

    // ---- Speech ----

    @Composable
    private fun SpeechPage() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val scope = rememberCoroutineScope()
        var support by remember { mutableStateOf<Engines.PhoneSupport?>(null) }
        LaunchedEffect(fresh, Store.language) { support = Engines.phoneSupport(this@HomeActivity) }
        val s = support
        val has = s?.let { Engines.installedFor(Store.language, it) }
        Card("Recogniser") {
            Pick("Automatic", "Phone's own on-device one when it has your language, otherwise the built-in one", Store.speech == Store.Speech.AUTO) { Store.updateSpeech(Store.Speech.AUTO) }
            Pick("Phone's own, on-device only", when {
                s == null -> "Checking"
                !s.available -> "This phone doesn't offer one"
                has != null -> "Ready" + if (s.installed != null) " for ${Agent.languageName(has)}" else ""
                else -> "${Agent.languageName(Store.language)} isn't downloaded for offline use yet"
            }, Store.speech == Store.Speech.PHONE) { Store.updateSpeech(Store.Speech.PHONE) }
            Pick("Built-in", "English only. Comes with the app", Store.speech == Store.Speech.BUILT_IN) { Store.updateSpeech(Store.Speech.BUILT_IN) }
            Small("The phone's ordinary online recogniser is never used, because it can send your voice to Google.")
        }
        Card("Language for the phone's own recogniser") {
            for (tag in listOf("en-IN", "en-US", "te-IN", "hi-IN")) Pick(Agent.languageName(tag), "", Store.language == tag) { Store.updateLanguage(tag) }
            if (s != null && s.available && has == null && Build.VERSION.SDK_INT >= 33) {
                OutlinedButton({ Engines.download(this@HomeActivity, Store.language) }) { Text("Ask the phone to download it") }
                Small("Your phone's speech service does the download, not this app.")
            }
        }
        var result by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        Card("Check on this phone") {
            Small("Plays a short recording into both built-in models and times them.")
            Button({
                busy = true
                scope.launch {
                    result = withContext(Dispatchers.Default) {
                        try {
                            val r = SelfTest.run(this@HomeActivity)
                            "Wake phrase: ${if (r.wake) "heard" else "missed"}, uses about ${r.wakeLoad}% of one processor core while there is sound\n" +
                                "Heard: \"${r.text}\"\nReady in ${r.loadMs} ms, then ${r.decodeMs} ms for ${"%.1f".format(r.audioMs / 1000.0)} seconds of speech"
                        } catch (e: Throwable) { "Failed: ${e.message}" }
                    }
                    android.util.Log.i("PlumeAgent", "self test: $result")
                    busy = false
                }
            }, enabled = !busy) { Text(if (busy) "Checking" else "Run the check") }
            result?.let { Text(it) }
        }
    }

    // ---- My words ----

    @Composable
    private fun WordsPage() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        var phrase by remember { mutableStateOf("") }
        var meaning by remember { mutableStateOf("") }
        Card("Teach a phrase") {
            OutlinedTextField(phrase, { phrase = it }, Modifier.fillMaxWidth(), label = { Text("When I say") }, singleLine = true, shape = RoundedCornerShape(16.dp))
            OutlinedTextField(meaning, { meaning = it }, Modifier.fillMaxWidth(), label = { Text("I mean") }, singleLine = true, shape = RoundedCornerShape(16.dp))
            Small("I mean can be a name (\"mom\" is \"Amma\"), a whole command (\"pay\" is \"open PhonePe scanner\") or a link starting with https://")
            Button({ Store.updateWords(Store.words.filter { Words.norm(it.phrase) != Words.norm(phrase) } + Store.MyWord(phrase.trim(), meaning.trim())); phrase = ""; meaning = "" },
                enabled = phrase.isNotBlank() && meaning.isNotBlank()) { Text("Add") }
        }
        if (Store.words.isNotEmpty()) Card("Your phrases") {
            Store.words.forEach { w ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(w.phrase, fontWeight = FontWeight.Medium); Small(w.meaning) }
                    IconButton({ Store.updateWords(Store.words - w) }) { Icon(Icons.Rounded.Delete, "Delete ${w.phrase}") }
                }
            }
        }
    }

    // ---- Places inside apps ----

    @Composable
    private fun rememberPlaces(): List<Pair<App, List<Place>>>? = produceState<List<Pair<App, List<Place>>>?>(null, fresh) {
        value = withContext(Dispatchers.IO) { val a = Apps(this@HomeActivity); a.all.map { it to a.places(it) } }
    }.value

    private fun LazyListScope.places(all: List<Pair<App, List<Place>>>?, query: String, onQuery: (String) -> Unit) {
        item {
            Small("Say \"open\", the app, then the place: \"open PhonePe scanner\". Tap a place to try it. Apps that aren't listed only open at their start screen.")
            if (!AgentInteractionService.isAssistant(this@HomeActivity)) Text("Set Plume Agent as the default digital assistant to see all of them.", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
            OutlinedTextField(query, onQuery, Modifier.fillMaxWidth().padding(top = 8.dp), placeholder = { Text("Find an app") }, singleLine = true, shape = RoundedCornerShape(16.dp))
        }
        if (all == null) { item { LinearProgressIndicator(Modifier.fillMaxWidth()) }; return }
        items(all.filter { (a, p) -> (p.isNotEmpty() || query.isNotBlank()) && Words.norm(query) in Words.norm(a.label) }) { (app, list) ->
            Card(app.label) {
                if (list.isEmpty()) Small("Offers no direct way in, so only its start screen can be opened")
                list.forEach { p ->
                    Link(p.label, when (p.how) { Place.How.SCREEN -> "Screen that looks like a scanner. Not checked"; else -> "" }) {
                        val r = Actions(this@HomeActivity, Apps(this@HomeActivity)).open(Target.OpenPlace(p))
                        android.widget.Toast.makeText(this@HomeActivity, r.text, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    // ---- Log and help ----

    private fun LazyListScope.log() {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Small("Kept only on this phone. The last 200 commands.") }
                TextButton({ Store.clearLog() }, enabled = Store.log.isNotEmpty()) { Text("Clear") }
            }
        }
        items(Store.log) { e ->
            Card(null) {
                Text("\"${e.said}\"", fontWeight = FontWeight.Medium)
                Text(e.result, color = if (e.understood) MaterialTheme.colorScheme.onSurfaceVariant else Bad)
                Small(DateUtils.getRelativeTimeSpanString(e.time).toString())
            }
        }
    }

    private fun LazyListScope.help() {
        for ((title, lines) in HELP) item { Card(title) { lines.forEach { Text("\"$it\"") } } }
    }

    companion object {
        private val HELP = listOf(
            "Open anything" to listOf("Open PhonePe scanner", "Open Cricbuzz website in Chrome", "Open Google AI mode", "Go to settings", "Open Wi-Fi settings", "Open eenadu dot net", "Swiggy open cheyyi"),
            "Call" to listOf("Call Amma", "Call Ravi Kumar", "Ravi ki call cheyyi", "రవికి కాల్ చెయ్యి"),
            "SMS (asks before sending)" to listOf("Send a message to Ravi saying I will be late", "Ravi ki vastunna ani message pampu"),
            "WhatsApp (asks before sending)" to listOf("WhatsApp Suresh are you coming today", "Send a WhatsApp message to Amma saying I reached home"),
            "YouTube and search" to listOf("Play Butta Bomma on YouTube", "Search Amazon for running shoes", "Search for weather in Hyderabad"),
            "Inside apps" to listOf("Open YouTube, search for cricket highlights and play the first video", "Search Swiggy for biryani", "Play the second one", "Tap Subscribe", "Scroll down", "Pause", "Go back", "Type I am on my way"),
            "While the mic button is red" to listOf("Open YouTube", "Scroll down", "Go back", "Stop", "Stop listening"),
            "Goals (needs smart mode)" to listOf("Turn on dark theme", "Make my screen stay on for five minutes", "Find a wireless mouse on Amazon under 700 rupees", "What did Amma say on WhatsApp"),
            "Small jobs" to listOf("Set a timer for ten minutes", "Set an alarm for 6:30 am", "Turn on the flashlight", "Navigate to Hyderabad airport"),
        )
    }
}

@Composable
private fun Card(title: String?, content: @Composable ColumnScope.() -> Unit) = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun Small(text: String) = Text(text, fontSize = 14.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Step(title: String, why: String, done: Boolean, onClick: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 10.dp)) { Text(title, fontWeight = FontWeight.Medium); if (!done) Small(why) }
    if (done) Icon(Icons.Rounded.CheckCircle, "Done", tint = Good) else FilledTonalButton(onClick) { Text("Allow") }
}

@Composable
private fun Link(title: String, detail: String, onClick: () -> Unit) = Surface(onClick, Modifier.fillMaxWidth(), color = Color.Transparent) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium); if (detail.isNotEmpty()) Small(detail) }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Pick(title: String, detail: String, on: Boolean, onClick: () -> Unit) = Surface(onClick, Modifier.fillMaxWidth(), color = Color.Transparent) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(on, onClick)
        Column(Modifier.padding(vertical = 4.dp)) { Text(title, fontWeight = FontWeight.Medium); if (detail.isNotEmpty()) Small(detail) }
    }
}
