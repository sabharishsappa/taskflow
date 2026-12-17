package com.sappa.annals.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sappa.annals.core.time.Dates
import com.sappa.annals.ui.LocalActivity
import com.sappa.annals.ui.LocalContainer
import com.sappa.annals.ui.MainViewModel
import com.sappa.annals.ui.components.CategoryChips
import com.sappa.annals.ui.components.DatePickerSheet
import com.sappa.annals.ui.components.TagInput
import com.sappa.annals.ui.components.TimePickerDialog
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Records an event in seconds: title, date, category, tags and an optional note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickEntrySheet(vm: MainViewModel, onDismiss: () -> Unit, onSaved: (String) -> Unit, onMore: (String) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val categories by vm.categories.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var time by remember { mutableStateOf<Int?>(null) }
    var cat by remember { mutableStateOf<String?>(null) }
    var tagNames by remember { mutableStateOf(listOf<String>()) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(250); runCatching { focus.requestFocus() } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding()) {
            Text("Quick entry", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("What happened? e.g. Dentist check-up") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                textStyle = MaterialTheme.typography.titleMedium, shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { date = LocalDate.now() }, label = { Text("Today") })
                AssistChip(onClick = { date = LocalDate.now().minusDays(1) }, label = { Text("Yesterday") })
                AssistChip(
                    onClick = { pickDate = true },
                    label = { Text(settings.dateStyle.format(date)) },
                    leadingIcon = { Icon(Icons.Outlined.CalendarToday, null, Modifier.size(16.dp)) },
                )
                AssistChip(
                    onClick = { pickTime = true },
                    label = { Text(time?.let { Dates.formatTime(it, settings.use24h) } ?: "Time") },
                    leadingIcon = { Icon(Icons.Outlined.Schedule, null, Modifier.size(16.dp)) },
                )
            }
            Spacer(Modifier.height(8.dp))
            com.sappa.annals.ui.components.CategoryDropdown(categories, cat, { cat = it }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            TagInput(tags, tagNames, { tagNames = it })
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = note, onValueChange = { note = it }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Short note (optional)") }, minLines = 2, maxLines = 4, shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    vm.quickAdd(title.ifBlank { "" }, date, time, cat, tagNames, note) { id ->
                        vm.launch { vm.c.repo.update(id) { it.copy(isDraft = true) } }
                        onMore(id)
                    }
                }, modifier = Modifier.weight(1f)) { Text("Add details & files") }
                Button(onClick = { vm.quickAdd(title, date, time, cat, tagNames, note) { onSaved(it) } }, enabled = title.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Save") }
            }
        }
    }
    if (pickDate) DatePickerSheet(date, { date = it }, { pickDate = false })
    if (pickTime) TimePickerDialog(time, settings.use24h, { time = it }, { pickTime = false })
}

/** Full-screen lock with PIN pad and optional biometric unlock. */
@Composable
fun LockScreen(biometricEnabled: Boolean) {
    val c = LocalContainer.current
    val activity = LocalActivity.current
    val numeric = remember { c.lock.credentialIsNumeric() }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val canBio = biometricEnabled && remember { activity.biometricAvailable() }

    fun tryUnlock(value: String) {
        val wait = c.lock.lockoutRemaining()
        if (wait > 0) { error = "Too many attempts. Try again in ${wait / 1000 + 1} s"; input = ""; return }
        scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { c.lock.verify(value.toCharArray()) }
            if (ok) { c.lock.unlock(); input = "" } else { error = "Incorrect ${if (numeric) "PIN" else "password"}"; input = "" }
        }
    }
    fun bio() = activity.authenticate("Unlock Annals", onSuccess = { c.lock.unlock() })
    LaunchedEffect(Unit) { if (canBio) bio() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(32.dp).navigationBarsPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("Annals is locked", style = MaterialTheme.typography.headlineSmall)
            Text(if (numeric) "Enter your PIN" else "Enter your password", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            if (numeric) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(maxOf(4, input.length)) { i ->
                        Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < input.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(error ?: " ", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "bio", "0", "del")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    keys.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            row.forEach { k ->
                                Surface(
                                    onClick = {
                                        error = null
                                        when (k) {
                                            "del" -> { input = input.dropLast(1) }
                                            "bio" -> if (canBio) bio() else Unit
                                            else -> { if (input.length < 12) input += k }
                                        }
                                    },
                                    shape = CircleShape,
                                    color = if (k == "bio" || k == "del") MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(72.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when (k) {
                                            "del" -> Icon(Icons.AutoMirrored.Outlined.Backspace, "Delete")
                                            "bio" -> if (canBio) Icon(Icons.Outlined.Fingerprint, "Biometric", tint = MaterialTheme.colorScheme.primary) else Unit
                                            else -> Text(k, style = MaterialTheme.typography.headlineSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(onClick = { tryUnlock(input) }, enabled = input.length >= 4) { Text("Unlock") }
            } else {
                OutlinedTextField(
                    value = input, onValueChange = { input = it; error = null }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = error != null, supportingText = { error?.let { Text(it) } }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = { tryUnlock(input) }, enabled = input.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Unlock") }
                if (canBio) TextButton(onClick = { bio() }) { Icon(Icons.Outlined.Fingerprint, null); Spacer(Modifier.width(6.dp)); Text("Use biometrics") }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                "App lock protects this phone's screen. Your data is also encrypted on the device.",
                style = MaterialTheme.typography.bodySmall, color = LocalAnnalsColors.current.subtle, textAlign = TextAlign.Center,
            )
        }
    }
}
