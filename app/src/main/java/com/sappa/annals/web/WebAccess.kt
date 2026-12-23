package com.sappa.annals.web

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.sappa.annals.AnnalsApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/**
 * Local Wi-Fi web access. Off by default; when on, an HTTPS server on the phone serves the
 * journal to browsers on the same network after they enter a one-time pairing code.
 *
 * Safeguards: private-network clients only, TLS with a per-device certificate, a fresh 6-digit
 * code for every new browser (rotated after each use and after 5 wrong tries), HttpOnly +
 * SameSite=Strict session cookies, a required custom header on every API call (blocks
 * cross-site requests), and automatic shutdown after a period with no requests.
 */
object WebAccess {
    const val PORT = 8443

    sealed interface State {
        data object Off : State
        data class NoNetwork(val reason: String) : State
        data class On(
            val urls: List<String>,
            val code: String,
            val fingerprint: String,
            val sessions: Int,
            val idleMinutes: Int,
            val lastActivity: Long,
            val vaultAllowed: Boolean = false,
            val vaultSessions: Int = 0,
        ) : State
    }

    private val _state = MutableStateFlow<State>(State.Off)
    val state: StateFlow<State> = _state

    private val random = SecureRandom()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var server: AnnalsWebServer? = null
    private var idleJob: Job? = null
    private val sessions = ConcurrentHashMap<String, Long>()
    private val failures = ConcurrentHashMap<String, Int>()
    private val lockedUntil = ConcurrentHashMap<String, Long>()

    /** Browser sessions that have unlocked the Vault with the app PIN → last Vault activity. */
    private val vaultSessions = ConcurrentHashMap<String, Long>()
    @Volatile private var vaultFails = 0
    @Volatile private var vaultLockedUntil = 0L

    /** Vault on the web is off every time web access starts; the user turns it on per session. */
    @Volatile var vaultAllowed = false
        private set
    const val VAULT_IDLE_MS = 5 * 60_000L

    @Volatile private var code = ""
    @Volatile private var lastActivity = 0L
    @Volatile var idleMinutes = 10
        private set

    /** Asks the foreground service to start the server (it calls [startServer]). */
    fun requestStart(context: Context) {
        ContextCompat.startForegroundService(context, Intent(context, WebAccessService::class.java))
    }

    fun requestStop(context: Context) {
        context.stopService(Intent(context, WebAccessService::class.java))
        stopServer()
    }

    fun setIdleMinutes(m: Int) {
        idleMinutes = m
        publish()
    }

    @Synchronized
    internal fun startServer(app: AnnalsApp): Boolean {
        if (server != null) return true
        val addrs = localAddresses()
        if (addrs.isEmpty()) {
            _state.value = State.NoNetwork("Connect this phone to Wi-Fi (or turn on its hotspot) first.")
            return false
        }
        return try {
            val tls = TlsIdentity.load(app, app.container.keys.fileKey())
            val s = AnnalsWebServer(app, PORT)
            s.makeSecure(tls.serverSocketFactory, null)
            s.start(fi.iki.elonen.NanoHTTPD.SOCKET_READ_TIMEOUT, true)
            server = s
            sessions.clear(); failures.clear(); lockedUntil.clear(); vaultSessions.clear(); vaultAllowed = false; vaultFails = 0
            rotateCode()
            lastActivity = System.currentTimeMillis()
            fingerprint = tls.fingerprint
            idleJob = scope.launch {
                while (isActive) {
                    delay(15_000)
                    if (System.currentTimeMillis() - lastActivity > idleMinutes * 60_000L) {
                        app.stopService(Intent(app, WebAccessService::class.java))
                        stopServer()
                        break
                    }
                    publish()
                }
            }
            publish()
            true
        } catch (t: Throwable) {
            server = null
            _state.value = State.NoNetwork("Couldn't start: ${t.message}")
            false
        }
    }

    @Volatile private var fingerprint = ""

    @Synchronized
    internal fun stopServer() {
        idleJob?.cancel(); idleJob = null
        runCatching { server?.stop() }
        server = null
        sessions.clear()
        vaultSessions.clear()
        vaultAllowed = false
        code = ""
        if (_state.value is State.On) _state.value = State.Off
    }

    private fun publish() {
        if (server == null) return
        _state.value = State.On(
            urls = localAddresses().map { "https://${it.hostAddress}:$PORT" },
            code = code, fingerprint = fingerprint, sessions = sessions.size,
            idleMinutes = idleMinutes, lastActivity = lastActivity,
            vaultAllowed = vaultAllowed, vaultSessions = vaultSessions.size,
        )
    }

    fun rotateCode() {
        code = String.format("%06d", random.nextInt(1_000_000))
        publish()
    }

    // ------------------------------------------------------------------ used by the server

    internal fun touch() { lastActivity = System.currentTimeMillis() }

