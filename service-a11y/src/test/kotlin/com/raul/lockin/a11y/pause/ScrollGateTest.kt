package com.raul.lockin.a11y.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.testing.FakeGrayscaleController
import com.raul.lockin.a11y.testing.FakeScrollStateStore
import com.raul.lockin.a11y.testing.TestClock
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.domain.scroll.ScrollStatus
import com.raul.lockin.core.model.config.ScrollClosure
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ScrollGateTest {

    private val clock = TestClock()

    private val on = ScrollClosure(enabled = true)

    @Test
    fun `reset olvida el scroll y el repaso de fondo devuelve el color`() = runTest {
        val grayscale = FakeGrayscaleController()
        val gate = ScrollGate(FakeScrollStateStore(), clock, grayscale)

        gate.check(true, on)
        assertThat(grayscale.gray).isTrue()

        gate.reset()
        grayscale.restore()

        assertThat(grayscale.gray).isFalse()
    }

    @Test
    fun `con la puerta cerrada no se pone el gris`() = runTest {
        val grayscale = FakeGrayscaleController()
        val closed = ScrollState(
            day = clock.today(),
            shifts = 1,
            spent = Duration.ZERO,
            closedUntil = Instant.parse("2026-11-14T12:00:00Z"),
        )
        val gate = ScrollGate(FakeScrollStateStore(closed), clock, grayscale)

        gate.check(true, on)

        assertThat(grayscale.gray).isFalse()
    }

    @Test
    fun `apagado no pone gris no guarda y quita el gris que habia`() = runTest {
        val grayscale = FakeGrayscaleController()
        val store = FakeScrollStateStore()
        val gate = ScrollGate(store, clock, grayscale)
        gate.check(true, on)
        assertThat(grayscale.gray).isTrue()

        val status = gate.check(true, ScrollClosure(enabled = false))

        assertThat(status).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
        assertThat(grayscale.gray).isFalse()
        assertThat(store.state).isEqualTo(ScrollState())
        assertThat(store.saves).isEqualTo(0)
    }

    @Test
    fun `apagar olvida el tramo en curso y encender empieza a contar despues`() = runTest {
        val store = FakeScrollStateStore()
        val gate = ScrollGate(store, clock, FakeGrayscaleController())
        gate.check(true, on)
        clock.instant = clock.instant.plusSeconds(300)
        gate.check(true, ScrollClosure(enabled = false))
        clock.instant = clock.instant.plusSeconds(60)
        gate.check(true, on)
        clock.instant = clock.instant.plusSeconds(60)
        gate.check(true, on)

        assertThat(store.state.spent).isEqualTo(Duration.ofMinutes(1))
    }

    @Test
    fun `bajar los minutos por debajo de lo gastado cierra una vez y vuelve a abrir a su hora`() = runTest {
        val store = FakeScrollStateStore(ScrollState(day = clock.today(), spent = Duration.ofMinutes(6)))
        val gate = ScrollGate(store, clock, FakeGrayscaleController())
        val lower = ScrollClosure(enabled = true, minutes = 5, closedMinutes = 30, opensHour = 0, closesHour = 24)
        val until = clock.now().plus(Duration.ofMinutes(30))

        assertThat(gate.check(false, lower)).isEqualTo(ScrollStatus.Closed(until))
        clock.instant = clock.now().plus(Duration.ofMinutes(20))
        assertThat(gate.check(false, lower)).isEqualTo(ScrollStatus.Closed(until))
        clock.instant = until

        assertThat(gate.check(false, lower)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
        assertThat(store.state.shifts).isEqualTo(1)
    }
}
