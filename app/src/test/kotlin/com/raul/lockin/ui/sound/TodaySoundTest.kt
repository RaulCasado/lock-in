package com.raul.lockin.ui.sound

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.checkin.CheckInValidator
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.SoundWho
import com.raul.lockin.core.model.protection.AccessibilityState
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
import com.raul.lockin.ui.today.TodayViewModel
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodaySoundTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `la pantalla lee los permisos reales y las etiquetas de apps elegidas`() = runTest(dispatcher) {
        val setup = FakeSetupChecker(snapshot(dnd = false, listener = false))
        val h = harness(setup = setup)
        val job = backgroundScope.launch { h.viewModel.state.collect {} }
        h.config.updateSettings {
            it.copy(appAlertsEnabled = true, appAlertsPackages = listOf("com.example.chat"))
        }

        h.viewModel.refresh()
        advanceUntilIdle()
        assertThat(h.viewModel.state.value.setup?.dndAccessGranted).isFalse()
        assertThat(h.viewModel.state.value.setup?.notificationListenerGranted).isFalse()
        assertThat(h.viewModel.state.value.soundAppLabels).containsExactly("Chat")

        setup.snapshot = snapshot(dnd = true, listener = true)
        h.viewModel.refresh()
        advanceUntilIdle()
        assertThat(h.viewModel.state.value.setup?.dndAccessGranted).isTrue()
        assertThat(h.viewModel.state.value.setup?.notificationListenerGranted).isTrue()
        job.cancel()
    }

    @Test
    fun `cambiar llamadas mensajes doble llamada y apps se guarda`() = runTest(dispatcher) {
        val h = harness()

        h.viewModel.updateSound { it.copy(callsWho = SoundWho.ALL) }
        h.viewModel.updateSound { it.copy(messagesWho = SoundWho.NOBODY) }
        h.viewModel.updateSound { it.copy(repeatCallers = false) }
        h.viewModel.updateSound { it.copy(appAlertsEnabled = true) }
        h.viewModel.updateSound { it.copy(appAlertsPackages = listOf("com.example.chat")) }
        h.viewModel.updateSound { it.copy(appAlertsPackages = it.appAlertsPackages + "com.example.mapas") }
        h.viewModel.updateSound { it.copy(appAlertsPackages = it.appAlertsPackages - "com.example.mapas") }
        advanceUntilIdle()

        val settings = h.config.current.settings
        assertThat(settings.callsWho).isEqualTo(SoundWho.ALL)
        assertThat(settings.messagesWho).isEqualTo(SoundWho.NOBODY)
        assertThat(settings.repeatCallers).isFalse()
        assertThat(settings.appAlertsEnabled).isTrue()
        assertThat(settings.appAlertsPackages).containsExactly("com.example.chat")
    }

    @Test
    fun `por defecto las apps estan vacias y apagadas`() = runTest(dispatcher) {
        val h = harness()
        advanceUntilIdle()
        assertThat(h.config.current.settings).isEqualTo(AppSettings())
        assertThat(h.config.current.settings.appAlertsPackages).isEmpty()
    }

    private fun harness(setup: FakeSetupChecker = FakeSetupChecker(snapshot(dnd = true, listener = true))): Harness {
        val clock = FakeClock(zone = ZoneId.of("Europe/Madrid")).also { it.set(LocalDateTime.of(2026, 11, 14, 23, 0)) }
        val config = FakeConfigRepository(LockInConfig(settings = AppSettings()))
        val viewModel = TodayViewModel(
            metricsRepository = FakeMetricsRepository(),
            configRepository = config,
            checkInRepository = FakeCheckInRepository(clock, CheckInValidator()),
            importStateStore = FakeImportStateStore(),
            setupChecker = setup,
            importer = FakeUsageImporter(),
            importStatusStore = com.raul.lockin.core.data.importer.ImportStatusStore(),
            appInfoProvider = FakeAppInfoProvider(mapOf("com.example.chat" to "Chat")),
            clock = clock,
            localeProvider = FakeLocaleProvider(Locale.forLanguageTag("es-ES")),
            ioDispatcher = dispatcher,
            modeStateStore = FakeModeStateStore(),
        )
        return Harness(config, viewModel)
    }

    private class Harness(val config: FakeConfigRepository, val viewModel: TodayViewModel)

    private fun snapshot(dnd: Boolean, listener: Boolean) = SetupSnapshot(
        usageAccess = UsageAccessStatus.GRANTED,
        hasRecentUsageData = true,
        notificationsGranted = true,
        accessibility = AccessibilityState.DISABLED,
        batteryUnrestricted = false,
        writeSecureSettingsGranted = false,
        dndAccessGranted = dnd,
        notificationListenerGranted = listener,
    )
}
