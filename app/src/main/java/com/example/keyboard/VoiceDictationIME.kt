package com.example.keyboard

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.media.MediaRecorder
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.data.TranscriptionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class VoiceDictationIME : InputMethodService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var transcriptionRepository: TranscriptionRepository

    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var isRecording = false

    private lateinit var statusTextView: TextView
    private lateinit var micButton: Button

    override fun onCreate() {
        super.onCreate()
        transcriptionRepository = TranscriptionRepository(this)
    }

    override fun onCreateInputView(): View {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0xFF121212.toInt())
        }

        statusTextView = TextView(this).apply {
            text = "Voice Launcher Active (Tap to Stop & Insert)"
            textSize = 13f
            setTextColor(0xFFB0BEC5.toInt())
            setPadding(0, 0, 0, 12)
        }
        layout.addView(statusTextView)

        micButton = Button(this).apply {
            text = "Stop & Insert Text"
            setBackgroundColor(0xFFD32F2F.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener {
                if (isRecording) {
                    stopAndTranscribe()
                } else {
                    startRecording()
                }
            }
        }
        layout.addView(micButton)

        return layout
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Automatically start recording when an input area is clicked and keyboard opens!
        if (!isRecording) {
            startRecording()
        }
    }

    private fun startRecording() {
        try {
            audioFile = File.createTempFile("ime_dictation_", ".m4a", cacheDir)
            mediaRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(32000)
                setOutputFile(audioFile!!.absolutePath)
                prepare()
                start()
            }
            isRecording = true
            if (::statusTextView.isInitialized) statusTextView.text = "Listening... Speak now"
            if (::micButton.isInitialized) {
                micButton.text = "Stop & Insert Text"
                micButton.setBackgroundColor(0xFFD32F2F.toInt())
            }
        } catch (e: Exception) {
            if (::statusTextView.isInitialized) statusTextView.text = "Mic access error"
            cleanupRecorder()
        }
    }

    private fun stopAndTranscribe() {
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null
            isRecording = false

            val file = audioFile
            if (file == null || !file.exists() || file.length() == 0L) {
                if (::statusTextView.isInitialized) statusTextView.text = "Ready"
                if (::micButton.isInitialized) {
                    micButton.text = "Start Dictation"
                    micButton.setBackgroundColor(0xFF1E88E5.toInt())
                }
                audioFile?.delete()
                audioFile = null
                return
            }

            if (::statusTextView.isInitialized) statusTextView.text = "AI Cleaning & Formatting..."
            if (::micButton.isInitialized) {
                micButton.text = "Processing..."
                micButton.isEnabled = false
            }

            serviceScope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        val b = file.readBytes()
                        file.delete()
                        b
                    }
                    audioFile = null

                    val result = withContext(Dispatchers.IO) {
                        transcriptionRepository.transcribeAudio(bytes)
                    }

                    if (result.isNotBlank()) {
                        currentInputConnection?.commitText(result, 1)
                        if (::statusTextView.isInitialized) statusTextView.text = "Inserted: $result"
                    } else {
                        if (::statusTextView.isInitialized) statusTextView.text = "No speech detected."
                    }
                } catch (e: Exception) {
                    if (::statusTextView.isInitialized) statusTextView.text = "Transcription failed."
                } finally {
                    if (::micButton.isInitialized) {
                        micButton.isEnabled = true
                        micButton.text = "Tap to Dictate Again"
                        micButton.setBackgroundColor(0xFF1E88E5.toInt())
                    }
                }
            }
        } catch (e: Exception) {
            cleanupRecorder()
            if (::statusTextView.isInitialized) statusTextView.text = "Error stopping record"
        }
    }

    private fun cleanupRecorder() {
        isRecording = false
        try {
            mediaRecorder?.release()
        } catch (_: Exception) {}
        mediaRecorder = null
        try {
            audioFile?.delete()
        } catch (_: Exception) {}
        audioFile = null
        if (::statusTextView.isInitialized) statusTextView.text = "Ready"
        if (::micButton.isInitialized) {
            micButton.text = "Start Dictation"
            micButton.setBackgroundColor(0xFF1E88E5.toInt())
            micButton.isEnabled = true
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cleanupRecorder()
        serviceScope.cancel()
    }
}
