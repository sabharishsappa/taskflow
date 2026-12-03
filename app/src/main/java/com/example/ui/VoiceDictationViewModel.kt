package com.example.ui

import android.content.Context
import android.media.MediaRecorder
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TranscriptionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "VoiceDictationVM"

sealed interface DictationState {
    data object Ready : DictationState
    data object Listening : DictationState
    data object Cleaning : DictationState
    data class Error(val message: String) : DictationState
}

class VoiceDictationViewModel : ViewModel {
    private val repository: TranscriptionRepository

    constructor() {
        this.repository = TranscriptionRepository()
    }

    constructor(repository: TranscriptionRepository) {
        this.repository = repository
    }

    private val _dictationState = MutableStateFlow<DictationState>(DictationState.Ready)
    val dictationState: StateFlow<DictationState> = _dictationState.asStateFlow()

    private val _transcribedText = MutableStateFlow("")
    val transcribedText: StateFlow<String> = _transcribedText.asStateFlow()

    private val _recordingTimerSeconds = MutableStateFlow(0)
    val recordingTimerSeconds: StateFlow<Int> = _recordingTimerSeconds.asStateFlow()

    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var timerJob: Job? = null

    fun updateTranscribedText(newText: String) {
        _transcribedText.value = newText
    }

    fun clearText() {
        _transcribedText.value = ""
    }

    fun startRecording(context: Context) {
        try {
            val cacheDir = context.cacheDir
            audioFile = File.createTempFile("dictation_", ".m4a", cacheDir)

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

            _dictationState.value = DictationState.Listening
            _recordingTimerSeconds.value = 0
            startTimer()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording", e)
            _dictationState.value = DictationState.Error("Failed to start recording: ${e.localizedMessage}")
            cleanupRecorder()
        }
    }

    fun stopAndTranscribe(context: Context) {
        try {
            stopTimer()
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null

            val file = audioFile
            if (file == null || !file.exists() || file.length() == 0L) {
                _dictationState.value = DictationState.Ready
                audioFile?.delete()
                audioFile = null
                return
            }

            _dictationState.value = DictationState.Cleaning

            viewModelScope.launch {
                try {
                    val bytes = file.readBytes()
                    // Delete temporary file immediately after reading bytes
                    file.delete()
                    audioFile = null

                    val result = repository.transcribeAudio(bytes)
                    if (result.isNotBlank()) {
                        val current = _transcribedText.value
                        _transcribedText.value = if (current.isBlank()) result else "$current $result"
                    }
                    _dictationState.value = DictationState.Ready
                } catch (e: Exception) {
                    Log.e(TAG, "Transcription failed", e)
                    file.delete()
                    audioFile = null
                    _dictationState.value = DictationState.Error(e.localizedMessage ?: "Transcription failed.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop recording", e)
            cleanupRecorder()
            _dictationState.value = DictationState.Error("Failed to stop recording: ${e.localizedMessage}")
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _recordingTimerSeconds.value += 1
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun cleanupRecorder() {
        stopTimer()
        try {
            mediaRecorder?.release()
        } catch (_: Exception) {}
        mediaRecorder = null
        try {
            audioFile?.delete()
        } catch (_: Exception) {}
        audioFile = null
        _dictationState.value = DictationState.Ready
    }

    override fun onCleared() {
        super.onCleared()
        cleanupRecorder()
    }
}
