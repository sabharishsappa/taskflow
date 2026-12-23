package com.sappa.annals

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.sappa.annals.ui.AnnalsRoot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : FragmentActivity() {
    /** One-shot navigation request from an intent (notification, shortcut). */
    val pendingRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val container = (application as AnnalsApp).container
        // Apply "hide content in recents" before the first frame.
        val secure = runBlocking { container.settings.current().secureScreen }
        if (secure && !BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        lifecycleScope.launch {
            container.settings.settings.collect { s ->
                if (s.secureScreen && !BuildConfig.DEBUG) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        publishShortcut()
        setContent { AnnalsRoot(this, container) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        val c = (application as AnnalsApp).container
        lifecycleScope.launch {
            val s = c.settings.settings.first()
            c.lock.onForeground(s.lockEnabled, s.lockTimeoutSec)
        }
    }

    override fun onStop() {
        super.onStop()
        (application as AnnalsApp).container.lock.onBackground()
        (application as AnnalsApp).container.vaultSession.lock()
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(EXTRA_REMINDER)?.let { pendingRoute.value = "reminder-open/$it" }
        intent.getStringExtra(EXTRA_ROUTE)?.let { pendingRoute.value = it }
        intent.getStringExtra("tab")?.let { pendingRoute.value = it } // used by automated UI tests
    }

    private fun publishShortcut() {
        runCatching {
            val quick = ShortcutInfoCompat.Builder(this, "quick")
                .setShortLabel("Quick entry")
                .setLongLabel("Record an event")
                .setIcon(IconCompat.createWithResource(this, R.drawable.ic_stat_annals))
                .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_ROUTE, "quick"))
                .build()
            val search = ShortcutInfoCompat.Builder(this, "search")
                .setShortLabel("Search")
                .setIcon(IconCompat.createWithResource(this, R.drawable.ic_stat_annals))
                .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_ROUTE, "search"))
                .build()
            ShortcutManagerCompat.setDynamicShortcuts(this, listOf(quick, search))
        }
    }

    fun biometricAvailable(): Boolean =
        BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(title: String, onSuccess: () -> Unit, onFail: (String) -> Unit = {}) {
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onFail(errString.toString())
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle("Annals is locked")
                .setNegativeButtonText("Use PIN")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build(),
        )
    }

    companion object {
        const val EXTRA_REMINDER = "open_reminder"
        const val EXTRA_ROUTE = "route"
    }
}
