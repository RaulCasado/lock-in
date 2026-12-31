package com.raul.lockin.ui.home

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.mode.startFocus
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeInstalledAppsSource
import com.raul.lockin.testing.FakeLocaleProvider
import com.raul.lockin.testing.FakeModeStateStore
import com.raul.lockin.testing.FakePauseSink
import com.raul.lockin.testing.FakeScrollStateStore
import com.raul.lockin.testing.MainDispatcherRule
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
class HomeModeTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `con un modo en marcha todas las apps se comporta como con el scroll cerrado`() = runTest(dispatcher) {
        val clock = FakeClock(zone = ZoneId.of("Europe/Madrid")).also { it.set(LocalDateTime.of(2026, 11, 14, 9, 0)) }
        val modes = FakeModeStateStore(ModeState().startFocus(clock.now(), 50))
        val config = FakeConfigRepository(LockInConfig(settings = AppSettings(scroll = ScrollClosure(enabled = true))))
        val viewModel = HomeViewModel(
            configRepository = config,
            installedAppsSource = FakeInstalledAppsSource(
                apps = listOf(InstalledApp("com.zhiliaoapp.musically", "TikTok")),
                allApps = listOf(
                    InstalledApp("com.zhiliaoapp.musically", "TikTok"),
                    InstalledApp("com.example", "Ejemplo"),
                ),
            ),
            scrollStateStore = FakeScrollStateStore(ScrollState(closedUntil = clock.now().plusSeconds(600))),
            pauseSink = FakePauseSink(),
            clock = clock,
            localeProvider = FakeLocaleProvider(Locale.forLanguageTag("es-ES")),
            modeStateStore = modes,
        )
        advanceUntilIdle()
        viewModel.openAllApps()
        viewModel.setQuery("tiktok")
        advanceUntilIdle()

        assertThat(viewModel.state.value.results.map { it.label }).doesNotContain("TikTok")
        assertThat(viewModel.state.value.scrollClosedUntil).isNull()

        viewModel.setQuery("ejemplo")
        advanceUntilIdle()
        assertThat(viewModel.state.value.results.map { it.label }).containsExactly("Ejemplo")
        assertThat(viewModel.state.value.scrollHint).isFalse()
    }

    @Test
    fun `sin modo las apps de scroll siguen apareciendo con su nombre entero`() = runTest(dispatcher) {
        val clock = FakeClock(zone = ZoneId.of("Europe/Madrid")).also { it.set(LocalDateTime.of(2026, 11, 14, 9, 0)) }
        val modes = FakeModeStateStore(ModeState())
        val viewModel = HomeViewModel(
            configRepository = FakeConfigRepository(LockInConfig(settings = AppSettings(scroll = ScrollClosure(enabled = false)))),
            installedAppsSource = FakeInstalledAppsSource(
                apps = emptyList(),
                allApps = listOf(
                    InstalledApp("com.zhiliaoapp.musically", "TikTok"),
                    InstalledApp("com.example", "Ejemplo"),
                ),
            ),
            scrollStateStore = FakeScrollStateStore(ScrollState()),
            pauseSink = FakePauseSink(),
            clock = clock,
            localeProvider = FakeLocaleProvider(Locale.forLanguageTag("es-ES")),
            modeStateStore = modes,
        )
        advanceUntilIdle()
        viewModel.openAllApps()
        viewModel.setQuery("tiktok")
        advanceUntilIdle()

        assertThat(viewModel.state.value.results.map { it.label }).containsExactly("TikTok").inOrder()
    }
}
