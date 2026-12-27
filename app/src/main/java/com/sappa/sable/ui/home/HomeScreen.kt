package com.sappa.sable.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.model.AppDisplay
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherAction
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.TextAlignment
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.AppLabel
import com.sappa.sable.ui.common.GlyphButton
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.displayName
import com.sappa.sable.ui.common.glyph
import com.sappa.sable.ui.common.pressable
import kotlin.math.roundToInt

val HomeMargin = 32.dp

/** What can be done on the home screen. The preview in the settings uses the empty default. */
@Stable
interface HomeActions {
    fun open(app: AppEntry) {}
    fun manage(app: AppEntry) {}
    fun run(action: LauncherAction) {}
    fun chooseFavourites() {}

    object None : HomeActions
}

/**
 * Clock, favourites and quick actions, with nothing else.
 *
 * Swipes can't be used with a screen reader, so the same destinations are offered as accessibility
 * actions on the clock.
 */
@Composable
fun HomeScreen(
    settings: LauncherSettings,
    catalog: Catalog,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val screenReaderActions = listOf(
        LauncherAction.System.DRAWER to stringResource(R.string.action_drawer),
        LauncherAction.System.SEARCH to stringResource(R.string.action_search),
        LauncherAction.System.LAUNCHER_SETTINGS to stringResource(R.string.action_launcher_settings),
    ).map { (action, label) ->
        CustomAccessibilityAction(label) {
            actions.run(action)
            true
        }
    }

    HomeLayout(
        clockPosition = settings.clockPosition,
        appsPosition = settings.appsPosition,
        modifier = modifier,
        clock = {
            ClockBlock(
                settings = settings,
                accessibilityActions = screenReaderActions,
                onClock = { actions.run(settings.tapClock) },
                onDate = { actions.run(settings.tapDate) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = HomeMargin),
            )
        },
        apps = { maxHeight -> Favourites(settings, catalog, actions, maxHeight) },
        quickActions = {
            if (settings.showQuickActions) QuickActions(settings, catalog, actions)
        },
    )
}

@Composable
private fun Favourites(settings: LauncherSettings, catalog: Catalog, actions: HomeActions, maxHeight: Dp) {
    val align = when (settings.homeAlignment) {
        TextAlignment.START -> Alignment.Start
        TextAlignment.CENTER -> Alignment.CenterHorizontally
        TextAlignment.END -> Alignment.End
    }
    val shown = if (settings.homeScroll) catalog.favourites else catalog.favourites.take(settings.homeSlots)

    if (shown.isEmpty()) {
        if (catalog.isLoaded) {
            Column(Modifier.fillMaxWidth().padding(horizontal = HomeMargin), horizontalAlignment = align) {
                Label(
                    text = stringResource(R.string.home_empty),
                    color = Sable.colors.secondary,
                    modifier = Modifier.pressable { actions.chooseFavourites() }.padding(vertical = 14.dp),
                )
            }
        }
        return
    }

    // The rows' real height depends on the font, so the visible part is measured and not calculated.
    var rowHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val window = with(density) { (rowHeight * settings.homeSlots).toDp() }
    val limit = if (settings.homeScroll && rowHeight > 0) minOf(window, maxHeight) else maxHeight
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = limit)
            // While everything fits, the list ignores drags and swipes that start on an app still work.
            .verticalScroll(scroll, enabled = scroll.maxValue in 1 until Int.MAX_VALUE)
            .padding(horizontal = HomeMargin)
            .semantics { testTag = "favourites" },
        horizontalAlignment = align,
    ) {
        shown.forEachIndexed { position, app ->
            Box(
                modifier = Modifier
                    .then(if (position == 0) Modifier.onSizeChanged { rowHeight = it.height } else Modifier)
                    .pressable(
                        label = stringResource(R.string.open),
                        longLabel = stringResource(R.string.manage_app),
                        onLongClick = { actions.manage(app) },
                        onClick = { actions.open(app) },
                    )
                    .heightIn(min = 48.dp)
                    .padding(vertical = settings.homeSpacing.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                AppLabel(
                    app = app,
                    style = Sable.type.homeApp,
                    showIcon = settings.homeDisplay == AppDisplay.ICON_AND_TEXT,
                    greyIcon = settings.greyIcons,
                )
            }
        }
    }
}

@Composable
private fun QuickActions(settings: LauncherSettings, catalog: Catalog, actions: HomeActions) {
    Row(
        // Pulls the 48 dp targets out so that the icons themselves line up with the text margin.
        modifier = Modifier.fillMaxWidth().padding(horizontal = HomeMargin - 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickAction(settings.quickStart, catalog, actions)
        QuickAction(settings.quickEnd, catalog, actions)
    }
}

@Composable
private fun QuickAction(action: LauncherAction, catalog: Catalog, actions: HomeActions) {
    val name = action.displayName(catalog)
    val glyph = (action as? LauncherAction.System)?.glyph
    when {
        action == LauncherAction.System.NONE -> Box(Modifier)
        glyph != null -> GlyphButton(glyph, name, { actions.run(action) }, color = Sable.colors.secondary)
        else -> Label(
            text = name,
            color = Sable.colors.secondary,
            maxLines = 1,
            modifier = Modifier
                .pressable { actions.run(action) }
                .heightIn(min = 48.dp)
                .widthIn(max = 140.dp)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

/**
 * Places the clock and the apps by the user's two position settings.
 *
 * Each block is measured first and only the space left over is shared out, so no combination of text
 * sizes and positions can make them overlap. In landscape the clock and the apps sit side by side.
 */
@Composable
private fun HomeLayout(
    clockPosition: Float,
    appsPosition: Float,
    clock: @Composable () -> Unit,
    apps: @Composable (maxHeight: Dp) -> Unit,
    quickActions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val gap = with(density) { 24.dp.roundToPx() }
    val edge = with(density) { 12.dp.roundToPx() }

    Layout(
        modifier = modifier,
        content = {
            Box(Modifier.layoutId("clock")) { clock() }
            Box(Modifier.layoutId("apps")) { BoxWithConstraints { apps(maxHeight) } }
            Box(Modifier.layoutId("quick")) { quickActions() }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val sideBySide = width > height
        val column = if (sideBySide) width / 2 else width
        val loose = Constraints(maxWidth = column, maxHeight = height)

        fun child(id: String) = measurables.first { it.layoutId == id }
        val quickBlock = child("quick").measure(Constraints(maxWidth = width, maxHeight = height))
        val clockBlock = child("clock").measure(loose)
        val bottom = height - quickBlock.height - edge

        val appsRoom = (if (sideBySide) bottom - edge else bottom - edge - clockBlock.height - gap).coerceAtLeast(0)
        val appsBlock = child("apps").measure(loose.copy(maxHeight = appsRoom))

        val clockY: Int
        val appsY: Int
        if (sideBySide) {
            clockY = edge + ((bottom - edge - clockBlock.height).coerceAtLeast(0) * clockPosition).roundToInt()
            appsY = edge + ((bottom - edge - appsBlock.height).coerceAtLeast(0) * appsPosition).roundToInt()
        } else {
            val free = (appsRoom - appsBlock.height).coerceAtLeast(0)
            clockY = edge + (free * clockPosition).roundToInt()
            val top = clockY + clockBlock.height + gap
            appsY = top + ((bottom - appsBlock.height - top).coerceAtLeast(0) * appsPosition).roundToInt()
        }

        layout(width, height) {
            clockBlock.placeRelative(0, clockY)
            appsBlock.placeRelative(if (sideBySide) column else 0, appsY)
            quickBlock.placeRelative(0, height - quickBlock.height)
        }
    }
}
