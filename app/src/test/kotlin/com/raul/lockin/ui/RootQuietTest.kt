package com.raul.lockin.ui

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.quiet.QuietSync
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RootQuietTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `abrir la app pide sync`() {
        var syncs = 0
        val viewModel = RootViewModel(FakeConfigRepository(), QuietSync { syncs++ })

        viewModel.onOpen()

        assertThat(syncs).isEqualTo(1)
    }
}
