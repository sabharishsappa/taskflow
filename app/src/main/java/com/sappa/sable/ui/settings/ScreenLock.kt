package com.sappa.sable.ui.settings

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect

/** Whether the phone has a PIN, pattern, password or fingerprint that could be asked for. */
fun Context.hasScreenLock(): Boolean = keyguard().isDeviceSecure

private fun Context.keyguard() = getSystemService(KeyguardManager::class.java)

/**
 * Shows [content] after the phone's own screen lock was confirmed, if [locked] says so. A phone without
 * a screen lock has nothing to ask for, so there the content opens directly.
 *
 * It isn't asked again after turning the phone or a short visit to another screen, such as a file picker.
 */
@Composable
fun ScreenLock(
    locked: Boolean,
    title: String,
    reason: String,
    onCancel: () -> Unit,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var unlocked by rememberSaveable { mutableStateOf(!locked || !context.hasScreenLock()) }
    var leftAt by rememberSaveable { mutableLongStateOf(0L) }
    val prompt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            leftAt = 0L
            unlocked = true
        } else {
            onCancel()
        }
    }
    LifecycleStartEffect(locked) {
        val away = SystemClock.elapsedRealtime() - leftAt
        if (locked && unlocked && leftAt > 0 && away > STAYS_OPEN_MS && context.hasScreenLock()) unlocked = false
        onStopOrDispose { leftAt = SystemClock.elapsedRealtime() }
    }
    if (unlocked) {
        content()
    } else {
        LaunchedEffect(Unit) {
            // Deprecated in favour of BiometricPrompt, which would add a permission for the same result.
            @Suppress("DEPRECATION")
            val intent = context.keyguard().createConfirmDeviceCredentialIntent(title, reason)
            if (intent != null) prompt.launch(intent) else unlocked = true
        }
        PageFrame(title, onCancel) {}
    }
}

private const val STAYS_OPEN_MS = 2 * 60 * 1000L