    internal fun isAllowedClient(ip: String): Boolean = runCatching {
        val a = InetAddress.getByName(ip)
        a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress ||
            // Carrier-grade NAT range used by some hotspots.
            (a is Inet4Address && a.address[0].toInt() and 0xFF == 100 && (a.address[1].toInt() and 0xC0) == 64)
    }.getOrDefault(false)

    sealed interface PairResult {
        data class Ok(val token: String) : PairResult
        data object Wrong : PairResult
        data class LockedOut(val seconds: Long) : PairResult
    }

    internal fun pair(ip: String, attempt: String): PairResult {
        val now = System.currentTimeMillis()
        lockedUntil[ip]?.let { if (it > now) return PairResult.LockedOut((it - now) / 1000 + 1) }
        val ok = code.isNotEmpty() && java.security.MessageDigest.isEqual(code.toByteArray(), attempt.trim().toByteArray())
        if (!ok) {
            val n = (failures[ip] ?: 0) + 1
            failures[ip] = n
            if (n >= 5) {
                failures.remove(ip)
                lockedUntil[ip] = now + 60_000
                rotateCode()
                return PairResult.LockedOut(60)
            }
            return PairResult.Wrong
        }
        failures.remove(ip)
        val token = ByteArray(32).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        sessions[token] = now
        rotateCode() // every new browser needs a fresh code
        publish()
        return PairResult.Ok(token)
    }

    internal fun validSession(token: String?): Boolean {
        if (token.isNullOrEmpty()) return false
        if (!sessions.containsKey(token)) return false
        sessions[token] = System.currentTimeMillis()
        return true
    }

    internal fun endSession(token: String?) {
        if (token != null) { sessions.remove(token); vaultSessions.remove(token) }
        publish()
    }

    fun disconnectAll() {
        sessions.clear()
        vaultSessions.clear()
        publish()
    }

    // ------------------------------------------------------------------ Vault on the web

    fun setVaultAllowed(allowed: Boolean) {
        vaultAllowed = allowed
        if (!allowed) vaultSessions.clear()
        publish()
    }

    fun lockWebVault() { vaultSessions.clear(); publish() }
    internal fun endVault(token: String) { vaultSessions.remove(token); publish() }

    /** True while this browser session has the Vault unlocked; refreshes its idle timer. */
    internal fun vaultUnlocked(token: String?): Boolean {
        if (!vaultAllowed || token == null) return false
        val last = vaultSessions[token] ?: return false
        val now = System.currentTimeMillis()
        if (now - last > VAULT_IDLE_MS) { vaultSessions.remove(token); publish(); return false }
        vaultSessions[token] = now
        return true
    }

    internal fun vaultRemainingMs(token: String?): Long =
        token?.let { vaultSessions[it] }?.let { (VAULT_IDLE_MS - (System.currentTimeMillis() - it)).coerceAtLeast(0) } ?: 0

    sealed interface VaultUnlock {
        data object Ok : VaultUnlock
        data object Wrong : VaultUnlock
        data object NoPin : VaultUnlock
        data object NotAllowed : VaultUnlock
        data class LockedOut(val seconds: Long) : VaultUnlock
    }

    /**
     * Checks the app PIN/password on the phone. 5 wrong tries lock the web Vault for 5 minutes and
     * also count toward the app's own lockout.
     */
    @Synchronized
    internal fun unlockVault(app: AnnalsApp, token: String, pin: String): VaultUnlock {
        if (!vaultAllowed) return VaultUnlock.NotAllowed
        val lock = app.container.lock
        if (!lock.hasCredential()) return VaultUnlock.NoPin
        val now = System.currentTimeMillis()
        if (vaultLockedUntil > now) return VaultUnlock.LockedOut((vaultLockedUntil - now) / 1000 + 1)
        lock.lockoutRemaining().takeIf { it > 0 }?.let { return VaultUnlock.LockedOut(it / 1000 + 1) }
        val chars = pin.toCharArray()
        val ok = try { lock.verify(chars) } finally { chars.fill('\u0000') }
        if (!ok) {
            vaultFails++
            if (vaultFails >= 5) { vaultFails = 0; vaultLockedUntil = now + 5 * 60_000; vaultSessions.clear(); publish(); return VaultUnlock.LockedOut(300) }
            return VaultUnlock.Wrong
        }
        vaultFails = 0
        vaultSessions[token] = now
        publish()
        return VaultUnlock.Ok
    }

    private fun localAddresses(): List<InetAddress> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else if (it.name.startsWith("ap") || it.name.startsWith("swlan")) 1 else 2 }
            .flatMap { it.inetAddresses.toList() }
            .filter { it is Inet4Address && (it.isSiteLocalAddress || isCgnat(it)) }
    }.getOrDefault(emptyList())

    private fun isCgnat(a: InetAddress) = a.address[0].toInt() and 0xFF == 100 && (a.address[1].toInt() and 0xC0) == 64
}
