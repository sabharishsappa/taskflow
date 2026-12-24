package com.sappa.plume.agent.brain

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.sappa.plume.agent.BuildConfig
import com.sappa.plume.agent.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * The language model for smart mode (Gemma 4 E2B). The user downloads the file with their browser
 * and picks it here, because this app has no internet access. It runs on the phone, is loaded only
 * for a goal, and is dropped from memory a few minutes later.
 */
object Brain {
    const val DOWNLOAD = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm?download=true"
    private const val TAG = "PlumeAgent"
    private const val MIN_SIZE = 2_300_000_000L
    private const val KEEP_MS = 180_000L

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var engine: Engine? = null
    private var unload: Job? = null
    /** The next conversation, with the rules already read, and the rules it was made for. */
    private var next: Pair<String, Conversation>? = null
    @Volatile private var talking: Conversation? = null

    /** Whether the model file is in place. */
    var ready by mutableStateOf(false); private set
    /** 0..1 while the file is being copied in or out, else null. */
    var copying by mutableStateOf<Float?>(null); private set
    /** Whether the copy being made is a backup. */
    var backingUp by mutableStateOf(false); private set
    var problem by mutableStateOf<String?>(null); private set

    private val file get() = File(app.filesDir, "brain.litertlm").takeIf { it.exists() } ?: testFile ?: File(app.filesDir, "brain.litertlm")
    private val testFile get() = if (BuildConfig.TEST_AUDIO) File(app.getExternalFilesDir(null), "brain.litertlm").takeIf { it.exists() } else null

    fun init(c: Context) { app = c.applicationContext; File(app.filesDir, PART).delete(); refresh() }
    fun refresh() { ready = file.length() > MIN_SIZE }

    /** The phone's memory in GB, as sold: Android reports a little less. */
    fun memoryGb(): Int {
        val m = ActivityManager.MemoryInfo().also { app.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        return Math.round(m.totalMem / 1e9 * 1.05).toInt()
    }

    fun import(from: Uri, done: (Boolean) -> Unit) {
        if (copying != null) return
        copying = 0f; problem = null
        scope.launch {
            val part = File(app.filesDir, PART)
            val error = try { copy(from, part); null } catch (e: IOException) { part.delete(); e.message ?: "The file couldn't be copied" } catch (e: SecurityException) { part.delete(); "The file couldn't be opened" }
            withContext(Dispatchers.Main) { copying = null; problem = error; refresh(); done(error == null) }
        }
    }

    /** Writes a copy of the model to [to], a file the user chose, so that it outlives the app. */
    fun backup(to: Uri, done: (Boolean) -> Unit) {
        if (copying != null) return
        copying = 0f; backingUp = true; problem = null
        scope.launch {
            val source = file
            val error = try {
                val size = source.length()
                source.inputStream().use { input ->
                    (app.contentResolver.openOutputStream(to, "w") ?: throw IOException("The backup couldn't be written there")).use { transfer(input, it, size) }
                }
                val saved = app.contentResolver.openAssetFileDescriptor(to, "r")?.use { it.length } ?: -1
                if (saved >= 0 && saved != size) throw IOException("The backup is incomplete, so it was not kept")
                null
            } catch (e: IOException) { e.message ?: "The backup couldn't be written" } catch (e: SecurityException) { "The backup couldn't be written there" }
            // Half a model is no use, and it would look like a good backup.
            if (error != null) runCatching { DocumentsContract.deleteDocument(app.contentResolver, to) }
            withContext(Dispatchers.Main) {
                copying = null; backingUp = false
                problem = if (error != null && "ENOSPC" in error) "Not enough free space for the backup. It needs 2.5 GB" else error
                done(error == null)
            }
        }
    }

    private fun transfer(input: InputStream, out: OutputStream, size: Long) {
        val buf = ByteArray(1 shl 20)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (total == 0L && String(buf, 0, minOf(n, 8), Charsets.US_ASCII) != MAGIC) throw IOException("That isn't the model file. Its name ends in .litertlm")
            out.write(buf, 0, n)
            total += n
            if (size > 0) copying = total.toFloat() / size
        }
    }

