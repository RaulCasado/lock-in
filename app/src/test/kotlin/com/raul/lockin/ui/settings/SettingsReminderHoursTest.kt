package com.raul.lockin.ui.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeDataMaintenanceRepository
import com.raul.lockin.testing.FakeExportRepository
import com.raul.lockin.testing.FakeFileExporter
import com.raul.lockin.testing.FakeImportStateStore
import com.raul.lockin.testing.FakeLocaleProvider
import com.raul.lockin.testing.FakeSetupChecker
import com.raul.lockin.testing.MainDispatcherRule
import com.raul.lockin.work.ReminderScheduler
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsReminderHoursTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `apagar el aviso diario reprograma solo el diario`() = runTest(dispatcher) {
        val h = harness()

        h.viewModel.updateReminder(false) { it.copy(dailyReminderEnabled = false) }
        advanceUntilIdle()

        assertThat(h.config.current.settings.dailyReminderEnabled).isFalse()
        assertThat(h.config.current.settings.weeklyReminderEnabled).isTrue()
        assertThat(h.config.current.settings.notificationsEnabled).isTrue()
        assertThat(h.reminders.daily.size).isEqualTo(1)
        assertThat(h.reminders.daily.single().dailyReminderEnabled).isFalse()
        assertThat(h.reminders.weekly).isEmpty()
    }

    @Test
    fun `cambiar la revision semanal reprograma solo la semanal`() = runTest(dispatcher) {
        val h = harness()

        h.viewModel.updateReminder(true) { it.copy(weeklyReminderDay = DayOfWeek.MONDAY, weeklyReminderTime = LocalTime.of(9, 0)) }
        advanceUntilIdle()

        assertThat(h.config.current.settings.weeklyReminderDay).isEqualTo(DayOfWeek.MONDAY)
        assertThat(h.config.current.settings.weeklyReminderTime).isEqualTo(LocalTime.of(9, 0))
        assertThat(h.reminders.weekly.size).isEqualTo(1)
        assertThat(h.reminders.weekly.single().weeklyReminderDay).isEqualTo(DayOfWeek.MONDAY)
        assertThat(h.reminders.daily).isEmpty()
    }

    @Test
    fun `cambiar tus horas se guarda al momento sin tocar metas ni avisos`() = runTest(dispatcher) {
        val h = harness()
        val goals = DailyGoals(unlocksMax = 60, blocksMin = 2)

        h.viewModel.updateSettings {
            it.copy(
                goals = goals,
                preSleepWindowStart = LocalTime.of(8, 0),
                preSleepWindowEnd = LocalTime.of(16, 0),
                screenFreeStartHour = 10,
                screenFreeEndHour = 22,
            )
        }
        advanceUntilIdle()

        val settings = h.config.current.settings
        assertThat(settings.preSleepWindowStart).isEqualTo(LocalTime.of(8, 0))
        assertThat(settings.preSleepWindowEnd).isEqualTo(LocalTime.of(16, 0))
        assertThat(settings.screenFreeStartHour).isEqualTo(10)
        assertThat(settings.screenFreeEndHour).isEqualTo(22)
        assertThat(settings.goals).isEqualTo(goals)
        assertThat(h.reminders.daily).isEmpty()
        assertThat(h.reminders.weekly).isEmpty()
    }

    @Test
    fun `el estado de ajustes lleva los avisos y las horas`() = runTest(dispatcher) {
        val h = harness()
        h.config.updateSettings {
            it.copy(
                dailyReminderEnabled = false,
                weeklyReminderDay = DayOfWeek.TUESDAY,
                preSleepWindowStart = LocalTime.of(22, 0),
                preSleepWindowEnd = LocalTime.of(7, 0),
            )
        }

        h.viewModel.state.test {
            var state = awaitItem()
            while (state.settings.preSleepWindowStart.hour != 22) state = awaitItem()
            assertThat(state.settings.dailyReminderEnabled).isFalse()
            assertThat(state.settings.weeklyReminderDay).isEqualTo(DayOfWeek.TUESDAY)
            assertThat(state.settings.preSleepWindowEnd).isEqualTo(LocalTime.of(7, 0))
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun harness(): Harness {
        val clock = FakeClock(zone = ZoneId.of("Europe/Madrid")).also { it.set(LocalDateTime.of(2026, 11, 14, 9, 0)) }
        val config = FakeConfigRepository()
        val reminders = RecordingScheduler()
        val viewModel = SettingsViewModel(
            configRepository = config,
            setupChecker = FakeSetupChecker(),
            heartbeat = AccessibilityHeartbeat(),
            importStateStore = FakeImportStateStore(Instant.parse("2026-11-14T08:05:00Z")),
            importStatusStore = ImportStatusStore(),
            exportRepository = FakeExportRepository(),
            fileExporter = FakeFileExporter(),
            maintenanceRepository = FakeDataMaintenanceRepository(),
            clock = clock,
            localeProvider = FakeLocaleProvider(Locale.forLanguageTag("es-ES")),
            reminderScheduler = reminders,
            ioDispatcher = dispatcher,
        )
        return Harness(config, reminders, viewModel)
    }

    private data class Harness(
        val config: FakeConfigRepository,
        val reminders: RecordingScheduler,
        val viewModel: SettingsViewModel,
    )

    private class RecordingScheduler : ReminderScheduler {
        val daily = mutableListOf<AppSettings>()
        val weekly = mutableListOf<AppSettings>()

        override fun schedulePeriodic() = Unit

        override fun reschedule(settings: AppSettings, weekly: Boolean) {
            if (weekly) this.weekly += settings else daily += settings
        }
    }
}
