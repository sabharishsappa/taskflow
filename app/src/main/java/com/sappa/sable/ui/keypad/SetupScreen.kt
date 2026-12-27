package com.sappa.sable.ui.keypad

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.sappa.sable.BuildConfig
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.AppKey
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.Library
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.AppLabel
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.pressable
import com.sappa.sable.ui.settings.PageMargin

/** Shown once, before the keypad phone: the choice of apps. */
@Composable
fun SetupScreen(
    viewModel: LauncherViewModel,
    settings: LauncherSettings,
    catalog: Catalog,
    onDone: (List<AppKey>) -> Unit,
) {
    val phone = remember(catalog) { viewModel.phoneApp(catalog)?.key }
    // Starts with a suggestion, which stays open to change until the user touches the list.
    var edited by remember { mutableStateOf<List<AppKey>?>(null) }
    val chosen = edited
        ?: (listOfNotNull(phone) + catalog.favourites.map { it.key }).distinct().take(Library.MAX_PHONE_APPS)

    Box(
        Modifier.fillMaxSize().background(Sable.colors.background).semantics { testTagsAsResourceId = true },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.safeDrawingPadding().widthIn(max = 640.dp).fillMaxSize()) {
            Label(
                text = stringResource(R.string.setup_title),
                style = Sable.type.title,
                modifier = Modifier.padding(start = PageMargin, end = PageMargin, top = 32.dp).semantics { heading() },
            )
            Label(
                text = stringResource(R.string.setup_note),
                color = Sable.colors.secondary,
                modifier = Modifier.padding(horizontal = PageMargin, vertical = 12.dp),
            )
            PhoneAppList(
                catalog = catalog,
                settings = settings,
                chosen = chosen,
                fixed = phone,
                onToggle = { edited = Library(phoneApps = chosen).togglePhoneApp(it).phoneApps },
                modifier = Modifier.weight(1f),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(
                    text = stringResource(R.string.setup_count, chosen.size, Library.MAX_PHONE_APPS),
                    color = Sable.colors.secondary,
                    modifier = Modifier.weight(1f),
                )
                val ready = chosen.isNotEmpty()
                Label(
                    text = stringResource(R.string.setup_done),
                    style = Sable.type.heading,
                    color = KeypadColors.Ink,
                    modifier = Modifier
                        .graphicsLayer { alpha = if (ready) 1f else 0.4f }
                        .pressable(enabled = ready) { onDone(chosen) }
                        .clip(RoundedCornerShape(10.dp))
                        .background(KeypadColors.Screen)
                        .padding(horizontal = 28.dp, vertical = 12.dp),
                )
            }
        }
    }
}

/** Every app on the phone. A chosen one shows the number key that opens it. [fixed] can't be removed. */
@Composable
fun PhoneAppList(
    catalog: Catalog,
    settings: LauncherSettings,
    chosen: List<AppKey>,
    fixed: AppKey?,
    onToggle: (AppKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = Sable.haptics
    val apps: List<AppEntry> = remember(catalog, fixed) {
        (catalog.visible + catalog.hidden)
            .filter { it.key.packageName != BuildConfig.APPLICATION_ID }
            .sortedWith(compareBy({ it.key != fixed }, { it.label.lowercase() }))
    }
    val isFull = chosen.size >= Library.MAX_PHONE_APPS
    LazyColumn(modifier.fillMaxWidth().semantics { testTag = "app_list" }, contentPadding = PaddingValues(bottom = 24.dp)) {
        items(apps, key = { it.key.toString() }) { app ->
            val number = chosen.indexOf(app.key) + 1
            val isChosen = number > 0
            val canChange = if (isChosen) app.key != fixed else !isFull
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = isChosen,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = canChange,
                        role = Role.Checkbox,
                        onValueChange = {
                            haptics.tick()
                            onToggle(app.key)
                        },
                    )
                    .heightIn(min = 52.dp)
                    .padding(horizontal = PageMargin),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppLabel(
                    app = app,
                    style = Sable.type.body,
                    showIcon = false,
                    greyIcon = settings.greyIcons,
                    modifier = Modifier.weight(1f).graphicsLayer { alpha = if (isChosen || canChange) 1f else 0.4f },
                )
                if (isChosen) {
                    Label(
                        text = if (app.key == fixed) stringResource(R.string.setup_always, number) else "$number",
                        color = KeypadColors.Screen,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
        }
    }
}
