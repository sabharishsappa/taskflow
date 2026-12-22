package com.taskflow.app.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.taskflow.app.domain.Category
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.EditScope
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Subtask
import com.taskflow.app.domain.TaskGroup
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.ui.theme.TaskflowColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** How long a just-ticked row stays visible so the check animation can be seen. */
const val COMPLETE_DELAY_MS = 420L

/** Every task is its own card now, so the shape no longer depends on its place in the group. */
fun rowShape(index: Int, size: Int): Shape = RoundedCornerShape(18.dp)

fun Priority.color(): Color? = when (this) {
    Priority.URGENT -> Color(0xFFD9576B)
    Priority.HIGH -> Color(0xFFE0954F)
    Priority.MEDIUM -> null
    Priority.LOW -> null
}

val ImportantColor = Color(0xFFE5A823)

/** Ticks a row, lets the check animate, then hands over to [onComplete]. Keeps rows from vanishing mid-animation. */
class CompletionController(private val scope: CoroutineScope, val completing: SnapshotStateMap<Long, Boolean>, private val haptic: () -> Unit) {
    fun complete(t: TaskItem, onComplete: (TaskItem) -> Unit) {
        if (t.completed) { onComplete(t); return }
        if (completing.containsKey(t.id)) return
        haptic()
        completing[t.id] = true
        scope.launch {
            delay(COMPLETE_DELAY_MS)
            onComplete(t)
            delay(800)
            completing.remove(t.id)
        }
    }
}

@Composable
fun rememberCompletionController(): CompletionController {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val map = remember { mutableStateMapOf<Long, Boolean>() }
    return remember {
        CompletionController(scope, map) {
            view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK)
        }
    }
}

