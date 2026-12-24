package com.sappa.plume.agent.ui

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.sappa.plume.agent.BuildConfig
import com.sappa.plume.agent.assistant.WakeService
import com.sappa.plume.agent.control.ControlService
import com.sappa.plume.agent.ui.Agent.State

/** The listening sheet at the bottom of the screen. */
class AgentActivity : ComponentActivity() {
    private lateinit var agent: Agent
    private var typing by mutableStateOf(false)
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() else typing = true }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        agent = Agent(this, lifecycleScope) { finish() }
        setContent { AgentTheme { Sheet(agent, typing, { typing = true; agent.stop() }, { typing = false; begin() }) } }
        // The emulator test hands commands over as text. The app people install ignores this.
        val given = take() ?: if (BuildConfig.TEST_AUDIO) intent.getStringExtra("say") else null
        if (given != null) agent.submit(given) else begin()
    }

    private fun begin() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) agent.listen()
        else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    /** Asked for again while the sheet is open: start over. */
    override fun onNewIntent(intent: Intent) { 
        super.onNewIntent(intent)
        typing = false
        val given = take()
        if (given != null) { agent.stop(); agent.submit(given) } else if (!agent.micOn) begin()
    }

    override fun onStart() { super.onStart(); WakeService.sheet(true); ControlService.instance?.sheet(true) }

    override fun onStop() {
        super.onStop()
        // Never keep listening out of sight.
        agent.stop()
        WakeService.sheet(false)
        ControlService.instance?.sheet(false)
        if (!isChangingConfigurations) finish()
    }

    override fun onDestroy() { agent.release(); super.onDestroy() }

    companion object {
        /** A sentence already heard by live listening. Kept here, not in the intent, so that other apps can't pass one in. */
        private var heard: String? = null
        private fun take() = heard.also { heard = null }

        /** Opens the sheet with [sentence] as if it had been spoken there. */
        fun saying(c: Context, sentence: String): Intent { heard = sentence; return intent(c) }

        fun intent(c: Context): Intent = Intent(c, AgentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}

/** Quick Settings tile: opens the sheet from any app. */
class AgentTileService : TileService() {
    override fun onStartListening() { qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() } }

    @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val i = AgentActivity.intent(this)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 4, i, PendingIntent.FLAG_IMMUTABLE)) else startActivityAndCollapse(i)
    }
}

@Composable
private fun Sheet(agent: Agent, typing: Boolean, onType: () -> Unit, onSpeak: () -> Unit) {
    // Plain taps, not clickable(): a clickable background takes keyboard focus, and Enter would then close the sheet.
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).pointerInput(Unit) { detectTapGestures { agent.cancel() } }, contentAlignment = Alignment.BottomCenter) {
        Surface(
            Modifier.fillMaxWidth().widthIn(max = 560.dp).imePadding().pointerInput(Unit) { detectTapGestures { } },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 12.dp,
        ) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 22.dp, vertical = 18.dp).heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                when (val s = agent.state) {
                    is State.Listening -> if (typing) Typing(agent, onSpeak) else Listening(agent, s, onType)
                    is State.Working -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp); Spacer(Modifier.width(14.dp)); Text("\"${agent.heard}\"", fontSize = 17.sp)
                    }
                    is State.Confirm -> Confirm(agent, s)
                    is State.Choose -> Choose(agent, s)
                    is State.Done -> Done(agent, s, onSpeak)
                }
            }
        }
    }
}

@Composable
private fun Listening(agent: Agent, s: State.Listening, onType: () -> Unit) {
    val size by animateFloatAsState(1f + agent.level * 0.35f, label = "level")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(s.prompt, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        val c = androidx.compose.ui.platform.LocalContext.current
        IconButton({ c.startActivity(Intent(c, HomeActivity::class.java)); agent.cancel() }) { Icon(Icons.Rounded.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    Text(agent.heard.ifEmpty { s.hint.ifEmpty { "Try \"open PhonePe scanner\" or \"call Amma\"" } }, fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Medium,
        color = if (agent.heard.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(vertical = 8.dp).heightIn(min = 58.dp))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onType) { Icon(Icons.Rounded.Keyboard, "Type instead") }
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size((66 * size).dp).background(Color(0xFF6A5AE0).copy(alpha = 0.18f), CircleShape))
            Box(Modifier.size(62.dp).background(BrandGradient, CircleShape).clickable(onClickLabel = "Finish speaking") { agent.finishSpeaking() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Mic, "Listening. Tap when you have finished", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
        TextButton({ agent.cancel() }) { Text("Stop", fontSize = 16.sp) }
    }
    Text("${agent.engineName.ifEmpty { "Starting" }} · nothing leaves the phone", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
private fun Typing(agent: Agent, onSpeak: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val go = { if (text.isNotBlank()) { keyboard?.hide(); agent.submit(text.trim()) } }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("Type a command") }, singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go() }), shape = RoundedCornerShape(16.dp))
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onSpeak) { Text("Speak") }
        Row { TextButton({ agent.cancel() }) { Text("Stop") }; Button(go, enabled = text.isNotBlank()) { Text("Go") } }
    }
}

@Composable
private fun Confirm(agent: Agent, s: State.Confirm) {
    val call = s.kind == Agent.Kind.CALL
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).background(BrandGradient, CircleShape), contentAlignment = Alignment.Center) { Icon(if (call) Icons.Rounded.Call else Icons.Rounded.Sms, null, tint = Color.White) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(if (call) "Call ${s.name}?" else if (s.kind == Agent.Kind.WHATSAPP) "WhatsApp ${s.name}?" else "Send SMS to ${s.name}?", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (s.number != s.name) Text(s.number, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (!call) {
        OutlinedTextField(agent.draft, { agent.edit(it) }, Modifier.fillMaxWidth().padding(top = 14.dp), shape = RoundedCornerShape(16.dp), maxLines = 6)
        if (!s.direct) Text("Plume Agent isn't allowed to send SMS, so this opens your messages app with the text ready.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
    s.others.forEach { o -> OptionRow(o) { agent.pick(o) } }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton({ agent.cancel() }, Modifier.weight(1f).height(52.dp)) { Text("Cancel", fontSize = 16.sp) }
        Button({ agent.go() }, Modifier.weight(1f).height(52.dp), enabled = call || agent.draft.isNotBlank()) { Text(if (call) "Call" else if (s.direct) "Send" else "Open", fontSize = 16.sp) }
    }
    if (agent.micOn) Text("Or say \"yes\" or \"cancel\"", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun Choose(agent: Agent, s: State.Choose) {
    Text(s.title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
    s.options.forEach { o -> OptionRow(o) { agent.pick(o) } }
    TextButton({ agent.cancel() }, Modifier.padding(top = 4.dp)) { Text("Cancel") }
}

@Composable
private fun OptionRow(o: Agent.Option, onClick: () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(o.title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (o.detail.isNotEmpty()) Text(o.detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Done(agent: Agent, s: State.Done, onSpeak: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (s.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, tint = if (s.ok) Good else Bad, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Text(s.text, fontSize = 17.sp, modifier = Modifier.weight(1f))
    }
    if (!s.ok) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
        TextButton({ agent.cancel() }) { Text("Close") }
        Button(onSpeak) { Text("Try again") }
    }
}
