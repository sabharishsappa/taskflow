package com.sappa.sable.ui.drawer

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.sappa.sable.DrawerContent
import com.sappa.sable.DrawerRow
import com.sappa.sable.R
import com.sappa.sable.model.AppDisplay
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.theme.Motion
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.AppLabel
import com.sappa.sable.ui.common.Glyph
import com.sappa.sable.ui.common.GlyphButton
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.pressable
import com.sappa.sable.ui.home.HomeMargin
import kotlinx.coroutines.launch

@Stable
interface DrawerActions {
    fun search(text: String)
    fun open(app: AppEntry)
    fun manage(app: AppEntry)
    fun searchWeb(text: String)
}

/** Every app in one list, with search above it. */
@Composable
fun AppDrawer(
    state: DrawerState,
    settings: LauncherSettings,
    query: String,
    content: DrawerContent,
    actions: DrawerActions,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val hideKeyboard = rememberHideKeyboard(state)
    val searchFocus = remember { FocusRequester() }
    var activeLetter by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.isOpen, state.wantsKeyboard) {
        if (state.isOpen && state.wantsKeyboard) {
            searchFocus.requestFocus()
            keyboard?.show()
        } else if (!state.isOpen) {
            hideKeyboard()
        }
    }
    // Search always starts empty and from the top, but only once the drawer is out of sight.
    LaunchedEffect(state.isVisible) {
        if (!state.isVisible) {
            actions.search("")
            list.scrollToItem(0)
        }
    }
    LaunchedEffect(content.query) { list.scrollToItem(0) }

    val dragToClose = rememberDragToClose(state, list, onScroll = {
        keyboard?.hide()
    })

    Column(modifier.fillMaxSize().nestedScroll(dragToClose)) {
        SearchField(
            query = query,
            onQuery = actions::search,
            onGo = { content.firstMatch?.takeIf { query.isNotBlank() }?.let(actions::open) },
            modifier = Modifier.focusRequester(searchFocus).focusProperties { canFocus = state.canFocusSearch },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val hasIndex = settings.showIndex && query.isBlank() && content.index.size > 1 && !isKeyboardVisible()
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().semantics { testTag = "drawer" },
                contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            ) {
                items(content.rows, key = { it.id }, contentType = { it::class }) { row ->
                    when (row) {
                        is DrawerRow.Heading -> SectionHeading(row.kind)
                        is DrawerRow.App -> DrawerApp(
                            app = row.entry,
                            settings = settings,
                            endPadding = if (hasIndex) 48.dp else HomeMargin,
                            actions = actions,
                            modifier = if (settings.animations) {
                                Modifier.animateItem(
                                    fadeInSpec = Sable.motion.spec(Motion.QUICK),
                                    placementSpec = Sable.motion.spec(Motion.QUICK),
                                    fadeOutSpec = Sable.motion.spec(Motion.QUICK),
                                )
                            } else {
                                Modifier
                            },
                        )
                    }
                }
                if (content.query.isNotBlank() && content.rows.isEmpty()) {
                    item(key = "none") { NothingFound(content.query, onSearchWeb = { actions.searchWeb(content.query) }) }
                }
            }
            if (hasIndex) {
                LetterIndex(
                    letters = remember(content.index) { content.index.map { it.first } },
                    onLetter = { position ->
                        content.index.getOrNull(position)?.let { (_, row) -> scope.launch { list.scrollToItem(row) } }
                    },
                    onActive = { activeLetter = it },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp, bottom = 16.dp),
                )
            }
            ActiveLetter(activeLetter, Modifier.align(Alignment.CenterEnd).padding(end = 72.dp))
        }
    }
}

/**
 * Lets go of the text field and closes the keyboard. Android remembers whether a window had its keyboard
 * open, so this also has to happen before leaving for an app, or the keyboard returns with the home screen.
 */
@Composable
fun rememberHideKeyboard(drawer: DrawerState): () -> Unit {
    val focus = LocalFocusManager.current
    val view = LocalView.current
    val window = LocalActivity.current?.window
    return remember(drawer, focus, view, window) {
        {
            if (window != null) WindowCompat.getInsetsController(window, view).hide(WindowInsetsCompat.Type.ime())
            drawer.letGoOfSearch { focus.clearFocus(force = true) }
        }
    }
}

@Composable
private fun isKeyboardVisible(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val visible by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    return visible
}

