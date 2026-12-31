package com.raul.lockin.ui.onboarding

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.testing.FakeInstalledAppsSource
import com.raul.lockin.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `party con las de fabrica instaladas primero y el resto por nombre y nunca las no instaladas`() = runTest(dispatcher) {
        val source = FakeInstalledAppsSource(
            apps = listOf(
                InstalledApp("com.example.zeta", "Zeta"),
                InstalledApp("com.example.alfa", "Alfa"),
                InstalledApp("com.reddit.frontpage", "Reddit"),
                InstalledApp("com.twitter.android", "X"),
            ),
        )
        val viewModel = OnboardingViewModel(source)

        advanceUntilIdle()

        assertThat(viewModel.apps.value.map { it.packageName })
            .containsExactly("com.twitter.android", "com.reddit.frontpage", "com.example.alfa", "com.example.zeta")
            .inOrder()
        assertThat(viewModel.apps.value.map { it.packageName }).doesNotContain("com.instagram.android")
    }
}
