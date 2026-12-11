package com.sappa.plume.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sappa.plume.bubble.BubbleService
import com.sappa.plume.bubble.MicService
import com.sappa.plume.data.Backup
import com.sappa.plume.data.History as DictationHistory
import com.sappa.plume.data.ModelStore
import com.sappa.plume.dictation.Dictation
import com.sappa.plume.data.Prefs
import com.sappa.plume.ai.AiModel
import com.sappa.plume.ai.AiModels
import com.sappa.plume.voice.Languages
import com.sappa.plume.voice.SpeechModel
import com.sappa.plume.voice.SpeechModels

class SettingsActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)
    private val page = mutableStateOf("home")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        intent?.getStringExtra(EXTRA_PAGE)?.let { page.value = it }
        val prefs = Prefs(this)
        SpeechModels.init(this); AiModels.init(this); DictationHistory.init(this); Dictation.init(this)
        setContent {
            PlumeAppTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SettingsRoot(prefs, page, resumeTick.intValue)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_PAGE)?.let { page.value = it }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
        // Start the always-ready microphone service while this screen is showing (Android requires it).
        val prefs = Prefs(this)
        if (prefs.bubbleOn && com.sappa.plume.bubble.BubbleService.isEnabled(this)) com.sappa.plume.bubble.MicService.startFromApp(this)
    }

    companion object { const val EXTRA_PAGE = "page" }
}

private val Brand = Color(0xFF4F5BD5)
private val Brand2 = Color(0xFF2F80ED)

