package com.sappa.annals.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sappa.annals.core.text.NoteLines
import com.sappa.annals.core.text.NoteLines.Kind
import com.sappa.annals.core.text.RichText

/**
 * State of the line-based note editor. Each line keeps its own [TextFieldValue] so the cursor and
 * selection survive recomposition; [markdown] is what gets saved.
 */
@Stable
class NoteEditorState(initial: String, checklist: Boolean) {
    var lines by mutableStateOf(
        NoteLines.parse(initial).let { if (checklist && initial.isBlank()) listOf(NoteLines.Line(NoteLines.newId(), Kind.CHECK, "")) else it },
    )
        private set
    private val values = mutableStateMapOf<Long, TextFieldValue>()
    val requesters = HashMap<Long, FocusRequester>()
    var focusedId by mutableStateOf<Long?>(null)
    var pendingFocus by mutableStateOf<Pair<Long, Int>?>(null)

    val markdown: String get() = NoteLines.serialize(lines)
    val focusedIndex: Int get() = lines.indexOfFirst { it.id == focusedId }

    fun value(l: NoteLines.Line): TextFieldValue {
        val v = values[l.id]
        return if (v != null && v.text == l.text) v else TextFieldValue(l.text, TextRange(l.text.length))
    }
    fun requester(id: Long) = requesters.getOrPut(id) { FocusRequester() }

    private fun apply(r: NoteLines.Result) {
        lines = r.lines
        val l = lines[r.focus]
        values[l.id] = TextFieldValue(l.text, TextRange(r.cursor))
        pendingFocus = l.id to r.cursor
    }

    fun onChange(index: Int, v: TextFieldValue) {
        val l = lines.getOrNull(index) ?: return
        if ('\n' in v.text) { apply(NoteLines.edit(lines, index, v.text, v.selection.end)); return }
        values[l.id] = v
        if (v.text != l.text) lines = lines.toMutableList().also { it[index] = l.copy(text = v.text) }
    }

    fun backspace(index: Int): Boolean {
        val r = NoteLines.backspaceAtStart(lines, index) ?: return false
        apply(r); return true
    }

    fun replaceAll(newLines: List<NoteLines.Line>) { lines = newLines }
    fun toggleChecked(index: Int) { lines = NoteLines.toggleChecked(lines, index) }
    fun remove(index: Int) {
        lines = NoteLines.remove(lines, index)
        val target = lines[(index - 1).coerceAtLeast(0)]
        pendingFocus = target.id to target.text.length
    }

    /** Toolbar: change the kind of the focused line (or the last line if none has focus). */
    fun toggleKind(kind: Kind) {
        val i = focusedIndex.takeIf { it >= 0 } ?: lines.lastIndex
        lines = NoteLines.toggleKind(lines, i, kind)
        val l = lines[i]
        pendingFocus = l.id to (values[l.id]?.selection?.end ?: l.text.length)
    }

    /** Toolbar: bold, italic or strike-through around the selection in the focused line. */
    fun wrap(marker: String) {
        val i = focusedIndex.takeIf { it >= 0 } ?: return
        val l = lines[i]
        val sel = value(l).selection
        val e = RichText.wrap(l.text, sel.min, sel.max, marker)
        lines = lines.toMutableList().also { it[i] = l.copy(text = e.text) }
        values[l.id] = TextFieldValue(e.text, TextRange(e.selStart, e.selEnd))
        pendingFocus = l.id to e.selEnd
    }

    fun focusEnd() { lines.lastOrNull()?.let { pendingFocus = it.id to it.text.length } }
    fun focusStart() { lines.firstOrNull()?.let { pendingFocus = it.id to 0 } }
}

/**
 * Bold, italic and strike-through shown as formatting while typing. The ** _ ~~ markers stay in the
 * saved text but are hidden on screen, so the note reads cleanly.
 */
private class InlineStyle : VisualTransformation {
    private val rules = listOf(
        Regex("\\*\\*(.+?)\\*\\*") to SpanStyle(fontWeight = FontWeight.Bold),
        Regex("~~(.+?)~~") to SpanStyle(textDecoration = TextDecoration.LineThrough),
        Regex("(?<![\\w])_(.+?)_(?![\\w])") to SpanStyle(fontStyle = FontStyle.Italic),
    )
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        if (s.none { it == '*' || it == '_' || it == '~' }) return TransformedText(text, OffsetMapping.Identity)
        val keep = BooleanArray(s.length) { true }
        val spans = ArrayList<Triple<SpanStyle, Int, Int>>()
        for ((re, style) in rules) re.findAll(s).forEach { m ->
            val a = m.range.first; val b = m.range.last + 1
            val mk = (m.value.length - m.groupValues[1].length) / 2
            for (i in a until a + mk) keep[i] = false
            for (i in b - mk until b) keep[i] = false
            spans += Triple(style, a + mk, b - mk)
        }
        // before[o] = visible characters before original offset o.
        val before = IntArray(s.length + 1)
        for (i in s.indices) before[i + 1] = before[i] + if (keep[i]) 1 else 0
        val kept = s.indices.filter { keep[it] }
        val out = AnnotatedString.Builder(buildString { kept.forEach { append(s[it]) } })
        spans.forEach { (st, a, b) -> if (before[b] > before[a]) out.addStyle(st, before[a], before[b]) }
        val map = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = before[offset.coerceIn(0, s.length)]
            override fun transformedToOriginal(offset: Int) = if (offset >= kept.size) s.length else kept[offset.coerceAtLeast(0)]
        }
        return TransformedText(out.toAnnotatedString(), map)
    }
}

