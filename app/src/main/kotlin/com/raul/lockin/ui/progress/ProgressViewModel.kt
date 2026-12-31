package com.raul.lockin.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.core.data.importer.ImportResult
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.MetricsRepository
import com.raul.lockin.core.data.repository.PauseEventRepository
import com.raul.lockin.core.domain.metrics.BASELINE_DAYS
import com.raul.lockin.core.domain.metrics.progressBaseline
import com.raul.lockin.core.domain.pause.PauseOutcomeSummary
import com.raul.lockin.core.domain.pause.PauseOutcomes
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.LeisureApps
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.platform.coroutines.IoDispatcher
import com.raul.lockin.core.platform.locale.LocaleProvider
import com.raul.lockin.core.platform.setup.SetupChecker
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModel @Inject constructor(
    private val metricsRepository: MetricsRepository,
    private val pauseEventRepository: PauseEventRepository,
    private val configRepository: ConfigRepository,
    private val setupChecker: SetupChecker,
    private val importer: UsageImporter,
    private val importStatusStore: ImportStatusStore,
    private val clock: Clock,
    private val localeProvider: LocaleProvider,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val today = MutableStateFlow(clock.today())
    private val access = MutableStateFlow<UsageAccessStatus?>(null)
    private val mutableEvents = MutableSharedFlow<ProgressEvent>(extraBufferCapacity = 2)
    val events: SharedFlow<ProgressEvent> = mutableEvents.asSharedFlow()

    private val weekMetrics = today.flatMapLatest { date ->
        metricsRepository.observeRange(date.minusDays(COMPLETE_DAYS), date)
    }

    private val baselineDays = today.flatMapLatest { metricsRepository.observeFirstObservedBefore(it, BASELINE_DAYS + 1) }

    private val baseState = combine(
        configRepository.config,
        weekMetrics,
        baselineDays,
        today,
        access,
    ) { config, metrics, firstDays, date, accessStatus ->
        buildState(metrics, firstDays, date, accessStatus, config.settings, config.weeklyReviews)
    }

    private val pauseOutcomes = today.flatMapLatest { date ->
        val from = date.minusDays(6).atStartOfDay(clock.zoneId()).toInstant()
        pauseEventRepository.observeSince(from)
    }.combine(configRepository.config) { events, config ->
        PauseOutcomes.summarize(events).toUi(config.appConfigs)
    }

    val state: StateFlow<ProgressUiState> = baseState
        .combine(importStatusStore.failure) { current, failure ->
            current.copy(importError = failure != null)
        }
        .combine(pauseOutcomes) { current, outcomes -> current.copy(pauseOutcomes = outcomes) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = buildState(emptyList(), emptyList(), clock.today(), null, AppSettings(), emptyList()),
        )

    fun refresh() {
        today.value = clock.today()
        viewModelScope.launch {
            val snapshot = withContext(ioDispatcher) { setupChecker.check() }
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

    fun saveReview(achievement: String, pattern: String, experiment: String) {
        val cleanAchievement = achievement.trim()
        val cleanPattern = pattern.trim()
        val cleanExperiment = experiment.trim()
        if (cleanAchievement.isBlank() || cleanPattern.isBlank() || cleanExperiment.isBlank()) {
            viewModelScope.launch { mutableEvents.emit(ProgressEvent.ReviewInvalid) }
            return
        }
        viewModelScope.launch {
            val date = clock.today()
            configRepository.saveWeeklyReview(
                WeeklyReview(
                    isoWeek = isoWeekOf(date),
                    weekStart = mondayOf(date),
                    achievement = cleanAchievement,
                    pattern = cleanPattern,
                    experiment = cleanExperiment,
                    savedAt = clock.now(),
                ),
            )
            mutableEvents.emit(ProgressEvent.ReviewSaved)
        }
    }

    private fun buildState(
        metrics: List<DailyMetrics>,
        firstDays: List<DailyMetrics>,
        date: LocalDate,
        accessStatus: UsageAccessStatus?,
        settings: AppSettings,
        reviews: List<WeeklyReview>,
    ): ProgressUiState {
        val locale = localeProvider.current()
        val start = date.minusDays(6)
        val byDate = metrics.associateBy { it.date }
        val days = (0..6).map { offset ->
            val day = start.plusDays(offset.toLong())
            val metric = byDate[day]
            ProgressDayUi(
                dateLabel = day.format(DateTimeFormatter.ofPattern("d MMM", locale)),
                weekdayLabel = day.format(DateTimeFormatter.ofPattern("EEEEE", locale)),
                screenTimeSec = metric?.screenTimeSec ?: 0,
                hasData = metric?.hasObservedData == true,
                isToday = day == date,
            )
        }
        val withData = metrics.filter { it.hasObservedData && it.date.isBefore(date) }
        val averageScreen = if (withData.isEmpty()) 0 else (withData.sumOf { it.screenTimeSec } / withData.size / 60).toInt()
        val averageLeisure = if (withData.isEmpty()) 0 else (withData.sumOf { it.leisureSec } / withData.size / 60).toInt()
        val baseline = progressBaseline(firstDays, date)
        val currentWeek = isoWeekOf(date)
        return ProgressUiState(
            days = days,
            averageScreenMin = averageScreen,
            baselineScreenMin = baseline?.screenMinutes,
            averageLeisureMin = averageLeisure,
            baselineLeisureMin = baseline?.leisureMinutes,
            daysWithData = withData.size,
            hasLeisure = settings.leisurePackagesOn(date).isNotEmpty(),
            access = accessStatus,
            latestReview = reviews.sortedByDescending { it.savedAt }.firstOrNull { it.isoWeek == currentWeek }
                ?.let { WeeklyReviewUi(it.achievement, it.pattern, it.experiment) },
            reviewWeekLabel = "${mondayOf(date).format(DateTimeFormatter.ofPattern("d MMM", locale))} – " +
                date.format(DateTimeFormatter.ofPattern("d MMM", locale)),
        )
    }

    private fun PauseOutcomeSummary.toUi(apps: List<AppConfig>): PauseOutcomesUi = PauseOutcomesUi(
        pauses = total.pauses,
        closed = total.closed,
        left = total.left,
        reopenedSoon = total.reopenedSoon,
        apps = byPackage.entries
            .filter { it.value.pauses > 0 }
            .sortedByDescending { it.value.pauses }
            .take(MAX_OUTCOME_APPS)
            .map { (packageName, counts) ->
                PauseAppOutcomeUi(
                    label = apps.firstOrNull { it.packageName == packageName }?.label
                        ?: LeisureApps.labelFor(packageName)
                        ?: packageName,
                    pauses = counts.pauses,
                    closed = counts.closed,
                )
            },
    )

    private fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun isoWeekOf(date: LocalDate): String {
        val year = date.get(IsoFields.WEEK_BASED_YEAR)
        val week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        return "$year-W${week.toString().padStart(2, '0')}"
    }

    private companion object {
        const val MAX_OUTCOME_APPS = 5
        const val COMPLETE_DAYS = 7L
    }
}
