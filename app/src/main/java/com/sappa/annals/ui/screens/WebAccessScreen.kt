package com.sappa.annals.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sappa.annals.ui.theme.LocalAnnalsColors
import com.sappa.annals.web.WebAccess

@Composable
fun WebAccessScreen() {
    val context = LocalContext.current
    val state by WebAccess.state.collectAsState()
    var showFp by remember { mutableStateOf(false) }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { WebAccess.requestStart(context) }

    fun start() {
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) else WebAccess.requestStart(context)
    }

    SubScaffold("Web access") { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text(
                "Open your journal in a browser on a computer connected to the same Wi-Fi. You can browse, search, add and edit entries and upload or download attachments. Nothing goes through the internet or any cloud.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            when (val s = state) {
                is WebAccess.State.On -> OnPanel(s, showFp, { showFp = !showFp }) { WebAccess.requestStop(context) }
                else -> {
                    if (s is WebAccess.State.NoNetwork) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.WifiOff, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.width(10.dp))
                                Text(s.reason, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Button(onClick = { start() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Computer, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Turn on web access")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("HOW IT STAYS PRIVATE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            listOf(
                "Off unless you turn it on, and it switches itself off after the idle time you choose.",
                "Only devices on your own Wi-Fi or hotspot can connect.",
                "Every new browser needs the 6-digit code shown here. The code changes after each use and after 5 wrong tries.",
                "The connection is encrypted (HTTPS) with a certificate made on this phone.",
                "Your browser will warn about the certificate the first time, because it was made by your phone, not a public authority. Choose Advanced, then Proceed.",
            ).forEach { Row(Modifier.padding(bottom = 6.dp)) { Text("•  ", color = LocalAnnalsColors.current.gold); Text(it, style = MaterialTheme.typography.bodySmall) } }
        }
    }
}

@Composable
private fun OnPanel(s: WebAccess.State.On, showFp: Boolean, toggleFp: () -> Unit, onStop: () -> Unit) {
    var idleMenu by remember { mutableStateOf(false) }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text("1. On your computer, open", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SelectionContainer {
                Column { s.urls.forEach { Text(it, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily.Monospace) } }
            }
            Spacer(Modifier.height(14.dp))
            Text("2. Enter this code", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.code.chunked(3).joinToString(" "), fontSize = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 4.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { WebAccess.rotateCode() }) { Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("New code") }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (s.sessions == 0) "No browser connected yet" else "${s.sessions} browser${if (s.sessions > 1) "s" else ""} connected",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Timer, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text("Turns off after ${s.idleMinutes} min without activity", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    TextButton(onClick = { idleMenu = true }) { Text("Change") }
                    DropdownMenu(idleMenu, { idleMenu = false }) {
                        listOf(5, 10, 30, 60).forEach { m -> DropdownMenuItem(text = { Text("$m minutes") }, onClick = { WebAccess.setIdleMinutes(m); idleMenu = false }) }
                    }
                }
            }
            TextButton(onClick = toggleFp, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(if (showFp) "Hide certificate fingerprint" else "Show certificate fingerprint")
            }
            if (showFp) {
                Text("Your browser's certificate details should show this SHA-256 fingerprint:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer { Text(s.fingerprint, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
            }
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.HorizontalDivider(color = LocalAnnalsColors.current.cardBorder)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Key, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Allow Vault and locked notes in the browser", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (!s.vaultAllowed) "Off. The Vault and locked notes stay on the phone; journal and ordinary notes are available."
                        else "Browsers must also enter your app PIN. Re-locks after 5 idle minutes." + if (s.vaultSessions > 0) " ${s.vaultSessions} unlocked now." else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(s.vaultAllowed, { WebAccess.setVaultAllowed(it) })
            }
            if (s.vaultSessions > 0) TextButton(onClick = { WebAccess.lockWebVault() }) { Text("Lock Vault in browsers") }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onStop) { Text("Turn off") }
                if (s.sessions > 0) OutlinedButton(onClick = { WebAccess.disconnectAll() }) { Text("Disconnect browsers") }
            }
        }
    }
}
