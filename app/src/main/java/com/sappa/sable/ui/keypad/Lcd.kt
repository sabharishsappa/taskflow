package com.sappa.sable.ui.keypad

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.sappa.sable.Notice
import com.sappa.sable.PhoneApp
import com.sappa.sable.R
import com.sappa.sable.model.ClockFormat
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.pressable
import com.sappa.sable.ui.home.rememberTime
import com.sappa.sable.ui.keypad.KeypadState.Page
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object KeypadColors {
    val Body = Color(0xFF23282D)
    val Key = Color(0xFF343B42)
    val KeyLetters = Color(0xFFA7B0B7)
    val Direction = Color(0xFFD5DADD)
    val Green = Color(0xFF74D68A)
    val Red = Color(0xFFF0776B)
    val Screen = Color(0xFFA9BD78)
    val Ink = Color(0xFF1D2610)
    val Bezel = Color(0xFF0E1114)

    fun pressed(color: Color) = lerp(color, if (color == Direction) Body else Color.White, 0.22f)
}

/** The screen's one font, at the sizes it is used in. Languages it lacks use the phone's own font. */
private object Pixel {
    private val family = FontFamily(Font(R.font.vt323))
    private fun size(size: Int) = TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = 1.em)
    val clock = size(88)
    val clockSmall = size(56)
    val large = size(40)
    val row = size(29)
    val note = size(21)
}

@Composable
private fun Ink(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = KeypadColors.Ink,
    align: TextAlign = TextAlign.Unspecified,
    maxLines: Int = 1,
) = Label(text, modifier, style, color, align, maxLines)

/** Everything the phone's screen shows. */
class LcdContent(
    val state: KeypadState,
    val contents: Contents,
    val apps: List<PhoneApp>,
    val notices: List<Notice>,
    val menu: List<String>,
    val clockFormat: ClockFormat,
)

/**
 * The green screen. Every row and every word at the bottom can also be tapped, so the direction key is
 * never the only way.
 */
@Composable
fun Lcd(content: LcdContent, onKey: (Key) -> Unit, onRow: (Int) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val dots = with(density) { 3.dp.toPx() }
    Box(
        modifier
            .background(KeypadColors.Bezel, RoundedCornerShape(16.dp))
            .padding(7.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(KeypadColors.Screen)
            .drawWithContent {
                drawContent()
                // The faint grid between the dots of an old screen.
                var at = dots
                while (at < maxOf(size.width, size.height)) {
                    drawRect(KeypadColors.Screen, Offset(at, 0f), Size(1f, size.height), alpha = 0.22f)
                    drawRect(KeypadColors.Screen, Offset(0f, at), Size(size.width, 1f), alpha = 0.22f)
                    at += dots
                }
            },
    ) {
        // The screen has a fixed size, so very large text sizes stop growing before the words are cut off.
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
            Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
                StatusLine(content, onKey)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        content.state.isTyping -> Typing(content, onRow)
                        content.state.page == Page.HOME -> Home(content, onRow)
                        content.state.page == Page.INBOX -> InboxPage(content, onRow)
                        else -> MenuPage(content, onRow)
                    }
                }
                SoftKeys(content, onKey)
            }
        }
    }
}

@Composable
private fun StatusLine(content: LcdContent, onKey: (Key) -> Unit) {
    val count = content.notices.size
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        if (count > 0) {
            val spoken = stringResource(R.string.inbox_new, count)
            Row(
                Modifier
                    .pressable(onClick = { if (content.state.page == Page.HOME && !content.state.isTyping) onKey(Key.Left) })
                    .padding(horizontal = 6.dp)
                    .semantics(mergeDescendants = true) { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PixelGlyph(PixelIcons.Letter, KeypadColors.Ink, 20.dp)
                Ink(count.toString(), Pixel.note)
            }
        }
        Spacer(Modifier.weight(1f))
        if (content.state.page != Page.HOME || content.state.isTyping) {
            Ink(clockText(rememberTime(false).value, content.clockFormat), Pixel.note, Modifier.padding(end = 12.dp))
        }
        Battery()
    }
}

@Composable
private fun Battery() {
    val level = rememberBattery()
    if (level < 0) return
    val spoken = stringResource(R.string.battery, level)
    Row(
        Modifier.padding(end = 6.dp).semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.border(2.dp, KeypadColors.Ink).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Four bars, and the last one stays until the battery is really almost empty.
            val bars = if (level <= 5) 0 else (level + 24) / 25
            repeat(4) { bar ->
                Box(Modifier.size(4.dp, 9.dp).background(if (bar < bars) KeypadColors.Ink else Color.Transparent))
            }
        }
        Box(Modifier.size(2.dp, 7.dp).background(KeypadColors.Ink))
    }
}

