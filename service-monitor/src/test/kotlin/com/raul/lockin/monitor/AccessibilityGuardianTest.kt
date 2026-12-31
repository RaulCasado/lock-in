package com.raul.lockin.monitor

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.protection.AccessibilityProbe
import com.raul.lockin.core.platform.protection.AccessibilityRestarter
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * HyperOS's OneKeyClean killed Lock In. START_STICKY brought the monitor back
 * in a new process, but Android left the accessibility service as crashed: listed in the
 * settings, never bound. These tests replay that failure.
 */
class AccessibilityGuardianTest {

    private val clock = MutableClock(Instant.parse("2026-11-14T09:00:00Z"))
    private val device = FakeDevice()
    private val alerts = FakeAlerts()
    private val guardian = AccessibilityGuardian(device, device, alerts, clock)

    @Test
    fun `a service android left stopped is restarted by the monitor loop and pauses come back`() = runTest {
        device.state = AccessibilityState.STOPPED

        guardian.check() // first loop of the new process: still inside the grace period
        assertThat(device.restarts).isEqualTo(0)

        clock.advanceSeconds(60) // next loop
        guardian.check()
        assertThat(device.restarts).isEqualTo(1)

        device.state = AccessibilityState.RUNNING // Android bound it after the toggle
        clock.advanceSeconds(60)
        assertThat(guardian.check()).isEqualTo(AccessibilityState.RUNNING)
        assertThat(device.restarts).isEqualTo(1)
        assertThat(alerts.shown).isEmpty()
    }

    @Test
    fun `without the permission to restart, the user is told once and the alert goes when it runs`() = runTest {
        device.state = AccessibilityState.STOPPED
        device.canRestart = false

        repeat(10) {
            guardian.check()
            clock.advanceSeconds(60)
        }
        assertThat(alerts.shown).containsExactly(AccessibilityState.STOPPED)
        assertThat(device.restarts).isEqualTo(0)

        device.state = AccessibilityState.RUNNING
        guardian.check()
        assertThat(alerts.cleared).isEqualTo(1)
    }

    @Test
    fun `restarts that do not help end in one alert, not in an endless toggle`() = runTest {
        device.state = AccessibilityState.STOPPED

        repeat(30) {
            guardian.check()
            clock.advanceSeconds(60)
        }

        assertThat(device.restarts).isEqualTo(3)
        assertThat(alerts.shown).containsExactly(AccessibilityState.STOPPED)
    }

    @Test
    fun `a service the user turned off is reported, never turned back on`() = runTest {
        device.state = AccessibilityState.DISABLED

        repeat(5) {
            guardian.check()
            clock.advanceSeconds(60)
        }

        assertThat(device.restarts).isEqualTo(0)
        assertThat(alerts.shown).containsExactly(AccessibilityState.DISABLED)
    }

    @Test
    fun `an alert left by a process android killed goes away when the service runs`() = runTest {
        // A new process does not remember the alert, but the notification is still on screen.
        guardian.check()

        assertThat(alerts.cleared).isEqualTo(1)
    }

    @Test
    fun `repair now restarts at once a stopped service and nothing else`() = runTest {
        device.state = AccessibilityState.STOPPED
        assertThat(guardian.repairNow()).isTrue()
        assertThat(device.restarts).isEqualTo(1)

        device.state = AccessibilityState.DISABLED
        assertThat(guardian.repairNow()).isFalse()
        assertThat(device.restarts).isEqualTo(1)
    }

    @Test
    fun `check finishes a half repair before deciding and does not alert`() = runTest {
        device.state = AccessibilityState.DISABLED
        device.pendingRepair = true

        guardian.check()

        assertThat(device.events).containsExactly("finish", "state").inOrder()
        assertThat(device.state).isEqualTo(AccessibilityState.STOPPED)
        assertThat(device.restarts).isEqualTo(0)
        assertThat(alerts.shown).isEmpty()
    }

    @Test
    fun `repair now finishes a half repair without toggling again`() = runTest {
        device.state = AccessibilityState.DISABLED
        device.pendingRepair = true

        assertThat(guardian.repairNow()).isTrue()

        assertThat(device.events).containsExactly("finish").inOrder()
        assertThat(device.state).isEqualTo(AccessibilityState.STOPPED)
        assertThat(device.restarts).isEqualTo(0)
    }

    private class FakeDevice :
        AccessibilityProbe,
        AccessibilityRestarter {
        var state = AccessibilityState.RUNNING
        var canRestart = true
        var restarts = 0
        var pendingRepair = false
        val events = mutableListOf<String>()
        override fun state(): AccessibilityState {
            events += "state"
            return state
        }

        override fun canRestart(): Boolean = canRestart

        override fun finishPendingRepair(): Boolean {
            events += "finish"
            if (!pendingRepair || !canRestart) return false
            pendingRepair = false
            state = AccessibilityState.STOPPED
            return true
        }

        override suspend fun restart(): Boolean {
            events += "restart"
            if (!canRestart || state != AccessibilityState.STOPPED) return false
            restarts += 1
            return true
        }
    }

    private class FakeAlerts : ProtectionAlerts {
        val shown = mutableListOf<AccessibilityState>()
        var cleared = 0
        override fun show(state: AccessibilityState) {
            shown += state
        }

        override fun clear() {
            cleared += 1
        }
    }

    private class MutableClock(var instant: Instant) : Clock {
        fun advanceSeconds(seconds: Long) {
            instant = instant.plusSeconds(seconds)
        }

        override fun now(): Instant = instant
        override fun zoneId(): ZoneId = ZoneId.of("Europe/Madrid")
    }
}
