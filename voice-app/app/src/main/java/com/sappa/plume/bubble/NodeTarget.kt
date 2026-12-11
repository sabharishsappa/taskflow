package com.sappa.plume.bubble

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import com.sappa.plume.data.Prefs
import com.sappa.plume.dictation.TextTarget

/**
 * A text box in another app, reached through the accessibility service. Text is typed by setting the
 * box's text (keeps the clipboard untouched) or, where an app doesn't allow that, by pasting.
 */
class NodeTarget(
    private val context: Context,
    val node: AccessibilityNodeInfo,
    override val appName: String,
) : TextTarget {
    private val prefs = Prefs(context)

    fun sameAs(other: AccessibilityNodeInfo?) = other != null && other == node

    /** Cheap check that this box still has the focus. */
    fun stillFocused(): Boolean = try { node.refresh() && node.isFocused && node.isEditable } catch (t: Throwable) { false }

    private fun fresh(): AccessibilityNodeInfo? = try {
        if (node.refresh() && node.isEditable) node else null
    } catch (t: Throwable) { null }

    /**
     * The real text in the box. An empty box often reports its placeholder (WhatsApp's "Message",
     * "Type a message"…) as its text; that must never be kept in front of what you say.
     */
    private fun textOf(n: AccessibilityNodeInfo): String {
        if (Build.VERSION.SDK_INT >= 26 && n.isShowingHintText) return ""
        val t = n.text?.toString().orEmpty()
        if (t.isEmpty()) return ""
        val hint = if (Build.VERSION.SDK_INT >= 26) n.hintText?.toString() else null
        if (!hint.isNullOrEmpty() && t == hint) return ""
        if (t == n.contentDescription?.toString()) return ""
        // The placeholder seen while the box was empty (some apps don't report it as a hint).
        if (t == emptyPlaceholder) return ""
        return t
    }

    /** Text the box showed when we first saw it with no cursor inside text (a placeholder), if any. */
    private val emptyPlaceholder: String? = run {
        val t = node.text?.toString().orEmpty()
        val placeholder = t.isNotEmpty() && (
            (Build.VERSION.SDK_INT >= 26 && (node.isShowingHintText || t == node.hintText?.toString())) ||
            (node.textSelectionStart <= 0 && node.textSelectionEnd <= 0 && t.length < 40 && looksLikePlaceholder(t)))
        if (placeholder) t else null
    }

    private fun looksLikePlaceholder(t: String): Boolean {
        val l = t.lowercase()
        return listOf("message", "type", "write", "search", "reply", "comment", "say something", "ask", "enter", "add a", "what's on your mind", "post")
            .any { l.startsWith(it) || l.contains(" $it") } && !l.contains('\n')
    }

    private fun selection(n: AccessibilityNodeInfo, len: Int): Pair<Int, Int> {
        var s = n.textSelectionStart; var e = n.textSelectionEnd
        if (s < 0 || s > len) s = len
        if (e < 0 || e > len) e = s
        return minOf(s, e) to maxOf(s, e)
    }

    override fun before(): CharSequence? {
        val n = fresh() ?: return null
        val t = textOf(n)
        val (s, _) = selection(n, t.length)
        return t.substring(maxOf(0, s - 64), s)
    }

    override fun insert(text: String, allowPaste: Boolean): Int {
        val n = fresh() ?: return -1
        val cur = textOf(n)
        val (s, e) = selection(n, cur.length)
        val method = prefs.insertMethod
        if (method != "paste" || !allowPaste) {
            val updated = cur.substring(0, s) + text + cur.substring(e)
            if (setText(n, updated)) {
                setCursor(n, s + text.length)
                return s
            }
        }
        if (allowPaste && method != "type" && paste(n, text)) return -2
        return -1
    }

    override fun replace(start: Int, old: String, new: String): Boolean {
        val n = fresh() ?: return false
        val cur = textOf(n)
        val at = if (start >= 0 && cur.startsWith(old, start)) start else cur.lastIndexOf(old)
        if (at < 0) return false
        val (sel, _) = selection(n, cur.length)
        val updated = cur.substring(0, at) + new + cur.substring(at + old.length)
        if (!setText(n, updated)) return false
        setCursor(n, if (sel >= at + old.length) sel + new.length - old.length else minOf(sel, updated.length))
        return true
    }

    override fun selectedOrAll(): Pair<Int, String>? {
        val n = fresh() ?: return null
        val cur = textOf(n)
        if (cur.isEmpty()) return null
        val (s, e) = selection(n, cur.length)
        return if (e > s) s to cur.substring(s, e) else 0 to cur
    }

    private fun setText(n: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun setCursor(n: AccessibilityNodeInfo, at: Int) {
        val args = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, at)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, at)
        }
        n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args)
    }

    /** Pastes [text] and puts the user's clipboard back afterwards. */
    private fun paste(n: AccessibilityNodeInfo, text: String): Boolean {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return false
        val saved = runCatching { cm.primaryClip }.getOrNull()
        cm.setPrimaryClip(ClipData.newPlainText("Plume Voice", text))
        val ok = n.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching { if (saved != null) cm.setPrimaryClip(saved) else if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() }
        }, 700)
        return ok
    }
}
