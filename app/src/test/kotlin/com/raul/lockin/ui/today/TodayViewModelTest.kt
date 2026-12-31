package com.raul.lockin.ui.today

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.importer.ImportResult
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.checkin.CheckInValidator
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.metrics.AppUsage
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.platform.apps.AppInfoProvider
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import com.raul.lockin.testing.FakeAppInfoProvider
import com.raul.lockin.testing.FakeCheckInRepository
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeImportStateStore
import com.raul.lockin.testing.FakeLocaleProvider
import com.raul.lockin.testing.FakeMetricsRepository
import com.raul.lockin.testing.FakeModeStateStore
import com.raul.lockin.testing.FakeSetupChecker
import com.raul.lockin.testing.FakeUsageImporter
import com.raul.lockin.testing.MainDispatcherRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val zone = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.of(2026, 11, 14)

    @Test
    fun `without usage access the dashboard is honest and does not import`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.DENIED)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.PermissionMissing }
            assertThat(state.metrics).isEqualTo(TodayUiState.MetricsUi.PermissionMissing)
            assertThat(harness.importer.calls).isEqualTo(0)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `with data the dashboard shows all six metrics and the final goals`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            val metrics = state.metrics as TodayUiState.MetricsUi.Data

            assertThat(metrics.screenTimeSec).isEqualTo(7_200)
            assertThat(metrics.unlocks).isEqualTo(20)
            assertThat(metrics.leisureSec).isEqualTo(3_600)
            assertThat(metrics.firstHourSec).isEqualTo(600)
            assertThat(metrics.preSleepLeisureSec).isEqualTo(300)
            assertThat(metrics.screenFreeBlocks).isEqualTo(1)
            assertThat(state.checkInPrefill.date).isEqualTo(today)
            assertThat(state.checkInPrefill.screenTimeMin).isEqualTo(120)
            assertThat(state.goals).isEqualTo(DailyGoals())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sin meta de primera hora o noche solo propone marcado si hubo cero uso`() = runTest(dispatcher) {
        val used = harness(
            access = UsageAccessStatus.GRANTED,
            metrics = defaultMetrics().copy(firstHourSec = 60, preSleepLeisureSec = 1),
        )
        used.viewModel.state.test {
            used.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.checkInPrefill.firstHourClean).isFalse()
            assertThat(state.checkInPrefill.nightClean).isFalse()
            cancelAndIgnoreRemainingEvents()
        }

        val zero = harness(
            access = UsageAccessStatus.GRANTED,
            metrics = defaultMetrics().copy(firstHourSec = 0, preSleepLeisureSec = 0),
        )
        zero.viewModel.state.test {
            zero.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.checkInPrefill.firstHourClean).isTrue()
            assertThat(state.checkInPrefill.nightClean).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `con meta de primera hora y noche el prefill usa el limite elegido`() = runTest(dispatcher) {
        val over = harness(
            access = UsageAccessStatus.GRANTED,
            goals = DailyGoals(firstHourMinutesMax = 5, preSleepMinutesMax = 0),
            metrics = defaultMetrics().copy(firstHourSec = 600, preSleepLeisureSec = 60),
        )
        over.viewModel.state.test {
            over.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.checkInPrefill.firstHourClean).isFalse()
            assertThat(state.checkInPrefill.nightClean).isFalse()
            cancelAndIgnoreRemainingEvents()
        }

        val within = harness(
            access = UsageAccessStatus.GRANTED,
            goals = DailyGoals(firstHourMinutesMax = 5, preSleepMinutesMax = 0),
            metrics = defaultMetrics().copy(firstHourSec = 300, preSleepLeisureSec = 0),
        )
        within.viewModel.state.test {
            within.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.checkInPrefill.firstHourClean).isTrue()
            assertThat(state.checkInPrefill.nightClean).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `la meta nueva sale de ajustes al momento y no lanza importacion`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED)
        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            val imports = harness.importer.calls
            harness.viewModel.setGoal(MetricKind.UNLOCKS, 60)
            advanceUntilIdle()
            val state = awaitUntil { it.goals.unlocksMax == 60 }
            assertThat(state.goals).isEqualTo(DailyGoals(unlocksMax = 60))
            assertThat(harness.importer.calls).isEqualTo(imports)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cambiar lo que se cuenta guarda y lanza importacion`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED)
        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            val imports = harness.importer.calls
            harness.viewModel.setCounted(MetricKind.BLOCKS, 30)
            advanceUntilIdle()
            val state = awaitUntil { it.settings.screenFreeBlockMinutes == 30 }
            assertThat(state.settings.screenFreeBlockMinutes).isEqualTo(30)
            assertThat(harness.config.current.settings.screenFreeBlockMinutes).isEqualTo(30)
            assertThat(harness.importer.calls).isEqualTo(imports + 1)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `la media de siete dias ignora hoy y los dias sin datos`() = runTest(dispatcher) {
        val yesterday = today.minusDays(1)
        val twoDaysAgo = today.minusDays(2)
        val eightDaysAgo = today.minusDays(8)
        val harness = harness(
            access = UsageAccessStatus.GRANTED,
            extraMetrics = listOf(
                defaultMetrics(yesterday).copy(screenTimeSec = 7_200, unlocks = 20),
                defaultMetrics(twoDaysAgo).copy(screenTimeSec = 3_600, unlocks = 40),
                DailyMetrics(date = today.minusDays(3)),
                defaultMetrics(eightDaysAgo).copy(screenTimeSec = 99_999, unlocks = 999),
            ),
        )

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.weekMetrics.isNotEmpty() }
            val days = state.weekMetrics.filter { it.hasObservedData }
            assertThat(days.map { it.date }).containsExactly(twoDaysAgo, yesterday)
            assertThat(state.weekMetrics.map { it.date }).containsNoneOf(today, eightDaysAgo)
            assertThat(MetricKind.SCREEN.avg(days) / days.size).isEqualTo(90.0)
            assertThat(MetricKind.UNLOCKS.avg(days) / days.size).isEqualTo(30.0)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sin dias completos con datos no hay media`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.weekMetrics).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `granted access without events shows no data instead of zeros`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED, metrics = null)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.NoData }
            assertThat(state.metrics).isEqualTo(TodayUiState.MetricsUi.NoData)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saving a valid check-in persists it`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED)

        harness.viewModel.saveCheckIn(
            CheckInDraft(
                date = today,
                screenTimeMin = 90,
                unlocks = 12,
                leisureMin = 30,
                firstHourClean = true,
                nightClean = false,
                screenFreeBlock = true,
                note = "ok",
            ),
        )
        advanceUntilIdle()

        val saved = harness.checkIns.values[today]
        assertThat(saved).isNotNull()
        assertThat(saved!!.screenTimeMin).isEqualTo(90)
        assertThat(saved.note).isEqualTo("ok")
    }

    @Test
    fun `un registro abierto antes de medianoche se guarda en el dia en que se abrio`() = runTest(dispatcher) {
        val openedOn = LocalDate.of(2026, 11, 26)
        val openedAt = LocalDateTime.of(2026, 11, 26, 23, 58)
        val harness = harness(access = UsageAccessStatus.GRANTED, at = openedAt)

        harness.clock.set(LocalDateTime.of(2026, 11, 27, 0, 3))
        harness.viewModel.saveCheckIn(
            CheckInDraft(
                date = openedOn,
                screenTimeMin = 90,
                unlocks = 12,
                leisureMin = 30,
                firstHourClean = true,
                nightClean = false,
                screenFreeBlock = true,
            ),
        )
        advanceUntilIdle()

        assertThat(harness.checkIns.values.keys).containsExactly(openedOn)
        assertThat(harness.checkIns.values[openedOn]!!.screenTimeMin).isEqualTo(90)
        assertThat(harness.checkIns.values[LocalDate.of(2026, 11, 27)]).isNull()
    }

    @Test
    fun `un registro guardado sin cruzar medianoche se guarda en ese dia`() = runTest(dispatcher) {
        val day = LocalDate.of(2026, 11, 26)
        val harness = harness(
            access = UsageAccessStatus.GRANTED,
            at = LocalDateTime.of(2026, 11, 26, 23, 58),
        )

        harness.viewModel.saveCheckIn(
            CheckInDraft(
                date = day,
                screenTimeMin = 45,
                unlocks = 6,
                leisureMin = 10,
                firstHourClean = false,
                nightClean = true,
                screenFreeBlock = false,
            ),
        )
        advanceUntilIdle()

        assertThat(harness.checkIns.values.keys).containsExactly(day)
        assertThat(harness.checkIns.values[LocalDate.of(2026, 11, 27)]).isNull()
    }

    @Test
    fun `an invalid check-in is rejected with an event`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED)

        harness.viewModel.events.test {
            harness.viewModel.saveCheckIn(CheckInDraft(today, -1, 1, 1, true, true, true, ""))
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(TodayEvent.CheckInInvalid)
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(harness.checkIns.values).isEmpty()
    }

    @Test
    fun `top apps shows at most three apps with name and minutes`() = runTest(dispatcher) {
        val metrics = defaultMetrics().copy(
            appUsage = listOf(
                AppUsage("com.instagram.android", 3_600),
                AppUsage("com.preinstalled.search", 1_800),
                AppUsage("com.other.chat", 600),
                AppUsage("com.zhiliaoapp.musically", 300),
                AppUsage("com.too.short", 30),
            ),
        )
        val harness = harness(
            access = UsageAccessStatus.GRANTED,
            metrics = metrics,
            appInfoProvider = FakeAppInfoProvider(mapOf("com.preinstalled.search" to "Buscador")),
        )

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.topApps.map { it.label }).containsExactly("Instagram", "Buscador", "com.other.chat").inOrder()
            assertThat(state.topApps.map { it.minutes }).containsExactly(60, 30, 10).inOrder()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `without app usage top apps is empty`() = runTest(dispatcher) {
        val harness = harness(
            access = UsageAccessStatus.GRANTED,
            metrics = defaultMetrics().copy(appUsage = emptyList()),
        )

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.topApps).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `goals are the same before during and after the old plan`() = runTest(dispatcher) {
        val dates = listOf(
            LocalDateTime.of(2026, 11, 13, 9, 0),
            LocalDateTime.of(2026, 11, 25, 9, 0),
            LocalDateTime.of(2027, 6, 1, 9, 0),
        )
        dates.forEach { at ->
            val harness = harness(
                access = UsageAccessStatus.GRANTED,
                metrics = defaultMetrics(at.toLocalDate()),
                at = at,
            )
            harness.viewModel.state.test {
                harness.viewModel.refresh()
                advanceUntilIdle()
                val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }

                assertThat(state.goals).isEqualTo(DailyGoals())
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Test
    fun `refresh after midnight shows the new day and the same goals`() = runTest(dispatcher) {
        val day = LocalDate.of(2026, 11, 20)
        val nextDay = LocalDate.of(2026, 11, 21)
        val harness = harness(
            access = UsageAccessStatus.GRANTED,
            metrics = defaultMetrics(day).copy(screenTimeSec = 7_200, unlocks = 20),
            at = LocalDateTime.of(2026, 11, 20, 23, 59),
        )
        harness.metrics.set(nextDay, defaultMetrics(nextDay).copy(screenTimeSec = 10_800, unlocks = 33))

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val before = awaitUntil {
                it.todayLabel == "Viernes 20 nov" && (it.metrics as? TodayUiState.MetricsUi.Data)?.screenTimeSec == 7_200L
            }

            harness.clock.set(LocalDateTime.of(2026, 11, 21, 0, 1))
            harness.viewModel.refresh()
            advanceUntilIdle()
            val after = awaitUntil {
                it.todayLabel == "Sábado 21 nov" && (it.metrics as? TodayUiState.MetricsUi.Data)?.screenTimeSec == 10_800L
            }

            assertThat((before.metrics as TodayUiState.MetricsUi.Data).unlocks).isEqualTo(20)
            assertThat((after.metrics as TodayUiState.MetricsUi.Data).unlocks).isEqualTo(33)
            assertThat(before.goals).isEqualTo(DailyGoals())
            assertThat(after.goals).isEqualTo(DailyGoals())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an import failure is visible as a banner state`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val ok = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(ok.importError).isFalse()

            harness.status.report(ImportResult.Failed("io"), harness.clock.now())
            advanceUntilIdle()
            val failed = awaitUntil { it.importError }
            assertThat(failed.importError).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `last import label is shown in the sync state`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED, metrics = null)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.NoData }
            assertThat(state.lastSyncLabel).isEqualTo("09:05")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sin apps de ocio hoy no hay fila de ocio`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED, settings = AppSettings(leisurePackages = emptyList()))

        harness.viewModel.state.test {
            val state = awaitItem()
            assertThat(state.hasLeisure).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `el limite de ocio de hoy sale de ajustes y cambia solo`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED, leisureBudgetMinutes = 240)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val initial = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(initial.leisureBudgetMinutes).isEqualTo(240)

            harness.config.updateSettings { it.copy(leisureBudgetMinutes = 180) }
            advanceUntilIdle()
            val updated = awaitUntil { it.leisureBudgetMinutes == 180 }
            assertThat(updated.leisureBudgetMinutes).isEqualTo(180)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `el limite pendiente no cambia hoy hasta que llega`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED, leisureBudgetMinutes = 240)
        harness.config.setWanted(
            harness.config.current.copy(settings = harness.config.current.settings.copy(leisureBudgetMinutes = null)),
            Instant.parse("2026-11-15T09:00:00Z"),
        )

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.leisureBudgetMinutes).isEqualTo(240)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `english locale formats labels`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.GRANTED, localeTag = "en-US")

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.metrics is TodayUiState.MetricsUi.Data }
            assertThat(state.todayLabel).isEqualTo("Saturday 14 Nov")
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun harness(
        access: UsageAccessStatus,
        metrics: DailyMetrics? = defaultMetrics(),
        at: LocalDateTime = LocalDateTime.of(2026, 11, 14, 9, 0),
        localeTag: String = "es-ES",
        appInfoProvider: AppInfoProvider = FakeAppInfoProvider(),
        leisureBudgetMinutes: Int? = null,
        goals: DailyGoals = DailyGoals(),
        extraMetrics: List<DailyMetrics> = emptyList(),
        settings: AppSettings = AppSettings(
            leisurePackages = com.raul.lockin.core.model.config.LeisureApps.defaultPackages,
            leisureBudgetMinutes = leisureBudgetMinutes,
            goals = goals,
        ),
    ): Harness {
        val clock = FakeClock(zone = zone).also { it.set(at) }
        val setup = FakeSetupChecker(
            SetupSnapshot(
                usageAccess = access,
                hasRecentUsageData = access == UsageAccessStatus.GRANTED,
                notificationsGranted = true,
                accessibility = com.raul.lockin.core.model.protection.AccessibilityState.DISABLED,
                batteryUnrestricted = false,
            ),
        )
        val metricsRepository = FakeMetricsRepository(
            (if (metrics == null) emptyMap() else mapOf(metrics.date to metrics)) +
                extraMetrics.associateBy { it.date },
        )
        val checkIns = FakeCheckInRepository(clock, CheckInValidator())
        val importState = FakeImportStateStore(Instant.parse("2026-11-14T08:05:00Z"))
        val importer = FakeUsageImporter().apply {
            result = ImportResult.Success(5, 2, 1, Instant.EPOCH, Instant.EPOCH)
        }
        val status = ImportStatusStore()
        val config = FakeConfigRepository(
            LockInConfig(
                settings = settings,
                messages = DefaultMessages.all,
            ),
        )
        val viewModel = TodayViewModel(
            metricsRepository = metricsRepository,
            configRepository = config,
            checkInRepository = checkIns,
            importStateStore = importState,
            setupChecker = setup,
            importer = importer,
            importStatusStore = status,
            appInfoProvider = appInfoProvider,
            clock = clock,
            localeProvider = FakeLocaleProvider(Locale.forLanguageTag(localeTag)),
            ioDispatcher = dispatcher,
            modeStateStore = FakeModeStateStore(),
        )
        return Harness(clock, setup, metricsRepository, checkIns, importState, importer, status, config, viewModel)
    }

    private fun defaultMetrics(date: LocalDate = today): DailyMetrics = DailyMetrics(
        date = date,
        screenTimeSec = 7_200,
        unlocks = 20,
        leisureSec = 3_600,
        firstHourSec = 600,
        preSleepLeisureSec = 300,
        screenFreeBlocks = 1,
        coverageStart = Instant.parse("2026-11-14T07:00:00Z"),
        coverageEnd = Instant.parse("2026-11-14T20:00:00Z"),
    )

    private suspend fun <T> ReceiveTurbine<T>.awaitUntil(predicate: (T) -> Boolean): T {
        var item = awaitItem()
        while (!predicate(item)) item = awaitItem()
        return item
    }

    private data class Harness(
        val clock: FakeClock,
        val setup: FakeSetupChecker,
        val metrics: FakeMetricsRepository,
        val checkIns: FakeCheckInRepository,
        val importState: FakeImportStateStore,
        val importer: FakeUsageImporter,
        val status: ImportStatusStore,
        val config: FakeConfigRepository,
        val viewModel: TodayViewModel,
    )
}