/** The battery level in percent, or -1 before it is known. Only followed while the screen is visible. */
@Composable
private fun rememberBattery(): Int {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(-1) }
    LifecycleStartEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val now = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val full = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (now >= 0 && full > 0) level = now * 100 / full
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        // Only Android can send this. ContextCompat would guard it on older versions with a permission that
        // the stored last value doesn't pass, and the level would stay unknown until it next changes.
        context.registerReceiver(receiver, filter)
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return level
}

private fun clockText(time: ZonedDateTime, format: ClockFormat): String =
    DateTimeFormatter.ofPattern(if (format == ClockFormat.H24) "HH:mm" else "h:mm").format(time)

@Composable
private fun Home(content: LcdContent, onRow: (Int) -> Unit) {
    val time by rememberTime(false)
    val locale = LocalLocale.current.platformLocale
    val spoken = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "hmma"), locale)
    }
    val date = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)
    }
    val shortDate = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
    }
    val description = stringResource(R.string.clock_description, spoken.format(time))
    BoxWithConstraints {
        // On a small phone the apps matter more than a large clock.
        val height = maxHeight
        val now = clockText(time, content.clockFormat)
        Column(Modifier.fillMaxSize()) {
            if (height < 220.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ink(now, Pixel.large, Modifier.weight(1f).semantics { contentDescription = description })
                    Ink(shortDate.format(time), Pixel.note)
                }
            } else {
                Ink(
                    text = now,
                    style = if (height >= 290.dp) Pixel.clock else Pixel.clockSmall,
                    align = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
                )
                Ink(date.format(time), Pixel.note, Modifier.fillMaxWidth(), align = TextAlign.Center)
            }
            Spacer(Modifier.height(6.dp))
            Rows(
                count = content.apps.size,
                selected = content.state.row(content.contents),
                tag = "phone_apps",
                onRow = onRow,
            ) { index, color ->
                val app = content.apps[index]
                AppPicture(app, color)
                Ink(app.entry.label, Pixel.row, Modifier.weight(1f), color)
                Ink("${index + 1}", Pixel.note, color = color)
            }
        }
    }
}

/** The picture for the app's usual job, or a tile with its first letter. */
@Composable
private fun AppPicture(app: PhoneApp, color: Color) {
    val role = app.role
    if (role != null) {
        PixelGlyph(PixelIcons.of(role), color, 24.dp)
    } else {
        Box(Modifier.size(24.dp).border(2.dp, color), contentAlignment = Alignment.Center) {
            Ink(app.entry.label.take(1).uppercase(), Pixel.note, color = color)
        }
    }
}

@Composable
private fun Typing(content: LcdContent, onRow: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomEnd) {
            Ink(content.state.typed, Pixel.large, Modifier.semantics { testTag = "typed" }, align = TextAlign.End, maxLines = 3)
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            content.apps.getOrNull(content.contents.match)?.let { app ->
                Row(
                    Modifier
                        .fillMaxSize()
                        .pressable { onRow(content.contents.match) }
                        .background(KeypadColors.Ink)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AppPicture(app, KeypadColors.Screen)
                    Ink(app.entry.label, Pixel.row, Modifier.weight(1f), KeypadColors.Screen)
                    Ink(stringResource(R.string.key_ok), Pixel.note, color = KeypadColors.Screen)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun InboxPage(content: LcdContent, onRow: (Int) -> Unit) {
    Page(stringResource(R.string.inbox)) {
        when {
            !content.contents.inboxAllowed ->
                Ink(stringResource(R.string.inbox_off), Pixel.note, Modifier.padding(10.dp), maxLines = 9)
            content.notices.isEmpty() ->
                Ink(stringResource(R.string.inbox_empty), Pixel.row, Modifier.padding(10.dp), maxLines = 3)
            else -> Rows(
                count = content.notices.size,
                selected = content.state.row(content.contents),
                tag = "inbox",
                onRow = onRow,
                key = { content.notices[it].item.id },
            ) { index, color ->
                val notice = content.notices[index]
                Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Ink(notice.app.label, Pixel.note, Modifier.weight(1f), color)
                        Ink(shortTime(notice.item.time, content.clockFormat), Pixel.note, color = color)
                    }
                    if (notice.item.title.isNotEmpty()) Ink(notice.item.title, Pixel.row, color = color)
                    if (notice.item.text.isNotEmpty()) {
                        Ink(notice.item.text, Pixel.note, color = color, maxLines = 2)
                    }
                }
            }
        }
    }
}

/** The time for today, and the date for anything older. */
@Composable
private fun shortTime(millis: Long, format: ClockFormat): String {
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    if (time.toLocalDate() == LocalDate.now()) return clockText(time, format)
    val locale = LocalLocale.current.platformLocale
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale).format(time)
}

