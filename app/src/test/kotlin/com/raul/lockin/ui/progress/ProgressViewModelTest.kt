package com.raul.lockin.ui.progress

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseEvent
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeLocaleProvider
import com.raul.lockin.testing.FakeMetricsRepository
import com.raul.lockin.testing.FakePauseEventRepository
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
class ProgressViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val zone = ZoneId.of("Europe/Madrid")

    @Test
    fun `sin apps de ocio no se muestra media de ocio`() = runTest(dispatcher) {
        val config = FakeConfigRepository(
            LockInConfig(
                settings = AppSettings(leisurePackages = emptyList()),
                messages = DefaultMessages.all,
            ),
        )
        val harness = harness(days = 8, config = config)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.daysWithData == 7 }

            assertThat(state.hasLeisure).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `seven days are charted and compared with the baseline`() = runTest(dispatcher) {
        val harness = harness(days = 8)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.daysWithData == 7 }

            assertThat(state.days).hasSize(7)
            assertThat(state.averageScreenMin).isEqualTo(240)
            assertThat(state.baselineScreenMin).isEqualTo(240)
            assertThat(state.averageLeisureMin).isEqualTo(90)
            assertThat(state.baselineLeisureMin).isEqualTo(90)
            assertThat(state.latestReview).isNotNull()
            assertThat(state.access).isEqualTo(UsageAccessStatus.GRANTED)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `seven observed days without a later day have no comparison`() = runTest(dispatcher) {
        val harness = harness(days = 7)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.daysWithData == 7 }

            assertThat(state.baselineScreenMin).isNull()
            assertThat(state.baselineLeisureMin).isNull()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the baseline averages the first seven observed days and ignores empty days and later days`() = runTest(dispatcher) {
        val harness = harness(
            metrics = mapOf(
                LocalDate.of(2026, 11, 14) to day(0, 999, 999),
                LocalDate.of(2026, 11, 13) to day(1, 500, 50),
                LocalDate.of(2026, 11, 12) to DailyMetrics(date = LocalDate.of(2026, 11, 12)),
                LocalDate.of(2026, 11, 11) to day(3, 160, 16),
                LocalDate.of(2026, 11, 10) to day(4, 150, 15),
                LocalDate.of(2026, 11, 9) to day(5, 140, 14),
                LocalDate.of(2026, 11, 8) to day(6, 130, 13),
                LocalDate.of(2026, 11, 7) to day(7, 120, 12),
                LocalDate.of(2026, 11, 6) to day(8, 110, 11),
                LocalDate.of(2026, 11, 5) to day(9, 100, 10),
            ),
        )

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.baselineScreenMin != null }

            assertThat(state.baselineScreenMin).isEqualTo(130)
            assertThat(state.baselineLeisureMin).isEqualTo(13)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting measurements makes the baseline start over`() = runTest(dispatcher) {
        val harness = harness(days = 8)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            assertThat(awaitUntil { it.baselineScreenMin != null }.baselineScreenMin).isEqualTo(240)

            harness.metrics.clear()
            advanceUntilIdle()
            val cleared = awaitUntil { it.daysWithData == 0 && it.baselineScreenMin == null }

            assertThat(cleared.baselineScreenMin).isNull()
            assertThat(cleared.baselineLeisureMin).isNull()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `today is charted with the same figure as the Today screen but stays out of the average`() = runTest(dispatcher) {
        val harness = harness(todayScreenSec = 600)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.daysWithData == 7 }

            assertThat(state.days.last().screenTimeSec).isEqualTo(600)
            assertThat(state.days.last().isToday).isTrue()
            assertThat(state.averageScreenMin).isEqualTo(240)
            assertThat(state.averageLeisureMin).isEqualTo(90)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `missing complete days are counted for the missing line`() = runTest(dispatcher) {
        val harness = harness(days = 3)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.daysWithData == 3 }
            assertThat(state.missingDays).isEqualTo(4)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a complete review is saved`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.saveReview("Dormí mejor", "Scroll a las 22:00", "Móvil fuera de la cama")
        advanceUntilIdle()

        val saved = harness.config.current.weeklyReviews
        assertThat(saved).hasSize(1)
        assertThat(saved.single().achievement).isEqualTo("Dormí mejor")
    }

    @Test
    fun `an incomplete review is rejected`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.events.test {
            harness.viewModel.saveReview("", "algo", "otra cosa")
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(ProgressEvent.ReviewInvalid)
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(harness.config.current.weeklyReviews).hasSize(1)
    }

    @Test
    fun `an import failure is visible as a banner state`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            awaitUntil { it.daysWithData == 7 }

            harness.status.report(com.raul.lockin.core.data.importer.ImportResult.Failed("io"), harness.clock.now())
            advanceUntilIdle()
            assertThat(awaitUntil { it.importError }.importError).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `denied access is exposed to the screen`() = runTest(dispatcher) {
        val harness = harness(access = UsageAccessStatus.DENIED)

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            val state = awaitUntil { it.access == UsageAccessStatus.DENIED }
            assertThat(state.access).isEqualTo(UsageAccessStatus.DENIED)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun harness(
        days: Int = 7,
        todayScreenSec: Long = 4 * 3_600L,
        access: UsageAccessStatus = UsageAccessStatus.GRANTED,
        pauseEvents: (FakeClock) -> List<PauseEvent> = { emptyList() },
        metrics: Map<LocalDate, DailyMetrics>? = null,
        config: FakeConfigRepository? = null,
    ): Harness {
        val clock = FakeClock(zone = zone).also { it.set(LocalDateTime.of(2026, 11, 14, 9, 0)) }
        val pauseEvents = pauseEvents(clock)
        val metrics = metrics ?: (0..days).associate { daysAgo ->
            val date = clock.today().minusDays(daysAgo.toLong())
            date to DailyMetrics(
                date = date,
                screenTimeSec = if (daysAgo == 0) todayScreenSec else 4 * 3_600L,
                unlocks = 30,
                leisureSec = if (daysAgo == 0) todayScreenSec / 2 else 90 * 60L,
                firstHourSec = 600,
                preSleepLeisureSec = 300,
                screenFreeBlocks = 1,
                coverageStart = clock.now().minusSeconds(3_600),
                coverageEnd = clock.now(),
            )
        }
        val metricsRepository = FakeMetricsRepository(metrics)
        val config = config ?: FakeConfigRepository(
            LockInConfig(
                settings = AppSettings(leisurePackages = com.raul.lockin.core.model.config.LeisureApps.defaultPackages),
                messages = DefaultMessages.all,
                weeklyReviews = listOf(
                    com.raul.lockin.core.model.review.WeeklyReview(
                        isoWeek = "2026-W46",
                        weekStart = clock.today().minusDays(5),
                        achievement = "Caminé",
                        pattern = "Noche",
                        experiment = "Cargar fuera",
                        savedAt = clock.now(),
                    ),
                ),
            ),
        )
        val setup = FakeSetupChecker(
            SetupSnapshot(
                usageAccess = access,
                hasRecentUsageData = access == UsageAccessStatus.GRANTED,
                notificationsGranted = true,
                accessibility = com.raul.lockin.core.model.protection.AccessibilityState.DISABLED,
                batteryUnrestricted = false,
            ),
        )
        val status = ImportStatusStore()
        val viewModel = ProgressViewModel(
            metricsRepository = metricsRepository,
            pauseEventRepository = FakePauseEventRepository(pauseEvents),
            configRepository = config,
            setupChecker = setup,
            importer = FakeUsageImporter(),
            importStatusStore = status,
            clock = clock,
            localeProvider = FakeLocaleProvider(Locale.forLanguageTag("es-ES")),
            ioDispatcher = dispatcher,
        )
        return Harness(clock, config, status, metricsRepository, viewModel)
    }

    private fun day(daysAgo: Long, screenMin: Int, leisureMin: Int) = DailyMetrics(
        date = LocalDate.of(2026, 11, 14).minusDays(daysAgo),
        screenTimeSec = screenMin * 60L,
        leisureSec = leisureMin * 60L,
    )

    @Test
    fun `pause outcomes of the last seven days are summarised per app`() = runTest(dispatcher) {
        val harness = harness(
            pauseEvents = { clock ->
                val now = clock.now()
                listOf(
                    // Eight days ago: outside the window.
                    pause(now.minusSeconds(8 * 86_400L), PauseAction.SHOWN),
                    pause(now.minusSeconds(8 * 86_400L - 20), PauseAction.EXITED),
                    pause(now.minusSeconds(3_600), PauseAction.SHOWN),
                    pause(now.minusSeconds(3_580), PauseAction.EXITED),
                    pause(now.minusSeconds(3_500), PauseAction.SHOWN),
                    pause(now.minusSeconds(3_480), PauseAction.CONTINUED),
                    pause(now.minusSeconds(3_479), PauseAction.SHOWN),
                    pause(now.minusSeconds(3_470), PauseAction.SESSION_STARTED),
                )
            },
        )

        harness.viewModel.state.test {
            advanceUntilIdle()
            val outcomes = awaitUntil { it.pauseOutcomes.pauses > 0 }.pauseOutcomes

            assertThat(outcomes.pauses).isEqualTo(2)
            assertThat(outcomes.closed).isEqualTo(1)
            assertThat(outcomes.left).isEqualTo(0)
            assertThat(outcomes.reopenedSoon).isEqualTo(1)
            assertThat(outcomes.apps.single().label).isEqualTo("com.example.juego")
            assertThat(outcomes.apps.single().closed).isEqualTo(1)
            assertThat(outcomes.apps.single().pauses).isEqualTo(2)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `leaving without choosing counts apart and never as a close`() = runTest(dispatcher) {
        val harness = harness(
            pauseEvents = { clock ->
                val now = clock.now()
                listOf(
                    pause(now.minusSeconds(1_000), PauseAction.SHOWN),
                    pause(now.minusSeconds(980), PauseAction.EXITED),
                    pause(now.minusSeconds(500), PauseAction.SHOWN),
                    pause(now.minusSeconds(490), PauseAction.CANCELLED),
                )
            },
        )

        harness.viewModel.state.test {
            advanceUntilIdle()
            val outcomes = awaitUntil { it.pauseOutcomes.pauses == 2 }.pauseOutcomes

            assertThat(outcomes.closed).isEqualTo(1)
            assertThat(outcomes.left).isEqualTo(1)
            assertThat(outcomes.apps.single().closed).isEqualTo(1)
            assertThat(outcomes.apps.single().pauses).isEqualTo(2)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun pause(at: Instant, action: PauseAction) = PauseEvent(
        timestamp = at,
        packageName = "com.example.juego",
        surface = null,
        reason = PauseReason.APP_OPEN,
        action = action,
        durationSec = 0,
    )

    private suspend fun <T> ReceiveTurbine<T>.awaitUntil(predicate: (T) -> Boolean): T {
        var item = awaitItem()
        while (!predicate(item)) item = awaitItem()
        return item
    }

    private data class Harness(
        val clock: FakeClock,
        val config: FakeConfigRepository,
        val status: ImportStatusStore,
        val metrics: FakeMetricsRepository,
        val viewModel: ProgressViewModel,
    )
}