@Composable
fun NoteLinesEditor(state: NoteEditorState, accent: Color, onTouch: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val faint = colors.onSurfaceVariant
    val inline = remember { InlineStyle() }
    val body = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface)
    val lines = state.lines
    val tapBelow = remember { MutableInteractionSource() }

    LaunchedEffect(state.pendingFocus) {
        val (id, _) = state.pendingFocus ?: return@LaunchedEffect
        withFrameNanos { }
        runCatching { state.requesters[id]?.requestFocus() }
        state.pendingFocus = null
    }

    Column(modifier.testTag("note_lines")) {
        lines.forEachIndexed { i, l ->
            val focused = state.focusedId == l.id
            val style: TextStyle = when {
                l.kind == Kind.HEADING -> MaterialTheme.typography.titleLarge.copy(color = colors.onSurface, fontWeight = FontWeight.SemiBold,
                    fontFamily = com.sappa.annals.ui.theme.Sans, fontSize = if (l.level == 1) MaterialTheme.typography.headlineSmall.fontSize else MaterialTheme.typography.titleLarge.fontSize)
                l.kind == Kind.CHECK && l.checked -> body.copy(color = faint, textDecoration = TextDecoration.LineThrough)
                l.kind == Kind.QUOTE -> body.copy(color = faint, fontStyle = FontStyle.Italic)
                else -> body
            }
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = if (l.kind == Kind.CHECK) 44.dp else 32.dp)
                    .padding(top = if (l.kind == Kind.HEADING && i > 0) 10.dp else 0.dp),
                verticalAlignment = Alignment.Top,
            ) {
                when (l.kind) {
                    Kind.CHECK -> IconButton(onClick = { onTouch(); state.toggleChecked(i) }, modifier = Modifier.size(44.dp).testTag("note_check_$i")) {
                        if (l.checked) Icon(Icons.Filled.CheckBox, "Ticked", tint = accent, modifier = Modifier.size(22.dp))
                        else Icon(Icons.Outlined.CheckBoxOutlineBlank, "Not ticked", tint = faint, modifier = Modifier.size(22.dp))
                    }
                    Kind.BULLET -> Text("•", style = body, color = accent, fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp).padding(start = 14.dp, top = 4.dp))
                    Kind.NUMBER -> Text("${NoteLines.numberOf(lines, i)}.", style = body.copy(fontFeatureSettings = "tnum"), color = accent, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(36.dp).padding(start = 10.dp, top = 4.dp))
                    Kind.QUOTE -> Box(Modifier.padding(start = 14.dp, end = 12.dp, top = 6.dp, bottom = 6.dp).width(3.dp).fillMaxHeight().background(accent.copy(alpha = 0.5f)))
                    else -> Spacer(Modifier.width(14.dp))
                }
                BasicTextField(
                    value = state.value(l),
                    onValueChange = { onTouch(); state.onChange(i, it) },
                    textStyle = style,
                    cursorBrush = SolidColor(accent),
                    visualTransformation = inline,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f).padding(top = if (l.kind == Kind.CHECK) 10.dp else 4.dp, bottom = 4.dp, end = 8.dp)
                        .focusRequester(state.requester(l.id))
                        .onFocusChanged { if (it.isFocused) state.focusedId = l.id else if (state.focusedId == l.id) state.focusedId = null }
                        .onPreviewKeyEvent { e ->
                            val v = state.value(l)
                            if (e.type == KeyEventType.KeyDown && e.key == Key.Backspace && v.selection.collapsed && v.selection.start == 0) state.backspace(i) else false
                        }
                        .testTag("note_line_$i"),
                    decorationBox = { inner ->
                        Box {
                            if (l.text.isEmpty() && lines.size == 1) Text(if (l.kind == Kind.CHECK) "List item" else "Note", style = style.copy(color = faint.copy(alpha = 0.7f)))
                            inner()
                        }
                    },
                )
                if (focused && l.kind == Kind.CHECK) IconButton(onClick = { state.remove(i) }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Outlined.Close, "Remove item", tint = faint, modifier = Modifier.size(18.dp))
                }
            }
        }
        // Tapping below the last line puts the cursor at the end, like a page.
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp).clickable(tapBelow, null) { state.focusEnd() })
    }
}
