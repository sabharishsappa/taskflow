package com.sappa.annals.core.security

import android.content.Context
import android.util.Base64
import com.sappa.annals.core.crypto.PasswordKdf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App lock (who may open the app on this phone). Separate from backup encryption:
 *  - The lock PIN/password only gates the user interface on this device. It is stored as a salted
 *    PBKDF2-SHA256 hash and is never part of any backup.
 *  - The backup password encrypts backup files. Anyone with the file and that password can restore it.
 */
class AppLock(context: Context) {
    private val prefs = context.getSharedPreferences("annals_lock", Context.MODE_PRIVATE)
    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var backgroundedAt: Long = 0L
    private var coldStart = true

    fun hasCredential(): Boolean = prefs.contains("hash")
    fun credentialIsNumeric(): Boolean = prefs.getBoolean("numeric", true)

    fun setCredential(secret: CharArray, numeric: Boolean) {
        val salt = PasswordKdf.randomBytes(16)
        val hash = PasswordKdf.pbkdf2(secret, salt, ITERATIONS, 32)
        prefs.edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .putBoolean("numeric", numeric)
            .putInt("fails", 0).putLong("lockout_until", 0)
            .commit()
    }

    fun clearCredential() {
        prefs.edit().clear().commit()
        _locked.value = false
    }

    /** Remaining lockout in ms after repeated wrong attempts (0 = may try now). */
    fun lockoutRemaining(): Long = (prefs.getLong("lockout_until", 0) - System.currentTimeMillis()).coerceAtLeast(0)

    fun verify(secret: CharArray): Boolean {
        if (lockoutRemaining() > 0) return false
        val salt = Base64.decode(prefs.getString("salt", null) ?: return false, Base64.NO_WRAP)
        val expected = Base64.decode(prefs.getString("hash", null) ?: return false, Base64.NO_WRAP)
        val ok = PasswordKdf.constantTimeEquals(PasswordKdf.pbkdf2(secret, salt, ITERATIONS, 32), expected)
        if (ok) {
            prefs.edit().putInt("fails", 0).apply()
        } else {
            val fails = prefs.getInt("fails", 0) + 1
            val e = prefs.edit().putInt("fails", fails)
            if (fails >= 5) e.putLong("lockout_until", System.currentTimeMillis() + 30_000L * (1 shl (fails - 5).coerceAtMost(5)))
            e.apply()
        }
        return ok
    }

    fun unlock() { _locked.value = false }
    fun lockNow() { if (hasCredential()) _locked.value = true }

    fun onBackground() { backgroundedAt = System.currentTimeMillis() }

    /** Called when the app returns to the foreground. */
    fun onForeground(lockEnabled: Boolean, timeoutSec: Int) {
        if (!lockEnabled || !hasCredential()) { _locked.value = false; coldStart = false; return }
        val elapsed = System.currentTimeMillis() - backgroundedAt
        if (coldStart || elapsed >= timeoutSec * 1000L) _locked.value = true
        coldStart = false
    }

    companion object {
        const val ITERATIONS = 150_000
    }
}
