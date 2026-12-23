package com.sappa.annals.core.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The Vault has its own short-lived unlock on top of the app lock: it needs a fresh biometric or
 * PIN check, locks after [TIMEOUT_MS] of no activity, and locks whenever the app leaves the screen.
 */
class VaultSession {
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked
    @Volatile private var lastActivity = 0L

    fun unlock() { lastActivity = System.currentTimeMillis(); _unlocked.value = true }
    fun lock() { _unlocked.value = false }
    fun touch() { if (_unlocked.value) lastActivity = System.currentTimeMillis() }

    /** Returns remaining ms before auto-lock, locking if expired. */
    fun check(now: Long = System.currentTimeMillis()): Long {
        if (!_unlocked.value) return 0
        val left = TIMEOUT_MS - (now - lastActivity)
        if (left <= 0) lock()
        return left.coerceAtLeast(0)
    }

    companion object { const val TIMEOUT_MS = 3 * 60_000L }
}
