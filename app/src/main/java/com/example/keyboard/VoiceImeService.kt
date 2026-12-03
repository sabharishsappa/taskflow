package com.example.keyboard

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.repository.TranscriptionRepository
import kotlinx.coroutines.*
import java.io.File
import java.io.FileInputStream

class VoiceImeService : android.inputmethodservice.InputMethodService() {

    private var serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private val repository = TranscriptionRepository()

    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var isRecording = false
    private var silenceJob: Job? = null

    private lateinit var statusText: TextView
    private lateinit var stopInsertButton: Button
    private lateinit var backspaceButton: Button
    private lateinit var switchKeyboardButton: Button

    override fun onCreateInputView(): View {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 16, 16, 16)
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF1E1E1EFF.toInt())
        }

        // 1. Live status
        statusText = TextView(this).apply {
            text = "Ready"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 14f
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            setPadding(8, 0, 8, 0)
        }

        // 2. Stop & Insert button
        stopInsertButton = Button(this).apply {
            text = "Stop & Insert"
            textSize = 14f
            setOnClickListener {
                stopRecordingAndTranscribe()
            }
        }

        // 3. Backspace button
        backspaceButton = Button(this).apply {
            text = "⌫"
            textSize = 16f
            setOnClickListener {
                currentInputConnection?.deleteSurroundingText(1, 0)
            }
        }

        // 4. Switch to Keyboard button
        switchKeyboardButton = Button(this).apply {
            text = "Switch Keyboard"
            textSize = 14f
            setOnClickListener {
                try {
                    switchToPreviousInputMethod()
                } catch (e: Exception) {
                    Log.e("VoiceImeService", "Failed to switch keyboard", e)
                }
            }
        }

        val paramWeights = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val paramWrap = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)

        layout.addView(statusText, paramWeights)
        layout.addView(stopInsertButton, paramWrap)
        layout.addView(backspaceButton, paramWrap)
        layout.addView(switchKeyboardButton, paramWrap)

        return layout
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)

        // Check RECORD_AUDIO permission
        val hasPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            if (::statusText.isInitialized) {
                statusText.text = "Mic Permission Required"
            }
            return
        }

        // Automatically start recording voice audio as soon as user taps any text input field
        startRecording()
    }

    private fun startRecording() {
        if (isRecording) return

        try {
            audioFile = File.createTempFile("auto_ime_", ".m4a", cacheDir)
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128000)
                setOutputFile(audioFile!!.absolutePath)
                prepare()
                start()
            }
            isRecording = true
            if (::statusText.isInitialized) {
                statusText.text = "Listening..."
            }
            if (::stopInsertButton.isInitialized) {
                stopInsertButton.isEnabled = true
            }

            // Monitor silence / auto-stop after silence or duration
            startSilenceDetection()
        } catch (e: Exception) {
            Log.e("VoiceImeService", "Start recording failed", e)
            if (::statusText.isInitialized) {
                statusText.text = "Error recording"
            }
            cleanupAudio()
        }
    }

    private fun startSilenceDetection() {
        silenceJob?.cancel()
        silenceJob = serviceScope.launch {
            // Wait briefly before starting amplitude checks to let user begin speaking
            delay(1200L)
            var lowAmplitudeCount = 0
            while (isRecording) {
                delay(300L)
                val recorder = mediaRecorder ?: break
                try {
                    val maxAmp = recorder.maxAmplitude
                    // Silence threshold (adjust as needed for mic sensitivity)
                    if (maxAmp < 300) {
                        lowAmplitudeCount++
                        // 2 seconds of silence (2000ms / 300ms ≈ 7 checks)
                        if (lowAmplitudeCount >= 7) {
                            stopRecordingAndTranscribe()
                            break
                        }
                    } else {
                        lowAmplitudeCount = 0
                    }
                } catch (e: Exception) {
                    break
                }
            }
        }
    }

    private fun stopRecordingAndTranscribe() {
        if (!isRecording) return
        silenceJob?.cancel()
        silenceJob = null

        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            Log.e("VoiceImeService", "Stop recording failed", e)
        } finally {
            mediaRecorder = null
            isRecording = false
        }

        val file = audioFile
        if (file != null && file.exists() && file.length() > 0) {
            if (::statusText.isInitialized) {
                statusText.text = "Transcribing..."
            }
            if (::stopInsertButton.isInitialized) {
                stopInsertButton.isEnabled = false
            }

            serviceScope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        FileInputStream(file).use { it.readBytes() }
                    }
                    cleanupAudio()

                    val result = withContext(Dispatchers.IO) {
                        repository.transcribeAudio(bytes, "audio/mp4")
                    }

                    if (result.isNotBlank()) {
                        val ic = currentInputConnection
                        ic?.commitText("$result ", 1)
                    }
                    if (::statusText.isInitialized) {
                        statusText.text = "Ready"
                    }
                } catch (e: Exception) {
                    Log.e("VoiceImeService", "Transcription failed", e)
                    if (::statusText.isInitialized) {
                        statusText.text = "Transcription error"
                    }
                } finally {
                    if (::stopInsertButton.isInitialized) {
                        stopInsertButton.isEnabled = true
                    }
                    cleanupAudio()
                }
            }
        } else {
            cleanupAudio()
            if (::statusText.isInitialized) {
                statusText.text = "Ready"
            }
        }
    }

    override fun onFinishInput() {
        super.onFinishInput()
        // Immediately stop recording and cancel pending API calls so switching apps never inserts text into wrong field
        silenceJob?.cancel()
        silenceJob = null
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            // ignore
        }
        mediaRecorder = null
        isRecording = false
        cleanupAudio()
        serviceJob.cancel()
        serviceJob = SupervisorJob()

        if (::statusText.isInitialized) {
            statusText.text = "Ready"
        }
        if (::stopInsertButton.isInitialized) {
            statusText.isEnabled = true
        }
    }

    private fun cleanupAudio() {
        try {
            audioFile?.let { if (it.exists()) it.delete() }
        } catch (e: Exception) {
            // ignore
        }
        audioFile = null
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
        try {
            mediaRecorder?.release()
        } catch (e: Exception) {
            // ignore
        }
        cleanupAudio()
    }
}
