package com.example

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AccessibilityService that tracks editable text input focus, detects manual typing
 * with a 2-second resume debounce, ignores its own AI text insertions for a 600 ms
 * cooldown window, and inserts transcribed text at the cursor. Password fields are ignored.
 */
class VoiceAccessibilityService : AccessibilityService(), DictationStateManager.AccessibilityBridge {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val isInsertingAiText = AtomicBoolean(false)

    @Volatile
    private var activeEditableNode: AccessibilityNodeInfo? = null

    private val clearAiInsertFlagRunnable = Runnable {
        isInsertingAiText.set(false)
    }

    private val typingDebounceRunnable = Runnable {
        if (isEditableFieldCurrentlyFocused() && DictationStateManager.autoListenEnabled.value) {
            DictationStateManager.notifyTypingDebounceElapsed()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        DictationStateManager.registerAccessibilityService(this)
        Log.i(TAG, "VoiceAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_CLICKED -> handleFocusOrClick(event)

            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> handleTextChanged(event)

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> handleWindowStateChanged()
        }
    }

    private fun handleFocusOrClick(event: AccessibilityEvent) {
        val sourceNode = event.source
        if (sourceNode != null && sourceNode.isEditable && !sourceNode.isPassword) {
            activeEditableNode = sourceNode
            mainHandler.removeCallbacks(typingDebounceRunnable)
            if (DictationStateManager.autoListenEnabled.value) {
                DictationStateManager.notifyEditableFieldFocused()
            } else {
                // Keep focus tracked so toggling floating pill ON immediately starts listening
                DictationStateManager.notifyEditableFieldFocused()
            }
            return
        }

        // Check whether an editable input field still retains input focus
        val focusedInput = findFocusedEditableNode()
        if (focusedInput != null) {
            activeEditableNode = focusedInput
            if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
                DictationStateManager.notifyEditableFieldFocused()
            }
        } else {
            clearEditableFocusAndPause()
        }
    }

    private fun handleWindowStateChanged() {
        val focusedInput = findFocusedEditableNode()
        if (focusedInput != null) {
            activeEditableNode = focusedInput
            DictationStateManager.notifyEditableFieldFocused()
        } else {
            clearEditableFocusAndPause()
        }
    }

    private fun handleTextChanged(event: AccessibilityEvent) {
        // Ignore text change events triggered by our own AI paste/setText during 600ms cooldown
        if (isInsertingAiText.get()) {
            return
        }

        val sourceNode = event.source
        if (sourceNode != null && sourceNode.isEditable) {
            activeEditableNode = sourceNode
        }

        // User is typing manually: immediately pause/cancel recording & discard partial clip
        DictationStateManager.notifyManualTypingDetected()

        // Start/reset 2-second debounce timer to resume listening if still focused
        mainHandler.removeCallbacks(typingDebounceRunnable)
        mainHandler.postDelayed(typingDebounceRunnable, TYPING_DEBOUNCE_MS)
    }

    private fun clearEditableFocusAndPause() {
        mainHandler.removeCallbacks(typingDebounceRunnable)
        activeEditableNode = null
        DictationStateManager.notifyEditableFieldBlurred()
    }

    override fun isEditableFieldCurrentlyFocused(): Boolean {
        val focused = findFocusedEditableNode()
        if (focused != null) {
            activeEditableNode = focused
            return true
        }
        val cached = activeEditableNode
        if (cached != null) {
            val refreshed = try {
                cached.refresh()
            } catch (_: Exception) {
                false
            }
            if (refreshed && cached.isEditable && cached.isFocused && !cached.isPassword) {
                return true
            }
        }
        return false
    }

    /** Starts the cooldown that stops our own edits from counting as manual typing. */
    private fun beginAiEdit() {
        isInsertingAiText.set(true)
        mainHandler.removeCallbacks(clearAiInsertFlagRunnable)
        mainHandler.postDelayed(clearAiInsertFlagRunnable, AI_INSERT_COOLDOWN_MS)
    }

