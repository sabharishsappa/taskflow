package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.LocalBackupEntry
import com.example.data.local.ActivityEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.OccurrenceEntity
import com.example.data.local.UserPreferences
import com.example.data.model.ActivityStatus
import com.example.data.model.AnalyticsTimeframe
import com.example.data.model.AppColorTheme
import com.example.data.model.AppDisplaySize
import com.example.data.model.AppFontStyle
import com.example.data.model.BackupScheduleFrequency
import com.example.data.model.DateTimeUtil
import com.example.data.model.DisplayOccurrenceStatus
import com.example.data.model.ScheduledOccurrence
import com.example.data.model.ThemeMode
import com.example.data.model.TimelineFilter
import com.example.data.model.TimelineViewMode
import com.example.data.repository.CadenceRepository
import com.example.domain.AnalyticsEngine
import com.example.domain.AnalyticsSnapshot
import com.example.domain.HabitStreakInfo
import com.example.domain.MilestoneCelebrationEvent
import com.example.domain.ScheduleEngine
import com.example.domain.StreakMilestone
import com.example.domain.StreakMilestoneEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DateWiseTimelineSection(
    val epochDay: Long,
    val items: List<ScheduledOccurrence>,
    val completedCount: Int,
    val totalCount: Int
)

data class TimelineUiState(
    val selectedDateEpochDay: Long = DateTimeUtil.todayEpochDay(),
    val todayEpochDay: Long = DateTimeUtil.todayEpochDay(),
    val filter: TimelineFilter = TimelineFilter.ALL,
    val viewMode: TimelineViewMode = TimelineViewMode.DAY,
    val allItemsForDay: List<ScheduledOccurrence> = emptyList(),
    val filteredItems: List<ScheduledOccurrence> = emptyList(),
    val dateWiseSections: List<DateWiseTimelineSection> = emptyList(),
    val dateWiseHorizonDays: Int = 14,
    val includePastDaysInList: Boolean = false,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val overdueCount: Int = 0,
    val skippedCount: Int = 0,
    val completionPercent: Int = 0,
    val currentStreak: Int = 0,
    val dailyStreaks: Map<Long, HabitStreakInfo> = emptyMap(),
    val hasAnyActivities: Boolean = false
)

data class UpcomingUiState(
    val configuredCount: Int = 5,
    val events: List<ScheduledOccurrence> = emptyList(),
    val nowMillis: Long = System.currentTimeMillis(),
    val activeActivitiesCount: Int = 0
)