    private suspend fun copy(from: Uri, part: File) {
        val size = app.contentResolver.openAssetFileDescriptor(from, "r")?.use { it.length } ?: throw IOException("The file couldn't be opened")
        if (size in 0 until MIN_SIZE) throw IOException("That isn't the model, or its download hasn't finished")
        if (size > StatFs(app.filesDir.path).availableBytes - 300_000_000) throw IOException("Not enough free space. About ${size / 1_000_000_000 + 1} GB is needed")
        app.contentResolver.openInputStream(from)?.use { input ->
            part.outputStream().use { transfer(input, it, size) }
        } ?: throw IOException("The file couldn't be opened")
        lock.withLock { drop(); if (!part.renameTo(File(app.filesDir, "brain.litertlm"))) throw IOException("The file couldn't be saved") }
    }

    fun delete() { scope.launch { lock.withLock { drop(); File(app.filesDir, "brain.litertlm").delete() }; withContext(Dispatchers.Main) { refresh() } } }

    /** One question, one answer. Stops working when the caller is cancelled. */
    suspend fun ask(system: String, question: String): String = withContext(Dispatchers.IO) {
        lock.withLock {
            unload?.cancel()
            val e = engine ?: load().also { engine = it }
            val caller = currentCoroutineContext()
            // Reading and answering happen in one blocking call, so a cancelled caller interrupts it from outside.
            val watch = scope.launch { while (true) { delay(100); if (caller[Job]?.isActive == false) talking?.cancelProcess() } }
            try {
                val prepared = next?.takeIf { it.first == system }?.second ?: run { next?.second?.close(); prepare(e, system) }
                next = null
                prepared.use { c ->
                    talking = c
                    val t = System.currentTimeMillis()
                    val answer = c.sendMessage(question).toString()
                    caller.ensureActive()
                    Log.i(TAG, "model answered in ${System.currentTimeMillis() - t} ms")
                    answer
                }
            } finally {
                talking = null
                watch.cancel()
                // Reading the rules again takes most of the time, so it is done while the screen reacts to this step.
                scope.launch { lock.withLock { val now = engine; if (now != null && next == null) next = runCatching { system to prepare(now, system) }.getOrNull() } }
                unload = scope.launch { delay(KEEP_MS); lock.withLock { drop() } }
            }
        }
    }

    private fun prepare(e: Engine, system: String): Conversation = e.createConversation(
        ConversationConfig(systemInstruction = Contents.of(system), samplerConfig = SamplerConfig(1, 1.0, 1.0, 0), prefillPrefaceOnInit = true, maxOutputToken = 90))

    private fun load(): Engine {
        // If the graphics chip crashed the app last time, this mark is still set: use the processor from now on.
        if (Store.brainGpu && Store.brainTrying) Store.updateBrainGpu(false)
        if (Store.brainGpu) {
            Store.updateBrainTrying(true)
            try { return open(Backend.GPU()).also { Store.updateBrainTrying(false) } } catch (e: Exception) { Log.w(TAG, "The graphics chip can't run the model", e); Store.updateBrainGpu(false); Store.updateBrainTrying(false) }
        }
        return open(Backend.CPU(4))
    }

    private fun open(b: Backend): Engine {
        val t = System.currentTimeMillis()
        val e = Engine(EngineConfig(modelPath = file.path, backend = b, maxNumTokens = 4096, cacheDir = app.cacheDir.path))
        try { e.initialize() } catch (x: Exception) { runCatching { e.close() }; throw x }
        Log.i(TAG, "model loaded in ${System.currentTimeMillis() - t} ms")
        return e
    }

    private fun drop() { next?.second?.close(); next = null; engine?.close(); engine = null }

    /** The phone is short of memory and no goal is running. */
    fun trim() { scope.launch { if (lock.tryLock()) try { drop() } finally { lock.unlock() } } }

    private const val PART = "brain.part"
    private const val MAGIC = "LITERTLM"
}
