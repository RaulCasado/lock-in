package com.raul.lockin.ui.today

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.checkin.CheckInValidator
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.domain.mode.NightRecord
import com.raul.lockin.core.domain.mode.active
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.messages.DefaultMessages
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
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodayModeTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val zone = ZoneId.of("Europe/Madrid")

    @Test
    fun `me voy a dormir guarda duraciones y pasa a dormido solo al llegar la hora`() = runTest(dispatcher) {
        val h = harness(at = LocalDateTime.of(2026, 11, 14, 23, 0))
        collect(h)
        advanceUntilIdle()

        h.viewModel.startNight(beforeMinutes = 30, firstHourMinutes = 90)
        runCurrent()
        var state = h.viewModel.state.value
        assertThat(state.mode!!.phase).isEqualTo(ModePhase.BEFORE_SLEEP)
        assertThat(state.mode!!.endsAt).isEqualTo(Instant.parse("2026-11-14T22:30:00Z"))
        assertThat(h.config.current.settings.beforeSleepMinutes).isEqualTo(30)
        assertThat(h.config.current.settings.firstHourMinutes).isEqualTo(90)

        h.clock.advanceBy(Duration.ofMinutes(30))
        advanceTimeBy(1_001)
        runCurrent()
        state = h.viewModel.state.value
        assertThat(state.mode!!.phase).isEqualTo(ModePhase.SLEEPING)
        assertThat(state.mode!!.startedAt).isEqualTo(Instant.parse("2026-11-14T22:30:00Z"))
    }

    @Test
    fun `despertar tras medianoche apunta la noche en el dia nuevo y arranca la primera hora`() = runTest(dispatcher) {
        val h = harness(at = LocalDateTime.of(2026, 11, 14, 23, 30))
        collect(h)
        advanceUntilIdle()
        h.viewModel.startNight(0, 60)
        runCurrent()
        h.clock.set(LocalDateTime.of(2026, 11, 15, 7, 20))
        h.viewModel.onMode(ModeAction.WAKE)
        runCurrent()

        val saved = h.modes.value
        assertThat(saved.nights).containsExactly(
            NightRecord(
                date = LocalDate.of(2026, 11, 15),
                asleepAt = Instant.parse("2026-11-14T22:30:00Z"),
                wokeAt = Instant.parse("2026-11-15T06:20:00Z"),
            ),
        )
        val mode = h.viewModel.state.value.mode!!
        assertThat(mode.phase).isEqualTo(ModePhase.FIRST_HOUR)
        assertThat(mode.endsAt).isEqualTo(Instant.parse("2026-11-15T07:20:00Z"))
        assertThat(h.importer.calls).isEqualTo(1)
    }

    @Test
    fun `concentrarme siete minutos sin fin no termina solo y terminar lo apaga al momento`() = runTest(dispatcher) {
        val h = harness(at = LocalDateTime.of(2026, 11, 14, 9, 0))
        collect(h)
        advanceUntilIdle()

        h.viewModel.startFocus(minutes = 0)
        runCurrent()
        assertThat(h.config.current.settings.focusMinutes).isEqualTo(0)
        val mode = h.viewModel.state.value.mode!!
        assertThat(mode.phase).isEqualTo(ModePhase.FOCUS)
        assertThat(mode.endsAt).isNull()

        h.clock.advanceBy(Duration.ofHours(5))
        advanceTimeBy(1_001)
        runCurrent()
        assertThat(h.viewModel.state.value.mode).isNotNull()

        h.viewModel.onMode(ModeAction.FINISH)
        runCurrent()
        assertThat(h.modes.value.active(h.clock.now())).isNull()
        assertThat(h.modes.value.nights).isEmpty()
    }

    @Test
    fun `salir antes dura treinta segundos enteros y al irse reinicia la cuenta`() = runTest(dispatcher) {
        val h = harness(at = LocalDateTime.of(2026, 11, 14, 9, 0))
        collect(h)
        advanceUntilIdle()
        h.viewModel.startFocus(50)
        runCurrent()

        h.viewModel.onMode(ModeAction.EXIT)
        runCurrent()
        assertThat(h.viewModel.state.value.exitRemaining).isEqualTo(30)
        advanceTimeBy(10_000)
        runCurrent()
        assertThat(h.viewModel.state.value.exitRemaining).isEqualTo(20)
        assertThat(h.viewModel.state.value.mode).isNotNull()

        h.viewModel.onAppLifecycle(false)
        runCurrent()
        assertThat(h.viewModel.state.value.exitRemaining).isEqualTo(30)
        advanceTimeBy(5_000)
        runCurrent()
        assertThat(h.viewModel.state.value.exitRemaining).isEqualTo(30)
        assertThat(h.viewModel.state.value.mode).isNotNull()

        h.viewModel.onAppLifecycle(true)
        runCurrent()
        advanceTimeBy(29_000)
        runCurrent()
        assertThat(h.viewModel.state.value.mode).isNotNull()
        assertThat(h.viewModel.state.value.exitRemaining).isEqualTo(1)
        advanceTimeBy(1_000)
        runCurrent()
        assertThat(h.viewModel.state.value.mode).isNull()
        assertThat(h.viewModel.state.value.exitRemaining).isNull()
    }

    @Test
    fun `me quedo cancela salir antes sin apagar el modo`() = runTest(dispatcher) {
        val h = harness(at = LocalDateTime.of(2026, 11, 14, 9, 0))
        collect(h)
        advanceUntilIdle()
        h.viewModel.startFocus(50)
        runCurrent()
        h.viewModel.onMode(ModeAction.EXIT)
        advanceTimeBy(5_000)
        runCurrent()

        h.viewModel.onMode(ModeAction.STAY)
        advanceTimeBy(40_000)
        runCurrent()

        assertThat(h.viewModel.state.value.exitRemaining).isNull()
        assertThat(h.viewModel.state.value.mode).isNotNull()
    }

    @Test
    fun `la pregunta tambien sale en la pantalla del modo a las tres horas`() = runTest(dispatcher) {
        val h = harness(at = LocalDateTime.of(2026, 11, 14, 23, 0))
        collect(h)
        advanceUntilIdle()
        h.viewModel.startNight(0, 60)
        runCurrent()
        assertThat(h.viewModel.state.value.modeQuestion).isFalse()

        h.clock.set(LocalDateTime.of(2026, 11, 15, 1, 59))
        advanceTimeBy(1_001)
        runCurrent()
        assertThat(h.viewModel.state.value.modeQuestion).isFalse()

        h.clock.set(LocalDateTime.of(2026, 11, 15, 2, 0))
        advanceTimeBy(1_001)
        runCurrent()
        assertThat(h.viewModel.state.value.modeQuestion).isTrue()

        h.viewModel.onMode(ModeAction.NO)
        runCurrent()
        assertThat(h.viewModel.state.value.modeQuestion).isFalse()
        h.clock.advanceBy(Duration.ofMinutes(29))
        advanceTimeBy(1_001)
        runCurrent()
        assertThat(h.viewModel.state.value.modeQuestion).isFalse()
        h.clock.advanceBy(Duration.ofMinutes(1))
        advanceTimeBy(1_001)
        runCurrent()
        assertThat(h.viewModel.state.value.modeQuestion).isTrue()

        h.viewModel.onMode(ModeAction.YES)
        runCurrent()
        assertThat(h.modes.value.phase).isEqualTo(ModePhase.FIRST_HOUR)
        assertThat(h.modes.value.nights).hasSize(1)
    }

    @Test
    fun `si la noche acaba sola al despertar no se queda bloqueado`() = runTest(dispatcher) {
        val h = harness(at = LocalDateTime.of(2026, 11, 14, 23, 0))
        collect(h)
        advanceUntilIdle()
        h.viewModel.startNight(0, 60)
        runCurrent()
        h.clock.set(LocalDateTime.of(2026, 11, 15, 15, 0))
        advanceTimeBy(1_001)
        runCurrent()
        assertThat(h.viewModel.state.value.mode).isNull()
        assertThat(h.modes.value.nights).isEmpty()
    }

    private fun TestScope.harness(at: LocalDateTime): Harness {
        val clock = FakeClock(zone = zone).also { it.set(at) }
        val config = FakeConfigRepository(
            LockInConfig(settings = AppSettings(leisurePackages = emptyList()), messages = DefaultMessages.all),
        )
        val modes = FakeModeStateStore()
        val importer = FakeUsageImporter().apply {
            result = com.raul.lockin.core.data.importer.ImportResult.Success(0, 0, 0, Instant.EPOCH, Instant.EPOCH)
        }
        val viewModel = TodayViewModel(
            metricsRepository = FakeMetricsRepository(emptyMap()),
            configRepository = config,
            checkInRepository = FakeCheckInRepository(clock, CheckInValidator()),
            importStateStore = FakeImportStateStore(),
            setupChecker = FakeSetupChecker(
                SetupSnapshot(
                    UsageAccessStatus.GRANTED,
                    true,
                    true,
                    com.raul.lockin.core.model.protection.AccessibilityState.DISABLED,
                    false,
                ),
            ),
            importer = importer,
            importStatusStore = ImportStatusStore(),
            appInfoProvider = FakeAppInfoProvider(),
            clock = clock,
            localeProvider = FakeLocaleProvider(Locale.forLanguageTag("es-ES")),
            ioDispatcher = dispatcher,
            modeStateStore = modes,
        )
        return Harness(clock, config, modes, importer, viewModel)
    }

    private fun TestScope.collect(harness: Harness): kotlinx.coroutines.Job = backgroundScope.launch { harness.viewModel.state.collect { } }

    private data class Harness(
        val clock: FakeClock,
        val config: FakeConfigRepository,
        val modes: FakeModeStateStore,
        val importer: FakeUsageImporter,
        val viewModel: TodayViewModel,
    )
}
