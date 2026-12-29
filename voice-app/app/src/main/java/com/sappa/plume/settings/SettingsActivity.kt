package com.sappa.plume.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sappa.plume.ai.Cloud
import com.sappa.plume.ai.Provider
import com.sappa.plume.bubble.BubbleService
import com.sappa.plume.bubble.MicService
import com.sappa.plume.data.Backup
import com.sappa.plume.data.History
import com.sappa.plume.data.Prefs
import com.sappa.plume.dictation.Dictation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        Dictation.init(this)
        setContent {
            PlumeTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Home(prefs, resumeTick.intValue)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
        // The microphone service must be started while one of the app's screens is showing.
        val prefs = Prefs(this)
        if (prefs.bubbleOn && BubbleService.isEnabled(this)) MicService.startFromApp(this)
    }
}

private val Brand = Color(0xFF4F5BD5)

@Composable
private fun PlumeTheme(content: @Composable () -> Unit) {
    val scheme: ColorScheme = if (isSystemInDarkTheme()) darkColorScheme(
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
// Building blocks
// ---------------------------------------------------------------------------------------------

@Composable
private fun Card(padding: androidx.compose.ui.unit.Dp = 18.dp, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(padding)
    ) { content() }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
    Card(padding = 4.dp) { content() }
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
}

@Composable
private fun SwitchRow(title: String, subtitle: String? = null, state: MutableState<Boolean>) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .clickable { state.value = !state.value }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = state.value, onCheckedChange = { state.value = it })
    }
}

@Composable
private fun SliderRow(title: String, state: MutableState<Int>, range: IntRange, step: Int, label: (Int) -> String) {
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
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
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

@Composable
private fun SetupStep(n: Int, label: String, done: Boolean, action: String, onClick: () -> Unit) {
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
        if (!done) FilledTonalButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 16.dp)) { Text(action) }
    }
}

/** API key for [p]: hidden by default, with Paste, Test and a link to get a key. */
@Composable
private fun KeyRows(prefs: Prefs, p: Provider, onChange: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember(p) { mutableStateOf(prefs.key(p)) }
    var show by remember(p) { mutableStateOf(false) }
    var status by remember(p) { mutableStateOf<String?>(null) }
    fun save(v: String) { key = v.trim(); prefs.put(p.keyPref, key); status = null; onChange() }
    OutlinedTextField(
        value = key, onValueChange = { save(it) },
        label = { Text("${p.label} API key") },
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Hide" else "Show") }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = {
            val clip = ctx.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
            if (clip.isNotBlank()) save(clip)
        }) { Text("Paste") }
        TextButton(enabled = key.isNotBlank(), onClick = {
            status = "Checking…"
            scope.launch {
                val r = withContext(Dispatchers.IO) { Cloud.testKey(p, key) }
                status = if (r == null) "✓ Key works" else "✗ $r"
            }
        }) { Text("Test") }
        TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(p.keyUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) {
            Text("Get a key")
        }
        Spacer(Modifier.weight(1f))
    }
    status?.let { Hint(it) }
}

/** Model name (advanced): empty means the default. */
@Composable
private fun ModelRow(prefs: Prefs, key: String, default: String, label: String) {
    var v by remember(key) { mutableStateOf(prefs.sp.getString(key, "") ?: "") }
    OutlinedTextField(
        value = v, onValueChange = { v = it.trim(); prefs.put(key, v) },
        label = { Text(label) }, placeholder = { Text(default) }, singleLine = true,
        supportingText = { Text("Leave empty for $default") },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
    )
}

