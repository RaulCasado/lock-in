package com.raul.lockin.core.domain.scroll

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Test

class ScrollClosureTest {

    private val day1 = LocalDate.of(2026, 12, 27)
    private val clock = FixedClock()

    @Test
    fun `el gasto se reparte entre dos apps`() {
        val first = add(ScrollState(), at(10, 0), at(10, 4))
        val state = add(first, at(10, 4), at(10, 10))

        assertThat(state.shifts).isEqualTo(1)
        assertThat(state.spent).isEqualTo(Duration.ZERO)
        assertThat(state.closedUntil).isEqualTo(at(11, 10))
        assertThat(status(state, at(10, 10))).isEqualTo(ScrollStatus.Closed(at(11, 10)))
    }

    @Test
    fun `lo que no se gasta se conserva`() {
        val state = add(ScrollState(), at(10, 0), at(10, 4))

        assertThat(status(state, at(10, 4))).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(6)))
        val later = add(state, at(10, 4), at(10, 5))
        assertThat(later.spent).isEqualTo(Duration.ofMinutes(5))
        assertThat(status(later, at(10, 5))).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
    }

    @Test
    fun `cierra exactamente a los diez minutos y abre exactamente a los sesenta`() {
        val state = add(ScrollState(), at(10, 0), at(10, 10))
        val opens = at(11, 10)

        assertThat(status(state, opens.minusMillis(1))).isEqualTo(ScrollStatus.Closed(opens))
        assertThat(status(state, opens)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
    }

    @Test
    fun `un turno a medias caduca al cambiar de dia`() {
        val state = add(ScrollState(), at(20, 0), at(20, 4))
        val nextDay = day1.plusDays(1)

        assertThat(status(state, nextDay.atTime(10, 0).atZone(ZONE).toInstant()))
            .isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
        val later = add(
            state,
            nextDay.atTime(10, 0).atZone(ZONE).toInstant(),
            nextDay.atTime(10, 5).atZone(ZONE).toInstant(),
        )
        assertThat(later.day).isEqualTo(nextDay)
        assertThat(later.shifts).isEqualTo(0)
        assertThat(later.spent).isEqualTo(Duration.ofMinutes(5))
    }

    @Test
    fun `un intervalo que cruza la medianoche solo cuenta la parte del dia nuevo`() {
        val state = add(
            ScrollState(),
            day1.atTime(23, 55).atZone(ZONE).toInstant(),
            day1.plusDays(1).atTime(0, 5).atZone(ZONE).toInstant(),
        )

        assertThat(state.day).isEqualTo(day1.plusDays(1))
        assertThat(state.shifts).isEqualTo(0)
        assertThat(state.spent).isEqualTo(Duration.ofMinutes(5))
        val morning = day1.plusDays(1).atTime(9, 5).atZone(ZONE).toInstant()
        assertThat(status(state, morning)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
    }

    @Test
    fun `un cierre a las 23_50 sigue a las 00_20`() {
        val state = add(ScrollState(), at(23, 40), at(23, 50))
        val opens = day1.plusDays(1).atTime(0, 50).atZone(ZONE).toInstant()
        val morning = day1.plusDays(1).atTime(9, 0).atZone(ZONE).toInstant()

        assertThat(state.closedUntil).isEqualTo(opens)
        assertThat(status(state, day1.plusDays(1).atTime(0, 20).atZone(ZONE).toInstant()))
            .isEqualTo(ScrollStatus.Closed(morning))
        assertThat(status(state, morning)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
    }

    @Test
    fun `el cuarto turno se niega y el dia siguiente vuelve a tener tres`() {
        val first = add(ScrollState(), at(10, 0), at(10, 10))
        val second = add(first, at(11, 10), at(11, 20))
        val third = add(second, at(12, 20), at(12, 30))
        val nextStart = day1.plusDays(1).atStartOfDay(ZONE).toInstant()

        assertThat(third.shifts).isEqualTo(3)
        assertThat(third.closedUntil).isEqualTo(nextStart)
        val nextMorning = day1.plusDays(1).atTime(9, 0).atZone(ZONE).toInstant()
        assertThat(status(third, at(23, 59))).isEqualTo(ScrollStatus.Closed(nextMorning))
        assertThat(add(third, at(13, 0), at(13, 10))).isEqualTo(third)
        assertThat(status(third, nextMorning)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))

        val fourth = add(third, nextStart, nextStart.plusSeconds(600))
        assertThat(fourth.shifts).isEqualTo(1)
        assertThat(fourth.closedUntil).isEqualTo(nextStart.plusSeconds(4_200))
    }

    @Test
    fun `si el reloj retrocede no suma`() {
        val state = add(ScrollState(), at(10, 0), at(10, 5))

        assertThat(add(state, at(10, 4), at(10, 2))).isEqualTo(state)
        assertThat(add(state, at(10, 5), at(10, 5))).isEqualTo(state)
        assertThat(status(state, at(10, 5))).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
    }

    @Test
    fun `con la hora automatica apagada esta cerrado y el estado no cambia`() {
        val state = add(ScrollState(), at(10, 0), at(10, 4))
        clock.automatic = false

        assertThat(add(state, at(10, 4), at(11, 4))).isEqualTo(state)
        assertThat(status(state, at(10, 4))).isEqualTo(ScrollStatus.AutomaticTimeOff)
        clock.automatic = true
        assertThat(status(state, at(10, 4))).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(6)))
    }

    @Test
    fun `con la hora automatica apagada no importa el horario`() {
        clock.automatic = false

        assertThat(status(ScrollState(), at(22, 0))).isEqualTo(ScrollStatus.AutomaticTimeOff)
    }

    @Test
    fun `comprobaciones cada 300 ms suman bien`() {
        var state = ScrollState()
        val start = at(10, 0)
        repeat(20) { index ->
            val from = start.plusMillis(index * 300L)
            state = add(state, from, from.plusMillis(300))
        }

        assertThat(state.spent).isEqualTo(Duration.ofMillis(6_000))
        assertThat(status(state, start.plusMillis(6_000))).isEqualTo(ScrollStatus.Open(Duration.ofSeconds(594)))
    }

    @Test
    fun `a las 20_59 esta abierto y queda un minuto`() {
        assertThat(status(ScrollState(), at(20, 59))).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(1)))
    }

    @Test
    fun `a las 21_00 esta cerrado hasta las 09_00`() {
        val morning = day1.plusDays(1).atTime(9, 0).atZone(ZONE).toInstant()

        assertThat(status(ScrollState(), at(21, 0))).isEqualTo(ScrollStatus.Closed(morning))
    }

    @Test
    fun `a las 08_59 esta cerrado hasta las 09_00`() {
        val morning = day1.atTime(9, 0).atZone(ZONE).toInstant()

        assertThat(status(ScrollState(), at(8, 59))).isEqualTo(ScrollStatus.Closed(morning))
    }

    @Test
    fun `a las 09_00 esta abierto`() {
        assertThat(status(ScrollState(), at(9, 0))).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
    }

    @Test
    fun `a las 00_30 abre ese mismo dia a las 09_00`() {
        val morning = day1.atTime(9, 0).atZone(ZONE).toInstant()

        assertThat(status(ScrollState(), at(0, 30))).isEqualTo(ScrollStatus.Closed(morning))
    }

    @Test
    fun `a las 20_55 con nueve minutos libres quedan cinco`() {
        val state = add(ScrollState(), at(20, 54), at(20, 55))

        assertThat(status(state, at(20, 55))).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
    }

    @Test
    fun `el tercer turno acabado a las 20_50 abre a las 09_00`() {
        val first = add(ScrollState(), at(10, 0), at(10, 10))
        val second = add(first, at(11, 10), at(11, 20))
        val third = add(second, at(20, 40), at(20, 50))
        val morning = day1.plusDays(1).atTime(9, 0).atZone(ZONE).toInstant()

        assertThat(third.shifts).isEqualTo(3)
        assertThat(status(third, at(20, 50))).isEqualTo(ScrollStatus.Closed(morning))
    }

    @Test
    fun `un cierre que empieza a las 20_30 abre a las 09_00`() {
        val state = add(ScrollState(), at(20, 20), at(20, 30))
        val morning = day1.plusDays(1).atTime(9, 0).atZone(ZONE).toInstant()

        assertThat(status(state, at(20, 30))).isEqualTo(ScrollStatus.Closed(morning))
    }

    @Test
    fun `el horario cierra tambien con turnos sin gastar`() {
        val morning = day1.plusDays(1).atTime(9, 0).atZone(ZONE).toInstant()

        assertThat(status(ScrollState(), at(22, 0))).isEqualTo(ScrollStatus.Closed(morning))
    }

    @Test
    fun `las apps enteras y las partes de scroll se reconocen`() {
        assertThat(ScrollApps.isScroll("com.zhiliaoapp.musically")).isTrue()
        assertThat(ScrollApps.isWhole("com.twitter.android")).isTrue()
        assertThat(ScrollApps.isPartial("com.instagram.android")).isTrue()
        assertThat(ScrollApps.isScroll("com.example.juego")).isFalse()
        assertThat(SurfaceType.REELS.isScrollSurface()).isTrue()
        assertThat(SurfaceType.SHORTS.isScrollSurface()).isTrue()
        assertThat(SurfaceType.STORIES.isScrollSurface()).isFalse()
    }

    @Test
    fun `la configuracion cambia los minutos el cierre y los turnos`() {
        val closure = ScrollClosure(enabled = true, minutes = 5, closedMinutes = 30, timesPerDay = 2)
        val first = add(ScrollState(), at(10, 0), at(10, 5), closure)

        assertThat(first.shifts).isEqualTo(1)
        assertThat(first.closedUntil).isEqualTo(at(10, 35))
        assertThat(status(first, at(10, 35), closure)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
        val second = add(first, at(10, 35), at(10, 40), closure)
        val nextStart = day1.plusDays(1).atStartOfDay(ZONE).toInstant()
        assertThat(second.closedUntil).isEqualTo(nextStart)
        assertThat(status(second, at(11, 0), closure)).isEqualTo(ScrollStatus.Closed(at(9, 0).plus(Duration.ofDays(1))))
    }

    @Test
    fun `sin tope de veces el cierre dura solo lo configurado`() {
        val closure = ScrollClosure(enabled = true, minutes = 5, closedMinutes = 30, timesPerDay = null)
        var state = ScrollState()
        repeat(4) { index ->
            val start = at(10, 0).plus(Duration.ofMinutes(index * 35L))
            state = add(state, start, start.plus(Duration.ofMinutes(5)), closure)
        }

        assertThat(state.shifts).isEqualTo(4)
        assertThat(state.closedUntil).isEqualTo(at(10, 0).plus(Duration.ofMinutes(140)))
        assertThat(status(state, at(10, 0).plus(Duration.ofMinutes(200)), closure))
            .isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
    }

    @Test
    fun `apagado no cuenta no cierra y conserva lo contado`() {
        val off = ScrollClosure(enabled = false)
        val spent = ScrollState(day = day1, spent = Duration.ofMinutes(4))
        val closed = ScrollState(day = day1, spent = Duration.ofMinutes(4), closedUntil = at(11, 0))

        assertThat(add(spent, at(10, 0), at(10, 20), off)).isEqualTo(spent)
        assertThat(add(closed, at(10, 0), at(10, 20), off)).isEqualTo(closed)
        assertThat(status(spent, at(10, 0), off)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
        assertThat(status(spent, at(22, 0), off)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
        clock.automatic = false
        assertThat(status(spent, at(10, 0), off)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
        clock.automatic = true
    }

    @Test
    fun `encender empieza a contar en ese momento y no borra lo gastado`() {
        val on = ScrollClosure(enabled = true)
        val state = ScrollState(day = day1, spent = Duration.ofMinutes(4))

        val counted = add(state, at(10, 0), at(10, 2), on)

        assertThat(counted.spent).isEqualTo(Duration.ofMinutes(6))
        assertThat(status(counted, at(10, 2), on)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(4)))
    }

    @Test
    fun `bajar los minutos por debajo de lo gastado cierra sin tiempo negativo`() {
        val closure = ScrollClosure(enabled = true, minutes = 5, closedMinutes = 30)
        val state = ScrollState(day = day1, spent = Duration.ofMinutes(6))

        val status = status(state, at(10, 30), closure)

        assertThat(status).isEqualTo(ScrollStatus.Closed(at(11, 0)))
        assertThat(status(state, at(10, 30), closure)).isNotInstanceOf(ScrollStatus.Open::class.java)
    }

    @Test
    fun `a las 24 se cierra justo a medianoche`() {
        val closure = ScrollClosure(enabled = true, opensHour = 8, closesHour = 24)
        val tomorrowEight = day1.plusDays(1).atTime(8, 0).atZone(ZONE).toInstant()

        assertThat(status(ScrollState(), at(23, 59), closure)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(1)))
        assertThat(status(ScrollState(), day1.plusDays(1).atStartOfDay(ZONE).toInstant(), closure))
            .isEqualTo(ScrollStatus.Closed(tomorrowEight))
        assertThat(status(ScrollState(), at(7, 59), closure)).isEqualTo(ScrollStatus.Closed(at(8, 0)))
    }

    @Test
    fun `el horario configurado abre y cierra a sus horas`() {
        val closure = ScrollClosure(enabled = true, minutes = 10, opensHour = 10, closesHour = 12)

        assertThat(status(ScrollState(), at(9, 59), closure)).isEqualTo(ScrollStatus.Closed(at(10, 0)))
        assertThat(status(ScrollState(), at(10, 0), closure)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(10)))
        assertThat(status(ScrollState(), at(11, 55), closure)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
        assertThat(status(ScrollState(), at(12, 0), closure))
            .isEqualTo(ScrollStatus.Closed(day1.plusDays(1).atTime(10, 0).atZone(ZONE).toInstant()))
    }

    @Test
    fun `el cambio de hora de marzo cuenta minutos reales y no los de pared`() {
        val spring = LocalDate.of(2026, 3, 29)
        val zone = ZONE
        val closure = ScrollClosure(enabled = true, minutes = 10, closedMinutes = 30, opensHour = 1, closesHour = 4)
        val from = spring.atTime(1, 55).atZone(zone).toInstant()
        val to = spring.atTime(3, 0).atZone(zone).toInstant()

        val state = add(ScrollState(), from, to, closure)

        assertThat(Duration.between(from, to)).isEqualTo(Duration.ofMinutes(5))
        assertThat(state.shifts).isEqualTo(0)
        assertThat(state.spent).isEqualTo(Duration.ofMinutes(5))
        assertThat(status(state, to, closure)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(5)))
        val full = add(state, to, spring.atTime(3, 5).atZone(zone).toInstant(), closure)
        assertThat(full.shifts).isEqualTo(1)
        assertThat(full.closedUntil).isEqualTo(spring.atTime(3, 35).atZone(zone).toInstant())
    }

    @Test
    fun `el cambio de hora de octubre respeta el horario y los minutos reales`() {
        val autumn = LocalDate.of(2026, 10, 25)
        val closure = ScrollClosure(enabled = true, minutes = 10, closedMinutes = 30, opensHour = 2, closesHour = 3)
        val first = autumn.atTime(2, 50).atZone(ZONE).withEarlierOffsetAtOverlap().toInstant()
        val second = autumn.atTime(2, 10).atZone(ZONE).withLaterOffsetAtOverlap().toInstant()

        val state = add(ScrollState(), first, second, closure)

        assertThat(Duration.between(first, second)).isEqualTo(Duration.ofMinutes(20))
        assertThat(state.shifts).isEqualTo(1)
        assertThat(state.closedUntil).isEqualTo(second.plus(Duration.ofMinutes(30)))
        val end = autumn.atTime(3, 0).atZone(ZONE).toInstant()
        assertThat(status(ScrollState(), end.minusSeconds(1), closure)).isEqualTo(ScrollStatus.Open(Duration.ofSeconds(1)))
        assertThat(status(ScrollState(), end, closure))
            .isEqualTo(ScrollStatus.Closed(autumn.plusDays(1).atTime(2, 0).atZone(ZONE).toInstant()))
    }

    private fun add(
        state: ScrollState,
        from: Instant,
        to: Instant,
        closure: ScrollClosure = ScrollClosure(enabled = true),
    ): ScrollState = state.add(from, to, clock, closure)

    private fun status(state: ScrollState, now: Instant, closure: ScrollClosure = ScrollClosure(enabled = true)): ScrollStatus =
        state.status(now, clock, closure)

    private fun at(hour: Int, minute: Int): Instant =
        LocalDateTime.of(day1.year, day1.month, day1.dayOfMonth, hour, minute).atZone(ZONE).toInstant()

    private class FixedClock : Clock {
        var automatic = true
        override fun now(): Instant = error("unused")
        override fun zoneId(): ZoneId = ZONE
        override fun isAutomatic(): Boolean = automatic
    }

    private companion object {
        val ZONE: ZoneId = ZoneId.of("Europe/Madrid")
    }
}
