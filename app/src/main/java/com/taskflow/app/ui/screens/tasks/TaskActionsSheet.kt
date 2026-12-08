package com.taskflow.app.ui.screens.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.ui.components.DatePickerModal
import com.taskflow.app.ui.components.ImportantColor
import com.taskflow.app.ui.components.LocalFormats
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.ui.theme.TaskflowColors
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Long-press actions for a task. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskActionsSheet(t: TaskItem, viewModel: MainViewModel, onDismiss: () -> Unit, onOpen: () -> Unit, onDelete: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val formats = LocalFormats.current
    var pickDate by remember { mutableStateOf(false) }
    fun done(action: () -> Unit) { action(); scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    val today = LocalDate.now()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                t.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            if (!t.completed && !t.archived) {
                Text(
                    "Reschedule", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 6.dp),
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    QuickDate("Today", formats.date(today)) { done { viewModel.reschedule(t, today.toEpochDay()) } }
                    QuickDate("Tomorrow", formats.date(today.plusDays(1))) { done { viewModel.reschedule(t, today.plusDays(1).toEpochDay()) } }
                    val nw = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                    QuickDate("Next week", formats.date(nw)) { done { viewModel.reschedule(t, nw.toEpochDay()) } }
                    QuickDate("Pick…", "Date", icon = Icons.Rounded.Event) { pickDate = true }
                }
                HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            Action(Icons.AutoMirrored.Rounded.OpenInNew, "Open details") { done(onOpen) }
            Action(if (t.important) Icons.Rounded.Star else Icons.Rounded.StarOutline, if (t.important) "Remove from important" else "Mark important", tint = ImportantColor) {
                done { viewModel.setImportant(t, !t.important) }
            }
            Action(Icons.Rounded.ContentCopy, "Duplicate") { done { viewModel.duplicate(t) } }
            if (t.repeats && !t.completed) Action(Icons.Rounded.SkipNext, "Skip this occurrence") { done { viewModel.skip(t) } }
            Action(if (t.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive, if (t.archived) "Unarchive" else "Archive") {
                done { viewModel.setArchived(t, !t.archived) }
            }
            Action(Icons.Rounded.DeleteOutline, "Delete", tint = TaskflowColors.extended.danger) { done(onDelete) }
        }
    }
    if (pickDate) DatePickerModal(t.dueDate, onDismiss = { pickDate = false }) { d -> done { viewModel.reschedule(t, d) } }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.QuickDate(label: String, sub: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).padding(horizontal = 4.dp).clip12().clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

private fun Modifier.clip12() = this.then(Modifier.clip(RoundedCornerShape(12.dp)))

@Composable
private fun Action(icon: ImageVector, label: String, tint: Color? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (tint == TaskflowColors.extended.danger) tint else MaterialTheme.colorScheme.onSurface)
    }
}
