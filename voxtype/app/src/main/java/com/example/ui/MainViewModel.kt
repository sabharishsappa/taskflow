package com.example.ui

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.DictationStateManager
import com.example.DictationStatus
import com.example.PrefsManager
import com.example.SpeechModels
import com.example.TextPolisher
import com.example.VoiceAccessibilityService
import com.example.VoiceForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class SpeechModelRow(
    val id: String,
    val name: String,
    val description: String,
    val downloadMb: Int,
    val bundled: Boolean,
    val installed: Boolean,
    val progress: String?,
    val usesLanguage: Boolean,
)

data class MainUiState(
    val speechModels: List<SpeechModelRow> = emptyList(),
    val selectedSpeechModelId: String = SpeechModels.DEFAULT_ID,
    val whisperLanguage: String = "en",
    val polishEnabled: Boolean = true,
    val engineStatus: String = "",
    val cleanupStatus: String = "",
    val cleanupNeedsDownload: Boolean = false,
    val hasMicPermission: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isServiceRunning: Boolean = false,
    val autoListenEnabled: Boolean = true,
    val dictationStatus: DictationStatus = DictationStatus.DEACTIVATED,
    val rmsLevel: Float = 0f,
    val lastTranscript: String = "",
    val lastError: String? = null,
    val sandboxText: String = "",
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val prefsManager = PrefsManager(appContext)

    private data class LocalFormState(
        val polishEnabled: Boolean = true,
        val selectedSpeechModelId: String = SpeechModels.DEFAULT_ID,
        val whisperLanguage: String = "en",
        val hasMicPermission: Boolean = false,
        val hasOverlayPermission: Boolean = false,
        val isAccessibilityEnabled: Boolean = false,
        val sandboxText: String = "",
    )

    private val localState = MutableStateFlow(
        LocalFormState(
            polishEnabled = prefsManager.isPolishEnabled(),
            selectedSpeechModelId = prefsManager.getSpeechModelId(),
            whisperLanguage = prefsManager.getWhisperLanguage(),
            hasMicPermission = checkMicPermission(),
            hasOverlayPermission = Settings.canDrawOverlays(appContext),
            isAccessibilityEnabled = checkAccessibilityEnabled(),
        )
    )

    init {
        DictationStateManager.updateAutoListenEnabled(prefsManager.isAutoListenEnabled())
    }

    private data class ServiceTelemetry(
        val isServiceRunning: Boolean,
        val autoListenEnabled: Boolean,
        val status: DictationStatus,
        val rmsLevel: Float,
        val lastTranscript: String,
        val lastError: String?,
        val accessibilityConnected: Boolean,
        val engineStatus: String = "",
        val cleanupStatus: String = "",
    )

    private data class EngineTelemetry(
        val error: String?,
        val accessibilityConnected: Boolean,
        val engineStatus: String,
        val cleanupStatus: String,
    )

    private val telemetryFlow = combine(
        DictationStateManager.isServiceRunning,
        DictationStateManager.autoListenEnabled,
        DictationStateManager.status,
        DictationStateManager.rmsLevel,
        DictationStateManager.lastTranscript,
    ) { running, autoListen, status, rms, transcript ->
        ServiceTelemetry(
            isServiceRunning = running,
            autoListenEnabled = autoListen,
            status = status,
            rmsLevel = rms,
            lastTranscript = transcript,
            lastError = null,
            accessibilityConnected = false,
        )
    }.combine(
        combine(
            DictationStateManager.lastError,
            DictationStateManager.isAccessibilityConnected,
            DictationStateManager.engineStatus,
            DictationStateManager.cleanupStatus,
        ) { err, accConnected, engine, cleanup -> EngineTelemetry(err, accConnected, engine, cleanup) }
    ) { base, extra ->
        base.copy(
            lastError = extra.error,
            accessibilityConnected = extra.accessibilityConnected,
            engineStatus = extra.engineStatus,
            cleanupStatus = extra.cleanupStatus,
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        localState,
        telemetryFlow,
        SpeechModels.progress,
        SpeechModels.changes,
    ) { local, telemetry, progress, _ ->
        MainUiState(
            speechModels = SpeechModels.all.map { m ->
                SpeechModelRow(
                    id = m.id,
                    name = m.name,
                    description = m.description,
                    downloadMb = m.downloadMb,
                    bundled = m.isBundled,
                    installed = SpeechModels.isInstalled(appContext, m),
                    progress = progress[m.id],
                    usesLanguage = m.usesLanguage,
                )
            },
            selectedSpeechModelId = local.selectedSpeechModelId,
            whisperLanguage = local.whisperLanguage,
            polishEnabled = local.polishEnabled,
            engineStatus = telemetry.engineStatus,
            cleanupStatus = telemetry.cleanupStatus,
            cleanupNeedsDownload = TextPolisher.needsDownload && !TextPolisher.isDownloading,
            hasMicPermission = local.hasMicPermission,
            hasOverlayPermission = local.hasOverlayPermission,
            isAccessibilityEnabled = local.isAccessibilityEnabled || telemetry.accessibilityConnected,
            isServiceRunning = telemetry.isServiceRunning,
            autoListenEnabled = telemetry.autoListenEnabled,
            dictationStatus = telemetry.status,
            rmsLevel = telemetry.rmsLevel,
            lastTranscript = telemetry.lastTranscript,
            lastError = telemetry.lastError,
            sandboxText = local.sandboxText,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    fun refreshPermissions() {
        val mic = checkMicPermission()
        val overlay = Settings.canDrawOverlays(appContext)
        val accessibility = checkAccessibilityEnabled()

        localState.update {
            it.copy(
                hasMicPermission = mic,
                hasOverlayPermission = overlay,
                isAccessibilityEnabled = accessibility,
            )
        }

        // If service is already running and user just granted overlay permission, attach pill
        if (DictationStateManager.isServiceRunning.value && mic && overlay) {
            VoiceForegroundService.start(appContext)
        }
    }

    /** Use an installed model, or download it first (then switch to it automatically). */
    fun onSpeechModelTapped(id: String) {
        val model = SpeechModels.byId(id)
        if (SpeechModels.isInstalled(appContext, model)) {
            useSpeechModel(id)
            return
        }
        Thread {
            SpeechModels.download(appContext, model)
            if (SpeechModels.isInstalled(appContext, model)) {
                android.os.Handler(android.os.Looper.getMainLooper()).post { useSpeechModel(id) }
            }
        }.start()
    }

    private fun useSpeechModel(id: String) {
        if (id == localState.value.selectedSpeechModelId) return
        prefsManager.setSpeechModelId(id)
        localState.update { it.copy(selectedSpeechModelId = id) }
        DictationStateManager.requestSpeechModelReload()
    }

    fun deleteSpeechModel(id: String) {
        if (id == localState.value.selectedSpeechModelId) useSpeechModel(SpeechModels.DEFAULT_ID)
        Thread { SpeechModels.delete(appContext, SpeechModels.byId(id)) }.start()
    }

    fun setWhisperLanguage(language: String) {
        prefsManager.setWhisperLanguage(language)
        localState.update { it.copy(whisperLanguage = language) }
        if (SpeechModels.byId(localState.value.selectedSpeechModelId).usesLanguage) {
            DictationStateManager.requestSpeechModelReload()
        }
    }

    /** One-time download of the AI clean-up model; everything is offline afterwards. */
    fun downloadCleanupModel() {
        DictationStateManager.updateCleanupStatus("Starting download…")
        Thread {
            TextPolisher.download(appContext) {
                DictationStateManager.updateCleanupStatus(TextPolisher.state)
            }
        }.start()
    }

    fun setPolishEnabled(enabled: Boolean) {
        prefsManager.setPolishEnabled(enabled)
        localState.update { it.copy(polishEnabled = enabled) }
    }

    fun toggleVoiceService() {
        if (DictationStateManager.isServiceRunning.value) {
            VoiceForegroundService.stop(appContext)
            return
        }

        if (!checkMicPermission()) {
            DictationStateManager.recordError("Grant Microphone permission before starting the voice service.")
            return
        }

        DictationStateManager.recordError(null)
        VoiceForegroundService.start(appContext)
    }

    fun setAutoListenEnabled(enabled: Boolean) {
        prefsManager.setAutoListenEnabled(enabled)
        DictationStateManager.toggleAutoListenFromUi(enabled)
    }

    fun onSandboxTextChanged(text: String) {
        localState.update { it.copy(sandboxText = text) }
    }

    fun clearError() {
        DictationStateManager.recordError(null)
    }

    private fun checkMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkAccessibilityEnabled(): Boolean {
        if (DictationStateManager.isAccessibilityConnected.value) return true
        val expectedComponent = ComponentName(appContext, VoiceAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentName = ComponentName.unflattenFromString(splitter.next())
            if (componentName == expectedComponent) {
                return true
            }
        }
        return false
    }
}
