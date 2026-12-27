package com.sappa.sable.ui.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.model.AppEntry
import com.sappa.sable.system.AppShortcut
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.pressable
import kotlinx.coroutines.launch

@Stable
interface AppMenuActions {
    suspend fun shortcuts(app: AppEntry): List<AppShortcut>
    fun open(app: AppEntry)
    fun open(shortcut: AppShortcut)
    fun pin(app: AppEntry)
    fun unpin(app: AppEntry)
    fun rearrange()
    fun rename(app: AppEntry, name: String?)
    fun hide(app: AppEntry)
    fun restore(app: AppEntry)
    fun showInfo(app: AppEntry)
    fun uninstall(app: AppEntry)
}

/**
 * The menu for one app. "Pin to Home" covers both pinning and adding to favourites, because the home
 * screen is the list of favourites and two names for it would only confuse.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppManagementBottomSheet(
    app: AppEntry,
    isPinned: Boolean,
    isHidden: Boolean,
    actions: AppMenuActions,
    onRename: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    val animate = Sable.motion.enabled
    val shortcuts by produceState(emptyList<AppShortcut>(), app.key) { value = actions.shortcuts(app) }

    /** Closes the sheet, then does the thing, so that two movements never overlap. */
    fun choose(action: () -> Unit) {
        if (!animate) {
            onDismiss()
            action()
            return
        }
        scope.launch { sheet.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = Sable.colors.raised,
        contentColor = Sable.colors.text,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        dragHandle = {
            Box(
                Modifier.padding(top = 12.dp).size(32.dp, 3.dp).clip(RoundedCornerShape(2.dp))
                    .background(Sable.colors.divider),
            )
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(top = 20.dp, bottom = 16.dp),
        ) {
            Label(
                text = app.label,
                style = Sable.type.title,
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 28.dp).semantics { heading() },
            )
            val note = when {
                app.isRenamed -> app.originalLabel
                app.isOtherProfile -> stringResource(R.string.work_mark)
                else -> null
            }
            if (note != null) {
                Label(
                    text = note,
                    style = Sable.type.caption,
                    color = Sable.colors.secondary,
                    modifier = Modifier.padding(horizontal = 28.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            shortcuts.forEach { shortcut ->
                MenuItem(shortcut.label, secondary = true) { choose { actions.open(shortcut) } }
            }
            if (shortcuts.isNotEmpty()) Line()

            MenuItem(stringResource(R.string.menu_open)) { choose { actions.open(app) } }
            if (isHidden) {
                MenuItem(stringResource(R.string.menu_restore)) { choose { actions.restore(app) } }
            } else if (isPinned) {
                MenuItem(stringResource(R.string.menu_unpin)) { choose { actions.unpin(app) } }
                MenuItem(stringResource(R.string.menu_rearrange)) { choose { actions.rearrange() } }
            } else {
                MenuItem(stringResource(R.string.menu_pin)) { choose { actions.pin(app) } }
            }
            MenuItem(stringResource(R.string.menu_rename)) { choose(onRename) }
            if (!isHidden) MenuItem(stringResource(R.string.menu_hide)) { choose { actions.hide(app) } }
            Line()
            MenuItem(stringResource(R.string.menu_info)) { choose { actions.showInfo(app) } }
            // Android doesn't allow removing apps that came with the phone.
            if (!app.isSystem) MenuItem(stringResource(R.string.menu_uninstall)) { choose { actions.uninstall(app) } }
        }
    }
}

@Composable
private fun MenuItem(text: String, secondary: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().pressable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 28.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Label(text, color = if (secondary) Sable.colors.secondary else Sable.colors.text, maxLines = 1)
    }
}

@Composable
private fun Line() {
    Box(
        Modifier.padding(horizontal = 28.dp, vertical = 8.dp).fillMaxWidth().height(1.dp)
            .background(Sable.colors.divider),
    )
}

@Composable
fun RenameDialog(app: AppEntry, onRename: (String?) -> Unit, onDismiss: () -> Unit) {
    var name by remember(app.key) { mutableStateOf(TextFieldValue(app.label, TextRange(0, app.label.length))) }
    val focus = remember { FocusRequester() }
    val fieldLabel = stringResource(R.string.rename_field)
    fun save() {
        onRename(name.text)
        onDismiss()
    }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sable.colors.raised,
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 0.dp,
        title = { Label(stringResource(R.string.rename_title, app.originalLabel), style = Sable.type.heading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = name,
                    onValueChange = { if (it.text.length <= MAX_NAME) name = it },
                    singleLine = true,
                    textStyle = Sable.type.heading.copy(color = Sable.colors.text),
                    cursorBrush = SolidColor(Sable.colors.accent),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).focusRequester(focus)
                        .semantics { contentDescription = fieldLabel },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(Sable.colors.secondary))
            }
        },
        confirmButton = { DialogButton(stringResource(R.string.save), ::save) },
        dismissButton = {
            if (app.isRenamed) {
                DialogButton(
                    text = stringResource(R.string.rename_reset),
                    onClick = {
                        onRename(null)
                        onDismiss()
                    },
                    secondary = true,
                )
            } else {
                DialogButton(stringResource(R.string.cancel), onDismiss, secondary = true)
            }
        },
    )
}

@Composable
private fun DialogButton(text: String, onClick: () -> Unit, secondary: Boolean = false) {
    Box(
        Modifier.pressable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, color = if (secondary) Sable.colors.secondary else Sable.colors.text)
    }
}

private const val MAX_NAME = 40
