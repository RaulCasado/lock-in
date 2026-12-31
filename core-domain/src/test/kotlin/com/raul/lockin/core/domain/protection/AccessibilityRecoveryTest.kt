package com.raul.lockin.core.domain.protection

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.protection.AccessibilityState.DISABLED
import com.raul.lockin.core.model.protection.AccessibilityState.RUNNING
import com.raul.lockin.core.model.protection.AccessibilityState.STOPPED
import java.time.Instant
import org.junit.Test

class AccessibilityRecoveryTest {

    private val start = Instant.parse("2026-11-14T09:00:00Z")
    private fun at(seconds: Long): Instant = start.plusSeconds(seconds)

    @Test
    fun `a stopped service is restarted once the grace period is over`() {
        // OneKeyClean killed the process; the monitor came back, the service did not.
        val recovery = AccessibilityRecovery()

        assertThat(recovery.next(STOPPED, at(0), canRestart = true)).isEqualTo(RecoveryAction.WAIT)
        assertThat(recovery.next(STOPPED, at(19), canRestart = true)).isEqualTo(RecoveryAction.WAIT)
        assertThat(recovery.next(STOPPED, at(60), canRestart = true)).isEqualTo(RecoveryAction.RESTART)
        assertThat(recovery.incident!!.restarts).isEqualTo(1)
    }

    @Test
    fun `exactly at the end of the grace period the service is restarted`() {
        val recovery = AccessibilityRecovery()

        assertThat(recovery.next(STOPPED, at(0), canRestart = true)).isEqualTo(RecoveryAction.WAIT)
        assertThat(recovery.next(STOPPED, at(20), canRestart = true)).isEqualTo(RecoveryAction.RESTART)
    }

    @Test
    fun `restarts are spaced and capped, then the user is asked`() {
        val recovery = AccessibilityRecovery()
        recovery.next(STOPPED, at(0), canRestart = true)

        val actions = listOf(60L, 120L, 180L, 300L, 420L, 540L).map { recovery.next(STOPPED, at(it), canRestart = true) }

        assertThat(actions).containsExactly(
            RecoveryAction.RESTART, // 60 s
            RecoveryAction.WAIT, // 120 s: only 1 min after the first
            RecoveryAction.RESTART, // 180 s
            RecoveryAction.RESTART, // 300 s
            RecoveryAction.ASK_USER, // 420 s: three restarts did not help
            RecoveryAction.ASK_USER,
        ).inOrder()
    }

    @Test
    fun `without permission to write the settings the user is asked`() {
        val recovery = AccessibilityRecovery()
        recovery.next(STOPPED, at(0), canRestart = false)

        assertThat(recovery.next(STOPPED, at(60), canRestart = false)).isEqualTo(RecoveryAction.ASK_USER)
    }

    @Test
    fun `a service the user turned off is never turned back on`() {
        val recovery = AccessibilityRecovery()
        recovery.next(DISABLED, at(0), canRestart = true)

        assertThat(recovery.next(DISABLED, at(60), canRestart = true)).isEqualTo(RecoveryAction.ASK_USER)
        assertThat(recovery.next(DISABLED, at(600), canRestart = true)).isEqualTo(RecoveryAction.ASK_USER)
    }

    @Test
    fun `running again closes the incident and a new stop starts from zero`() {
        val recovery = AccessibilityRecovery()
        recovery.next(STOPPED, at(0), canRestart = true)
        recovery.next(STOPPED, at(60), canRestart = true)

        assertThat(recovery.next(RUNNING, at(70), canRestart = true)).isEqualTo(RecoveryAction.NONE)
        assertThat(recovery.incident).isNull()
        assertThat(recovery.next(STOPPED, at(100), canRestart = true)).isEqualTo(RecoveryAction.WAIT)
        assertThat(recovery.incident!!.restarts).isEqualTo(0)
    }

    @Test
    fun `changing between stopped and disabled starts a new incident`() {
        val recovery = AccessibilityRecovery()
        recovery.next(STOPPED, at(0), canRestart = true)

        assertThat(recovery.next(DISABLED, at(60), canRestart = true)).isEqualTo(RecoveryAction.WAIT)
        assertThat(recovery.incident!!.since).isEqualTo(at(60))
    }
}
