package com.raul.lockin.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.core.data.importer.ImportResult
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.data.repository.CheckInRepository
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.data.repository.MetricsRepository
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.domain.checkin.CheckInValidation
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.mode.active
import com.raul.lockin.core.domain.mode.dismissQuestion
import com.raul.lockin.core.domain.mode.questionDue
import com.raul.lockin.core.domain.mode.sleepNow
import com.raul.lockin.core.domain.mode.startBeforeSleep
import com.raul.lockin.core.domain.mode.startFocus
import com.raul.lockin.core.domain.mode.stopEarly
import com.raul.lockin.core.domain.mode.wake
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.checkin.CheckIn
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.LeisureApps
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.platform.apps.AppInfoProvider
import com.raul.lockin.core.platform.coroutines.IoDispatcher
import com.raul.lockin.core.platform.locale.LocaleProvider
import com.raul.lockin.core.platform.setup.SetupChecker
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel @Inject constructor(
    private val metricsRepository: MetricsRepository,
    private val configRepository: ConfigRepository,
    private val checkInRepository: CheckInRepository,
    private val importStateStore: ImportStateStore,
    private val setupChecker: SetupChecker,
    private val importer: UsageImporter,
    private val importStatusStore: ImportStatusStore,
    private val appInfoProvider: AppInfoProvider,
    private val clock: Clock,
    private val localeProvider: LocaleProvider,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val modeStateStore: ModeStateStore,
) : ViewModel() {

    private val today = MutableStateFlow(clock.today())
    private val exitRemaining = MutableStateFlow<Int?>(null)
    private var exitJob: Job? = null
    private val access = MutableStateFlow<UsageAccessStatus?>(null)
    private val setup = MutableStateFlow<SetupSnapshot?>(null)
    private val mutableEvents = MutableSharedFlow<TodayEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<TodayEvent> = mutableEvents.asSharedFlow()

    private val metrics = today.flatMapLatest { date -> metricsRepository.observeDay(date) }
    private val checkIn = today.flatMapLatest { date -> checkInRepository.observe(date) }
    private val weekMetrics = today.flatMapLatest { date -> metricsRepository.observeRange(date.minusDays(7), date.minusDays(1)) }

    private val partial = combine(
        metrics,
        today,
        checkIn,
        access,
        configRepository.config,
    ) { daily, date, savedCheckIn, accessStatus, config ->
        PartialState(daily, date, savedCheckIn, accessStatus, config.settings)
    }

    private val modeNow = modeStateStore.mode.transformLatest { raw ->
        var at = clock.now()
        emit(raw to at)
        while (raw.phase != null && raw.active(at) != null) {
            delay(SECOND_MS)
            at = clock.now()
            emit(raw to at)
        }
    }

    val state: StateFlow<TodayUiState> = combine(partial, importStateStore.lastImport, weekMetrics) { input, lastImport, week ->
        buildState(input, lastImport, week)
    }.combine(modeNow) { current, (raw, at) ->
        val active = raw.active(at)
        current.copy(
            mode = active,
            modeQuestion = raw.questionDue(at),
            modeSince = active?.startedAt?.atZone(clock.zoneId())?.toLocalTime(),
            modeRemainingSec = active?.endsAt?.let { (Duration.between(at, it).toMillis() / 1000).coerceAtLeast(0) },
        )
    }.combine(importStatusStore.failure) { current, failure -> current.copy(importError = failure != null) }
        .combine(exitRemaining) { current, exit -> current.copy(exitRemaining = exit) }
        .combine(setup) { current, snapshot -> current.copy(setup = snapshot) }
        .flowOn(ioDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = buildState(PartialState(null, clock.today(), null, null, AppSettings()), null, emptyList()),
        )

    fun refresh() {
        today.value = clock.today()
        viewModelScope.launch {
            val snapshot = withContext(ioDispatcher) { setupChecker.check() }
            setup.value = snapshot
            access.value = snapshot.usageAccess
            if (snapshot.usageAccess == UsageAccessStatus.GRANTED) {
                when (importer.import()) {
                    is ImportResult.Success -> access.value = UsageAccessStatus.GRANTED
                    ImportResult.NoPermission -> access.value = UsageAccessStatus.DENIED
                    ImportResult.UserLocked, ImportResult.UpToDate, is ImportResult.Failed -> Unit
                }
            }
        }
    }

    fun setGoal(kind: MetricKind, value: Int?) = viewModelScope.launch {
        configRepository.updateSettings { it.copy(goals = kind.withGoal(it.goals, value)) }
    }

    fun updateSound(transform: (AppSettings) -> AppSettings) = viewModelScope.launch { configRepository.updateSettings(transform) }

    fun setCounted(kind: MetricKind, minutes: Int) = viewModelScope.launch {
        configRepository.updateSettings { settings ->
            when (kind) {
                MetricKind.FIRST_HOUR -> settings.copy(firstHourMinutes = minutes)
                MetricKind.PRE_SLEEP -> settings.copy(preSleepBufferMinutes = minutes)
                MetricKind.BLOCKS -> settings.copy(screenFreeBlockMinutes = minutes)
                else -> settings
            }
        }
        importer.import()
    }

    fun saveCheckIn(draft: CheckInDraft) {
        viewModelScope.launch {
            val checkIn = CheckIn(
                date = draft.date,
                screenTimeMin = draft.screenTimeMin,
                unlocks = draft.unlocks,
                leisureMin = draft.leisureMin,
                firstHourClean = draft.firstHourClean,
                nightClean = draft.nightClean,
                screenFreeBlock = draft.screenFreeBlock,
                note = draft.note.trim(),
                updatedAt = clock.now(),
            )
            when (checkInRepository.upsert(checkIn)) {
                CheckInValidation.Valid -> mutableEvents.emit(TodayEvent.CheckInSaved)
                is CheckInValidation.Invalid -> mutableEvents.emit(TodayEvent.CheckInInvalid)
            }
        }
    }

    private fun clearExit() {
        exitJob?.cancel()
        exitJob = null
        exitRemaining.value = null
    }

    private fun applyMode(update: (AppSettings) -> AppSettings = { it }, make: (ModeState) -> ModeState) = viewModelScope.launch {
        configRepository.updateSettings(update)
        modeStateStore.updateMode(make)
    }

    fun startNight(beforeMinutes: Int, firstHourMinutes: Int) = applyMode(
        { it.copy(beforeSleepMinutes = beforeMinutes, firstHourMinutes = firstHourMinutes) },
    ) { it.startBeforeSleep(clock.now(), beforeMinutes) }

    fun startFocus(minutes: Int) = applyMode({ it.copy(focusMinutes = minutes) }) { it.startFocus(clock.now(), minutes) }

    internal fun onMode(action: ModeAction) {
        when (action) {
            ModeAction.SLEEP_NOW -> applyMode { it.sleepNow(clock.now()) }

            ModeAction.WAKE, ModeAction.YES -> viewModelScope.launch {
                val firstHour = configRepository.latest().settings.firstHourMinutes
                modeStateStore.updateMode { it.wake(clock.now(), clock.zoneId(), firstHour) }
                importer.import()
            }

            ModeAction.NO -> applyMode { it.dismissQuestion(clock.now()) }

            ModeAction.EXIT -> {
                clearExit()
                exitRemaining.value = EXIT_SECONDS
                exitJob = viewModelScope.launch {
                    while ((exitRemaining.value ?: 0) > 1) {
                        delay(SECOND_MS)
                        exitRemaining.value = exitRemaining.value?.minus(1)
                    }
                    if (exitRemaining.value == null) return@launch
                    delay(SECOND_MS)
                    exitRemaining.value = null
                    modeStateStore.updateMode { it.stopEarly(clock.now(), clock.zoneId()) }
                }
            }

            ModeAction.STAY -> clearExit()

            ModeAction.FINISH -> {
                clearExit()
                applyMode { it.stopEarly(clock.now(), clock.zoneId()) }
            }

            else -> Unit
        }
    }

    fun onAppLifecycle(started: Boolean) {
        if (!started) {
            if (exitRemaining.value != null) {
                exitJob?.cancel()
                exitJob = null
                exitRemaining.value = EXIT_SECONDS
            }
        } else if (exitRemaining.value != null && exitJob?.isActive != true) {
            onMode(ModeAction.EXIT)
        }
    }

    suspend fun refreshAtMidnight() {
        while (true) {
            delay(millisUntilNextMidnight().coerceAtLeast(MIN_MIDNIGHT_WAIT_MS))
            refresh()
        }
    }

    internal fun millisUntilNextMidnight(): Long {
        val zone = clock.zoneId()
        val now = clock.now().atZone(zone)
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(zone)
        return Duration.between(now, nextMidnight).toMillis()
    }

    private fun buildState(input: PartialState, lastImport: Instant?, week: List<DailyMetrics>): TodayUiState {
        val locale = localeProvider.current()
        val lastSyncLabel = lastImport?.let { formatTime(it, locale) }
        return TodayUiState(
            goals = input.settings.goals,
            leisureBudgetMinutes = input.settings.leisureBudgetMinutes,
            hasLeisure = input.settings.leisurePackagesOn(input.date).isNotEmpty(),
            settings = input.settings,
            weekMetrics = week,
            metrics = buildMetrics(input.metrics, input.access),
            checkIn = input.checkIn?.let(::buildCheckIn),
            checkInPrefill = buildPrefill(input.metrics, input.settings.goals, input.date),
            lastSyncLabel = lastSyncLabel,
            topApps = buildTopApps(input.metrics),
            todayLabel = formatToday(input.date, locale),
            soundAppLabels = input.settings.appAlertsPackages.map { appInfoProvider.label(it) ?: it },
        )
    }

    private fun buildPrefill(metrics: DailyMetrics?, goals: DailyGoals, date: LocalDate) = CheckInDraft(
        date = date,
        screenTimeMin = ((metrics?.screenTimeSec ?: 0) / 60).toInt(),
        unlocks = metrics?.unlocks ?: 0,
        leisureMin = ((metrics?.leisureSec ?: 0) / 60).toInt(),
        firstHourClean = metrics.isClean(metrics?.firstHourSec ?: 0, goals.firstHourMinutesMax),
        nightClean = metrics.isClean(metrics?.preSleepLeisureSec ?: 0, goals.preSleepMinutesMax),
        screenFreeBlock = (metrics?.screenFreeBlocks ?: 0) > 0,
    )

    private fun DailyMetrics?.isClean(used: Long, goal: Int?) = this != null && if (goal == null) used == 0L else used <= goal * 60L

    private fun buildTopApps(metrics: DailyMetrics?): List<AppUsageUi> = metrics?.appUsage.orEmpty()
        .filter { it.seconds >= MIN_TOP_APP_SECONDS }
        .take(MAX_TOP_APPS)
        .map { usage ->
            AppUsageUi(
                label = LeisureApps.labelFor(usage.packageName)
                    ?: appInfoProvider.label(usage.packageName)
                    ?: usage.packageName,
                minutes = (usage.seconds / 60).toInt(),
            )
        }

    private fun formatTime(instant: Instant, locale: Locale): String =
        instant.atZone(clock.zoneId()).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm", locale))

    private fun formatToday(date: LocalDate, locale: Locale): String {
        val label = date.format(DateTimeFormatter.ofPattern("EEEE d MMM", locale))
        return label.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    private data class PartialState(
        val metrics: DailyMetrics?,
        val date: LocalDate,
        val checkIn: CheckIn?,
        val access: UsageAccessStatus?,
        val settings: AppSettings,
    )

    private companion object {
        const val EXIT_SECONDS = 30
        const val MIN_MIDNIGHT_WAIT_MS = 1L
        const val SECOND_MS = 1_000L
        const val MIN_TOP_APP_SECONDS = 60L
    }
}

private fun buildMetrics(metrics: DailyMetrics?, access: UsageAccessStatus?): TodayUiState.MetricsUi = when {
    access == null -> TodayUiState.MetricsUi.Loading

    access == UsageAccessStatus.DENIED -> TodayUiState.MetricsUi.PermissionMissing

    metrics == null || !metrics.hasObservedData -> TodayUiState.MetricsUi.NoData

    else -> TodayUiState.MetricsUi.Data(
        screenTimeSec = metrics.screenTimeSec,
        unlocks = metrics.unlocks,
        leisureSec = metrics.leisureSec,
        firstHourSec = metrics.firstHourSec,
        preSleepLeisureSec = metrics.preSleepLeisureSec,
        screenFreeBlocks = metrics.screenFreeBlocks,
    )
}

private fun buildCheckIn(checkIn: CheckIn) = CheckInDraft(
    checkIn.date,
    checkIn.screenTimeMin,
    checkIn.unlocks,
    checkIn.leisureMin,
    checkIn.firstHourClean,
    checkIn.nightClean,
    checkIn.screenFreeBlock,
    checkIn.note,
)
