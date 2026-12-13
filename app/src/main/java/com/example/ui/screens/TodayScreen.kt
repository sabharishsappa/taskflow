package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.UserPreferences
import com.example.data.model.ColorPalette
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.ScheduledOccurrence
import com.example.data.model.TimelineFilter
import com.example.data.model.TimelineViewMode
import com.example.domain.HabitStreakInfo
import com.example.ui.components.CadenceCard
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.CheckOrb
import com.example.ui.components.ChoiceChip
import com.example.ui.components.CompactOccurrenceRow
import com.example.ui.components.Eyebrow
import com.example.ui.components.ProgressBar
import com.example.ui.components.ProgressRing
import com.example.ui.components.RoundIconButton
import com.example.ui.components.SegmentedPills
import com.example.ui.components.TimelineEntry
import com.example.ui.components.contentOn
import com.example.ui.components.epochDayToUtcPickerMillis
import com.example.ui.components.utcPickerMillisToEpochDay
import com.example.ui.theme.LocalCadenceColors
import com.example.ui.viewmodel.DateWiseTimelineSection
import com.example.ui.viewmodel.TimelineUiState
import com.example.ui.viewmodel.UpcomingUiState
import java.util.Calendar

private enum class DayPart(val label: String, val icon: ImageVector) {
    MORNING("Morning", Icons.Rounded.WbSunny),
    AFTERNOON("Afternoon", Icons.Rounded.WbTwilight),
    EVENING("Evening", Icons.Rounded.DarkMode),
    ANYTIME("Anytime", Icons.Rounded.AllInclusive)
}

