package com.raul.lockin.ui.protection

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.model.protection.ExitCause
import com.raul.lockin.core.model.protection.ProcessExit
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import com.raul.lockin.core.platform.protection.AccessibilityProbe
import com.raul.lockin.core.platform.protection.AccessibilityRestarter
import com.raul.lockin.core.platform.protection.ProcessExitReader
import com.raul.lockin.monitor.AccessibilityGuardian
import com.raul.lockin.monitor.ProtectionAlerts
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeLocaleProvider
import com.raul.lockin.testing.MainDispatcherRule
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProtectionViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val device = FakeDevice()
    private val heartbeat = AccessibilityHeartbeat()

    /** A system cleanup exit as `dumpsys activity exit-info` reports it. */
    private val oneKeyClean = ProcessExit(Instant.parse("2026-11-14T08:00:00Z"), ExitCause.SYSTEM_CLEANUP, "OneKeyClean")

    private fun viewModel(exit: ProcessExit? = oneKeyClean) = ProtectionViewModel(
        probe = device,
        restarter = device,
        exits = object : ProcessExitReader {
            override fun lastExit(): ProcessExit? = exit
        },
        guardian = AccessibilityGuardian(device, device, NoAlerts, FakeClock()),
        heartbeat = heartbeat,
        clock = FakeClock(),
        localeProvider = FakeLocaleProvider(),
        ioDispatcher = dispatcher,
    )

    @Test
    fun `a stopped service shows the banner with when and why android closed lock in`() = runTest(dispatcher) {
        device.state = AccessibilityState.STOPPED
        val vm = viewModel()

        vm.refresh()
        advanceUntilIdle()

        val state = vm.state.value
        assertThat(state.broken).isTrue()
        assertThat(state.accessibility).isEqualTo(AccessibilityState.STOPPED)
        assertThat(state.lastExitCause).isEqualTo(ExitCause.SYSTEM_CLEANUP)
        assertThat(state.lastExitLabel).isEqualTo("14 nov, 09:00")
        assertThat(state.canRepair).isTrue()
    }

    @Test
    fun `the banner goes by itself when android binds the service with the app open`() = runTest(dispatcher) {
        device.state = AccessibilityState.STOPPED
        val vm = viewModel()
        vm.refresh()
        advanceUntilIdle()
        assertThat(vm.state.value.broken).isTrue()

        device.state = AccessibilityState.RUNNING
        heartbeat.onConnected()
        advanceUntilIdle()

        assertThat(vm.state.value.broken).isFalse()
    }

    @Test
    fun `the banner comes by itself when android drops the service with the app open`() = runTest(dispatcher) {
        heartbeat.onConnected()
        val vm = viewModel()
        vm.refresh()
        advanceUntilIdle()

        device.state = AccessibilityState.STOPPED
        heartbeat.onDisconnected()
        advanceUntilIdle()

        assertThat(vm.state.value.broken).isTrue()
    }

    @Test
    fun `a running service shows nothing`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.refresh()
        advanceUntilIdle()

        assertThat(vm.state.value.broken).isFalse()
        assertThat(vm.state.value.lastExitLabel).isNull()
    }

    @Test
    fun `nothing is shown before the first check`() {
        assertThat(viewModel().state.value.broken).isFalse()
    }

    @Test
    fun `repair restarts the service and the banner goes once android binds it`() = runTest(dispatcher) {
        device.state = AccessibilityState.STOPPED
        device.bindsAfterRestart = true
        val vm = viewModel()
        vm.refresh()
        advanceUntilIdle()

        vm.repair()
        advanceUntilIdle()

        assertThat(device.restarts).isEqualTo(1)
        assertThat(vm.state.value.repair).isEqualTo(RepairState.IDLE)
        assertThat(vm.state.value.broken).isFalse()
    }

    @Test
    fun `a repair android ignores says so instead of pretending`() = runTest(dispatcher) {
        device.state = AccessibilityState.STOPPED
        device.bindsAfterRestart = false
        val vm = viewModel()

        vm.repair()
        advanceUntilIdle()

        assertThat(vm.state.value.repair).isEqualTo(RepairState.FAILED)
        assertThat(vm.state.value.broken).isTrue()
    }

    @Test
    fun `a service the user turned off is shown as disabled, without a repair button`() = runTest(dispatcher) {
        device.state = AccessibilityState.DISABLED
        val vm = viewModel()

        vm.refresh()
        advanceUntilIdle()
        vm.repair()
        advanceUntilIdle()

        assertThat(vm.state.value.accessibility).isEqualTo(AccessibilityState.DISABLED)
        assertThat(device.restarts).isEqualTo(0)
    }

    private class FakeDevice :
        AccessibilityProbe,
        AccessibilityRestarter {
        var state = AccessibilityState.RUNNING
        var bindsAfterRestart = true
        var restarts = 0
        override fun state(): AccessibilityState = state
        override fun canRestart(): Boolean = true
        override suspend fun restart(): Boolean {
            if (state != AccessibilityState.STOPPED) return false
            restarts += 1
            if (bindsAfterRestart) state = AccessibilityState.RUNNING
            return true
        }
    }

    private object NoAlerts : ProtectionAlerts {
        override fun show(state: AccessibilityState) = Unit
        override fun clear() = Unit
    }
}
