package com.sappa.plume.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.sappa.plume.data.ClipStore
import com.sappa.plume.data.Dictionary
import com.sappa.plume.data.KbTheme
import com.sappa.plume.data.ModelStore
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
        SpeechModels.init(this); AiModels.init(this)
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
            "voice" -> Page("Voice typing", { page.value = "home" }) { VoicePage(prefs, tick) }
            "themes" -> Page("Theme", { page.value = "home" }) { ThemePage(prefs) }
            "prefs" -> Page("Keys & layout", { page.value = "home" }) { KeysPage(prefs) }
            "correction" -> Page("Autocorrect & punctuation", { page.value = "home" }) { CorrectionPage(prefs) }
            "ai" -> Page("AI correction", { page.value = "home" }) { AiPage(prefs) }
            "feedback" -> Page("Sound & vibration", { page.value = "home" }) { FeedbackPage(prefs) }
            "clipboard" -> Page("Clipboard", { page.value = "home" }) { ClipboardPage(prefs) }
            "about" -> Page("About", { page.value = "home" }) { AboutPage() }
            "languages" -> Page("Languages", { page.value = "home" }) { LanguagesPage(prefs) }
            "dictionary" -> Page("Dictionary & shortcuts", { page.value = "home" }) { DictionaryPage(prefs) }
            "models" -> Page("Back up & restore", { page.value = "home" }) { ModelStorageSection() }
            else -> HomePage(prefs, tick) { page.value = it }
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

private fun isEnabled(ctx: Context): Boolean {
    val imm = ctx.getSystemService(InputMethodManager::class.java)
    return imm.enabledInputMethodList.any { it.packageName == ctx.packageName }
}

private fun isSelected(ctx: Context): Boolean {
    val id = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: return false
    return id.startsWith(ctx.packageName + "/")
}

private fun hasMic(ctx: Context) =
    ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