/** Renders grouped tasks as inset rounded sections with sticky headers. */
@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.taskGroups(
    groups: List<TaskGroup>,
    controller: CompletionController,
    showCategories: (TaskGroup) -> Boolean,
    onComplete: (TaskItem) -> Unit,
    onOpen: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit,
    onLongPress: (TaskItem) -> Unit,
    sticky: Boolean = true,
    onToggleSubtask: ((Subtask, Boolean) -> Unit)? = null,
) {
    groups.forEach { group ->
        if (group.title.isNotEmpty()) {
            if (sticky) stickyHeader(key = "h-${group.key}", contentType = "header") { GroupHeader(group) }
            else item(key = "h-${group.key}", contentType = "header") { GroupHeader(group) }
        }
        itemsIndexed(group.items, key = { _, t -> "${group.key}-${t.id}" }, contentType = { _, _ -> "row" }) { i, t ->
            val shape = rowShape(i, group.items.size)
            Column(Modifier.animateItem()) {
                SwipeRow(shape, completed = t.completed, onComplete = { controller.complete(t, onComplete) }, onDelete = { onDelete(t) }) {
                    TaskRow(
                        t, checked = t.completed || controller.completing.containsKey(t.id), showCategories = showCategories(group),
                        shape = shape, onToggle = { controller.complete(t, onComplete) }, onClick = { onOpen(t) }, onLongClick = { onLongPress(t) },
                        onToggleSubtask = onToggleSubtask,
                    )
                }
                if (i < group.items.lastIndex) Spacer(Modifier.height(if (LocalFormats.current.compact) 4.dp else 8.dp))
            }
        }
        item(key = "s-${group.key}", contentType = "spacer") { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
fun GroupHeader(group: TaskGroup) {
    val color = if (group.overdue) TaskflowColors.extended.danger else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 4.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (group.color != null) { Box(Modifier.size(9.dp).clip(CircleShape).background(group.color.asColor())); Spacer(Modifier.width(8.dp)) }
        Text(group.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.clip(RoundedCornerShape(8.dp)).background((if (group.overdue) color else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.10f))
                .padding(horizontal = 7.dp, vertical = 1.dp),
        ) {
            Text(group.items.size.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                color = if (group.overdue) color else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeRow(shape: Shape, completed: Boolean, onComplete: () -> Unit, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val state = rememberSwipeToDismissBoxState(
        positionalThreshold = { it * 0.35f },
        confirmValueChange = { v ->
            if (v != SwipeToDismissBoxValue.Settled) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            when (v) {
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                SwipeToDismissBoxValue.StartToEnd -> onComplete()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = !completed,
        backgroundContent = {
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val c = if (toEnd) TaskflowColors.extended.success else TaskflowColors.extended.danger
            Box(
                Modifier.fillMaxSize().clip(shape).background(c).padding(horizontal = 22.dp),
                contentAlignment = if (toEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(if (toEnd) Icons.Rounded.Check else Icons.Rounded.DeleteOutline, if (toEnd) "Complete" else "Delete", tint = Color.White)
            }
        },
    ) { content() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskRow(
    t: TaskItem, checked: Boolean, showCategories: Boolean, shape: Shape,
    onToggle: () -> Unit, onClick: () -> Unit, onLongClick: () -> Unit,
    onToggleSubtask: ((Subtask, Boolean) -> Unit)? = null,
) {
    var expanded by rememberSaveable(t.id) { mutableStateOf(false) }
    val canExpand = t.subtasks.isNotEmpty() && onToggleSubtask != null
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, TaskflowColors.extended.cardBorder, shape)) {
        TaskRowLine(t, checked, showCategories, onToggle, onClick, onLongClick, if (canExpand) expanded else null) { expanded = !expanded }
        AnimatedVisibility(canExpand && expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(start = 44.dp, end = 12.dp, bottom = 8.dp)) {
                t.subtasks.sortedBy { it.position }.forEach { st ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleSubtask?.invoke(st, !st.done) }.padding(vertical = 6.dp)
                            .semantics(mergeDescendants = true) { contentDescription = "Subtask ${st.title}" + if (st.done) ", done" else "" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val c = MaterialTheme.colorScheme.primary
                        Box(
                            Modifier.size(18.dp).clip(CircleShape)
                                .then(if (st.done) Modifier.background(c) else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)),
                            contentAlignment = Alignment.Center,
                        ) { if (st.done) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp)) }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            st.title, style = MaterialTheme.typography.bodyMedium,
                            color = if (st.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (st.done) TextDecoration.LineThrough else null,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskRowLine(
    t: TaskItem, checked: Boolean, showCategories: Boolean,
    onToggle: () -> Unit, onClick: () -> Unit, onLongClick: () -> Unit, expanded: Boolean?, onExpand: () -> Unit,
) {
    val formats = LocalFormats.current
    val compact = formats.compact
    val overdue = !checked && DateUtils.isOverdue(t)
    val danger = TaskflowColors.extended.danger
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val categoryColor = t.categories.firstOrNull()?.color?.asColor()
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 6.dp, end = 14.dp, top = if (compact) 4.dp else 12.dp, bottom = if (compact) 4.dp else 12.dp)
            .semantics { contentDescription = "Task ${t.title}" + if (overdue) ", overdue" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompletionCheck(
            checked = checked, onToggle = onToggle, size = 22.dp,
            color = when { overdue -> danger; categoryColor != null -> categoryColor; else -> MaterialTheme.colorScheme.primary },
        )
        Column(Modifier.weight(1f).alpha(if (t.completed) 0.55f else 1f)) {
            Text(
                t.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
                textDecoration = if (checked) TextDecoration.LineThrough else null,
                color = if (checked) muted else MaterialTheme.colorScheme.onSurface,
            )
            val due = if (t.completed && t.completedAt != null) "Done " + formats.dateTime(t.completedAt) else formats.due(t.dueDate, t.dueTime)
            val cats = if (showCategories) t.categories else emptyList()
            val reminderAhead = t.reminderAt != null && !t.completed && t.reminderAt > System.currentTimeMillis()
            val hasSubs = t.subtasks.isNotEmpty()
            if (due != null || reminderAhead || t.repeats || cats.isNotEmpty() || hasSubs || t.description.isNotBlank()) {
                if (!compact) Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (due != null) {
                        Text(
                            if (overdue) "Overdue · $due" else due, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            color = if (overdue) danger else muted, fontWeight = if (overdue) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                    if (reminderAhead) Icon(Icons.Rounded.NotificationsNone, "Reminder set", tint = muted, modifier = Modifier.padding(start = 6.dp).size(13.dp))
                    if (t.repeats) Icon(Icons.Rounded.Repeat, "Repeats", tint = muted, modifier = Modifier.padding(start = 5.dp).size(13.dp))
                    if (hasSubs) {
                        Icon(Icons.Rounded.TaskAlt, null, tint = muted, modifier = Modifier.padding(start = if (due != null) 7.dp else 0.dp).size(12.dp))
                        Text(
                            "${t.subtaskDone}/${t.subtasks.size}", style = MaterialTheme.typography.bodySmall, color = muted,
                            modifier = Modifier.padding(start = 3.dp).semantics { contentDescription = "${t.subtaskDone} of ${t.subtasks.size} subtasks done" },
                        )
                    }
                    if (due == null && !hasSubs && t.description.isNotBlank()) {
                        Icon(Icons.AutoMirrored.Rounded.Notes, "Has notes", tint = muted, modifier = Modifier.size(13.dp))
                    }
                    if (cats.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        CategoryMarks(cats.take(2), extra = cats.size - 2)
                    }
                }
            }
        }
        val pc = t.priority.color()
        if (pc != null && !t.completed) Icon(Icons.Rounded.Flag, "${t.priority.label} priority", tint = pc, modifier = Modifier.padding(start = 6.dp).size(17.dp))
        if (t.important) Icon(Icons.Rounded.Star, "Important", tint = ImportantColor, modifier = Modifier.padding(start = 4.dp).size(18.dp))
        if (expanded != null) {
            Box(
                Modifier.padding(start = 6.dp).size(30.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f))
                    .clickable(onClick = onExpand)
                    .semantics { contentDescription = if (expanded) "Hide subtasks" else "Show subtasks" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (expanded) Icons.Rounded.Remove else Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun CategoryMarks(cats: List<Category>, extra: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cats.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(c.color.asColor()))
                Spacer(Modifier.width(4.dp))
                Text(c.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (extra > 0) Text("+$extra", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PropertyPill(
    icon: ImageVector, label: String, active: Boolean, danger: Boolean = false, muted: Boolean = false,
    tint: Color? = null, onClear: (() -> Unit)? = null, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val accent = when {
        danger -> TaskflowColors.extended.danger
        tint != null && active -> tint
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bg = when {
        danger -> TaskflowColors.extended.danger.copy(alpha = 0.10f)
        tint != null && active -> tint.copy(alpha = 0.13f)
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Row(
        modifier.height(36.dp).clip(RoundedCornerShape(11.dp)).background(bg).clickable(onClick = onClick)
            .padding(start = 10.dp, end = if (onClear != null) 4.dp else 12.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label, style = MaterialTheme.typography.labelLarge, maxLines = 1,
            color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else if (active || danger) accent else MaterialTheme.colorScheme.onSurface,
        )
        if (onClear != null) {
            Icon(
                Icons.Rounded.Close, "Clear $label", tint = accent.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 2.dp).size(26.dp).clip(CircleShape).clickable(onClick = onClear).padding(5.dp),
            )
        }
    }
}

@Composable
fun CategoryChip(c: Category, selected: Boolean, onClick: () -> Unit) {
    val col = c.color.asColor()
    Row(
        Modifier.height(34.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) col.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (selected) col.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 11.dp)
            .semantics { contentDescription = c.name + if (selected) ", selected" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = col, modifier = Modifier.size(15.dp))
        else Icon(CategoryIcons.get(c.icon), null, tint = col, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            c.name, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

/** Small selectable chip for single or multi choice. */
@Composable
fun ChoiceChip(label: String, selected: Boolean, color: Color? = null, onClick: () -> Unit) {
    val accent = color ?: MaterialTheme.colorScheme.primary
    Box(
        Modifier.height(34.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent)
            .border(1.dp, if (selected) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp)
            .semantics { contentDescription = label + if (selected) ", selected" else "" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, style = MaterialTheme.typography.labelLarge, color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
fun PlainField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    big: Boolean = false, singleLine: Boolean = true, imeAction: ImeAction = ImeAction.Default, onDone: () -> Unit = {},
) {
    val style = if (big) MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
    else MaterialTheme.typography.bodyMedium
    BasicTextField(
        value = value, onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        singleLine = singleLine, maxLines = if (singleLine) 1 else if (big) 3 else 8,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                inner()
            }
        },
    )
}

@Composable
fun MenuRow(text: String, selected: Boolean = false, trailing: String? = null, leading: ImageVector? = null, color: Color? = null, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = color ?: MaterialTheme.colorScheme.onSurface) },
        leadingIcon = leading?.let { { Icon(it, null, tint = color ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) } },
        trailingIcon = when {
            selected -> ({ Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) })
            trailing != null -> ({ Text(trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) })
            else -> null
        },
        onClick = onClick,
    )
}

@Composable
fun DateMenu(expanded: Boolean, onDismiss: () -> Unit, onPick: (Long?) -> Unit, onCustom: () -> Unit, allowNone: Boolean = true) {
    val today = LocalDate.now()
    val formats = LocalFormats.current
    val nextWeek = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
    DropdownMenu(expanded, onDismiss, shape = RoundedCornerShape(14.dp)) {
        MenuRow("Today", trailing = formats.date(today)) { onPick(today.toEpochDay()) }
        MenuRow("Tomorrow", trailing = formats.date(today.plusDays(1))) { onPick(today.plusDays(1).toEpochDay()) }
        MenuRow("Next week", trailing = formats.date(nextWeek)) { onPick(nextWeek.toEpochDay()) }
        MenuRow("Pick a date…") { onCustom() }
        if (allowNone) MenuRow("No date") { onPick(null) }
    }
}

@Composable
fun ReminderMenu(
    expanded: Boolean, dueDate: Long?, dueTime: Int?, now: Long,
    onDismiss: () -> Unit, onPick: (Long) -> Unit, onCustom: () -> Unit,
    lead: Int? = null, onPickLead: ((Int) -> Unit)? = null,
) {
    val formats = LocalFormats.current
    val timed = dueDate != null && dueTime != null
    val leads = if (timed) com.taskflow.app.domain.ReminderLead.CHOICES
        .map { it to com.taskflow.app.domain.ReminderLead.at(dueDate!!, dueTime!!, it) }.filter { it.second > now } else emptyList()
    val options = buildList {
        if (dueDate != null && !timed) {
            add("Morning of due date" to DateUtils.millisOf(LocalDate.ofEpochDay(dueDate), 9 * 60))
            add("Day before" to DateUtils.millisOf(LocalDate.ofEpochDay(dueDate - 1), 9 * 60))
        }
        add("In 1 hour" to now + 60 * 60_000L)
        add("Tomorrow morning" to DateUtils.millisOf(LocalDate.now().plusDays(1), 9 * 60))
    }.filter { it.second > now }.distinctBy { it.second }
    DropdownMenu(expanded, onDismiss, shape = RoundedCornerShape(14.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        leads.forEach { (m, at) ->
            MenuRow(com.taskflow.app.domain.ReminderLead.label(m), trailing = formats.dateTime(at), selected = lead == m) {
                if (onPickLead != null) onPickLead(m) else onPick(at)
            }
        }
        if (leads.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 4.dp), thickness = 0.5.dp)
        options.forEach { (label, at) -> MenuRow(label, trailing = formats.dateTime(at)) { onPick(at) } }
        MenuRow("Pick date & time…") { onCustom() }
    }
}

/** Asks how much of a repeating task to delete; plain tasks get a simple confirmation. */
@Composable
fun DeleteTaskDialog(t: TaskItem, onDismiss: () -> Unit, onDelete: (EditScope) -> Unit) {
    val danger = TaskflowColors.extended.danger
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (t.repeats && !t.completed) "Delete repeating task?" else "Delete task?") },
        text = {
            Text(
                if (t.repeats && !t.completed) "\"${t.title}\" repeats. Delete only this occurrence, or the whole series? Completed history is kept."
                else "\"${t.title}\" will be removed. You can undo right after."
            )
        },
        confirmButton = {
            if (t.repeats && !t.completed) {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { onDelete(EditScope.THIS) }) { Text("This occurrence", color = danger) }
                    TextButton(onClick = { onDelete(EditScope.SERIES) }) { Text("Entire series", color = danger) }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            } else {
                TextButton(onClick = { onDelete(EditScope.THIS) }) { Text("Delete", color = danger) }
            }
        },
        dismissButton = if (t.repeats && !t.completed) null else ({ TextButton(onClick = onDismiss) { Text("Cancel") } }),
    )
}
