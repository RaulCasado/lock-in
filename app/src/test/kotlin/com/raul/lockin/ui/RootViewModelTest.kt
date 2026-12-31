package com.raul.lockin.ui

import android.app.UiModeManager
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `onboarding completion is persisted with the chosen preset`() = runTest(dispatcher) {
        val repository = FakeConfigRepository()
        val viewModel = RootViewModel(repository)

        viewModel.state.test {
            advanceUntilIdle()
            var state = awaitItem()
            while (!state.loaded) state = awaitItem()
            assertThat(state.onboardingDone).isFalse()

            viewModel.completeOnboarding(Preset.STRICT, emptyList(), false)
            advanceUntilIdle()
            state = awaitItem()
            while (!state.onboardingDone) state = awaitItem()
            assertThat(state.themeMode).isEqualTo(ThemeMode.SYSTEM)
            assertThat(repository.current.settings.preset).isEqualTo(Preset.STRICT)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unreadable config still loads the app with defaults`() = runTest(dispatcher) {
        val repository = object : ConfigRepository by FakeConfigRepository() {
            override val config: Flow<LockInConfig> = flow { throw IOException("unreadable config") }
        }
        val viewModel = RootViewModel(repository)

        viewModel.state.test {
            advanceUntilIdle()
            assertThat(viewModel.state.value.loaded).isTrue()
            assertThat(viewModel.state.value.onboardingDone).isFalse()
            assertThat(viewModel.state.value.themeMode).isEqualTo(ThemeMode.SYSTEM)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `each theme mode gives its night mode`() {
        assertThat(ThemeMode.SYSTEM.toNightMode()).isEqualTo(UiModeManager.MODE_NIGHT_AUTO)
        assertThat(ThemeMode.LIGHT.toNightMode()).isEqualTo(UiModeManager.MODE_NIGHT_NO)
        assertThat(ThemeMode.DARK.toNightMode()).isEqualTo(UiModeManager.MODE_NIGHT_YES)
    }
}