@Composable
private fun PlumeAppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme: ColorScheme = if (dark) darkColorScheme(
        primary = Color(0xFF9AA4FF), onPrimary = Color(0xFF12142A), primaryContainer = Color(0xFF2B3170),
        onPrimaryContainer = Color(0xFFDDE0FF), background = Color(0xFF101218), surface = Color(0xFF101218),
        surfaceVariant = Color(0xFF1C1F27), onSurfaceVariant = Color(0xFFB9BECC), secondaryContainer = Color(0xFF262A36),
    ) else lightColorScheme(
        primary = Brand, onPrimary = Color.White, primaryContainer = Color(0xFFE0E3FF),
        onPrimaryContainer = Color(0xFF151A63), background = Color(0xFFF7F8FC), surface = Color(0xFFF7F8FC),
        surfaceVariant = Color(0xFFFFFFFF), onSurfaceVariant = Color(0xFF5A6070), secondaryContainer = Color(0xFFEDEFF7),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

// ---------------------------------------------------------------------------------------------
// Preference state helpers
// ---------------------------------------------------------------------------------------------

@Composable
private fun boolPref(prefs: Prefs, key: String, def: Boolean): MutableState<Boolean> {
    val s = remember(key) { mutableStateOf(prefs.sp.getBoolean(key, def)) }
    return remember(key) {
        object : MutableState<Boolean> by s {
            override var value: Boolean
                get() = s.value
                set(v) { s.value = v; prefs.put(key, v) }
        }
    }
}

@Composable
private fun intPref(prefs: Prefs, key: String, def: Int): MutableState<Int> {
    val s = remember(key) { mutableStateOf(prefs.sp.getInt(key, def)) }
    return remember(key) {
        object : MutableState<Int> by s {
            override var value: Int
                get() = s.value
                set(v) { s.value = v; prefs.put(key, v) }
        }
    }
}

@Composable
private fun strPref(prefs: Prefs, key: String, def: String): MutableState<String> {
    val s = remember(key) { mutableStateOf(prefs.sp.getString(key, def) ?: def) }
    return remember(key) {
        object : MutableState<String> by s {
            override var value: String
                get() = s.value
                set(v) { s.value = v; prefs.put(key, v) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Navigation
// ---------------------------------------------------------------------------------------------

@Composable
private fun SettingsRoot(prefs: Prefs, page: MutableState<String>, tick: Int) {
    BackHandler(enabled = page.value != "home") { page.value = "home" }
    AnimatedContent(
        targetState = page.value,
        transitionSpec = {
            if (targetState != "home") (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut())
            else (slideInHorizontally { -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
        },
        label = "page",
    ) { p ->
        when (p) {
            "voice" -> Page("Voice", { page.value = "home" }) { VoicePage(prefs, tick) }
            "ai" -> Page("AI writing", { page.value = "home" }) { AiPage(prefs) }
            "bubble" -> Page("Floating bubble", { page.value = "home" }) { BubblePage(prefs) }
            "history" -> Page("History", { page.value = "home" }) { HistoryPage() }
            "backup" -> Page("Export & import", { page.value = "home" }) { BackupPage(prefs) }
            "models" -> Page("Export & import", { page.value = "home" }) { BackupPage(prefs) }
            "about" -> Page("About", { page.value = "home" }) { AboutPage() }
            else -> HomeScreen(prefs, tick) { page.value = it }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                .navigationBarsPadding().imePadding()
        ) {
            content()
            Spacer(Modifier.height(32.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------------------------

@Composable
private fun SetupStep(n: Int, label: String, done: Boolean, action: String, enabledButton: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(30.dp).clip(CircleShape)
                .background(if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
            else Text("$n", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        Text(label, Modifier.weight(1f).padding(horizontal = 12.dp), fontSize = 15.sp)
        if (!done) FilledTonalButton(onClick = onClick, enabled = enabledButton, contentPadding = PaddingValues(horizontal = 16.dp)) { Text(action) }
    }
}

@Composable
private fun Card(padding: androidx.compose.ui.unit.Dp = 18.dp, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(padding)
    ) { content() }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, highlight: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                .background(if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (highlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------------------------
// Building blocks for setting pages
// ---------------------------------------------------------------------------------------------

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
        modifier = Modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp))
    Card(padding = 4.dp) { content() }
}

@Composable
private fun SwitchRow(title: String, subtitle: String? = null, state: MutableState<Boolean>, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled) { state.value = !state.value }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 16.sp, color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = state.value, onCheckedChange = { state.value = it }, enabled = enabled)
    }
}

@Composable
private fun SliderRow(title: String, state: MutableState<Int>, range: IntRange, step: Int, label: (Int) -> String, enabled: Boolean = true) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row {
            Text(title, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(label(state.value), fontSize = 14.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = state.value.toFloat(),
            onValueChange = { state.value = (Math.round(it / step) * step).coerceIn(range.first, range.last) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
            enabled = enabled,
        )
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChoiceRow(title: String, state: MutableState<String>, options: List<Pair<String, String>>) {
    var open by remember { mutableStateOf(false) }
    ActionRow(title, options.firstOrNull { it.first == state.value }?.second ?: state.value) { open = true }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.height(420.dp)) {
                items(options) { (value, name) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable { state.value = value; open = false }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = state.value == value, onClick = { state.value = value; open = false })
                        Text(name, fontSize = 16.sp)
                    }
                }
            }
        },
    )
}

// ---------------------------------------------------------------------------------------------
// Voice typing
// ---------------------------------------------------------------------------------------------

@Composable
private fun VoicePage(prefs: Prefs, tick: Int) {
    val ctx = LocalContext.current
    val enabled = remember { mutableStateOf(true) }
    val engine = strPref(prefs, Prefs.VOICE_ENGINE, "offline")
    val modelId = strPref(prefs, Prefs.VOICE_MODEL, SpeechModels.DEFAULT_ID)
    var mic by remember(tick) { mutableStateOf(hasMic(ctx)) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic = it }
    val online = remember(tick) { SpeechRecognizer.isRecognitionAvailable(ctx) }
    val progress by SpeechModels.progress.collectAsState()
    val changes by SpeechModels.changes.collectAsState()
    val error by SpeechModels.error.collectAsState()
    val selected = SpeechModels.byId(modelId.value)
    val selectedReady = remember(changes, modelId.value) { SpeechModels.isInstalled(ctx, selected) }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Mic, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Tap the bubble and speak", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("Words appear in the bubble's caption as you speak and are typed into the text box when you pause. Tap again to stop. Long-press for languages and the magic wand.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        StatusLine("Microphone", if (mic) "Allowed" else "Not allowed", mic)
        StatusLine("Speech model on phone", if (selectedReady) "${selected.name} ready" else "Not downloaded", selectedReady)
        StatusLine("Online speech service", if (online) "Available" else "Not found", online)
        if (!mic) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.fillMaxWidth()) { Text("Allow microphone") }
        }
    }

    Section("Voice engine") {
        EngineOption("On-phone model", "Offline and private. An open-source model you download once runs on your phone.",
            engine.value == "offline") { engine.value = "offline" }
        EngineOption("Phone speech service", "Online. Uses your phone's speech service (for example Google). Needs internet unless you download its offline languages.",
            engine.value == "online") { engine.value = "online" }
        EngineOption("Cloud voice only", "Most accurate, no model download. Each phrase is sent to Gemini or OpenAI with your own API key (set it below).",
            engine.value == "cloud") { engine.value = "cloud" }
        if (engine.value == "offline" && !selectedReady) {
            Text("Download the model below. Until then Plume Voice uses cloud voice or the phone's speech service.",
                fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
    }

    for ((title, live) in listOf("Live models · words appear as you speak" to true, "Phrase models · text appears after each pause" to false)) {
        Section(title) {
            if (live) error?.let {
                Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            }
            SpeechModels.all.filter { it.isStreaming == live }.forEach { m ->
                val installed = remember(changes) { SpeechModels.isInstalled(ctx, m) }
                ModelRow(m, installed, progress[m.id], m.id == modelId.value,
                    onUse = { modelId.value = m.id; engine.value = "offline" },
                    onDownload = { SpeechModels.downloadAsync(ctx, m) },
                    onDelete = { SpeechModels.delete(ctx, m) })
            }
            Text(if (live) "Kroko live is recommended: small, fast on any phone, and adds punctuation. Downloads use data once; keep this screen open until it finishes, and tap Download again to resume if it stops."
                 else "Phrase models wait until you pause, then type the whole phrase. Use them for other languages (Whisper, Qwen3-ASR, Omnilingual).",
                fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(14.dp))
        }
    }

    Section("Add your own model") {
        AddFromLinkRow(
            "Add a speech model from a link",
            "Paste a link to a sherpa-onnx model archive (.tar.bz2), for example from github.com/k2-fsa/sherpa-onnx/releases (asr-models). Names with \"streaming\" become live models. Supported: Zipformer, Kroko, Nemotron, Parakeet, Whisper, Moonshine, SenseVoice and single-file CTC models.",
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/….tar.bz2",
        ) { name, url -> SpeechModels.addCustom(ctx, name, url) }
    }

    Section("Language") {
        SwitchRow("Auto-listen", "Start listening as soon as you tap a text box in another app, so you can just speak. Off: listens when you tap the bubble", boolPref(prefs, Prefs.VOICE_AUTO_START, false))
        ChoiceRow("Language", strPref(prefs, Prefs.VOICE_LANG, ""), Languages.all)
        ChoiceRow("Second language", strPref(prefs, Prefs.VOICE_LANG2, ""), listOf("" to "None") + Languages.all.drop(1))
        Text("Long-press the bubble to switch between your two languages. On-phone, only Whisper models use the language setting; English models always hear English.",
            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp))
        Spacer(Modifier.height(8.dp))
    }

    Section("Online service options") {
        val isOnline = engine.value == "online"
        SwitchRow("Prefer offline languages", "Uses languages downloaded in the phone's speech service when possible", boolPref(prefs, Prefs.VOICE_OFFLINE, false), isOnline)
        ActionRow("Phone speech service settings", "Download its offline languages") {
            val intents = listOf(
                Intent("com.google.android.speech.embedded.MANAGE_LANGUAGES"),
                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )
            for (i in intents) {
                try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); break } catch (_: Exception) {}
            }
        }
        SwitchRow("Keep listening", "Restart after each pause until you tap the mic (the on-phone model always does this)", boolPref(prefs, Prefs.VOICE_CONTINUOUS, true), isOnline)
        SliderRow("Stop after silence", intPref(prefs, Prefs.VOICE_SILENCE, 2000), 1000..5000, 500, { "%.1f s".format(it / 1000f) }, isOnline)
        SwitchRow("Hide offensive words", "Android 13 and later", boolPref(prefs, Prefs.VOICE_MASK, false), isOnline)
    }

    Section("Text formatting") {
        SwitchRow("Auto punctuation", "The speech model adds full stops, commas and question marks", boolPref(prefs, Prefs.VOICE_AUTO_PUNCT, true), enabled.value)
        SwitchRow("AI polishes what you say", "With an AI model or cloud AI set up, each finished sentence gets its grammar, spelling and filler words fixed", boolPref(prefs, Prefs.AI_VOICE_TIDY, true), enabled.value)
        SwitchRow("Re-check each sentence", "When you pause, a stronger model (Parakeet, Whisper small or Moonshine base, whichever you've downloaded) listens again and swaps in better words. Download Parakeet below for the best results", boolPref(prefs, Prefs.VOICE_RECHECK, true), enabled.value)
        SwitchRow("Spoken punctuation", "Say \"comma\", \"period\", \"question mark\", \"new line\"", boolPref(prefs, Prefs.VOICE_PUNCT, true), enabled.value)
        SwitchRow("Auto capitals & spacing", "Capitalise sentences and add spaces between phrases", boolPref(prefs, Prefs.VOICE_FORMAT, true), enabled.value)
        SwitchRow("Vibrate on start and stop", null, boolPref(prefs, Prefs.VOICE_HAPTIC, true), enabled.value)
    }

    CloudVoiceSection(prefs)

    Section("Try it") {
        var text by remember { mutableStateOf("") }
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(10.dp), shape = RoundedCornerShape(16.dp),
            placeholder = { Text("Tap here, then tap the bubble and speak") }, minLines = 3,
        )
    }
}

@Composable
private fun EngineOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ModelRow(m: SpeechModel, installed: Boolean, progress: String?, selected: Boolean,
                     onUse: () -> Unit, onDownload: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (selected && installed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .clickable(enabled = installed) { onUse() }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                if (selected && installed) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp).size(16.dp))
            }
            Text(m.description, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(progress ?: if (installed) "Downloaded" else if (m.isCustom) "Not downloaded" else "${m.downloadMb} MB",
                fontSize = 12.sp, color = if (progress != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            progress != null -> Text("…", fontSize = 18.sp, modifier = Modifier.padding(horizontal = 12.dp))
            installed -> {
                if (!selected) FilledTonalButton(onClick = onUse, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Use") }
                TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
            }
            else -> FilledTonalButton(onClick = onDownload, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Download") }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${m.name}?") },
        text = { Text(if (m.isCustom) "This removes the model and its link from the list." else "You can download it again later (${m.downloadMb} MB).") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun CloudKeyRows(prefs: Prefs, provider: com.sappa.plume.ai.CloudProvider, withModel: Boolean) {
    val ctx = LocalContext.current
    val keyPref = if (provider == com.sappa.plume.ai.CloudProvider.CLAUDE) Prefs.AI_CLOUD_KEY else "key_${provider.name.lowercase()}"
    val modelPref = "model_${provider.name.lowercase()}"
    val key = strPref(prefs, keyPref, "")
    val model = strPref(prefs, modelPref, provider.textModel)
    var edit by remember(provider) { mutableStateOf(false) }
    ActionRow("${provider.label} API key", if (key.value.isBlank()) "Not set. Tap to paste your key" else "Set (ends in …${key.value.takeLast(4)}). Tap to change") { edit = true }
    ActionRow("Get a ${provider.label} key", provider.keyUrl.removePrefix("https://")) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.keyUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    if (edit) {
        var k by remember { mutableStateOf(key.value) }
        var m by remember { mutableStateOf(model.value) }
        AlertDialog(
            onDismissRequest = { edit = false },
            title = { Text("${provider.label} API key") },
            text = {
                Column {
                    OutlinedTextField(k, { k = it.trim() }, label = { Text("API key") }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    if (withModel) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(m, { m = it.trim() }, label = { Text("Model for rewriting") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Text("Stored only on this phone. The same key is used for AI rewriting and cloud voice.", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = { TextButton(onClick = { key.value = k; if (withModel) model.value = m.ifBlank { provider.textModel }; edit = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { edit = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CloudAiSection(prefs: Prefs) {
    val on = boolPref(prefs, Prefs.AI_CLOUD, false)
    val provider = strPref(prefs, Prefs.AI_PROVIDER, "CLAUDE")
    val p = com.sappa.plume.ai.CloudProvider.of(provider.value)
    Section("Cloud AI with your own API key") {
        SwitchRow("Use cloud AI", "Fix, Rephrase, Formal, Friendly, Shorter and voice polishing use a cloud model with your API key: far better than on-phone models. Text is sent only when you use the magic wand or a spoken sentence is polished", on)
        ChoiceRow("Provider", provider, com.sappa.plume.ai.CloudProvider.entries.map { it.name to it.label })
        CloudKeyRows(prefs, p, withModel = true)
        Text("If the internet or the key fails, Plume Voice falls back to the on-phone model. Costs are billed by the provider to your account; a sentence usually costs a fraction of a rupee.",
            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
    }
}

@Composable
private fun CloudVoiceSection(prefs: Prefs) {
    val on = boolPref(prefs, Prefs.VOICE_CLOUD, false)
    val provider = strPref(prefs, Prefs.VOICE_PROVIDER, "GEMINI")
    val p = com.sappa.plume.ai.CloudProvider.of(provider.value)
    Section("Cloud voice with your own API key") {
        SwitchRow("Re-check with cloud voice", "With a live on-phone model: words still appear live, then each finished sentence is sent to the cloud and the more accurate transcript is typed. Best for Indian English and Hinglish. (For cloud only, pick \"Cloud voice only\" above.)", on)
        ChoiceRow("Provider", provider, com.sappa.plume.ai.CloudProvider.entries.filter { it.voiceModel != null }.map { it.name to it.label })
        CloudKeyRows(prefs, p, withModel = false)
    }
}

@Composable
private fun HeroChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun AddFromLinkRow(title: String, help: String, placeholder: String, onAdd: (name: String, url: String) -> String?) {
    var open by remember { mutableStateOf(false) }
    ActionRow(title, "Any model you choose, downloaded to your phone") { open = true }
    if (open) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var problem by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    Text(help, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(url, { url = it; problem = null }, label = { Text("Download link") },
                        placeholder = { Text(placeholder, fontSize = 12.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    problem?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp)) }
                }
            },
            confirmButton = { TextButton(onClick = { problem = onAdd(name, url); if (problem == null) open = false }) { Text("Add & download") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ModelStorageSection() {
    val ctx = LocalContext.current
    val status by ModelStore.status.collectAsState()
    val busy by ModelStore.busy.collectAsState()
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let { ModelStore.backup(ctx, it) } }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let { ModelStore.restore(ctx, it) } }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { ModelStore.importFile(ctx, it) } }
    Section("Save & restore models") {
        Text("Download each model only once. Back up your models to a folder on the phone (for example Download), and restore them after reinstalling, or on another phone.",
            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        status?.let {
            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
        if (!busy) {
            ActionRow("Back up models to a folder", "Copies all downloaded speech and AI models into \"${ModelStore.FOLDER}\"") { backup.launch(null) }
            ActionRow("Restore models from a folder", "Pick the \"${ModelStore.FOLDER}\" folder (or the folder that holds it)") { restore.launch(null) }
            ActionRow("Import a model file", "A .tar.bz2 speech model or Qwen 2.5 .gguf file you downloaded or copied from a computer") { importer.launch(arrayOf("*/*")) }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ok) Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF2EAD67), modifier = Modifier.size(18.dp))
        Text(value, Modifier.padding(start = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = if (ok) Color(0xFF2EAD67) else Color(0xFFD9534F))
    }
}

@Composable
private fun AiPage(prefs: Prefs) {
    val ctx = LocalContext.current
    val modelId = strPref(prefs, Prefs.AI_MODEL, AiModels.DEFAULT_ID)
    val progress by AiModels.progress.collectAsState()
    val changes by AiModels.changes.collectAsState()
    val error by AiModels.error.collectAsState()
    val selected = AiModels.byId(modelId.value)
    val ready = remember(changes, modelId.value) { AiModels.isInstalled(ctx, selected) }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoFixHigh, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Fix and rewrite with AI", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("Long-press the bubble and choose Fix, Rephrase, Formal, Friendly or Shorter. It rewrites the selected text, or the whole text box. On 8 GB phones, Qwen3 4B gives the best on-phone results; cloud AI is better still.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        StatusLine("AI model", if (ready) "${selected.name.substringBefore(" (")} ready" else "Not downloaded", ready)
    }

    Section("Models") {
        error?.let {
            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        }
        AiModels.all.forEach { m ->
            val installed = remember(changes) { AiModels.isInstalled(ctx, m) }
            AiModelRow(m, installed, progress[m.id], m.id == modelId.value,
                onUse = { modelId.value = m.id },
                onDownload = { modelId.value = m.id; AiModels.downloadAsync(ctx, m) },
                onDelete = { AiModels.delete(ctx, m) })
        }
        Text("Download once, ideally on Wi-Fi, and keep this screen open until it finishes. If it stops, tap Download again to resume. After that it works offline.",
            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(14.dp))
        AddFromLinkRow(
            "Add a model from a link",
            "Paste the download link of one .gguf file, for example from Hugging Face (open the file, then copy the link of its download button). Works best with Qwen 2.5 instruct models under 3 GB (Q4_K_M), because Plume Voice talks to the model in Qwen's chat format. Other chat models may give weaker fixes.",
            "https://huggingface.co/…/resolve/main/model-q4_k_m.gguf",
        ) { name, url -> AiModels.addCustom(ctx, name, url) }
    }

    CloudAiSection(prefs)

    Section("Options") {
        SwitchRow("Polish voice typing", "After each spoken sentence, the model fixes grammar and fillers and swaps the better version in place. You can keep speaking and typing", boolPref(prefs, Prefs.AI_VOICE_TIDY, true))
    }
    Text("On-phone rewriting works in English. Cloud AI works in any language.",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
}

@Composable
private fun AiModelRow(m: AiModel, installed: Boolean, progress: String?, selected: Boolean,
                       onUse: () -> Unit, onDownload: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (selected && installed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .clickable(enabled = installed) { onUse() }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                if (selected && installed) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp).size(16.dp))
            }
            Text(m.description, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(progress ?: if (installed) "Downloaded" else m.size.ifEmpty { "Not downloaded" }, fontSize = 12.sp,
                color = if (progress != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            progress != null -> Text("…", fontSize = 18.sp, modifier = Modifier.padding(horizontal = 12.dp))
            installed -> {
                if (!selected) FilledTonalButton(onClick = onUse, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Use") }
                TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
            }
            else -> FilledTonalButton(onClick = onDownload, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Download") }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${m.name.substringBefore(" (")}?") },
        text = { Text(if (m.isCustom) "This removes the model and its link from the list." else "You can download it again later (${m.size}).") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun AboutPage() {
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    Card {
        Text("Plume Voice $version", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text("With an on-phone model, your voice never leaves the phone. Plume Voice only goes online to download a model you pick, or when you turn on cloud voice or cloud AI with your own key (then the audio or text goes to that provider). The accessibility permission is used only to find the active text box and type into it; nothing else on screen is read or stored.",
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Section("Open-source licences") {
        Text("Icons: Material Icons by Google, Apache License 2.0.\nSpeech: sherpa-onnx (Apache 2.0) with Kroko (Banafo), NVIDIA Nemotron, Moonshine, Whisper, Parakeet, Qwen3-ASR and Omnilingual models under their own open licences.\nAI correction: llama.cpp (MIT) with Qwen 2.5 models (Qwen licence / Apache 2.0).",
            fontSize = 13.5.sp, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(8.dp))
    Text("Made with care.", Modifier.fillMaxWidth().padding(8.dp), textAlign = TextAlign.Center,
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}


// ---------------------------------------------------------------------------------------------
// Settings search
// ---------------------------------------------------------------------------------------------

private data class Option(val title: String, val where: String, val page: String, val keywords: String = "")

private val allOptions = listOf(
    Option("Floating bubble on or off", "Floating bubble", "bubble", "overlay mic float show hide enable disable"),
    Option("Show the bubble only when typing or always", "Floating bubble", "bubble", "visible every screen text box"),
    Option("Tap or hold to talk", "Floating bubble", "bubble", "push to talk press hold mode mic works"),
    Option("Bubble size", "Floating bubble", "bubble", "big small large"),
    Option("Bubble opacity", "Floating bubble", "bubble", "transparent transparency fade"),
    Option("Live caption next to the bubble", "Floating bubble", "bubble", "words preview subtitle"),
    Option("Reset bubble position", "Floating bubble", "bubble", "move drag edge"),
    Option("Stop after silence", "Floating bubble", "bubble", "auto stop timeout pause seconds"),
    Option("Auto-listen when you tap a text box", "Floating bubble", "bubble", "auto start automatic mic"),
    Option("Vibrate or sound on start and stop", "Floating bubble", "bubble", "haptic beep feedback"),
    Option("When to type (instant or improved)", "Floating bubble", "bubble", "insert delay"),
    Option("How to type (set text or paste)", "Floating bubble", "bubble", "clipboard insert method app not working"),
    Option("Add \"Speak\" to quick settings", "Floating bubble", "bubble", "tile shortcut shade notification"),
    Option("Accessibility permission", "Floating bubble", "bubble", "type into apps restricted setting"),
    Option("Voice engine: on-phone, phone speech or cloud", "Voice", "voice", "offline online google engine"),
    Option("Download a speech model (Kroko, Parakeet, Whisper…)", "Voice", "voice", "model kroko parakeet nemotron moonshine whisper qwen asr omnilingual download delete"),
    Option("Add a speech model from a link", "Voice", "voice", "custom url sherpa onnx"),
    Option("Language and second language", "Voice", "voice", "hindi telugu tamil english switch"),
    Option("Cloud voice with your API key (Gemini, OpenAI)", "Voice", "voice", "api key gemini openai cloud transcribe hinglish accent"),
    Option("Re-check each sentence with a stronger model", "Voice", "voice", "parakeet recheck accuracy"),
    Option("Auto punctuation", "Voice", "voice", "full stop comma question mark"),
    Option("Spoken punctuation (say \"comma\", \"new line\")", "Voice", "voice", "commands period"),
    Option("Auto capitals and spacing", "Voice", "voice", "capitalise format"),
    Option("AI polishes what you say", "Voice", "voice", "grammar fix filler tidy"),
    Option("Hide offensive words", "Voice", "voice", "mask profanity"),
    Option("Download an AI model (Qwen)", "AI writing", "ai", "qwen gguf llm on phone offline"),
    Option("Cloud AI with your API key (Claude, Gemini, OpenAI)", "AI writing", "ai", "api key anthropic claude gemini openai provider model"),
    Option("Fix, Rephrase, Formal, Friendly, Shorter", "AI writing", "ai", "magic wand rewrite grammar tone"),
    Option("Add an AI model from a link", "AI writing", "ai", "custom gguf hugging face"),
    Option("History of dictations", "History", "history", "copy share past search transcripts"),
    Option("Keep history on or off", "Floating bubble", "bubble", "save history privacy"),
    Option("Export everything (models, keys, settings)", "Export & import", "backup", "backup save transfer new phone"),
    Option("Import from a folder or Plume Keyboard", "Export & import", "backup", "restore plume keyboard models keys settings"),
    Option("Import a model file (.gguf or .tar.bz2)", "Export & import", "backup", "file manual"),
    Option("Privacy and licences", "About", "about", "version data"),
)

private fun searchOptions(q: String): List<Option> {
    val words = q.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return allOptions.map { o ->
        val titleWords = o.title.lowercase().split(Regex("[^a-z0-9]+"))
        val otherWords = (o.where + " " + o.keywords).lowercase().split(Regex("[^a-z0-9]+"))
        o to words.sumOf { w ->
            when {
                titleWords.any { it.startsWith(w) } -> 3
                otherWords.any { it.startsWith(w) } -> 2
                o.title.lowercase().contains(w) -> 1
                else -> -100
            }.toInt()
        }
    }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
}

@Composable
private fun SearchBox(query: MutableState<String>) {
    OutlinedTextField(
        value = query.value, onValueChange = { query.value = it },
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50), singleLine = true,
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { if (query.value.isNotEmpty()) IconButton(onClick = { query.value = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
        placeholder = { Text("Search settings (API key, size, language…)", maxLines = 1) },
    )
}

@Composable
private fun SearchResults(q: String, open: (String) -> Unit) {
    val results = searchOptions(q)
    Card(padding = 4.dp) {
        if (results.isEmpty()) Text("No setting matches \"$q\"", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        results.take(12).forEach { o ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { open(o.page) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(o.title, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                    Text(o.where, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.primary)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------------------------

private fun hasMic(ctx: Context) =
    ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

@Composable
private fun HomeScreen(prefs: Prefs, tick: Int, open: (String) -> Unit) {
    val ctx = LocalContext.current
    var mic by remember(tick) { mutableStateOf(hasMic(ctx)) }
    val access = remember(tick) { BubbleService.isEnabled(ctx) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic = it; if (it) MicService.startFromApp(ctx) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val bubbleOn = boolPref(prefs, Prefs.BUBBLE_ON, true)
    val state by Dictation.state.collectAsState()
    var explain by remember { mutableStateOf(false) }
    val speechChanges by SpeechModels.changes.collectAsState()
    val aiChanges by AiModels.changes.collectAsState()
    val voiceModel = SpeechModels.byId(prefs.voiceModel)
    val aiModel = AiModels.byId(prefs.aiModel)
    val voiceReady = remember(speechChanges, tick) { SpeechModels.isInstalled(ctx, voiceModel) }
    val aiReady = remember(aiChanges, tick) { AiModels.isInstalled(ctx, aiModel) }
    val anyModel = remember(speechChanges, tick) { SpeechModels.all.any { SpeechModels.isInstalled(ctx, it) } }
    val ready = mic && access && bubbleOn.value
    val search = remember { mutableStateOf("") }
    val engineReady = anyModel || prefs.voiceEngine == "online" ||
        prefs.cloudKey(com.sappa.plume.ai.CloudProvider.GEMINI).isNotBlank() || prefs.cloudKey(com.sappa.plume.ai.CloudProvider.OPENAI).isNotBlank()

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SearchBox(search) }
        if (search.value.isNotBlank()) {
            item { SearchResults(search.value) { open(it) } }
            return@LazyColumn
        }
        item {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF6A5AE0), Brand2, Color(0xFF00B4D8)))).padding(22.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val listening = state != Dictation.State.IDLE
                        Box(
                            Modifier.size(64.dp).clip(CircleShape)
                                .background(if (listening) Color(0xFFFF5F6D) else Color.White.copy(alpha = 0.22f))
                                .clickable { if (mic) MicService.ensure(ctx, toggle = true) else micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Mic, "Speak", tint = Color.White, modifier = Modifier.size(34.dp)) }
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text("Plume Voice", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                            Text(when {
                                listening -> "Listening… tap the mic to stop"
                                ready -> "Ready in every app"
                                else -> "Speak anywhere. Finish setup below"
                            }, color = Color.White.copy(alpha = 0.88f), fontSize = 14.5.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.16f))
                            .clickable { bubbleOn.value = !bubbleOn.value }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Floating bubble", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(if (bubbleOn.value) "Shows when you tap a text box" else "Off", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                        }
                        Switch(checked = bubbleOn.value, onCheckedChange = {
                            bubbleOn.value = it
                            if (it) MicService.startFromApp(ctx) else ctx.stopService(Intent(ctx, MicService::class.java))
                        })
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroChip(Icons.Rounded.GraphicEq, when (prefs.voiceEngine) {
                            "cloud" -> "Cloud voice"; "online" -> "Phone speech"
                            else -> if (voiceReady) voiceModel.name else "Pick a voice model"
                        }) { open("voice") }
                        HeroChip(Icons.Rounded.AutoFixHigh, when {
                            prefs.aiCloud && prefs.aiCloudKey.isNotBlank() -> "Cloud AI"
                            aiReady -> aiModel.name.substringBefore(" (")
                            else -> "Add AI"
                        }) { open("ai") }
                    }
                }
            }
        }
        item {
            val live by Dictation.live.collectAsState()
            val session by Dictation.session.collectAsState()
            val note by Dictation.note.collectAsState()
            if (state != Dictation.State.IDLE || session.isNotEmpty()) Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state != Dictation.State.IDLE) "Listening" else "Last dictation", color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    if (session.isNotEmpty()) IconButton(onClick = {
                        ctx.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText("Plume Voice", session))
                        android.widget.Toast.makeText(ctx, "Copied", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Rounded.ContentCopy, "Copy", modifier = Modifier.size(20.dp)) }
                }
                Text((session + (if (live.isNotEmpty()) " $live" else "")).trim().ifEmpty { note ?: "Speak now…" }, fontSize = 16.sp)
            }
        }
        if (!mic || !access || !engineReady) item {
            Card {
                Text("Set up in three quick steps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                SetupStep(1, "Allow the microphone", mic, "Allow") { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                SetupStep(2, "Let Plume Voice type into other apps", access, "Turn on") { explain = true }
                SetupStep(3, "Choose how it hears you (import, download or cloud key)", engineReady, "Choose") { open("voice") }
                if (!access) Text("If Android says \"Restricted setting\": open App info, tap ⋮ (top right), choose \"Allow restricted settings\", then turn it on again.",
                    fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                if (!access) TextButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
                }) { Text("Open App info") }
            }
        }
        if (!anyModel && prefs.cloudKey(com.sappa.plume.ai.CloudProvider.GEMINI).isBlank() && prefs.cloudKey(com.sappa.plume.ai.CloudProvider.OPENAI).isBlank()) item {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Download, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text("Coming from Plume Keyboard?", fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp)
                        Text("Bring over your downloaded models in one go, with no downloads. Then paste your API keys once.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { open("backup") }) { Text("Import") }
                    FilledTonalButton(onClick = { open("voice") }) { Text("Download a model") }
                }
            }
        }
        item {
            var text by remember { mutableStateOf("") }
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                placeholder = { Text(if (ready) "Tap here, then tap the bubble and speak" else "Try it here after setup") }, minLines = 3,
            )
        }
        item {
            Card(padding = 4.dp) {
                NavRow(Icons.Rounded.GraphicEq, "Voice", "Models, cloud voice, languages, formatting", highlight = true) { open("voice") }
                NavRow(Icons.Rounded.AutoFixHigh, "AI writing", "Fix, Rephrase, Formal, Shorter · on-phone or cloud", highlight = true) { open("ai") }
                NavRow(Icons.Rounded.BubbleChart, "Floating bubble", "Size, tap or hold, auto-stop, how text is typed") { open("bubble") }
                NavRow(Icons.Rounded.History, "History", "Everything you dictated, to copy or share") { open("history") }
                NavRow(Icons.Rounded.SwapVert, "Export & import", "Models, API keys and all settings") { open("backup") }
                NavRow(Icons.Rounded.Info, "About", "Privacy and licences") { open("about") }
            }
        }
        item {
            Card(padding = 4.dp) {
                Text("Quick settings", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp))
                SwitchRow("Auto-listen", "Start listening as soon as you tap a text box", boolPref(prefs, Prefs.VOICE_AUTO_START, false))
                SwitchRow("Auto punctuation", "Full stops, commas and question marks", boolPref(prefs, Prefs.VOICE_AUTO_PUNCT, true))
                SwitchRow("Re-check each sentence", "A stronger model (Parakeet) listens again when you pause", boolPref(prefs, Prefs.VOICE_RECHECK, true))
                SwitchRow("AI polishes what you say", "Fixes grammar and filler words in each sentence", boolPref(prefs, Prefs.AI_VOICE_TIDY, true))
            }
        }
        if (Build.VERSION.SDK_INT >= 33 && mic && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) item {
            TextButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
                Text("Show the \"Speak\" notification", fontSize = 13.sp)
            }
        }
    }
    if (explain) AlertDialog(
        onDismissRequest = { explain = false },
        title = { Text("Type into other apps") },
        text = {
            Text("Plume Voice uses Android's accessibility service to:\n\n• see which text box you tapped, so the bubble appears there\n• type your words into it\n• show the bubble over other apps\n\nIt doesn't read, collect or share anything else on your screen. On the next screen, open \"Plume Voice\" (it may be under \"Downloaded apps\") and turn it on.")
        },
        confirmButton = { TextButton(onClick = {
            explain = false
            runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }) { Text("Open settings") } },
        dismissButton = { TextButton(onClick = { explain = false }) { Text("Not now") } },
    )
}

// ---------------------------------------------------------------------------------------------
// Floating bubble
// ---------------------------------------------------------------------------------------------

@Composable
private fun BubblePage(prefs: Prefs) {
    val ctx = LocalContext.current
    val on = boolPref(prefs, Prefs.BUBBLE_ON, true)
    Section("Bubble") {
        SwitchRow("Floating bubble", "A mic over other apps that types what you say", on)
        ChoiceRow("Show the bubble", strPref(prefs, Prefs.BUBBLE_SHOW, "typing"),
            listOf("typing" to "Only when a text box is active", "always" to "Always (on every screen)"))
        ChoiceRow("How the mic works", strPref(prefs, Prefs.BUBBLE_MODE, "tap"),
            listOf("tap" to "Tap to start, tap to stop · long-press for menu", "hold" to "Hold to talk, release to stop · tap for menu"))
        SliderRow("Size", intPref(prefs, Prefs.BUBBLE_SIZE, 60), 40..84, 4, { "$it dp" })
        SliderRow("Opacity when idle", intPref(prefs, Prefs.BUBBLE_OPACITY, 100), 30..100, 10, { "$it%" })
        SwitchRow("Live caption", "Show the words in a small bubble while you speak, before they are typed. Off: nothing covers the screen", boolPref(prefs, Prefs.BUBBLE_CAPTION, false))
        ActionRow("Reset bubble position", "Moves it back to the right edge") {
            prefs.sp.edit().remove(Prefs.BUBBLE_X).remove(Prefs.BUBBLE_Y).apply()
            prefs.put("bubble_reset", System.currentTimeMillis().toString())
        }
        Text("Drag the bubble anywhere; it snaps to the nearest edge and moves above the keyboard when the keyboard opens.",
            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
    }
    Section("Listening") {
        SliderRow("Stop after silence", intPref(prefs, Prefs.AUTO_STOP, 8), 0..30, 2, { if (it == 0) "Never" else "$it s" })
        SwitchRow("Auto-listen", "Start listening as soon as you tap a text box", boolPref(prefs, Prefs.VOICE_AUTO_START, false))
        SwitchRow("Vibrate on start and stop", null, boolPref(prefs, Prefs.VOICE_HAPTIC, true))
        SwitchRow("Sound on start and stop", null, boolPref(prefs, Prefs.SOUNDS, false))
    }
    Section("Typing into apps") {
        ChoiceRow("When to type", strPref(prefs, Prefs.INSERT_MODE, "improved"), listOf(
            "improved" to "After re-check and AI polish (clean, a moment later)",
            "instant" to "Instantly, then swap in the improved words",
        ))
        ChoiceRow("How to type", strPref(prefs, Prefs.INSERT_METHOD, "auto"), listOf(
            "auto" to "Automatic (recommended)",
            "type" to "Set the text only (never touches the clipboard)",
            "paste" to "Paste (for apps that ignore typing)",
        ))
        SwitchRow("Keep history", "Save each dictation on this phone to copy later", boolPref(prefs, Prefs.SAVE_HISTORY, true))
    }
    Section("Shortcuts") {
        ActionRow("Add \"Speak\" to quick settings", "Pull down the shade and tap Speak to dictate into the app you're in") {
            if (Build.VERSION.SDK_INT >= 33) {
                val sbm = ctx.getSystemService(android.app.StatusBarManager::class.java)
                sbm?.requestAddTileService(android.content.ComponentName(ctx, com.sappa.plume.bubble.VoiceTileService::class.java), "Speak",
                    android.graphics.drawable.Icon.createWithResource(ctx, com.sappa.plume.R.drawable.ic_mic), ctx.mainExecutor) { }
            } else android.widget.Toast.makeText(ctx, "Edit your quick settings and drag \"Speak\" in", android.widget.Toast.LENGTH_LONG).show()
        }
        ActionRow("Accessibility settings", if (BubbleService.isEnabled(ctx)) "Plume Voice is on" else "Turn on Plume Voice to type into apps") {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// History
// ---------------------------------------------------------------------------------------------

@Composable
private fun HistoryPage() {
    val ctx = LocalContext.current
    LaunchedEffectOnce { DictationHistory.init(ctx) }
    val items by DictationHistory.items.collectAsState()
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val fmt = remember { java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault()) }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true,
        leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Search your dictations") })
    Spacer(Modifier.height(12.dp))
    val shown = items.filter { query.isBlank() || it.text.contains(query, ignoreCase = true) }
    if (shown.isEmpty()) {
        Text(if (items.isEmpty()) "Nothing yet. Everything you dictate shows up here, so you can copy it again." else "No matches.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
    }
    shown.forEach { h ->
        Card(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fmt.format(java.util.Date(h.time)) + if (h.app.isNotEmpty()) " · ${h.app}" else "",
                    fontSize = 12.5.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    ctx.getSystemService(android.content.ClipboardManager::class.java)
                        ?.setPrimaryClip(android.content.ClipData.newPlainText("Plume Voice", h.text))
                    android.widget.Toast.makeText(ctx, "Copied", android.widget.Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Rounded.ContentCopy, "Copy", modifier = Modifier.size(20.dp)) }
                IconButton(onClick = {
                    runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, h.text), "Share")) }
                }) { Icon(Icons.Rounded.Share, "Share", modifier = Modifier.size(20.dp)) }
                IconButton(onClick = { DictationHistory.delete(ctx, h) }) { Icon(Icons.Rounded.DeleteOutline, "Delete", modifier = Modifier.size(20.dp)) }
            }
            Text(h.text, fontSize = 15.sp)
        }
        Spacer(Modifier.height(10.dp))
    }
    if (items.isNotEmpty()) TextButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) { Text("Clear all history") }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear all history?") },
        text = { Text("This deletes all ${items.size} saved dictations from this phone.") },
        confirmButton = { TextButton(onClick = { confirmClear = false; DictationHistory.clear(ctx) }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
    )
}

@Composable
private fun LaunchedEffectOnce(block: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { block() }
}

// ---------------------------------------------------------------------------------------------
// Export & import
// ---------------------------------------------------------------------------------------------

@Composable
private fun BackupPage(prefs: Prefs) {
    val ctx = LocalContext.current
    val status by ModelStore.status.collectAsState()
    val busy by ModelStore.busy.collectAsState()
    val keys = remember { mutableStateOf(true) }
    val models = remember { mutableStateOf(true) }
    val history = remember { mutableStateOf(true) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { Backup.export(ctx, it, Backup.Options(keys.value, models.value, history.value)) }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let { Backup.import(ctx, it) } }
    val settingsFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { Backup.importSettingsFile(ctx, it) } }
    val modelFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { ModelStore.importFile(ctx, it) } }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SwapVert, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Everything in one folder", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("Export saves your settings, API keys, history and every downloaded model into \"${Backup.FOLDER}\". Import brings it all back, on this phone or a new one.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        status?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }

    Section("Export") {
        SwitchRow("Include API keys", "Your Claude, Gemini and OpenAI keys. Keep the folder private", keys)
        SwitchRow("Include models", "Can be several GB; copies are skipped if already there", models)
        SwitchRow("Include history", null, history)
        Button(onClick = { exporter.launch(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(10.dp)) { Text("Export everything to a folder") }
    }

    Section("Import") {
        ActionRow("Import from a folder", "Pick \"${Backup.FOLDER}\", Plume Keyboard's \"${ModelStore.FOLDER}\" folder, or the folder that holds them (for example Download). Settings, keys, history and models are all brought in") {
            if (!busy) importer.launch(null)
        }
        ActionRow("Import a settings file", "Just the settings and keys (${Backup.SETTINGS_FILE})") { if (!busy) settingsFile.launch(arrayOf("application/json", "text/plain", "*/*")) }
        ActionRow("Import a model file", "A .tar.bz2 speech model or .gguf AI model you downloaded or copied from a computer") { if (!busy) modelFile.launch(arrayOf("*/*")) }
    }

    Section("Moving from Plume Keyboard") {
        Text("1. Open Plume Keyboard, tap \"Back up & restore models\", then \"Back up models to a folder\", and pick the Download folder.\n2. Come back here, tap \"Import from a folder\" and pick Download. Every model is copied over, with nothing downloaded.\n3. Paste your API keys once in Voice (cloud voice) and AI writing (cloud AI). Plume Keyboard keeps its settings private, so keys can't be read from it.\n\nFrom then on, \"Export everything\" here saves your keys and settings too.",
            fontSize = 14.sp, modifier = Modifier.padding(14.dp))
    }
}