class CadenceViewModel(
    private val repository: CadenceRepository
) : ViewModel() {

    private val _selectedDateEpochDay = MutableStateFlow(DateTimeUtil.todayEpochDay())
    val selectedDateEpochDay: StateFlow<Long> = _selectedDateEpochDay.asStateFlow()

    private val _selectedTimelineFilter = MutableStateFlow(TimelineFilter.ALL)
    val selectedTimelineFilter: StateFlow<TimelineFilter> = _selectedTimelineFilter.asStateFlow()

    private val _dateWiseHorizonDays = MutableStateFlow(14)
    private val _includePastDaysInList = MutableStateFlow(false)

    private val _selectedTimeframe = MutableStateFlow(AnalyticsTimeframe.MONTH)
    val selectedTimeframe: StateFlow<AnalyticsTimeframe> = _selectedTimeframe.asStateFlow()

    private val _localBackups = MutableStateFlow<List<LocalBackupEntry>>(emptyList())
    val localBackups: StateFlow<List<LocalBackupEntry>> = _localBackups.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _deepLinkReschedule = MutableStateFlow<Pair<Long, Long>?>(null)
    val deepLinkReschedule: StateFlow<Pair<Long, Long>?> = _deepLinkReschedule.asStateFlow()

    private val _milestoneCelebration = MutableStateFlow<MilestoneCelebrationEvent?>(null)
    val milestoneCelebration: StateFlow<MilestoneCelebrationEvent?> = _milestoneCelebration.asStateFlow()

    init {
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
                _selectedTimeframe.value = prefs.defaultAnalyticsTimeframe
            }
        }
        refreshLocalBackups()
    }

    // Live 30-second clock ticker so relative times ("In 15m") and overdue statuses stay accurate
    private val clockTicker: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    val categories: StateFlow<List<CategoryEntity>> = repository.categoriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activities: StateFlow<List<ActivityEntity>> = repository.activitiesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val occurrences: StateFlow<List<OccurrenceEntity>> = repository.occurrencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<UserPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    private data class CoreBundle(
        val categories: List<CategoryEntity>,
        val activities: List<ActivityEntity>,
        val occurrences: List<OccurrenceEntity>,
        val preferences: UserPreferences,
        val nowMillis: Long
    )

    private val coreBundle = combine(
        categories,
        activities,
        occurrences,
        preferences,
        clockTicker
    ) { cats, acts, occs, prefs, now ->
        CoreBundle(cats, acts, occs, prefs, now)
    }

    val analyticsState: StateFlow<AnalyticsSnapshot> = combine(
        _selectedTimeframe,
        coreBundle
    ) { timeframe, bundle ->
        AnalyticsEngine.compute(
            timeframe = timeframe,
            activities = bundle.activities,
            categories = bundle.categories,
            occurrences = bundle.occurrences,
            nowMillis = bundle.nowMillis
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            AnalyticsEngine.compute(
                AnalyticsTimeframe.MONTH,
                emptyList(),
                emptyList(),
                emptyList()
            )
        )

    val dailyHabitStreaks: StateFlow<Map<Long, HabitStreakInfo>> = coreBundle
        .combine(kotlinx.coroutines.flow.flowOf(Unit)) { bundle, _ ->
            StreakMilestoneEngine.computeDailyHabitStreaks(
                activities = bundle.activities,
                categories = bundle.categories.associateBy { it.id },
                occurrences = bundle.occurrences,
                nowMillis = bundle.nowMillis
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val dateWiseConfig = combine(_dateWiseHorizonDays, _includePastDaysInList) { horizon, past ->
        horizon to past
    }

    val timelineState: StateFlow<TimelineUiState> = combine(
        _selectedDateEpochDay,
        _selectedTimelineFilter,
        dateWiseConfig,
        coreBundle,
        combine(analyticsState, dailyHabitStreaks) { a, s -> a to s }
    ) { selectedDay, filter, (horizonDays, includePast), bundle, (analytics, streakMap) ->
        val today = DateTimeUtil.todayEpochDay(bundle.nowMillis)
        val catMap = bundle.categories.associateBy { it.id }
        val viewMode = bundle.preferences.timelineViewMode

        fun applyFilter(items: List<ScheduledOccurrence>): List<ScheduledOccurrence> {
            val visibleByPrefs = items.filter { item ->
                val hideCompleted = !bundle.preferences.showCompletedInTimeline &&
                    filter == TimelineFilter.ALL &&
                    item.displayStatus == DisplayOccurrenceStatus.COMPLETED
                val hideSkipped = !bundle.preferences.showSkippedInTimeline &&
                    filter == TimelineFilter.ALL &&
                    item.displayStatus == DisplayOccurrenceStatus.SKIPPED
                !hideCompleted && !hideSkipped
            }
            return when (filter) {
                TimelineFilter.ALL -> visibleByPrefs
                TimelineFilter.PENDING -> items.filter {
                    it.displayStatus == DisplayOccurrenceStatus.PENDING ||
                        it.displayStatus == DisplayOccurrenceStatus.RESCHEDULED
                }
                TimelineFilter.COMPLETED -> items.filter {
                    it.displayStatus == DisplayOccurrenceStatus.COMPLETED
                }
                TimelineFilter.OVERDUE -> items.filter {
                    it.displayStatus == DisplayOccurrenceStatus.OVERDUE ||
                        it.displayStatus == DisplayOccurrenceStatus.MISSED
                }
                TimelineFilter.SKIPPED -> items.filter {
                    it.displayStatus == DisplayOccurrenceStatus.SKIPPED
                }
            }
        }

        val dayItems = ScheduleEngine.buildTimelineForDate(
            targetEpochDay = selectedDay,
            activities = bundle.activities,
            categories = catMap,
            occurrences = bundle.occurrences,
            nowMillis = bundle.nowMillis
        )
        val filtered = applyFilter(dayItems)

        val dateWiseSections = if (viewMode != TimelineViewMode.DAY && bundle.activities.isNotEmpty()) {
            val fromDay = if (includePast) today - 7L else today
            val toDay = today + horizonDays.toLong()
            val rangeItems = ScheduleEngine.buildOccurrencesForRange(
                fromEpochDay = fromDay,
                toEpochDay = toDay,
                activities = bundle.activities,
                categories = catMap,
                occurrences = bundle.occurrences,
                nowMillis = bundle.nowMillis
            )
            val groupedByDay = rangeItems.groupBy { it.effectiveDateEpochDay }
            (fromDay..toDay).mapNotNull { day ->
                val allForDate = groupedByDay[day].orEmpty().sortedWith(
                    compareBy<ScheduledOccurrence>(
                        { it.isFlexibleTime && it.effectiveHour == null },
                        { it.effectiveHour ?: 23 },
                        { it.effectiveMinute ?: 59 },
                        { it.activityName.lowercase() }
                    )
                )
                val filteredForDate = applyFilter(allForDate)
                if (filteredForDate.isEmpty() && !(day == today && filter == TimelineFilter.ALL)) {
                    null
                } else {
                    DateWiseTimelineSection(
                        epochDay = day,
                        items = filteredForDate,
                        completedCount = allForDate.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED },
                        totalCount = allForDate.size
                    )
                }
            }
        } else {
            emptyList()
        }

        val completedCount = dayItems.count { it.displayStatus == DisplayOccurrenceStatus.COMPLETED }
        val overdueCount = dayItems.count {
            it.displayStatus == DisplayOccurrenceStatus.OVERDUE ||
                it.displayStatus == DisplayOccurrenceStatus.MISSED
        }
        val skippedCount = dayItems.count { it.displayStatus == DisplayOccurrenceStatus.SKIPPED }
        val nonSkipped = (dayItems.size - skippedCount).coerceAtLeast(0)
        val pct = if (nonSkipped > 0) (completedCount * 100 / nonSkipped).coerceIn(0, 100) else 0

        TimelineUiState(
            selectedDateEpochDay = selectedDay,
            todayEpochDay = today,
            filter = filter,
            viewMode = viewMode,
            allItemsForDay = dayItems,
            filteredItems = filtered,
            dateWiseSections = dateWiseSections,
            dateWiseHorizonDays = horizonDays,
            includePastDaysInList = includePast,
            completedCount = completedCount,
            totalCount = dayItems.size,
            overdueCount = overdueCount,
            skippedCount = skippedCount,
            completionPercent = pct,
            currentStreak = analytics.currentStreak,
            dailyStreaks = streakMap,
            hasAnyActivities = bundle.activities.isNotEmpty()
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineUiState())

    val upcomingState: StateFlow<UpcomingUiState> = combine(
        _selectedDateEpochDay,
        coreBundle
    ) { selectedDay, bundle ->
        val catMap = bundle.categories.associateBy { it.id }
        val queue = ScheduleEngine.buildUpcomingQueue(
            limit = bundle.preferences.upcomingEventsCount,
            activities = bundle.activities,
            categories = catMap,
            occurrences = bundle.occurrences,
            nowMillis = bundle.nowMillis,
            startEpochDay = selectedDay
        )
        UpcomingUiState(
            configuredCount = bundle.preferences.upcomingEventsCount,
            events = queue,
            nowMillis = bundle.nowMillis,
            activeActivitiesCount = bundle.activities.count {
                ActivityStatus.fromName(it.status) == ActivityStatus.ACTIVE
            }
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UpcomingUiState())

    // --- Navigation & Date Selection ---

    fun selectToday() {
        _selectedDateEpochDay.value = DateTimeUtil.todayEpochDay()
    }

    fun selectPreviousDay() {
        _selectedDateEpochDay.value -= 1L
    }

    fun selectNextDay() {
        _selectedDateEpochDay.value += 1L
    }

    fun selectDate(epochDay: Long) {
        _selectedDateEpochDay.value = epochDay
    }

    fun selectTimelineFilter(filter: TimelineFilter) {
        _selectedTimelineFilter.value = filter
    }

    fun setTimelineViewMode(mode: TimelineViewMode) = viewModelScope.launch {
        repository.setTimelineViewMode(mode)
        _snackbarEvents.tryEmit("Switched to ${mode.label}")
    }

    fun expandDateWiseHorizon() {
        _dateWiseHorizonDays.value = (_dateWiseHorizonDays.value + 14).coerceAtMost(90)
    }

    fun toggleIncludePastDaysInList() {
        _includePastDaysInList.value = !_includePastDaysInList.value
    }

    fun selectTimeframe(timeframe: AnalyticsTimeframe) {
        _selectedTimeframe.value = timeframe
        viewModelScope.launch { repository.setDefaultAnalyticsTimeframe(timeframe) }
    }

    fun triggerDeepLinkReschedule(activityId: Long, originalDay: Long) {
        _deepLinkReschedule.value = activityId to originalDay
    }

    fun clearDeepLinkReschedule() {
        _deepLinkReschedule.value = null
    }

    fun resolveOccurrenceForDeepLink(activityId: Long, originalDay: Long): ScheduledOccurrence? {
        val activity = activities.value.firstOrNull { it.id == activityId } ?: return null
        val cat = categories.value.firstOrNull { it.id == activity.categoryId }
        val rec = occurrences.value.firstOrNull {
            it.activityId == activityId && it.originalDateEpochDay == originalDay
        }
        val now = System.currentTimeMillis()
        return ScheduleEngine.resolveOccurrence(
            activity = activity,
            category = cat,
            originalDateEpochDay = originalDay,
            record = rec,
            todayEpochDay = DateTimeUtil.todayEpochDay(now),
            nowMillis = now
        )
    }

    fun dismissMilestoneCelebration() {
        _milestoneCelebration.value = null
    }

    // --- Occurrence Actions ---

    fun completeOccurrence(occ: ScheduledOccurrence) {
        viewModelScope.launch {
            val activity = activities.value.firstOrNull { it.id == occ.activityId }
            val category = activity?.let { act -> categories.value.firstOrNull { it.id == act.categoryId } }
            val isDaily = activity != null && StreakMilestoneEngine.isDailyRecurring(activity)
            val beforeInfo = if (isDaily && activity != null) {
                StreakMilestoneEngine.computeSingleHabitStreak(
                    activity = activity,
                    category = category,
                    occurrences = repository.getAllOccurrences()
                )
            } else null

            repository.markOccurrenceComplete(occ.activityId, occ.originalDateEpochDay)

            val afterInfo = if (isDaily && activity != null) {
                StreakMilestoneEngine.computeSingleHabitStreak(
                    activity = activity,
                    category = category,
                    occurrences = repository.getAllOccurrences()
                )
            } else null

            if (afterInfo != null && beforeInfo != null && afterInfo.currentStreak > beforeInfo.currentStreak) {
                val hitMilestone = StreakMilestone.exactForDays(afterInfo.currentStreak)
                if (hitMilestone != null) {
                    _milestoneCelebration.value = MilestoneCelebrationEvent(
                        activityId = afterInfo.activityId,
                        activityName = afterInfo.activityName,
                        categoryName = afterInfo.categoryName,
                        iconKey = afterInfo.iconKey,
                        colorArgb = afterInfo.colorArgb,
                        streakDays = afterInfo.currentStreak,
                        longestStreak = afterInfo.longestStreak,
                        milestone = hitMilestone,
                        isNewPersonalBest = afterInfo.currentStreak > beforeInfo.longestStreak
                    )
                }
            }

            val streakSuffix = if (afterInfo != null && afterInfo.currentStreak > 0) {
                " · ${afterInfo.currentStreak}d streak"
            } else ""
            _snackbarEvents.tryEmit("Completed \"${occ.activityName}\"$streakSuffix")
        }
    }

    fun skipOccurrence(occ: ScheduledOccurrence) {
        viewModelScope.launch {
            repository.markOccurrenceSkipped(occ.activityId, occ.originalDateEpochDay)
            _snackbarEvents.tryEmit("Skipped \"${occ.activityName}\"")
        }
    }

    fun undoOccurrence(occ: ScheduledOccurrence) {
        viewModelScope.launch {
            repository.resetOccurrenceToPending(occ.activityId, occ.originalDateEpochDay)
            _snackbarEvents.tryEmit("Restored \"${occ.activityName}\" to pending")
        }
    }

    fun rescheduleOccurrence(
        occ: ScheduledOccurrence,
        newDateEpochDay: Long,
        newHour: Int?,
        newMinute: Int?
    ) {
        viewModelScope.launch {
            repository.rescheduleOccurrence(
                activityId = occ.activityId,
                originalDateEpochDay = occ.originalDateEpochDay,
                newDateEpochDay = newDateEpochDay,
                newHour = newHour,
                newMinute = newMinute
            )
            val dateStr = DateTimeUtil.formatShortDate(newDateEpochDay)
            val timeStr = DateTimeUtil.formatTime(newHour, newMinute, preferences.value.use24HourFormat)
            _snackbarEvents.tryEmit("Rescheduled \"${occ.activityName}\" to $dateStr · $timeStr")
        }
    }

    fun snoozeOccurrence(occ: ScheduledOccurrence, minutes: Int) {
        viewModelScope.launch {
            val baseMillis = maxOf(System.currentTimeMillis(), occ.effectiveTimestampMillis)
            val cal = java.util.Calendar.getInstance().apply {
                timeInMillis = baseMillis
                add(java.util.Calendar.MINUTE, minutes)
            }
            val newDay = DateTimeUtil.daysFromCivil(
                cal.get(java.util.Calendar.YEAR),
                cal.get(java.util.Calendar.MONTH) + 1,
                cal.get(java.util.Calendar.DAY_OF_MONTH)
            )
            val newHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
            val newMin = cal.get(java.util.Calendar.MINUTE)
            repository.rescheduleOccurrence(
                activityId = occ.activityId,
                originalDateEpochDay = occ.originalDateEpochDay,
                newDateEpochDay = newDay,
                newHour = newHour,
                newMinute = newMin
            )
            val label = if (minutes >= 60) "${minutes / 60}h" else "${minutes}m"
            _snackbarEvents.tryEmit("Snoozed \"${occ.activityName}\" by $label")
        }
    }

    // --- Activity & Category CRUD ---

    fun saveActivity(activity: ActivityEntity, isEdit: Boolean) {
        viewModelScope.launch {
            repository.saveActivity(activity)
            _snackbarEvents.tryEmit(if (isEdit) "Updated \"${activity.name}\"" else "Added \"${activity.name}\"")
        }
    }

    fun setActivityStatus(activityId: Long, name: String, newStatus: ActivityStatus) {
        viewModelScope.launch {
            repository.updateActivityStatus(activityId, newStatus)
            val verb = when (newStatus) {
                ActivityStatus.ACTIVE -> "Resumed"
                ActivityStatus.PAUSED -> "Paused"
                ActivityStatus.DISCONTINUED -> "Discontinued"
            }
            _snackbarEvents.tryEmit("$verb \"$name\"")
        }
    }

    fun deleteActivityPermanently(activityId: Long, name: String) {
        viewModelScope.launch {
            repository.deleteActivityPermanently(activityId)
            _snackbarEvents.tryEmit("Deleted \"$name\"")
        }
    }

    fun saveCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.saveCategory(category)
            _snackbarEvents.tryEmit("Saved category \"${category.name}\"")
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            val ok = repository.deleteCategory(category.id)
            _snackbarEvents.tryEmit(
                if (ok) "Deleted category \"${category.name}\""
                else "Keep at least one category"
            )
        }
    }

    fun loadStarterRoutine() {
        viewModelScope.launch {
            repository.loadStarterRoutine()
            _snackbarEvents.tryEmit("Loaded starter routine across 4 categories")
        }
    }

    // --- Preferences ---

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { repository.setThemeMode(mode) }

    fun setColorTheme(colorTheme: AppColorTheme) = viewModelScope.launch {
        repository.setColorTheme(colorTheme)
        _snackbarEvents.tryEmit("Theme changed to ${colorTheme.label}")
    }

    fun setDisplaySize(displaySize: AppDisplaySize) = viewModelScope.launch {
        repository.setDisplaySize(displaySize)
        _snackbarEvents.tryEmit("Display size set to ${displaySize.label}")
    }

    fun setFontStyle(fontStyle: AppFontStyle) = viewModelScope.launch {
        repository.setFontStyle(fontStyle)
        _snackbarEvents.tryEmit("Font changed to ${fontStyle.label}")
    }

    fun setUpcomingEventsCount(count: Int) = viewModelScope.launch {
        repository.setUpcomingEventsCount(count)
        _snackbarEvents.tryEmit("Upcoming queue set to $count events")
    }

    fun setUse24HourFormat(use24Hour: Boolean) = viewModelScope.launch {
        repository.setUse24HourFormat(use24Hour)
    }

    fun setRemindersGloballyEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setRemindersGloballyEnabled(enabled)
        _snackbarEvents.tryEmit(if (enabled) "Reminders enabled" else "Reminders paused")
    }

    fun setAlwaysOnTimelineEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setAlwaysOnTimelineEnabled(enabled)
        _snackbarEvents.tryEmit(
            if (enabled) "Always-on timeline pinned to notifications"
            else "Always-on timeline notification hidden"
        )
    }

    fun setDefaultReminderOffset(minutes: Int) = viewModelScope.launch {
        repository.setDefaultReminderOffsetMinutes(minutes)
    }

    fun setShowCompletedInTimeline(show: Boolean) = viewModelScope.launch {
        repository.setShowCompletedInTimeline(show)
    }

    fun setShowSkippedInTimeline(show: Boolean) = viewModelScope.launch {
        repository.setShowSkippedInTimeline(show)
    }

    fun sendTestNotification() {
        val sent = repository.sendTestNotification()
        _snackbarEvents.tryEmit(
            if (sent) "Test reminder sent to notification shade"
            else "Enable notification permission to receive reminders"
        )
    }

    fun hasNotificationPermission(): Boolean = repository.hasNotificationPermission()

    fun refreshNotifications() = viewModelScope.launch {
        repository.syncReminders()
    }

    // --- Backup, Restore & Scheduled Auto-Backup ---

    fun refreshLocalBackups() {
        viewModelScope.launch {
            runCatching { repository.listManagedBackups() }
                .onSuccess { _localBackups.value = it }
        }
    }

    fun createManualBackupNow() {
        viewModelScope.launch {
            runCatching { repository.createManualBackupSnapshot() }
                .onSuccess { entry ->
                    refreshLocalBackups()
                    val destNote = if (entry.syncedToExternalFolder) " & saved to backup folder" else ""
                    _snackbarEvents.tryEmit(
                        "Full backup created (${entry.activitiesCount} events, ${entry.occurrencesCount} records & all settings)$destNote"
                    )
                }
                .onFailure {
                    _snackbarEvents.tryEmit("Backup failed: ${it.localizedMessage ?: "Error"}")
                }
        }
    }

    fun restoreLocalBackup(entry: LocalBackupEntry) {
        viewModelScope.launch {
            runCatching { repository.restoreManagedBackup(entry.fileName) }
                .onSuccess { summary ->
                    refreshLocalBackups()
                    val prefsNote = if (summary.preferencesRestored) " & all settings" else ""
                    _snackbarEvents.tryEmit(
                        "Restored ${summary.categoriesCount} categories, ${summary.activitiesCount} events, ${summary.occurrencesCount} records$prefsNote"
                    )
                }
                .onFailure {
                    _snackbarEvents.tryEmit("Restore failed: ${it.localizedMessage ?: "Invalid snapshot"}")
                }
        }
    }

    suspend fun readLocalBackupJson(entry: LocalBackupEntry): String =
        repository.readManagedBackup(entry.fileName)

    fun deleteLocalBackup(entry: LocalBackupEntry) {
        viewModelScope.launch {
            val deleted = repository.deleteManagedBackup(entry.fileName)
            refreshLocalBackups()
            if (deleted) {
                _snackbarEvents.tryEmit("Deleted backup snapshot")
            }
        }
    }

    fun setBackupScheduleFrequency(frequency: BackupScheduleFrequency) = viewModelScope.launch {
        repository.setBackupScheduleFrequency(frequency)
        _snackbarEvents.tryEmit(
            if (frequency == BackupScheduleFrequency.OFF) "Scheduled backups turned off"
            else "Auto-backup scheduled: ${frequency.label}"
        )
    }

    fun setBackupScheduleTime(hour: Int, minute: Int) = viewModelScope.launch {
        repository.setBackupScheduleTime(hour, minute)
        val formatted = DateTimeUtil.formatTime(hour, minute, preferences.value.use24HourFormat)
        _snackbarEvents.tryEmit("Backup time set to $formatted")
    }

    fun setBackupRetentionCount(count: Int) = viewModelScope.launch {
        repository.setBackupRetentionCount(count)
        _snackbarEvents.tryEmit("Keeping last $count backup snapshots")
    }

    fun setBackupFolder(uri: String?, label: String?) = viewModelScope.launch {
        repository.setBackupFolder(uri, label)
        _snackbarEvents.tryEmit(
            if (uri == null) "External backup folder cleared"
            else "Auto-backups will also save to \"$label\""
        )
    }

    suspend fun generateCsvExport(): String = repository.exportCsv()

    suspend fun generateJsonBackup(): String = repository.exportBackupJson()

    fun importCsvContent(content: String) {
        viewModelScope.launch {
            runCatching { repository.importCsv(content) }
                .onSuccess { summary ->
                    _snackbarEvents.tryEmit(
                        "Imported ${summary.occurrencesCount} records (${summary.activitiesCount} new activities)"
                    )
                }
                .onFailure {
                    _snackbarEvents.tryEmit("Could not read CSV file: ${it.localizedMessage ?: "Invalid format"}")
                }
        }
    }

    fun restoreBackupContent(content: String) {
        viewModelScope.launch {
            runCatching { repository.restoreBackupJson(content) }
                .onSuccess { summary ->
                    refreshLocalBackups()
                    val prefsNote = if (summary.preferencesRestored) " & all settings" else ""
                    _snackbarEvents.tryEmit(
                        "Restored ${summary.categoriesCount} categories, ${summary.activitiesCount} events, ${summary.occurrencesCount} records$prefsNote"
                    )
                }
                .onFailure {
                    _snackbarEvents.tryEmit("Invalid backup file: ${it.localizedMessage ?: "Restore failed"}")
                }
        }
    }

    fun notifyMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    class Factory(private val repository: CadenceRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CadenceViewModel(repository) as T
        }
    }
}