@Composable
private fun HomePage(prefs: Prefs, tick: Int, open: (String) -> Unit) {
    val ctx = LocalContext.current
    var focusTick by remember { mutableIntStateOf(0) }
    val enabled = remember(tick, focusTick) { isEnabled(ctx) }
    val selected = remember(tick, focusTick) { isSelected(ctx) }
    var mic by remember(tick) { mutableStateOf(hasMic(ctx)) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic = it }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF6A5AE0), Brand2))).padding(24.dp)
            ) {
                Column {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Keyboard, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Plume Keyboard", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("Fast, beautiful typing with voice built in.", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                    Spacer(Modifier.height(14.dp))
                    val speechChanges by SpeechModels.changes.collectAsState()
                    val aiChanges by AiModels.changes.collectAsState()
                    val voiceModel = SpeechModels.byId(prefs.voiceModel)
                    val aiModel = AiModels.byId(prefs.aiModel)
                    val voiceReady = remember(speechChanges, tick) { SpeechModels.isInstalled(ctx, voiceModel) }
                    val aiReady = remember(aiChanges, tick) { AiModels.isInstalled(ctx, aiModel) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroChip(Icons.Rounded.Mic, if (voiceReady) voiceModel.name else "Online voice") { open("voice") }
                        HeroChip(Icons.Rounded.AutoFixHigh, if (aiReady) aiModel.name.substringBefore(" (") else "Add AI model") { open("ai") }
                    }
                }
            }
        }
        if (!enabled || !selected || !mic) item {
            Card {
                Text("Get started", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                SetupStep(1, "Turn on Plume in keyboard settings", enabled, "Open") {
                    ctx.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                SetupStep(2, "Switch to Plume Keyboard", selected, "Switch", enabledButton = enabled) {
                    ctx.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
                    focusTick++
                }
                SetupStep(3, "Allow the microphone for voice typing", mic, "Allow") {
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        item {
            var text by remember { mutableStateOf("") }
            OutlinedTextField(
                value = text, onValueChange = { text = it; focusTick++ },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                placeholder = { Text("Try your keyboard here") }, minLines = 2,
            )
        }
        item {
            Card(padding = 4.dp) {
                NavRow(Icons.Rounded.Mic, "Voice typing", "On-phone model or online, language", highlight = true) { open("voice") }
                NavRow(Icons.Rounded.Palette, "Theme", "7 themes, your own colours or photo, key shape") { open("themes") }
                NavRow(Icons.Rounded.Keyboard, "Keys & layout", "Number row, size, floating, toolbar") { open("prefs") }
                NavRow(Icons.Rounded.AutoFixHigh, "AI correction", "On-phone AI model fixes grammar & spelling", highlight = true) { open("ai") }
                NavRow(Icons.Rounded.Spellcheck, "Autocorrect & punctuation", "Suggestions, autocorrect, capitals, full stops") { open("correction") }
                NavRow(Icons.Rounded.Translate, "Languages", "English, Hindi and Telugu typing") { open("languages") }
                NavRow(Icons.Rounded.Spellcheck, "Dictionary & shortcuts", "Your words, and short codes that type whole phrases") { open("dictionary") }
                NavRow(Icons.Rounded.Vibration, "Sound & vibration", "Key haptics and clicks") { open("feedback") }
                NavRow(Icons.Rounded.ContentPaste, "Clipboard", "History and pinned items") { open("clipboard") }
                NavRow(Icons.Rounded.Tune, "Back up & restore", "Settings, keys, words and models, for after a reinstall") { open("models") }
                NavRow(Icons.Rounded.Info, "About", "Version and licences") { open("about") }
            }
        }
        item {
            Card(padding = 4.dp) {
                Text("Quick settings", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp))
                SwitchRow("Autocorrect", "Fix typos as you type, using where your finger landed on the keys", boolPref(prefs, Prefs.AUTO_CORRECT, true))
                SwitchRow("Next-word suggestions", "Suggests the next word before you start typing it", boolPref(prefs, Prefs.NEXT_WORD, true))
                SwitchRow("Swipe typing", "Slide your finger across the letters to type a word", boolPref(prefs, Prefs.GLIDE, true))
                SwitchRow("Auto-start mic", "On: starts listening as soon as you tap a text box. Off: listens only when you tap the mic", boolPref(prefs, Prefs.VOICE_AUTO_START, false))
                SwitchRow("Auto punctuation", "Full stops, commas and question marks in voice typing", boolPref(prefs, Prefs.VOICE_AUTO_PUNCT, true))
                SwitchRow("Double-space full stop", "Tap space twice to end a sentence", boolPref(prefs, Prefs.DOUBLE_SPACE, true))
                SwitchRow("AI polishes what you say", "Rewrites each finished spoken sentence in place when it finds a better version", boolPref(prefs, Prefs.AI_VOICE_TIDY, true))
            }
        }
    }
}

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
    val enabled = boolPref(prefs, Prefs.VOICE_ENABLED, true)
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
                Text("Tap the mic and keep typing", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("The keyboard stays open. The mic pulses while it listens; tap it again to stop. Long-press it to switch language.",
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
        if (engine.value == "offline" && !selectedReady) {
            Text("Download the model below. Until then Plume uses the online service.",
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
        SwitchRow("Voice typing", "Show the mic icon on the keyboard", enabled)
        SwitchRow("Auto-start mic", "On: starts listening as soon as you tap a text box, so you can just speak. Off: listens only when you tap the mic", boolPref(prefs, Prefs.VOICE_AUTO_START, false), enabled.value)
        ChoiceRow("Language", strPref(prefs, Prefs.VOICE_LANG, ""), Languages.all)
        ChoiceRow("Second language", strPref(prefs, Prefs.VOICE_LANG2, ""), listOf("" to "None") + Languages.all.drop(1))
        Text("Long-press the mic to switch between your two languages. On-phone, only Whisper models use the language setting; English models always hear English.",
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
        FixerChoice(prefs)
        FixerModels(prefs)
        SwitchRow("Re-check each sentence", "When you pause, a stronger model (Parakeet, Whisper small or Moonshine base, whichever you've downloaded) listens again and swaps in better words. Download Parakeet below for the best results", boolPref(prefs, Prefs.VOICE_RECHECK, true), enabled.value)
        VoiceCorrectionStatus(prefs)
        SwitchRow("Show words while speaking", "Words appear underlined in the text box as you speak and settle when you pause. You can keep typing at the same time", boolPref(prefs, Prefs.VOICE_LIVE, true), enabled.value)
        SwitchRow("Spoken punctuation", "Say \"comma\", \"period\", \"question mark\", \"new line\"", boolPref(prefs, Prefs.VOICE_PUNCT, true), enabled.value)
        SwitchRow("Auto capitals & spacing", "Capitalise sentences and add spaces between phrases", boolPref(prefs, Prefs.VOICE_FORMAT, true), enabled.value)
        SwitchRow("Vibrate on start and stop", null, boolPref(prefs, Prefs.VOICE_HAPTIC, true), enabled.value)
    }

    CloudVoiceSection(prefs)

    ModelStorageSection()

    Section("Try it") {
        var text by remember { mutableStateOf("") }
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(10.dp), shape = RoundedCornerShape(16.dp),
            placeholder = { Text("Tap here, then tap the mic on Plume") }, minLines = 3,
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
    // Real call to the provider with the saved key: shows its answer or its exact error.
    var testResult by remember(provider) { mutableStateOf<String?>(null) }
    ActionRow("Test key", testResult ?: "Sends one short sentence to ${provider.label} and shows the reply") {
        if (key.value.isBlank()) { testResult = "No key saved yet"; return@ActionRow }
        testResult = "Testing…"
        val k = key.value; val m = model.value.ifBlank { provider.textModel }
        Thread {
            val r = try {
                val out = com.sappa.plume.ai.CloudAi.rewrite(provider, k, m, "i has went to the market yesterday and buyed apples", com.sappa.plume.ai.AiMode.FIX)
                "Works ✓ ${provider.label} replied: \"$out\""
            } catch (e: Exception) { "Failed ✗ ${e.message ?: e.javaClass.simpleName}" }
            android.os.Handler(android.os.Looper.getMainLooper()).post { testResult = r }
        }.start()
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
        SwitchRow("Use cloud AI", "Fix, Rephrase, Formal, Shorter and voice polishing use a cloud model with your API key: far better than on-phone models. Text is sent only when you tap the wand or a spoken sentence is polished", on)
        ChoiceRow("Provider", provider, com.sappa.plume.ai.CloudProvider.entries.map { it.name to it.label })
        CloudKeyRows(prefs, p, withModel = true)
        Text("If the internet or the key fails, Plume falls back to the on-phone model. Costs are billed by the provider to your account; a sentence usually costs a fraction of a rupee.",
            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
    }
}

@Composable
private fun CloudVoiceSection(prefs: Prefs) {
    val on = boolPref(prefs, Prefs.VOICE_CLOUD, false)
    val provider = strPref(prefs, Prefs.VOICE_PROVIDER, "GEMINI")
    val p = com.sappa.plume.ai.CloudProvider.of(provider.value)
    Section("Cloud voice with your own API key") {
        SwitchRow("Use cloud voice", "Words still appear live from the on-phone model; each finished sentence is then sent to the cloud and the more accurate transcript replaces it. Best for Indian English and Hinglish", on)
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
    val voiceExport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let { com.sappa.plume.data.VoiceExport.export(ctx, it) } }
    Section("Save & restore models") {
        Text("Back up everything to a folder on the phone (for example Download): your settings, API keys, learned words, shortcuts and every downloaded model. Restore it after reinstalling Plume, or on another phone, and nothing has to be downloaded again. The backup holds your API keys, so keep it private.",
            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        status?.let {
            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
        if (!busy) {
            ActionRow("Back up everything to a folder", "Settings, keys, words, shortcuts and all downloaded models go into \"${ModelStore.FOLDER}\"") { backup.launch(null) }
            ActionRow("Restore from a folder", "Pick the \"${ModelStore.FOLDER}\" folder (or the folder that holds it)") { restore.launch(null) }
            ActionRow("Export everything for Plume Voice", "Settings, API keys and all models into \"${com.sappa.plume.data.VoiceExport.FOLDER}\". Pick the Download folder") { voiceExport.launch(null) }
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

// ---------------------------------------------------------------------------------------------
// Theme
// ---------------------------------------------------------------------------------------------

@Composable
private fun ThemePage(prefs: Prefs) {
    val theme = strPref(prefs, Prefs.THEME, "system")
    val borders = boolPref(prefs, Prefs.KEY_BORDERS, true)
    val ctx = LocalContext.current
    val options = listOf("system" to "Match phone") + KbTheme.ALL.map { it.id to it.name } + ("custom" to "Your colours")
    var customTick by remember { mutableStateOf(0) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxWidth().height(((options.size + 1) / 2 * 150).dp),
        userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(options) { (id, name) ->
            val t = remember(id, customTick) { KbTheme.resolve(ctx, id) }
            val sel = theme.value == id
            Column(
                Modifier.clip(RoundedCornerShape(20.dp))
                    .border(BorderStroke(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(20.dp))
                    .clickable { theme.value = id }.padding(8.dp)
            ) {
                MiniKeyboard(t, borders.value)
                Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    if (sel) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    if (theme.value == "custom") CustomThemeEditor(prefs) { customTick++ }
    Section("Keys") {
        SwitchRow("Key borders", "Off gives a flat, borderless look", borders)
        ChoiceRow("Key shape", strPref(prefs, Prefs.KEY_SHAPE, "rounded"),
            listOf("rounded" to "Rounded", "square" to "Square", "round" to "Extra round"))
    }
}

private val swatches = listOf(
    0xFFFFFFFF, 0xFFF1EBE1, 0xFFE9ECF2, 0xFFFDE2E4, 0xFFDDEFE3, 0xFFDCE8F7, 0xFFB0B8C8,
    0xFF35373F, 0xFF1A1B20, 0xFF000000, 0xFF1A3A50, 0xFF243A2F, 0xFF3B2340, 0xFF4A2B1A,
).map { it.toInt() }
private val accents = listOf(
    0xFF4F5BD5, 0xFF2D7FF9, 0xFF00A6A6, 0xFF2EAD5B, 0xFFE0A800, 0xFFF26B1D, 0xFFE5394A, 0xFFD5487C, 0xFF8E44D9, 0xFF5D6472,
).map { it.toInt() }

@Composable
private fun ColorChoices(title: String, colors: List<Int>, state: MutableState<Int>) {
    Text(title, fontSize = 15.sp, modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 6.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEach { c ->
            val sel = (state.value or 0xFF000000.toInt()) == c
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(50)).background(Color(c))
                .border(BorderStroke(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(50))
                .clickable { state.value = c })
        }
    }
}

@Composable
private fun CustomThemeEditor(prefs: Prefs, changed: () -> Unit) {
    val ctx = LocalContext.current
    val key = intPref(prefs, Prefs.CUSTOM_KEY, 0xFFFFFFFF.toInt())
    val bg = intPref(prefs, Prefs.CUSTOM_BG, 0xFFE9ECF2.toInt())
    val accent = intPref(prefs, Prefs.CUSTOM_ACCENT, 0xFF4F5BD5.toInt())
    val image = boolPref(prefs, Prefs.BG_IMAGE, false)
    val dim = intPref(prefs, Prefs.BG_DIM, 25)
    LaunchedEffect(key.value, bg.value, accent.value) { changed() }
    var problem by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) Thread {
            val ok = runCatching { saveBackgroundPhoto(ctx, uri) }.getOrDefault(false)
            if (ok) { prefs.put(Prefs.BG_IMAGE, false); prefs.put(Prefs.BG_IMAGE, true); image.value = true; problem = null }
            else problem = "Couldn't open that picture"
        }.start()
    }
    Section("Your colours") {
        ColorChoices("Keys", swatches, key)
        ColorChoices("Background", swatches, bg)
        ColorChoices("Accent (Enter key, highlights)", accents, accent)
        Spacer(Modifier.height(8.dp))
        ActionRow(if (image.value) "Change background photo" else "Use a photo as background", "Pick any picture from your phone") { picker.launch("image/*") }
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp)) }
        if (image.value) {
            SliderRow("Darken photo", dim, 0..80, 5, { "$it%" })
            SwitchRow("Show background photo", null, image)
        }
    }
}

/** Copies a picked photo into the app (scaled to at most 1600 px) for the keyboard background. */
private fun saveBackgroundPhoto(ctx: Context, uri: Uri): Boolean {
    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
    if (opts.outWidth <= 0) return false
    var sample = 1
    while (maxOf(opts.outWidth, opts.outHeight) / sample > 1600) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return false
    java.io.File(ctx.filesDir, com.sappa.plume.ime.PlumeInputMethodService.BG_FILE).outputStream().use {
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it)
    }
    return true
}

@Composable
private fun MiniKeyboard(t: KbTheme, borders: Boolean) {
    Column(
        Modifier.fillMaxWidth().aspectRatio(1.7f).clip(RoundedCornerShape(14.dp)).background(Color(t.bg)).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val rows = listOf(10 to 0f, 9 to 0.05f, 9 to 0f)
        rows.forEachIndexed { r, (n, _) ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(n) { i ->
                    val fn = r == 2 && (i == 0 || i == n - 1)
                    Box(Modifier.weight(if (fn) 1.4f else 1f).fillMaxSize().clip(RoundedCornerShape(3.dp))
                        .background(if (borders || fn) Color(if (fn) t.keyFn else t.key) else Color.Transparent))
                }
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.weight(1.4f).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Color(t.keyFn)))
            Box(Modifier.weight(5f).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(if (borders) Color(t.key) else Color(t.keyFn).copy(alpha = 0.4f)))
            Box(Modifier.weight(1.4f).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Color(t.accent)))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Other pages
// ---------------------------------------------------------------------------------------------

@Composable
private fun KeysPage(prefs: Prefs) {
    Section("Layout") {
        SwitchRow("Number row", "Always show 1–0 above the letters", boolPref(prefs, Prefs.NUMBER_ROW, false))
        SwitchRow("Emoji key", "Show the emoji key next to the space bar", boolPref(prefs, Prefs.EMOJI_KEY, true))
        SwitchRow("Long-press for symbols", "Show symbol hints on letter keys", boolPref(prefs, Prefs.SYMBOL_HINTS, true))
        ChoiceRow("One-handed mode", strPref(prefs, Prefs.ONE_HANDED, "off"),
            listOf("off" to "Off", "right" to "Right hand", "left" to "Left hand"))
        SliderRow("Keyboard height", intPref(prefs, Prefs.KEY_HEIGHT, 100), 80..130, 5, { "$it%" })
        SliderRow("Letter size", intPref(prefs, Prefs.KEY_TEXT, 100), 85..130, 5, { "$it%" })
    }
    Section("Floating keyboard") {
        SwitchRow("Floating keyboard", "A smaller keyboard you can drag anywhere along the bottom. Drag the bar on top to move it", boolPref(prefs, Prefs.FLOATING, false))
        SliderRow("Floating width", intPref(prefs, Prefs.FLOAT_WIDTH, 88), 60..100, 4, { "$it%" })
    }
    Section("Toolbar") {
        Text("Choose the buttons above the keys (shown when you're not typing a word).",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        val bar = strPref(prefs, Prefs.TOOLBAR, Prefs.DEFAULT_TOOLBAR)
        val on = bar.value.split(',').filter { it.isNotEmpty() }
        listOf("FIX" to "AI fix (magic wand)", "CLIPBOARD" to "Clipboard", "TEXT_EDIT" to "Text editing", "EMOJI" to "Emoji",
            "ONE_HANDED" to "One-handed mode", "FLOAT" to "Floating keyboard", "THEMES" to "Themes", "SETTINGS" to "Settings (always shown)",
            "LANG" to "Typing language (EN / हि / తె)", "AUTO_MIC" to "Auto-mic on/off", "HIDE" to "Hide keyboard").forEach { (id, label) ->
            val checked = id in on
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(enabled = id != "SETTINGS") {
                val order = listOf("FIX", "CLIPBOARD", "TEXT_EDIT", "EMOJI", "ONE_HANDED", "FLOAT", "THEMES", "SETTINGS", "LANG", "AUTO_MIC", "HIDE")
                val next = if (checked) on - id else on + id
                bar.value = order.filter { it in next }.joinToString(",")
            }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Checkbox(checked = checked || id == "SETTINGS", onCheckedChange = null, enabled = id != "SETTINGS")
            }
        }
    }
    Section("Keys") {
        SwitchRow("Popup on key press", "Show a larger letter above your finger", boolPref(prefs, Prefs.POPUP_ON_PRESS, true))
        SliderRow("Long-press delay", intPref(prefs, Prefs.LONG_PRESS_MS, 300), 150..700, 50, { "$it ms" })
    }
    Text("Tips: slide on the space bar to move the cursor. Swipe left from delete to remove whole words. Long-press the space bar to switch keyboards.",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
}

@Composable
private fun LanguagesPage(prefs: Prefs) {
    val langs = strPref(prefs, Prefs.LANGUAGES, "en")
    val on = langs.value.split(',').filter { it.isNotEmpty() }.toSet().ifEmpty { setOf("en") }
    Section("Typing languages") {
        Text("Turn on the languages you type in. With more than one, a globe key next to the space bar switches between them.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        com.sappa.plume.data.TypingLanguages.all.forEach { l ->
            val checked = l.id in on
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable {
                val next = if (checked) on - l.id else on + l.id
                if (next.isNotEmpty()) langs.value = com.sappa.plume.data.TypingLanguages.all.map { it.id }.filter { it in next }.joinToString(",")
            }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l.name, fontSize = 16.sp)
                    Text(when (l.id) {
                        "hi" -> "Type \"namaste aap kaise hain\" and get नमस्ते आप कैसे हैं"
                        "te" -> "Type \"meeru ela unnaru\" and get మీరు ఎలా ఉన్నారు"
                        else -> "Suggestions, autocorrect, swipe typing and next-word"
                    }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Checkbox(checked = checked, onCheckedChange = null)
            }
        }
    }
    Section("How Hindi and Telugu typing works") {
        Text("Type the word as it sounds in English letters. The word appears in Hindi or Telugu as you type, and other spellings show above the keys. " +
            "Tap the English word on the right to keep English (mixed typing); common English words like \"phone\" or \"ok\" stay English on their own. " +
            "Plume remembers the spelling you pick. Everything works offline.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(14.dp))
    }
}

@Composable
private fun DictionaryPage(prefs: Prefs) {
    val ctx = LocalContext.current
    val dict = remember { Dictionary.get(ctx) }
    var words by remember { mutableStateOf(dict.learnedWords()) }
    var shortcuts by remember { mutableStateOf(com.sappa.plume.data.Shortcuts.all(ctx).toList()) }
    var newWord by remember { mutableStateOf("") }
    var wordProblem by remember { mutableStateOf<String?>(null) }
    var editShortcut by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showAllWords by remember { mutableStateOf(false) }

    Section("Text shortcuts") {
        Text("Type a short code and tap the phrase above the keys. For example \"omw\" becomes \"On my way!\".",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        ActionRow("Add a shortcut", "A code without spaces, and the phrase it types") { editShortcut = "" to "" }
        shortcuts.forEach { (code, phrase) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { editShortcut = code to phrase }
                .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(code, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(phrase, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                IconButton(onClick = { com.sappa.plume.data.Shortcuts.remove(ctx, code); shortcuts = com.sappa.plume.data.Shortcuts.all(ctx).toList() }) {
                    Icon(Icons.Rounded.Close, "Delete $code")
                }
            }
        }
    }
    Section("Personal dictionary") {
        Text("Words here are always suggested and never autocorrected. Plume adds words you type; you can add or remove them.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newWord, { newWord = it; wordProblem = null }, label = { Text("Add a word") }, singleLine = true,
                modifier = Modifier.weight(1f))
            TextButton(onClick = {
                if (dict.addWord(newWord)) { newWord = ""; words = dict.learnedWords() }
                else wordProblem = "Use one word of letters (2 to 30)"
            }) { Text("Add") }
        }
        wordProblem?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 14.dp)) }
        if (!dict.isLoaded()) Text("Loading…", fontSize = 13.sp, modifier = Modifier.padding(14.dp))
        else if (words.isEmpty()) Text("No words yet", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(14.dp))
        (if (showAllWords) words else words.take(60)).forEach { w ->
            Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(w, fontSize = 15.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { dict.forget(w); words = dict.learnedWords() }) { Icon(Icons.Rounded.Close, "Remove $w") }
            }
        }
        if (!showAllWords && words.size > 60) ActionRow("Show all ${words.size} words") { showAllWords = true }
    }

    editShortcut?.let { (oldCode, oldPhrase) ->
        var code by remember(oldCode) { mutableStateOf(oldCode) }
        var phrase by remember(oldCode) { mutableStateOf(oldPhrase) }
        AlertDialog(
            onDismissRequest = { editShortcut = null },
            title = { Text(if (oldCode.isEmpty()) "Add shortcut" else "Edit shortcut") },
            text = {
                Column {
                    OutlinedTextField(code, { code = it.replace(" ", "") }, label = { Text("Shortcut, e.g. omw") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(phrase, { phrase = it }, label = { Text("Phrase, e.g. On my way!") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = code.isNotBlank() && phrase.isNotBlank(), onClick = {
                    if (oldCode.isNotEmpty() && oldCode != code.lowercase()) com.sappa.plume.data.Shortcuts.remove(ctx, oldCode)
                    com.sappa.plume.data.Shortcuts.put(ctx, code, phrase)
                    shortcuts = com.sappa.plume.data.Shortcuts.all(ctx).toList(); editShortcut = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editShortcut = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CorrectionPage(prefs: Prefs) {
    val ctx = LocalContext.current
    var cleared by remember { mutableStateOf(false) }
    Section("Suggestions") {
        SwitchRow("Show suggestions", "Word suggestions above the keys", boolPref(prefs, Prefs.SUGGESTIONS, true))
        SwitchRow("Swipe typing", "Slide your finger from letter to letter to type a word; a trail follows your finger and other guesses appear above the keys", boolPref(prefs, Prefs.GLIDE, true))
        SwitchRow("Next-word suggestions", "After a space, suggests the word you're most likely to type next, and learns your own phrases", boolPref(prefs, Prefs.NEXT_WORD, true))
        SwitchRow("Autocorrect", "Fix typos when you press space or punctuation. Uses where your finger landed to pick the right word. Press delete right after to undo", boolPref(prefs, Prefs.AUTO_CORRECT, true))
        SwitchRow("Learn new words", "Remembers words you type, on this phone only", boolPref(prefs, Prefs.LEARN_WORDS, true))
        SwitchRow("Emoji suggestions", "Shows a matching emoji while you type a word like \"love\" or \"pizza\"", boolPref(prefs, Prefs.EMOJI_SUGGEST, true))
        ActionRow("Clear learned words", if (cleared) "Cleared" else "Long-press a suggestion to forget one word") {
            Dictionary.get(ctx).clearLearned(); cleared = true
        }
    }
    Section("Punctuation & capitals") {
        SwitchRow("Auto-capitalisation", "Capitalise the first word of each sentence", boolPref(prefs, Prefs.AUTO_CAP, true))
        SwitchRow("Double-space full stop", "Tap space twice to type a full stop and space", boolPref(prefs, Prefs.DOUBLE_SPACE, true))
        SwitchRow("Auto punctuation in voice typing", "The speech model adds full stops, commas and question marks", boolPref(prefs, Prefs.VOICE_AUTO_PUNCT, true))
        SwitchRow("Spoken punctuation", "Say \"comma\", \"full stop\", \"question mark\", \"new line\"", boolPref(prefs, Prefs.VOICE_PUNCT, true))
    }
    Section("AI correction") {
        SwitchRow("AI polishes what you say", "Rewrites each finished spoken sentence in place (needs an AI model)", boolPref(prefs, Prefs.AI_VOICE_TIDY, true))
        SwitchRow("Show the AI fix button", "Magic-wand icon above the keys fixes the sentence you're typing", boolPref(prefs, Prefs.AI_FIX_BUTTON, true))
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
                Text("Fix grammar & spelling with AI", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("Tap the magic-wand icon above the keys, then choose Fix, Rephrase, Formal or Shorter. It works on the sentence you're writing, or the text you've selected. On 8 GB phones, Qwen3 4B gives the best on-phone results.",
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
            "Paste the download link of one .gguf file, for example from Hugging Face (open the file, then copy the link of its download button). Works best with Qwen 2.5 instruct models under 3 GB (Q4_K_M), because Plume talks to the model in Qwen's chat format. Other chat models may give weaker fixes.",
            "https://huggingface.co/…/resolve/main/model-q4_k_m.gguf",
        ) { name, url -> AiModels.addCustom(ctx, name, url) }
    }

    CloudAiSection(prefs)

    Section("Options") {
        SwitchRow("Show the fix button", "Magic-wand icon in the row above the keys", boolPref(prefs, Prefs.AI_FIX_BUTTON, true))
    }
    ModelStorageSection()
    Text("Corrections as you type (autocorrect and suggestions) still use the fast built-in dictionary, because an AI model is too slow to run on every key press. The AI fix button and voice tidy-up use the model. English only for now.",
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
private fun FeedbackPage(prefs: Prefs) {
    val vib = boolPref(prefs, Prefs.VIBRATE, true)
    val snd = boolPref(prefs, Prefs.SOUND, false)
    Section("Vibration") {
        SwitchRow("Vibrate on key press", null, vib)
        SliderRow("Strength", intPref(prefs, Prefs.VIBRATE_STRENGTH, 35), 5..100, 5, { "$it" }, vib.value)
    }
    Section("Sound") {
        SwitchRow("Sound on key press", null, snd)
        SliderRow("Volume", intPref(prefs, Prefs.SOUND_VOLUME, 40), 5..100, 5, { "$it%" }, snd.value)
    }
}

@Composable
private fun ClipboardPage(prefs: Prefs) {
    val ctx = LocalContext.current
    var cleared by remember { mutableStateOf(false) }
    Section("Clipboard") {
        SwitchRow("Clipboard history", "Keep text you copy so you can paste it later. Stored on this phone only", boolPref(prefs, Prefs.CLIPBOARD, true))
        ActionRow("Clear clipboard history", if (cleared) "Cleared (pinned items kept)" else "Pinned items are kept") {
            ClipStore.get(ctx).clear(); cleared = true
        }
    }
    Text("Open the clipboard from the toolbar above the keys. Recently copied text also shows as a one-tap paste chip.",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
}

@Composable
private fun AboutPage() {
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    Card {
        Text("Plume Keyboard $version", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text("Everything you type stays on your phone. Plume only goes online to download a speech or AI model you pick. With an on-phone model, your voice never leaves the phone; with the online service, it goes to your phone's speech provider.",
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Section("Open-source licences") {
        Text("Icons: Material Icons by Google, Apache License 2.0.\nWord lists: wordfreq by Robyn Speer (English and Hindi, CC BY-SA 4.0); Telugu words from FrequencyWords by Hermit Dave (CC BY-SA 4.0). Emoji keywords: Unicode CLDR (Unicode licence). Next-word data: word-pair counts from Peter Norvig's ngrams.\nSpeech: sherpa-onnx (Apache 2.0) with Kroko (Banafo), NVIDIA Nemotron, Moonshine, Whisper, Parakeet, Qwen3-ASR and Omnilingual models under their own open licences.\nAI correction: llama.cpp (MIT) with Qwen 2.5 models (Qwen licence / Apache 2.0).",
            fontSize = 13.5.sp, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        ActionRow("wordfreq on GitHub") {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/rspeer/wordfreq"))) }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("Made with care.", Modifier.fillMaxWidth().padding(8.dp), textAlign = TextAlign.Center,
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}



/** Says plainly whether re-check and AI polish can run, and what they use, so it's never a guess. */
@Composable
private fun VoiceCorrectionStatus(prefs: Prefs) {
    val ctx = LocalContext.current
    val cloudVoice = prefs.voiceCloud && prefs.voiceProvider.voiceModel != null && prefs.cloudKey(prefs.voiceProvider).isNotBlank()
    val recheckModel = com.sappa.plume.voice.Rechecker.pick(ctx)
    val main = SpeechModels.byId(prefs.voiceModel)
    val livePcm = prefs.voiceEngine == "offline" && main.isStreaming
    val recheck = when {
        !livePcm -> "Re-check: off. It works with a live model (Kroko or Nemotron); your current voice setup has no audio to re-check"
        !prefs.voiceRecheck && !cloudVoice -> "Re-check: switched off"
        cloudVoice -> "Re-check: on, using your cloud voice"
        recheckModel != null -> "Re-check: on, using ${recheckModel.name}"
        else -> "Re-check: not working. Download Parakeet 0.6B, Whisper small or Moonshine base below"
    }
    val aiCloud = prefs.voiceFixer == "cloud" && prefs.aiCloudKey.isNotBlank()
    val aiLocal = AiModels.isInstalled(ctx, AiModels.byId(prefs.aiModel))
    val polish = when {
        prefs.voiceFixer == "cloud" && !aiCloud && aiLocal -> "Fixing: no cloud key yet, using ${AiModels.byId(prefs.aiModel).name} on the phone"
        prefs.voiceFixer == "cloud" && !aiCloud -> "Fixing: add your cloud AI key on the AI page"
        aiCloud -> "Fixing: on, using cloud AI"
        aiLocal -> "Fixing: on, using ${AiModels.byId(prefs.aiModel).name}"
        else -> "Fixing: the on-phone model downloads by itself on Wi-Fi (or download it on the AI page)"
    }
    Text("$recheck\n$polish\nWhen a sentence is improved, \"Improved by re-check\" or \"Polished by AI\" shows above the keys for 5 seconds (tap to undo).",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}


/** The two Qwen3 fixing models right on the Voice page, with download state. */
@Composable
private fun FixerModels(prefs: Prefs) {
    val ctx = LocalContext.current
    val modelId = strPref(prefs, Prefs.AI_MODEL, AiModels.DEFAULT_ID)
    val progress by AiModels.progress.collectAsState()
    val changes by AiModels.changes.collectAsState()
    AiModels.all.filter { it.id == "qwen3-0.6b" || it.id == "qwen3-1.7b" }.forEach { m ->
        val installed = remember(changes) { AiModels.isInstalled(ctx, m) }
        AiModelRow(m, installed, progress[m.id], m.id == modelId.value,
            onUse = { modelId.value = m.id },
            onDownload = { modelId.value = m.id; AiModels.downloadAsync(ctx, m) },
            onDelete = { AiModels.delete(ctx, m) })
    }
}

/** One choice for who fixes spoken sentences; the same setting as "Use cloud AI" on the AI page. */
@Composable
private fun FixerChoice(prefs: Prefs) {
    val cloud = boolPref(prefs, Prefs.AI_CLOUD, false)
    val bridge = remember { mutableStateOf(if (cloud.value) "cloud" else "phone") }
    LaunchedEffect(bridge.value) { cloud.value = bridge.value == "cloud" }
    ChoiceRow("Fix sentences with", bridge, listOf("phone" to "On-phone model", "cloud" to "Cloud API (your key)"))
}