/** Pulling down at the top of the list closes the drawer under the finger. */
@Composable
private fun rememberDragToClose(
    state: DrawerState,
    list: LazyListState,
    onScroll: () -> Unit,
): NestedScrollConnection {
    val distance = with(LocalDensity.current) { 360.dp.toPx() }
    return remember(state, list, distance) {
        object : NestedScrollConnection {
            private var pulled = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                onScroll()
                // Pushing back up returns the drawer before the list starts to move.
                if (pulled > 0f && available.y < 0f) {
                    val used = maxOf(available.y, -pulled)
                    pull(used)
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                pull(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled == 0f) return Velocity.Zero
                val close = available.y > FLICK || (pulled / distance > 0.25f && available.y > -FLICK)
                pulled = 0f
                if (close) state.close() else state.open(keyboard = false)
                return available
            }

            private fun pull(delta: Float) {
                pulled = (pulled + delta).coerceIn(0f, distance)
                state.dragTo(1f - pulled / distance)
            }
        }
    }
}

private const val FLICK = 1_200f

@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hint = stringResource(R.string.search_hint)
    val line = Sable.colors.divider
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = HomeMargin, end = 12.dp, top = 8.dp)
            .heightIn(min = 56.dp)
            .drawBehind {
                val end = size.width - (HomeMargin - 12.dp).toPx()
                drawLine(line, Offset(0f, size.height), Offset(end, size.height), 1.dp.toPx())
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(R.drawable.ic_search, null, color = Sable.colors.secondary, size = 20.dp)
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            modifier = modifier.weight(1f).padding(horizontal = 14.dp).semantics { contentDescription = hint },
            singleLine = true,
            textStyle = Sable.type.heading.copy(color = Sable.colors.text),
            cursorBrush = SolidColor(Sable.colors.accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Label(hint, style = Sable.type.heading, color = Sable.colors.secondary)
                    field()
                }
            },
        )
        if (query.isNotEmpty()) {
            GlyphButton(R.drawable.ic_close, stringResource(R.string.search_clear), { onQuery("") })
        }
    }
}

@Composable
private fun DrawerApp(
    app: AppEntry,
    settings: LauncherSettings,
    endPadding: Dp,
    actions: DrawerActions,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pressable(
                label = stringResource(R.string.open),
                longLabel = stringResource(R.string.manage_app),
                onLongClick = { actions.manage(app) },
                onClick = { actions.open(app) },
            )
            .heightIn(min = 48.dp)
            .padding(start = HomeMargin, end = endPadding, top = settings.drawerSpacing.dp, bottom = settings.drawerSpacing.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AppLabel(
            app = app,
            style = Sable.type.drawerApp,
            showIcon = settings.drawerDisplay == AppDisplay.ICON_AND_TEXT,
            greyIcon = settings.greyIcons,
        )
    }
}

@Composable
private fun SectionHeading(kind: DrawerRow.Kind) {
    val text = when (kind) {
        DrawerRow.Kind.RECENT -> R.string.drawer_recent
        DrawerRow.Kind.FREQUENT -> R.string.drawer_frequent
        DrawerRow.Kind.ALL -> R.string.drawer_all
    }
    Label(
        text = stringResource(text),
        style = Sable.type.caption,
        color = Sable.colors.secondary,
        modifier = Modifier.padding(start = HomeMargin, top = 20.dp, bottom = 6.dp).semantics { heading() },
    )
}

@Composable
private fun NothingFound(query: String, onSearchWeb: () -> Unit) {
    Column(Modifier.padding(horizontal = HomeMargin, vertical = 20.dp)) {
        Label(stringResource(R.string.search_none), color = Sable.colors.secondary)
        Label(
            text = stringResource(R.string.search_web, query.trim()),
            modifier = Modifier.pressable(onClick = onSearchWeb).padding(vertical = 14.dp),
            maxLines = 2,
        )
    }
}

@Composable
private fun ActiveLetter(letter: String?, modifier: Modifier = Modifier) {
    // Holds the last letter while it fades out.
    var shown by remember { mutableStateOf("") }
    if (letter != null) shown = letter
    AnimatedVisibility(
        visible = letter != null,
        modifier = modifier,
        enter = fadeIn(Sable.motion.spec(Motion.QUICK)),
        exit = fadeOut(Sable.motion.spec(Motion.QUICK)),
    ) {
        Label(shown, style = Sable.type.clock, color = Sable.colors.accent)
    }
}
