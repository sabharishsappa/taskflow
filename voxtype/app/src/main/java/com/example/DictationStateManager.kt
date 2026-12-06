package com.example

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Operational state of the voice dictation pipeline.
 * Maps directly to floating pill visual cues:
 * - LISTENING -> Green
 * - PAUSED_TYPING / PROCESSING -> Yellow
 * - DEACTIVATED -> Red/Gray
 * - STANDBY -> Armed (auto-listen ON, waiting for editable text focus)
 */
enum class DictationStatus {
    DEACTIVATED,
    STANDBY,
    LISTENING,
    PAUSED_TYPING,
    PROCESSING,
}

/**
 * Process-wide reactive bridge coordinating [MainActivity],
 * [VoiceAccessibilityService], and [VoiceForegroundService].
 */
object DictationStateManager {

    interface ForegroundServiceBridge {
        fun onEditableFieldFocused()
        fun onEditableFieldBlurred()
        fun onManualTypingDetected()
        fun onTypingDebounceElapsed()
        fun setAutoListenEnabled(enabled: Boolean)
        /** The chosen speech model or language changed: load it. */
        fun reloadSpeechModel()
    }

    interface AccessibilityBridge {
        /** Inserts at the cursor. Returns the space put before the text, or null if nothing was inserted. */
        fun insertTranscribedText(text: String): String?
        fun isEditableFieldCurrentlyFocused(): Boolean
        /** Text currently in the focused field, or null if there is none. */
        fun currentFieldText(): String?
        /** Swaps the last occurrence of [old] in the focused field for [new]. */
        fun replaceLastOccurrence(old: String, new: String): Boolean
    }

    @Volatile
    private var foregroundBridge: ForegroundServiceBridge? = null

    @Volatile
    private var accessibilityBridge: AccessibilityBridge? = null

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _autoListenEnabled = MutableStateFlow(true)
    val autoListenEnabled: StateFlow<Boolean> = _autoListenEnabled.asStateFlow()

    private val _isEditableFocused = MutableStateFlow(false)
    val isEditableFocused: StateFlow<Boolean> = _isEditableFocused.asStateFlow()

    private val _status = MutableStateFlow(DictationStatus.DEACTIVATED)
    val status: StateFlow<DictationStatus> = _status.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    /** Offline engine progress, e.g. "Loading speech model…" or "Ready". */
    private val _engineStatus = MutableStateFlow("Speech model not loaded yet")
    val engineStatus: StateFlow<String> = _engineStatus.asStateFlow()

    private val _cleanupStatus = MutableStateFlow(TextPolisher.state)
    val cleanupStatus: StateFlow<String> = _cleanupStatus.asStateFlow()

    fun updateEngineStatus(text: String) {
        _engineStatus.value = text
    }

    fun updateCleanupStatus(text: String) {
        _cleanupStatus.value = text
    }

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun registerForegroundService(bridge: ForegroundServiceBridge) {
        foregroundBridge = bridge
        _isServiceRunning.value = true
    }

    fun unregisterForegroundService(bridge: ForegroundServiceBridge) {
        if (foregroundBridge === bridge) {
            foregroundBridge = null
        }
        _isServiceRunning.value = false
        _rmsLevel.value = 0f
        _status.value = DictationStatus.DEACTIVATED
    }

    fun registerAccessibilityService(bridge: AccessibilityBridge) {
        accessibilityBridge = bridge
        _isAccessibilityConnected.value = true
    }

    fun unregisterAccessibilityService(bridge: AccessibilityBridge) {
        if (accessibilityBridge === bridge) {
            accessibilityBridge = null
        }
        _isAccessibilityConnected.value = false
        _isEditableFocused.value = false
    }

    fun updateAutoListenEnabled(enabled: Boolean) {
        _autoListenEnabled.value = enabled
    }

    fun toggleAutoListenFromUi(enabled: Boolean) {
        _autoListenEnabled.value = enabled
        foregroundBridge?.setAutoListenEnabled(enabled)
    }

    fun updateStatus(newStatus: DictationStatus) {
        _status.value = newStatus
        if (newStatus != DictationStatus.LISTENING) {
            _rmsLevel.value = 0f
        }
    }

    fun updateRmsLevel(normalizedLevel: Float) {
        _rmsLevel.value = normalizedLevel.coerceIn(0f, 1f)
    }

    fun recordTranscript(text: String) {
        _lastTranscript.value = text
        _lastError.value = null
    }

    fun recordError(message: String?) {
        _lastError.value = message
    }

    fun notifyEditableFieldFocused() {
        _isEditableFocused.value = true
        foregroundBridge?.onEditableFieldFocused()
    }

    fun notifyEditableFieldBlurred() {
        _isEditableFocused.value = false
        foregroundBridge?.onEditableFieldBlurred()
    }

    fun requestSpeechModelReload() {
        foregroundBridge?.reloadSpeechModel()
    }

    fun notifyManualTypingDetected() {
        foregroundBridge?.onManualTypingDetected()
    }

    fun notifyTypingDebounceElapsed() {
        foregroundBridge?.onTypingDebounceElapsed()
    }

    fun dispatchInsertText(text: String): String? =
        accessibilityBridge?.insertTranscribedText(text)

    fun currentFieldText(): String? = accessibilityBridge?.currentFieldText()

    fun replaceLastOccurrence(old: String, new: String): Boolean =
        accessibilityBridge?.replaceLastOccurrence(old, new) ?: false

    fun isEditableNodeFocusedNow(): Boolean {
        return accessibilityBridge?.isEditableFieldCurrentlyFocused() ?: _isEditableFocused.value
    }
}
