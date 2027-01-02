package com.raul.lockin.ui.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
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
import java.time.Instant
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
class SettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val zone = ZoneId.of("Europe/Madrid")
    private val locale = FakeLocaleProvider()

    @Test
    fun `refresh exposes the real permission state`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            var state = awaitItem()
            while (state.setup == null) state = awaitItem()
            assertThat(state.setup!!.usageAccess).isEqualTo(UsageAccessStatus.GRANTED)
            assertThat(state.lastImportLabel).isEqualTo("14 nov 09:05")
            locale.set(Locale.ENGLISH)
            harness.viewModel.refresh()
            assertThat(awaitItem().lastImportLabel).isEqualTo("14 Nov 09:05")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `theme change is persisted through the config repository`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.setTheme(ThemeMode.DARK)
        advanceUntilIdle()

        assertThat(harness.config.current.settings.themeMode).isEqualTo(ThemeMode.DARK)
    }

    @Test
    fun `csv export writes the selected document`() = runTest(dispatcher) {
        val harness = harness()
        harness.exports.csv = "date,screen_time_min\n2026-11-14,120.0\n"

        harness.viewModel.exportCsv("content://export.csv")
        advanceUntilIdle()

        assertThat(harness.files.writes).hasSize(1)
        assertThat(harness.files.writes.single().uri).isEqualTo("content://export.csv")
        assertThat(harness.files.writes.single().mimeType).isEqualTo("text/csv")
        assertThat(harness.files.writes.single().text).contains("screen_time_min")
    }

    @Test
    fun `json export writes json`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.exportJson("content://export.json")
        advanceUntilIdle()

        assertThat(harness.files.writes.single().mimeType).isEqualTo("application/json")
    }

    @Test
    fun `a failed export emits an error event`() = runTest(dispatcher) {
        val harness = harness()
        harness.files.success = false

        harness.viewModel.events.test {
            harness.viewModel.exportCsv("content://export.csv")
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(SettingsEvent.ExportError)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `delete measurements calls the maintenance repository`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.deleteMeasurements()
        advanceUntilIdle()

        assertThat(harness.maintenance.deletes).isEqualTo(1)
    }

    @Test
    fun `deleting measurements clears the import failure banner`() = runTest(dispatcher) {
        val harness = harness()
        harness.status.report(com.raul.lockin.core.data.importer.ImportResult.Failed("io"), harness.clock.now())

        harness.viewModel.deleteMeasurements()
        advanceUntilIdle()

        assertThat(harness.status.failure.value).isNull()
    }

    @Test
    fun `preset is persisted`() = runTest(dispatcher) {
        val harness = harness()
        harness.viewModel.refresh()
        advanceUntilIdle()

        harness.viewModel.setPreset(com.raul.lockin.core.model.config.Preset.STRICT)
        advanceUntilIdle()

        assertThat(harness.config.current.settings.preset)
            .isEqualTo(com.raul.lockin.core.model.config.Preset.STRICT)
        assertThat(harness.config.current.settings.strictness)
            .isEqualTo(com.raul.lockin.core.model.config.Strictness.STRICT)
        assertThat(harness.config.current.appConfigs.first().pauseSeconds).isEqualTo(20)
    }

    @Test
    fun `an import failure is visible in settings`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            var state = awaitItem()
            while (state.setup == null) state = awaitItem()
            assertThat(state.importError).isFalse()

            harness.status.report(com.raul.lockin.core.data.importer.ImportResult.Failed("io"), harness.clock.now())
            advanceUntilIdle()
            state = awaitItem()
            while (!state.importError) state = awaitItem()
            assertThat(state.importError).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `export file name is deterministic`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.state.test {
            harness.viewModel.refresh()
            advanceUntilIdle()
            var state = awaitItem()
            while (state.setup == null) state = awaitItem()
            assertThat(state.exportFileName).isEqualTo("lockin-export-2026-11-14")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `la fila de intensidad ensena lo deseado y cuando llega`() = runTest(dispatcher) {
        val harness = harness()
        harness.config.setPreset(Preset.STRICT)
        val desired = harness.config.current.copy(
            settings = harness.config.current.settings.copy(preset = Preset.SOFT, strictness = Strictness.SOFT),
        )
        harness.config.setWanted(desired, Instant.parse("2026-11-15T09:00:00Z"))

        harness.viewModel.state.test {
            var state = awaitItem()
            while (!state.presetPending) state = awaitItem()
            assertThat(state.preset).isEqualTo(Preset.SOFT)
            assertThat(state.presetPending).isTrue()
            assertThat(state.pending).isEqualTo(PendingTiming(PendingWhen.TOMORROW, "10:00"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `volver al valor vigente devuelve la fila a lo normal`() = runTest(dispatcher) {
        val harness = harness()
        harness.config.setPreset(Preset.STRICT)
        val desired = harness.config.current.copy(
            settings = harness.config.current.settings.copy(preset = Preset.SOFT, strictness = Strictness.SOFT),
        )
        harness.config.setWanted(desired, Instant.parse("2026-11-15T09:00:00Z"))

        harness.viewModel.state.test {
            var state = awaitItem()
            while (!state.presetPending) state = awaitItem()
            harness.config.clearWanted()
            state = awaitItem()
            while (state.presetPending) state = awaitItem()
            assertThat(state.preset).isEqualTo(Preset.STRICT)
            assertThat(state.presetPending).isFalse()
            assertThat(state.pending).isEqualTo(null)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `el limite de ocio deseado y su aviso salen del estado`() = runTest(dispatcher) {
        val harness = harness()
        harness.config.updateSettings { it.copy(leisureBudgetMinutes = 180) }
        val desired = harness.config.current.copy(
            settings = harness.config.current.settings.copy(leisureBudgetMinutes = null),
        )
        harness.config.setWanted(desired, Instant.parse("2026-11-14T11:00:00Z"))

        harness.viewModel.state.test {
            var state = awaitItem()
            while (!state.leisurePending) state = awaitItem()
            assertThat(state.leisureBudgetMinutes).isNull()
            assertThat(state.pending).isEqualTo(PendingTiming(PendingWhen.TODAY, "12:00"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `el cierre del scroll deseado y su aviso salen del estado`() = runTest(dispatcher) {
        val harness = harness()
        harness.config.updateSettings { it.copy(scroll = ScrollClosure(enabled = true)) }
        val desired = harness.config.current.copy(
            settings = harness.config.current.settings.copy(scroll = ScrollClosure(enabled = true, minutes = 5)),
        )
        harness.config.setWanted(desired, Instant.parse("2026-11-15T09:00:00Z"))

        harness.viewModel.state.test {
            var state = awaitItem()
            while (!state.scrollPending) state = awaitItem()
            assertThat(state.scroll).isEqualTo(ScrollClosure(enabled = true, minutes = 5))
            assertThat(state.scrollPending).isTrue()
            assertThat(state.pending).isEqualTo(PendingTiming(PendingWhen.TOMORROW, "10:00"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cambiar el cierre del scroll desde ajustes se guarda`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.updateScroll { it.copy(enabled = true, minutes = 15, timesPerDay = null, opensHour = 8, closesHour = 22) }
        advanceUntilIdle()

        assertThat(harness.config.current.settings.scroll).isEqualTo(
            ScrollClosure(enabled = true, minutes = 15, timesPerDay = null, opensHour = 8, closesHour = 22),
        )
    }

    @Test
    fun `el estado de ajustes lleva las metas puestas`() = runTest(dispatcher) {
        val harness = harness()
        harness.config.updateSettings { it.copy(goals = DailyGoals(unlocksMax = 60, blocksMin = 2)) }

        harness.viewModel.state.test {
            var state = awaitItem()
            while (state.goals.unlocksMax != 60) state = awaitItem()
            assertThat(state.goals).isEqualTo(DailyGoals(unlocksMax = 60, blocksMin = 2))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `con hora automatica apagada el aviso espera a la hora automatica`() = runTest(dispatcher) {
        val harness = harness()
        harness.clock.automatic = false
        harness.clock.set(LocalDateTime.of(2026, 11, 15, 11, 0))
        harness.config.setPreset(Preset.STRICT)
        val desired = harness.config.current.copy(
            settings = harness.config.current.settings.copy(preset = Preset.SOFT, strictness = Strictness.SOFT),
        )
        harness.config.setWanted(desired, Instant.parse("2026-11-15T09:00:00Z"))

        harness.viewModel.state.test {
            var state = awaitItem()
            while (!state.presetPending) state = awaitItem()
            assertThat(state.pending).isEqualTo(PendingTiming(PendingWhen.AUTOMATIC, "10:00"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `los permisos se actualizan solos cuando android enciende la accesibilidad`() = runTest(dispatcher) {
        val harness = harness()
        harness.viewModel.refresh()

        harness.viewModel.state.test {
            var state = awaitItem()
            while (state.setup == null) state = awaitItem()
            assertThat(state.setup?.accessibility).isEqualTo(AccessibilityState.DISABLED)

            harness.setup.snapshot = harness.setup.snapshot.copy(accessibility = AccessibilityState.RUNNING)
            harness.heartbeat.onConnected()

            assertThat(awaitItem().setup?.accessibility).isEqualTo(AccessibilityState.RUNNING)
        }
    }

    private fun harness(): Harness {
        val clock = FakeClock(zone = zone).also { it.set(LocalDateTime.of(2026, 11, 14, 9, 0)) }
        val setup = FakeSetupChecker(
            SetupSnapshot(
                usageAccess = UsageAccessStatus.GRANTED,
                hasRecentUsageData = true,
                notificationsGranted = true,
                accessibility = AccessibilityState.DISABLED,
                batteryUnrestricted = false,
                writeSecureSettingsGranted = true,
            ),
        )
        val heartbeat = AccessibilityHeartbeat()
        val importState = FakeImportStateStore(Instant.parse("2026-11-14T08:05:00Z"))
        val config = FakeConfigRepository()
        val exports = FakeExportRepository()
        val files = FakeFileExporter()
        val maintenance = FakeDataMaintenanceRepository()
        val status = ImportStatusStore()
        val viewModel = SettingsViewModel(
            configRepository = config,
            setupChecker = setup,
            heartbeat = heartbeat,
            importStateStore = importState,
            importStatusStore = status,
            exportRepository = exports,
            fileExporter = files,
            maintenanceRepository = maintenance,
            clock = clock,
            localeProvider = locale,
            reminderScheduler = FakeReminderScheduler(),
            ioDispatcher = dispatcher,
        )
        return Harness(
            clock = clock,
            config = config,
            exports = exports,
            files = files,
            maintenance = maintenance,
            status = status,
            setup = setup,
            heartbeat = heartbeat,
            viewModel = viewModel,
        )
    }

    private data class Harness(
        val clock: FakeClock,
        val config: FakeConfigRepository,
        val exports: FakeExportRepository,
        val files: FakeFileExporter,
        val maintenance: FakeDataMaintenanceRepository,
        val status: ImportStatusStore,
        val setup: FakeSetupChecker,
        val heartbeat: AccessibilityHeartbeat,
        val viewModel: SettingsViewModel,
    )

    private class FakeReminderScheduler : ReminderScheduler {
        override fun schedulePeriodic() = Unit

        override fun reschedule(settings: AppSettings, weekly: Boolean) = Unit
    }
}