private fun dayPartOf(occ: ScheduledOccurrence): DayPart {
    val h = occ.effectiveHour ?: return DayPart.ANYTIME
    return when {
        h < 12 -> DayPart.MORNING
        h < 17 -> DayPart.AFTERNOON
        else -> DayPart.EVENING
    }
}

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 5 -> "Good night"
        h < 12 -> "Good morning"
        h < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    timelineState: TimelineUiState,
    upcomingState: UpcomingUiState,
    preferences: UserPreferences,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onSelectToday: () -> Unit,
    onSelectDate: (Long) -> Unit,
    onSelectFilter: (TimelineFilter) -> Unit,
    onSelectViewMode: (TimelineViewMode) -> Unit,
    onExpandHorizon: () -> Unit,
    onTogglePastDays: () -> Unit,
    onComplete: (ScheduledOccurrence) -> Unit,
    onSkip: (ScheduledOccurrence) -> Unit,
    onUndo: (ScheduledOccurrence) -> Unit,
    onOpenOccurrence: (ScheduledOccurrence) -> Unit,
    onCreateActivity: () -> Unit,
    onLoadStarterRoutine: () -> Unit,
    onStreakClick: (HabitStreakInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val isDay = timelineState.viewMode == TimelineViewMode.DAY
    val isToday = timelineState.selectedDateEpochDay == timelineState.todayEpochDay

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("today_list"),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                TodayHeader(
                    timelineState = timelineState,
                    onOpenDatePicker = { showDatePicker = true },
                    onSelectToday = onSelectToday
                )
            }
            item(key = "view_modes") {
                SegmentedPills(
                    options = TimelineViewMode.entries.toList(),
                    selected = timelineState.viewMode,
                    label = {
                        when (it) {
                            TimelineViewMode.DAY -> "Day"
                            TimelineViewMode.DATE_WISE_LIST -> "Agenda"
                            TimelineViewMode.COMPACT_LIST -> "Checklist"
                        }
                    },
                    onSelect = onSelectViewMode,
                    tagPrefix = "timeline_view",
                    tag = { it.name.lowercase() },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!timelineState.hasAnyActivities) {
                item(key = "first_run") {
                    FirstRunCard(onCreateActivity, onLoadStarterRoutine)
                }
                return@LazyColumn
            }

            if (isDay) {
                item(key = "hero") { DayHeroCard(timelineState, isToday) }
                item(key = "week") {
                    WeekStrip(
                        selected = timelineState.selectedDateEpochDay,
                        today = timelineState.todayEpochDay,
                        onSelect = onSelectDate,
                        onPrevious = onPreviousDay,
                        onNext = onNextDay
                    )
                }
                if (isToday && upcomingState.events.isNotEmpty()) {
                    item(key = "up_next") {
                        UpNextCard(
                            state = upcomingState,
                            use24 = preferences.use24HourFormat,
                            onComplete = onComplete,
                            onOpen = onOpenOccurrence
                        )
                    }
                }
                item(key = "filters") {
                    FilterRow(
                        current = timelineState.filter,
                        items = timelineState.allItemsForDay,
                        onSelect = onSelectFilter
                    )
                }
                if (timelineState.filteredItems.isEmpty()) {
                    item(key = "empty_day") {
                        EmptyDayCard(
                            filter = timelineState.filter,
                            onShowAll = { onSelectFilter(TimelineFilter.ALL) },
                            onCreate = onCreateActivity
                        )
                    }
                } else {
                    val groups = timelineState.filteredItems.groupBy { dayPartOf(it) }
                    DayPart.entries.forEach { part ->
                        val list = groups[part].orEmpty()
                        if (list.isNotEmpty()) {
                            item(key = "part_${part.name}") {
                                DayPartHeader(part, list)
                            }
                            itemsIndexed(list, key = { _, o -> o.uniqueKey }) { idx, occ ->
                                val streak = timelineState.dailyStreaks[occ.activityId]
                                TimelineEntry(
                                    occurrence = occ,
                                    use24HourFormat = preferences.use24HourFormat,
                                    isFirst = idx == 0,
                                    isLast = idx == list.lastIndex,
                                    streakInfo = streak,
                                    onComplete = { onComplete(occ) },
                                    onSkip = { onSkip(occ) },
                                    onUndo = { onUndo(occ) },
                                    onOpen = { onOpenOccurrence(occ) },
                                    onStreakClick = { streak?.let(onStreakClick) }
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "agenda_controls") {
                    AgendaControls(
                        timelineState = timelineState,
                        onTogglePastDays = onTogglePastDays,
                        onSelectFilter = onSelectFilter
                    )
                }
                val sections = timelineState.dateWiseSections
                if (sections.isEmpty() || sections.all { it.items.isEmpty() }) {
                    item(key = "agenda_empty") {
                        EmptyDayCard(
                            filter = timelineState.filter,
                            onShowAll = { onSelectFilter(TimelineFilter.ALL) },
                            onCreate = onCreateActivity
                        )
                    }
                }
                sections.forEach { section ->
                    item(key = "sec_${section.epochDay}") {
                        AgendaDateHeader(section, timelineState.todayEpochDay)
                    }
                    if (section.items.isEmpty()) {
                        item(key = "sec_empty_${section.epochDay}") {
                            Text(
                                "Nothing scheduled",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                    if (timelineState.viewMode == TimelineViewMode.COMPACT_LIST) {
                        items(section.items, key = { "c_${it.uniqueKey}" }) { occ ->
                            CompactOccurrenceRow(
                                occurrence = occ,
                                use24HourFormat = preferences.use24HourFormat,
                                onComplete = { onComplete(occ) },
                                onSkip = { onSkip(occ) },
                                onUndo = { onUndo(occ) },
                                onOpen = { onOpenOccurrence(occ) }
                            )
                        }
                    } else {
                        itemsIndexed(section.items, key = { _, o -> "a_${o.uniqueKey}" }) { idx, occ ->
                            val streak = timelineState.dailyStreaks[occ.activityId]
                            TimelineEntry(
                                occurrence = occ,
                                use24HourFormat = preferences.use24HourFormat,
                                isFirst = idx == 0,
                                isLast = idx == section.items.lastIndex,
                                streakInfo = streak,
                                onComplete = { onComplete(occ) },
                                onSkip = { onSkip(occ) },
                                onUndo = { onUndo(occ) },
                                onOpen = { onOpenOccurrence(occ) },
                                onStreakClick = { streak?.let(onStreakClick) }
                            )
                        }
                    }
                }
                if (timelineState.dateWiseHorizonDays < 90) {
                    item(key = "load_more") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(onClick = onExpandHorizon)
                                .testTag("load_more_days"),
                            shape = RoundedCornerShape(20.dp),
                            color = LocalCadenceColors.current.accentSoft
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.ExpandMore, null, tint = LocalCadenceColors.current.accent)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Show 14 more days",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LocalCadenceColors.current.accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = epochDayToUtcPickerMillis(timelineState.selectedDateEpochDay)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onSelectDate(utcPickerMillisToEpochDay(it)) }
                    if (timelineState.viewMode != TimelineViewMode.DAY) onSelectViewMode(TimelineViewMode.DAY)
                    showDatePicker = false
                }) { Text("Go to date") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun TodayHeader(
    timelineState: TimelineUiState,
    onOpenDatePicker: () -> Unit,
    onSelectToday: () -> Unit
) {
    val ext = LocalCadenceColors.current
    val isDay = timelineState.viewMode == TimelineViewMode.DAY
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Eyebrow(greeting(), color = ext.accent)
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (isDay) DateTimeUtil.formatDateTitle(timelineState.selectedDateEpochDay, timelineState.todayEpochDay)
                else "Your agenda",
                style = MaterialTheme.typography.headlineLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenDatePicker)
                    .testTag("date_picker_chip")
            )
        }
        if (isDay && timelineState.selectedDateEpochDay != timelineState.todayEpochDay) {
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onSelectToday)
                    .testTag("jump_today_button"),
                shape = CircleShape,
                color = ext.accent
            ) {
                Text(
                    "Today",
                    style = MaterialTheme.typography.labelLarge,
                    color = contentOn(ext.accent),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        RoundIconButton(
            icon = Icons.Rounded.CalendarMonth,
            contentDescription = "Choose date",
            onClick = onOpenDatePicker
        )
    }
}

@Composable
private fun DayHeroCard(state: TimelineUiState, isToday: Boolean) {
    val ext = LocalCadenceColors.current
    val pending = (state.totalCount - state.completedCount - state.skippedCount).coerceAtLeast(0)
    val progress = state.completionPercent / 100f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(ext.heroBrush)
            .testTag("day_hero")
    ) {
        // Decorative orbs
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 0.dp)
                .size(180.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.07f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(120.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.05f))
        )
        Column(modifier = Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow(if (isToday) "Today's rhythm" else "Day overview", color = Color.White.copy(alpha = 0.75f))
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${state.completedCount}",
                            style = MaterialTheme.typography.displayMedium,
                            color = Color.White
                        )
                        Text(
                            " / ${state.totalCount}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Text(
                        text = when {
                            state.totalCount == 0 -> "A free day. Enjoy it."
                            pending == 0 && state.overdueCount == 0 -> "Everything is wrapped up."
                            else -> "$pending still to go"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                ProgressRing(
                    progress = progress,
                    modifier = Modifier.size(104.dp),
                    strokeWidth = 11.dp,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    color = Color.White
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${state.completionPercent}%", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Text("done", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroChip(Icons.Rounded.LocalFireDepartment, "${state.currentStreak}d streak", Modifier.weight(1f))
                HeroChip(Icons.Rounded.History, "${state.overdueCount} overdue", Modifier.weight(1f))
                HeroChip(Icons.Rounded.Check, "${state.skippedCount} skipped", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroChip(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WeekStrip(
    selected: Long,
    today: Long,
    onSelect: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val ext = LocalCadenceColors.current
    val days = remember(selected) { (selected - 10L..selected + 10L).toList() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = 8)
    LaunchedEffect(selected) { listState.animateScrollToItem(8) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            contentDescription = "Previous day",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onPrevious)
                .padding(4.dp)
                .testTag("previous_day_button")
        )
        LazyRow(
            state = listState,
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(days, key = { it }) { day ->
                val isSel = day == selected
                val isToday = day == today
                val bg by animateColorAsState(if (isSel) ext.accent else ext.card, label = "dayBg")
                val civil = DateTimeUtil.civilFromDays(day)
                Column(
                    modifier = Modifier
                        .width(50.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(bg)
                        .then(
                            if (!isSel && isToday) Modifier.border(1.5.dp, ext.accent, RoundedCornerShape(20.dp))
                            else if (!isSel) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                            else Modifier
                        )
                        .clickable { onSelect(day) }
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        DateTimeUtil.weekdayShort(DateTimeUtil.dayOfWeekFromEpochDay(day)).take(3),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSel) contentOn(ext.accent).copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${civil.day}",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isSel) contentOn(ext.accent) else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isToday && isSel -> contentOn(ext.accent)
                                    isToday -> ext.accent
                                    else -> Color.Transparent
                                }
                            )
                    )
                }
            }
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "Next day",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onNext)
                .padding(4.dp)
                .testTag("next_day_button")
        )
    }
}

@Composable
private fun UpNextCard(
    state: UpcomingUiState,
    use24: Boolean,
    onComplete: (ScheduledOccurrence) -> Unit,
    onOpen: (ScheduledOccurrence) -> Unit
) {
    val ext = LocalCadenceColors.current
    val next = state.events.first()
    val later = state.events.drop(1).take(3)
    val isLate = next.effectiveTimestampMillis < state.nowMillis
    val badge = if (isLate) ext.overdue else accent
    val accent = ColorPalette.colorFromArgb(next.colorArgb)
    CadenceCard(contentPadding = PaddingValues(0.dp), modifier = Modifier.testTag("up_next_card")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen(next) }
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(next.iconKey, next.colorArgb, size = 52.dp, iconSize = 26.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("Up next", color = accent)
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = CircleShape, color = badge.copy(alpha = 0.14f)) {
                        Text(
                            DateTimeUtil.formatRelativeTime(next.effectiveTimestampMillis, state.nowMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = badge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(next.activityName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${DateTimeUtil.formatTime(next.effectiveHour, next.effectiveMinute, use24)} · ${next.categoryName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CheckOrb(
                isCompleted = false,
                isSkipped = false,
                activityId = next.activityId,
                onComplete = { onComplete(next) },
                onUndo = {},
                size = 40.dp
            )
        }
        if (later.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            )
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Eyebrow("Then", modifier = Modifier.padding(vertical = 4.dp))
                later.forEach { occ ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpen(occ) }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ColorPalette.colorFromArgb(occ.colorArgb))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            occ.activityName,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (occ.effectiveDateEpochDay != DateTimeUtil.todayEpochDay(state.nowMillis))
                                "${DateTimeUtil.formatShortDate(occ.effectiveDateEpochDay)} · ${DateTimeUtil.formatTime(occ.effectiveHour, occ.effectiveMinute, use24)}"
                            else DateTimeUtil.formatTime(occ.effectiveHour, occ.effectiveMinute, use24),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun countFor(filter: TimelineFilter, items: List<ScheduledOccurrence>): Int = when (filter) {
    TimelineFilter.ALL -> items.size
    TimelineFilter.PENDING -> items.count { it.displayStatus == DisplayOccurrenceStatus.PENDING || it.displayStatus == DisplayOccurrenceStatus.RESCHEDULED }
    TimelineFilter.COMPLETED -> items.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
    TimelineFilter.OVERDUE -> items.count { it.displayStatus == DisplayOccurrenceStatus.OVERDUE || it.displayStatus == DisplayOccurrenceStatus.MISSED }
    TimelineFilter.SKIPPED -> items.count { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
}

@Composable
private fun FilterRow(
    current: TimelineFilter,
    items: List<ScheduledOccurrence>?,
    onSelect: (TimelineFilter) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(TimelineFilter.entries.toList()) { f ->
            val label = if (items != null) "${f.label}  ${countFor(f, items)}" else f.label
            ChoiceChip(
                text = label,
                selected = current == f,
                onClick = { onSelect(f) },
                modifier = Modifier.testTag("timeline_filter_${f.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun DayPartHeader(part: DayPart, list: List<ScheduledOccurrence>) {
    val done = list.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(part.icon, null, tint = LocalCadenceColors.current.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(part.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Text(
            "$done of ${list.size}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AgendaControls(
    timelineState: TimelineUiState,
    onTogglePastDays: () -> Unit,
    onSelectFilter: (TimelineFilter) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Next ${timelineState.dateWiseHorizonDays} days",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            ChoiceChip(
                text = "Past 7 days",
                selected = timelineState.includePastDaysInList,
                onClick = onTogglePastDays,
                modifier = Modifier.testTag("toggle_past_days"),
                leading = {
                    Icon(
                        Icons.Rounded.History,
                        null,
                        modifier = Modifier.size(16.dp),
                        tint = if (timelineState.includePastDaysInList) contentOn(LocalCadenceColors.current.accent)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
        FilterRow(current = timelineState.filter, items = null, onSelect = onSelectFilter)
    }
}

@Composable
private fun AgendaDateHeader(section: DateWiseTimelineSection, today: Long) {
    val ext = LocalCadenceColors.current
    val isToday = section.epochDay == today
    val civil = DateTimeUtil.civilFromDays(section.epochDay)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (isToday) ext.accent else ext.card)
                .then(if (isToday) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                DateTimeUtil.weekdayShort(DateTimeUtil.dayOfWeekFromEpochDay(section.epochDay)).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = if (isToday) contentOn(ext.accent) else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "${civil.day}",
                style = MaterialTheme.typography.titleLarge,
                color = if (isToday) contentOn(ext.accent) else MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                DateTimeUtil.formatDateTitle(section.epochDay, today),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            ProgressBar(
                progress = if (section.totalCount > 0) section.completedCount.toFloat() / section.totalCount else 0f,
                modifier = Modifier.fillMaxWidth(),
                color = ext.completed
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            "${section.completedCount}/${section.totalCount}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyDayCard(filter: TimelineFilter, onShowAll: () -> Unit, onCreate: () -> Unit) {
    val ext = LocalCadenceColors.current
    CadenceCard(contentPadding = PaddingValues(26.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(ext.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = ext.accent, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(
                if (filter == TimelineFilter.ALL) "Nothing planned here" else "No ${filter.label.lowercase()} activities",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (filter == TimelineFilter.ALL) "Add a routine or pick another day." else "Try another filter to see the rest of your day.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            if (filter != TimelineFilter.ALL) {
                ChoiceChip("Show all", selected = true, onClick = onShowAll)
            } else {
                ChoiceChip(
                    "Add routine",
                    selected = true,
                    onClick = onCreate,
                    leading = { Icon(Icons.Rounded.Add, null, tint = contentOn(ext.accent), modifier = Modifier.size(16.dp)) }
                )
            }
        }
    }
}

@Composable
private fun FirstRunCard(onCreate: () -> Unit, onStarter: () -> Unit) {
    val ext = LocalCadenceColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(ext.heroBrush)
    ) {
        Column(Modifier.padding(24.dp)) {
            Image(
                painter = painterResource(R.drawable.img_cadence_empty_1797134472064),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Spacer(Modifier.height(18.dp))
            Text("Find your rhythm", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text(
                "Plan workouts, medication, self-care and any custom habit with smart reminders, streaks and insights.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable(onClick = onCreate)
                        .testTag("first_run_create"),
                    shape = CircleShape,
                    color = Color.White
                ) {
                    Text(
                        "Create routine",
                        style = MaterialTheme.typography.labelLarge,
                        color = ext.heroStart,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 14.dp)
                    )
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable(onClick = onStarter)
                        .testTag("first_run_starter"),
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
                ) {
                    Text(
                        "Starter pack",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 14.dp)
                    )
                }
            }
        }
    }
}
