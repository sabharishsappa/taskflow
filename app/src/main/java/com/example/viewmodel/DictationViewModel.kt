package com.example.viewmodel

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.repository.TranscriptionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream

sealed interface DictationState {
    data object Ready : DictationState
    data object Listening : DictationState
    data object Cleaning : DictationState
    data class Error(val message: String) : DictationState
}

class DictationViewModel(
    private val repository: TranscriptionRepository = TranscriptionRepository()
) : ViewModel() {

    private val _state = MutableStateFlow<DictationState>(DictationState.Ready)
    val state: StateFlow<DictationState> = _state.asStateFlow()

    private val _transcribedText = MutableStateFlow("")
    val transcribedText: StateFlow<String> = _transcribedText.asStateFlow()

    private val _timerSeconds = MutableStateFlow(0)
    val timerSeconds: StateFlow<Int> = _timerSeconds.asStateFlow()

    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var timerJob: Job? = null

    fun updateTranscribedText(newText: String) {
        _transcribedText.value = newText
    }

    fun clearText() {
        _transcribedText.value = ""
        _state.value = DictationState.Ready
    }

    fun startRecording(context: Context) {
        if (_state.value is DictationState.Listening || _state.value is DictationState.Cleaning) return

        try {
            audioFile = File.createTempFile("dictation_", ".m4a", context.cacheDir)
            
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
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

            _state.value = DictationState.Listening
            _timerSeconds.value = 0
            startTimer()
        } catch (e: Exception) {
            Log.e("DictationViewModel", "Failed to start recording", e)
            _state.value = DictationState.Error("Failed to start recording: ${e.localizedMessage}")
            cleanupAudioFile()
        }
    }

    fun stopRecording(context: Context) {
        if (_state.value !is DictationState.Listening) return

        stopTimer()
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            Log.e("DictationViewModel", "Error stopping recorder", e)
        } finally {
            mediaRecorder = null
        }

        val file = audioFile
        if (file != null && file.exists() && file.length() > 0) {
            _state.value = DictationState.Cleaning
            viewModelScope.launch {
                try {
                    val bytes = FileInputStream(file).use { it.readBytes() }
                    // Delete temporary file immediately after reading bytes
                    cleanupAudioFile()

                    val result = repository.transcribeAudio(bytes, "audio/mp4")
                    val current = _transcribedText.value
                    _transcribedText.value = if (current.isBlank()) result else "$current $result"
                    _state.value = DictationState.Ready
                } catch (e: Exception) {
                    Log.e("DictationViewModel", "Transcription failed", e)
                    _state.value = DictationState.Error("Transcription failed: ${e.localizedMessage}")
                    cleanupAudioFile()
                }
            }
        } else {
            cleanupAudioFile()
            _state.value = DictationState.Ready
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _timerSeconds.value += 1
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun cleanupAudioFile() {
        try {
            audioFile?.let {
                if (it.exists()) {
                    it.delete()
                }
            }
        } catch (e: Exception) {
            Log.e("DictationViewModel", "Failed to delete temp audio file", e)
        }
        audioFile = null
    }

    override fun onCleared() {
        super.onCleared()
        stopTimer()
        try {
            mediaRecorder?.release()
        } catch (e: Exception) {
            // ignore
        }
        cleanupAudioFile()
    }
}