private fun hasMic(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private val languages = listOf(
    "" to "Detect automatically",
    "en" to "English",
    "te-en" to "Telugu + English (mixed)",
    "hi-en" to "Hindi + English (mixed)",
    "te" to "Telugu",
    "hi" to "Hindi",
    "ta" to "Tamil",
    "kn" to "Kannada",
    "ml" to "Malayalam",
    "mr" to "Marathi",
    "bn" to "Bengali",
)

// ---------------------------------------------------------------------------------------------
// The one screen
// ---------------------------------------------------------------------------------------------

@Composable
private fun Home(prefs: Prefs, tick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    val mic = remember(tick, refresh) { hasMic(ctx) }
    val access = remember(tick, refresh) { BubbleService.isEnabled(ctx) }
    val stt = strPref(prefs, Prefs.STT_PROVIDER, Provider.GROQ.name)
    val sttProvider = Provider.of(stt.value, Provider.GROQ)
    val hasKey = remember(tick, refresh, stt.value) { prefs.key(sttProvider).isNotBlank() }
    val bubbleOn = boolPref(prefs, Prefs.BUBBLE_ON, true)
    val state by Dictation.state.collectAsState()
    val busy by Dictation.busy.collectAsState()
    val ready = mic && access && hasKey
    var explain by remember { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(horizontal = 16.dp).navigationBarsPadding().imePadding()
    ) {
        Spacer(Modifier.height(12.dp))
        // Hero
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF6A5AE0), Color(0xFF2F80ED), Color(0xFF00B4D8))))
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(if (state != Dictation.State.IDLE) Color(0xFFFF5F6D) else Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Mic, null, tint = Color.White) }
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text("Plume Voice", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(when {
                        state != Dictation.State.IDLE -> "Listening… tap the mic to stop"
                        busy -> "Writing what you said…"
                        ready -> "Ready: tap a text box, then the mic"
                        else -> "Finish the setup below"
                    }, color = Color.White.copy(alpha = 0.88f), fontSize = 13.5.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.16f))
                    .clickable { bubbleOn.value = !bubbleOn.value }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Mic in other apps", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Shows only while the keyboard is open", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                }
                Switch(checked = bubbleOn.value, onCheckedChange = { bubbleOn.value = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = Brand))
            }
        }

        // Try it
        Spacer(Modifier.height(14.dp))
        var tryText by remember { mutableStateOf("") }
        OutlinedTextField(
            value = tryText, onValueChange = { tryText = it },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), minLines = 3,
            placeholder = { Text(if (ready) "Tap here, then tap the mic and speak" else "Try it here after setup") },
        )

        if (!ready) {
            Spacer(Modifier.height(14.dp))
            Card {
                Text("Set up in three steps", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                SetupStep(1, "Allow the microphone", mic, "Allow") { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                SetupStep(2, "Let Plume Voice type into other apps", access, "Turn on") { explain = true }
                SetupStep(3, "Add your ${sttProvider.label} API key (below)", hasKey, "Get key") {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sttProvider.keyUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                if (!access) Hint("If Android says \"Restricted setting\": open App info, tap ⋮ and choose \"Allow restricted settings\", then try again.")
            }
        }

        // Speech
        Section("Speech to text") {
            ChoiceRow("Service", stt, Provider.speech.map { it.name to it.label })
            Hint(sttProvider.note)
            KeyRows(prefs, sttProvider) { refresh++ }
            ModelRow(prefs, "stt_model_${sttProvider.id}", sttProvider.sttModel.orEmpty(), "Speech model")
        }

        // Language
        Section("Language") {
            ChoiceRow("You speak", strPref(prefs, Prefs.LANGUAGE, ""), languages)
            ChoiceRow("Write Indian-language words in", strPref(prefs, Prefs.SCRIPT, "native"),
                listOf("native" to "Their own script (తెలుగు, हिन्दी)", "latin" to "English letters (telugu lo)"))
            var vocab by remember { mutableStateOf(prefs.vocabulary) }
            OutlinedTextField(
                value = vocab, onValueChange = { vocab = it; prefs.put(Prefs.VOCABULARY, it) },
                label = { Text("Names and words to get right") }, placeholder = { Text("Sappa, Hyderabad, Plume") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), shape = RoundedCornerShape(16.dp),
            )
        }

        // Formatting
        val formatOn = boolPref(prefs, Prefs.FORMAT_ON, true)
        val fmt = strPref(prefs, Prefs.FORMAT_PROVIDER, "same")
        Section("Formatting") {
            SwitchRow("Format with AI", "Punctuation, capitals, lists and paragraphs; removes um and uh. Your words stay the same", formatOn)
            if (formatOn.value) {
                ChoiceRow("Formatting by", fmt, listOf("same" to "Same service as speech") + Provider.entries.map { it.name to it.label })
                val fp = if (fmt.value == "same") sttProvider else Provider.of(fmt.value, sttProvider)
                if (fp != sttProvider) KeyRows(prefs, fp)
                ModelRow(prefs, "text_model_${fp.id}", fp.textModel, "Formatting model")
                if (fp == Provider.GEMINI && sttProvider == Provider.GEMINI) Hint("Gemini hears and formats in one request.")
            }
        }

        // Mic
        Section("Mic") {
            SliderRow("Send after a pause of", intPref(prefs, Prefs.PAUSE_MS, 900), 500..2500, 100, { "%.1f s".format(it / 1000f) })
            SliderRow("Stop after silence", intPref(prefs, Prefs.AUTO_STOP, 20), 0..60, 5, { if (it == 0) "Never" else "$it s" })
            SliderRow("Mic size", intPref(prefs, Prefs.BUBBLE_SIZE, 40), 32..64, 4, { "$it dp" })
            SwitchRow("Vibrate on start and stop", null, boolPref(prefs, Prefs.HAPTICS, true))
            ChoiceRow("How to type", strPref(prefs, Prefs.INSERT_METHOD, "auto"), listOf(
                "auto" to "Automatic (recommended)",
                "type" to "Set the text only (never touches the clipboard)",
                "paste" to "Paste (for apps that ignore typing)",
            ))
            Hint("Long-press the mic for Fix, Formal, Friendly, Shorter, Copy last dictation and Hide.")
        }

        // History
        val saveHistory = boolPref(prefs, Prefs.SAVE_HISTORY, true)
        val items by History.items.collectAsState()
        Section("Recent dictations") {
            SwitchRow("Keep history", "Saved only on this phone", saveHistory)
            if (items.isEmpty()) Hint("Nothing yet.")
            items.take(8).forEach { h ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Plume Voice", h.text))
                        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                    }.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Column {
                        Text(h.text, fontSize = 14.5.sp, maxLines = 3)
                        Text(h.app.ifBlank { "Plume Voice" } + " · tap to copy", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (items.isNotEmpty()) TextButton(onClick = { History.clear(ctx) }, modifier = Modifier.padding(start = 6.dp)) { Text("Clear history") }
        }

        // Backup
        val withKeys = remember { mutableStateOf(true) }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) scope.launch {
                val msg = withContext(Dispatchers.IO) { runCatching { Backup.export(ctx, uri, withKeys.value, true) }.getOrElse { "Couldn't save: ${it.message}" } }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }
        }
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                val msg = withContext(Dispatchers.IO) { runCatching { Backup.import(ctx, uri) }.getOrElse { "Couldn't import: ${it.message}" } }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                (ctx as? android.app.Activity)?.recreate()
            }
        }
        Section("Export and import") {
            SwitchRow("Include API keys", "Keep the file private", withKeys)
            ActionRow("Export settings", "One small file with all settings, keys and history") { exporter.launch(Backup.FILE_NAME) }
            ActionRow("Import settings", "From a Plume Voice export (1.x exports work too)") { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }
        }

        Section("Privacy") {
            Hint("Nothing is sent until you tap the mic. Then only your speech goes to the service you chose, with your key, and the text comes back. " +
                "The mic is off the rest of the time. The accessibility permission is used only to find the text box you're in (never password boxes) and type into it.")
            ActionRow("Accessibility settings", if (access) "Plume Voice is on" else "Turn on Plume Voice to type into apps") { explain = true }
        }
        if (Build.VERSION.SDK_INT >= 33 && mic && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            TextButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
                Text("Show the \"Speak\" notification", fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    if (explain) AlertDialog(
        onDismissRequest = { explain = false },
        title = { Text("Type into other apps") },
        text = {
            Text("Plume Voice uses Android's accessibility service to:\n\n• notice when you're in a text box with the keyboard open, so the mic appears there\n• type your words into it\n\nIt never looks at password boxes and doesn't read, collect or share anything else on your screen. On the next screen, open \"Plume Voice\" (it may be under \"Downloaded apps\") and turn it on.")
        },
        confirmButton = { TextButton(onClick = {
            explain = false
            runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }) { Text("Open settings") } },
        dismissButton = { TextButton(onClick = { explain = false }) { Text("Not now") } },
    )
}
