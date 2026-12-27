package com.sappa.sable.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import android.annotation.SuppressLint
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R
import com.sappa.sable.model.AppDisplay
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.AppLabel
import com.sappa.sable.ui.common.Glyph
import com.sappa.sable.ui.common.GlyphButton
import com.sappa.sable.ui.common.ReorderableList

/** The apps on the home screen: drag to reorder, tap the cross to remove. */
@Composable
fun FavouritesScreen(
    viewModel: LauncherViewModel,
    settings: LauncherSettings,
    catalog: Catalog,
    go: (String) -> Unit,
    onBack: () -> Unit,
) {
    PageFrame(stringResource(R.string.favourites), onBack) {
        ReorderableList(
            items = catalog.favourites,
            key = { it.key.toString() },
            onReorder = viewModel::reorderFavourites,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp),
            footer = { NavRow(stringResource(R.string.favourites_add)) { go(Routes.ADD_FAVOURITES) } },
        ) { app, handle ->
            DraggableAppRow(app, settings, handle, onRemove = { viewModel.unpin(app) })
        }
    }
}

@Composable
fun DraggableAppRow(
    app: AppEntry,
    settings: LauncherSettings,
    @SuppressLint("ModifierParameter") handle: Modifier,
    onRemove: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = PageMargin - 12.dp, end = PageMargin - 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(handle.size(48.dp), contentAlignment = Alignment.Center) {
            Glyph(R.drawable.ic_drag, stringResource(R.string.drag), color = Sable.colors.secondary)
        }
        AppLabel(
            app = app,
            style = Sable.type.heading,
            showIcon = settings.homeDisplay == AppDisplay.ICON_AND_TEXT,
            greyIcon = settings.greyIcons,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        if (onRemove != null) {
            GlyphButton(
                icon = R.drawable.ic_close,
                description = stringResource(R.string.remove_app, app.label),
                onClick = onRemove,
                color = Sable.colors.secondary,
            )
        }
    }
}

/** Every app with a tick mark, for choosing several at once. */
@Composable
fun AppPicker(
    title: String,
    apps: List<AppEntry>,
    settings: LauncherSettings,
    isSelected: (AppEntry) -> Boolean,
    onToggle: (AppEntry, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val haptics = Sable.haptics
    PageFrame(title, onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(apps, key = { it.key.toString() }) { app ->
                val selected = isSelected(app)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = selected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Checkbox,
                            onValueChange = {
                                haptics.tick()
                                onToggle(app, it)
                            },
                        )
                        .heightIn(min = 52.dp)
                        .padding(horizontal = PageMargin),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppLabel(
                        app = app,
                        style = Sable.type.body,
                        showIcon = settings.homeDisplay == AppDisplay.ICON_AND_TEXT,
                        greyIcon = settings.greyIcons,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) Glyph(R.drawable.ic_check, null, color = Sable.colors.accent)
                }
            }
        }
    }
}
