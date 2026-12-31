package com.raul.lockin.ui.settings

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.testing.FakeClock
import java.time.Instant
import java.time.LocalDateTime
import org.junit.Test

class PendingTimingTest {

    private val clock = FakeClock()

    @Test
    fun `el mismo dia dice hoy con la hora`() {
        clock.set(LocalDateTime.of(2026, 11, 14, 9, 0))

        val timing = pendingTiming(clock.now().plusSeconds(3 * 60 * 60), clock)

        assertThat(timing).isEqualTo(PendingTiming(PendingWhen.TODAY, "12:00"))
    }

    @Test
    fun `el dia siguiente dice manana con la hora`() {
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 2))

        val timing = pendingTiming(clock.now().plusSeconds(24 * 60 * 60), clock)

        assertThat(timing).isEqualTo(PendingTiming(PendingWhen.TOMORROW, "10:02"))
    }

    @Test
    fun `si ya vencio con la hora apagada espera la hora automatica`() {
        clock.set(LocalDateTime.of(2026, 11, 15, 11, 0))
        clock.automatic = false

        val timing = pendingTiming(Instant.parse("2026-11-15T09:00:00Z"), clock)

        assertThat(timing).isEqualTo(PendingTiming(PendingWhen.AUTOMATIC, "10:00"))
    }
}