@Composable
private fun MenuPage(content: LcdContent, onRow: (Int) -> Unit) {
    Page(stringResource(R.string.menu)) {
        Rows(content.menu.size, content.state.row(content.contents), "menu", onRow) { index, color ->
            Ink("${index + 1}", Pixel.note, color = color)
            Ink(content.menu[index], Pixel.row, Modifier.weight(1f), color)
        }
    }
}

@Composable
private fun Page(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Ink(title, Pixel.row, Modifier.fillMaxWidth(), align = TextAlign.Center)
        Box(Modifier.padding(top = 2.dp, bottom = 6.dp).fillMaxWidth().height(2.dp).background(KeypadColors.Ink))
        content()
    }
}

/** A list with one highlighted row, which is always kept in view. */
@Composable
private fun Rows(
    count: Int,
    selected: Int,
    tag: String,
    onRow: (Int) -> Unit,
    key: (Int) -> Any = { it },
    row: @Composable RowScope.(index: Int, color: Color) -> Unit,
) {
    val list = rememberLazyListState()
    LaunchedEffect(selected, count) {
        // Jumps a whole row at a time, as these screens did.
        val view = list.layoutInfo
        val shown = view.visibleItemsInfo.firstOrNull { it.index == selected }
        when {
            shown == null -> list.scrollToItem(selected)
            shown.offset < view.viewportStartOffset -> list.scrollToItem(selected)
            shown.offset + shown.size > view.viewportEndOffset ->
                list.dispatchRawDelta((shown.offset + shown.size - view.viewportEndOffset).toFloat())
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .wholeRows()
            .semantics { testTag = tag }
            .drawWithContent {
                drawContent()
                // A bar at the side says that there is more than what is shown.
                val shown = list.layoutInfo.visibleItemsInfo
                if (shown.isNotEmpty() && shown.size < count) {
                    val row = size.height / count
                    val width = 3.dp.toPx()
                    drawRect(KeypadColors.Ink, Offset(size.width - width, shown.first().index * row), Size(width, shown.size * row))
                }
            }
            .padding(end = if (list.canScrollForward || list.canScrollBackward) 6.dp else 0.dp),
        state = list,
    ) {
        itemsIndexed(List(count) { it }, key = { index, _ -> key(index) }) { index, _ ->
            val isSelected = index == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable { onRow(index) }
                    .semantics { this.selected = isSelected }
                    .background(if (isSelected) KeypadColors.Ink else Color.Transparent)
                    .heightIn(min = RowHeight)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                row(index, if (isSelected) KeypadColors.Screen else KeypadColors.Ink)
            }
        }
    }
}

private val RowHeight = 44.dp

/** Ends the list after a whole row, so that none is cut through the middle. Any rest is left empty below. */
private fun Modifier.wholeRows() = layout { measurable, constraints ->
    val row = RowHeight.roundToPx()
    val height = if (constraints.maxHeight >= row) constraints.maxHeight / row * row else constraints.maxHeight
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = height))
    layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
}

@Composable
private fun SoftKeys(content: LcdContent, onKey: (Key) -> Unit) {
    val state = content.state
    val (left, middle, right) = when {
        state.isTyping -> Triple(R.string.soft_call, R.string.soft_delete, R.string.back)
        state.page == Page.HOME -> Triple(R.string.open, R.string.inbox, R.string.menu)
        state.page == Page.MENU -> Triple(R.string.soft_select, null, R.string.back)
        !content.contents.inboxAllowed -> Triple(R.string.soft_turn_on, null, R.string.back)
        content.notices.isEmpty() -> Triple(null, null, R.string.back)
        else -> Triple(R.string.open, R.string.soft_clear, R.string.back)
    }
    Row(Modifier.fillMaxWidth().height(44.dp)) {
        SoftKey(left, TextAlign.Start) { onKey(Key.SoftLeft) }
        SoftKey(middle, TextAlign.Center) { onKey(Key.SoftMiddle) }
        SoftKey(right, TextAlign.End) { onKey(Key.SoftRight) }
    }
}

@Composable
private fun RowScope.SoftKey(text: Int?, align: TextAlign, onClick: () -> Unit) {
    if (text == null) {
        Spacer(Modifier.weight(1f))
        return
    }
    Box(
        Modifier.weight(1f).fillMaxHeight().pressable(onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Ink(stringResource(text), Pixel.row, Modifier.fillMaxWidth(), align = align)
    }
}