    private fun setTextAndCursor(node: AccessibilityNodeInfo, text: String, cursor: Int): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = try {
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (e: Exception) {
            Log.w(TAG, "ACTION_SET_TEXT failed", e)
            false
        }
        if (ok) {
            val selection = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
            }
            try {
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
            } catch (_: Exception) {
            }
        }
        return ok
    }

    /** Must be called on the main thread. Inserts at the cursor (or replaces the selection). */
    override fun insertTranscribedText(text: String): String? {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return null
        val targetNode = resolveTargetEditableNode()
        if (targetNode == null) {
            Log.w(TAG, "No active editable node available for text insertion")
            return null
        }

        val current = getCurrentNonHintText(targetNode)
        var start = targetNode.textSelectionStart
        var end = targetNode.textSelectionEnd
        if (start < 0 || start > current.length) start = current.length
        if (end < start || end > current.length) end = start
        val before = current.substring(0, start)
        val after = current.substring(end)
        val spaceBefore = if (before.isEmpty() || before.last().isWhitespace()) "" else " "
        val spaceAfter = if (after.isNotEmpty() && !after.first().isWhitespace()) " " else ""

        beginAiEdit()
        mainHandler.removeCallbacks(typingDebounceRunnable)
        val combined = before + spaceBefore + cleanText + spaceAfter + after
        if (setTextAndCursor(targetNode, combined, before.length + spaceBefore.length + cleanText.length)) {
            return spaceBefore
        }

        // Some apps (often web pages) refuse direct text changes; paste instead.
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, spaceBefore + cleanText))
        val pasted = try {
            targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (e: Exception) {
            Log.w(TAG, "ACTION_PASTE failed", e)
            false
        }
        return if (pasted) spaceBefore else null
    }

    override fun currentFieldText(): String? =
        resolveTargetEditableNode()?.let { getCurrentNonHintText(it) }

    /** Swaps in the AI-cleaned text for what was typed, keeping the cursor where it was. */
    override fun replaceLastOccurrence(old: String, new: String): Boolean {
        val node = resolveTargetEditableNode() ?: return false
        val current = getCurrentNonHintText(node)
        val at = current.lastIndexOf(old)
        if (at < 0) return false
        var cursor = node.textSelectionEnd
        if (cursor < 0 || cursor > current.length) cursor = current.length
        cursor = when {
            cursor >= at + old.length -> cursor + new.length - old.length
            cursor > at -> at + new.length
            else -> cursor
        }
        beginAiEdit()
        val replaced = current.substring(0, at) + new + current.substring(at + old.length)
        return setTextAndCursor(node, replaced, cursor)
    }

    private fun resolveTargetEditableNode(): AccessibilityNodeInfo? {
        val focusedNow = findFocusedEditableNode()
        if (focusedNow != null) {
            activeEditableNode = focusedNow
            return focusedNow
        }
        val cached = activeEditableNode ?: return null
        return try {
            if (cached.refresh() && cached.isEditable && !cached.isPassword) cached else null
        } catch (_: Exception) {
            null
        }
    }

    private fun findFocusedEditableNode(): AccessibilityNodeInfo? {
        return try {
            val root = rootInActiveWindow ?: return null
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            // Never listen into password fields.
            if (focused != null && focused.isEditable && !focused.isPassword) focused else null
        } catch (_: Exception) {
            null
        }
    }

    private fun getCurrentNonHintText(node: AccessibilityNodeInfo): String {
        if (node.isShowingHintText) return ""
        return node.text?.toString().orEmpty()
    }



    override fun onInterrupt() {
        mainHandler.removeCallbacksAndMessages(null)
        isInsertingAiText.set(false)
        activeEditableNode = null
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        isInsertingAiText.set(false)
        activeEditableNode = null
        DictationStateManager.unregisterAccessibilityService(this)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "VoiceAccessibilitySvc"
        private const val CLIP_LABEL = "VoxType Dictation"
        const val AI_INSERT_COOLDOWN_MS = 600L
        const val TYPING_DEBOUNCE_MS = 2_000L
    }
}
