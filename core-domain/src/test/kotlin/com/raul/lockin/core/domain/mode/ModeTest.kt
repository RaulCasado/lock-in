package com.raul.lockin.core.domain.mode

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class ModeTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val at = Instant.parse("2026-12-30T22:00:00Z") // 23:00 en Madrid

    @Test
    fun `antes de dormir pasa a dormiendo solo por la hora`() {
        val state = ModeState().startBeforeSleep(at, 30)

        assertThat(state.active(at)!!.phase).isEqualTo(ModePhase.BEFORE_SLEEP)
        assertThat(state.active(at.plus(Duration.ofMinutes(29)))!!.phase).isEqualTo(ModePhase.BEFORE_SLEEP)
        val sleeping = state.active(at.plus(Duration.ofMinutes(30)))!!
        assertThat(sleeping.phase).isEqualTo(ModePhase.SLEEPING)
        assertThat(sleeping.startedAt).isEqualTo(at.plus(Duration.ofMinutes(30)))
        assertThat(sleeping.endsAt).isNull()
    }

    @Test
    fun `cero minutos empieza durmiendo al momento`() {
        val state = ModeState().startBeforeSleep(at, 0)

        val active = state.active(at)!!
        assertThat(active.phase).isEqualTo(ModePhase.SLEEPING)
        assertThat(active.startedAt).isEqualTo(at)
    }

    @Test
    fun `dormir acaba a las dieciseis horas sin apuntar noche`() {
        val state = ModeState().startBeforeSleep(at, 0)

        assertThat(state.active(at.plus(Duration.ofHours(16)).minusMillis(1))!!.phase).isEqualTo(ModePhase.SLEEPING)
        assertThat(state.active(at.plus(Duration.ofHours(16)))).isNull()
        assertThat(state.nights).isEmpty()
        assertThat(state.questionDue(at.plus(Duration.ofHours(17)))).isFalse()
    }

    @Test
    fun `la pregunta sale a las tres horas y no a las dos`() {
        val state = ModeState().startBeforeSleep(at, 0)

        assertThat(state.questionDue(at.plus(Duration.ofHours(2)))).isFalse()
        assertThat(state.questionDue(at.plus(Duration.ofHours(3)))).isTrue()
    }

    @Test
    fun `no sigo durmiendo la quita treinta minutos o mas`() {
        val state = ModeState().startBeforeSleep(at, 0)
        val dismissed = state.dismissQuestion(at.plus(Duration.ofHours(3)).plus(Duration.ofMinutes(5)))

        assertThat(dismissed.questionDue(at.plus(Duration.ofHours(3)).plus(Duration.ofMinutes(34)))).isFalse()
        assertThat(dismissed.questionDue(at.plus(Duration.ofHours(3)).plus(Duration.ofMinutes(35)))).isTrue()
    }

    @Test
    fun `despertar cruza medianoche y cuenta para el dia en que despierta`() {
        val start = Instant.parse("2026-12-30T22:30:00Z") // 23:30 Madrid
        val wake = Instant.parse("2026-12-31T06:20:00Z") // 07:20 del dia 31
        val sleeping = ModeState().startBeforeSleep(start, 0)

        val woke = sleeping.wake(wake, zone, 60)

        assertThat(woke.nights).containsExactly(
            NightRecord(LocalDate.of(2026, 12, 31), asleepAt = start, wokeAt = wake),
        )
        val active = woke.active(wake)!!
        assertThat(active.phase).isEqualTo(ModePhase.FIRST_HOUR)
        assertThat(active.endsAt).isEqualTo(wake.plus(Duration.ofMinutes(60)))
        assertThat(woke.active(wake.plus(Duration.ofMinutes(60)))).isNull()
    }

    @Test
    fun `una siesta o un toque sin querer no cambian la noche ya apuntada`() {
        val night = NightRecord(LocalDate.of(2026, 12, 30), at.minus(Duration.ofHours(23)), at.minus(Duration.ofHours(15)))
        val state = ModeState(nights = listOf(night))

        val tap = state.startBeforeSleep(at.minus(Duration.ofMinutes(5)), 0).wake(at, zone, 60)
        val nap = state.startBeforeSleep(at.minus(Duration.ofHours(4)), 0).wake(at, zone, 60)
        val empty = ModeState().startBeforeSleep(at.minus(Duration.ofMinutes(179)), 0).wake(at, zone, 60)

        assertThat(tap.nights).containsExactly(night)
        assertThat(nap.nights).containsExactly(night)
        assertThat(empty.nights).isEmpty()
        assertThat(empty.active(at)!!.phase).isEqualTo(ModePhase.FIRST_HOUR)
    }

    @Test
    fun `salir antes de dormir no apunta noche`() {
        val state = ModeState().startBeforeSleep(at, 0)

        val stopped = state.stopEarly(at.plus(Duration.ofMinutes(10)), zone)

        assertThat(stopped.active(at.plus(Duration.ofMinutes(10)))).isNull()
        assertThat(stopped.nights).isEmpty()
    }

    @Test
    fun `me acuesto ya pasa a dormir en ese instante`() {
        val state = ModeState().startBeforeSleep(at, 90)
        val now = at.plus(Duration.ofMinutes(12))

        val sleeping = state.sleepNow(now)

        assertThat(sleeping.active(now)!!.phase).isEqualTo(ModePhase.SLEEPING)
        assertThat(sleeping.active(now)!!.startedAt).isEqualTo(now)
    }

    @Test
    fun `concentrarme dura lo elegido y hasta que lo pare no termina solo`() {
        val finite = ModeState().startFocus(at, 50)
        val forever = ModeState().startFocus(at, 0)

        assertThat(finite.active(at.plus(Duration.ofMinutes(49)))!!.endsAt).isEqualTo(at.plus(Duration.ofMinutes(50)))
        assertThat(finite.active(at.plus(Duration.ofMinutes(50)))).isNull()
        assertThat(forever.active(at.plus(Duration.ofDays(30)))!!.phase).isEqualTo(ModePhase.FOCUS)
        assertThat(forever.active(at.plus(Duration.ofDays(30)))!!.endsAt).isNull()
    }

    @Test
    fun `los fines son instantes y no se mueven con la zona o la hora de verano`() {
        val spring = Instant.parse("2026-03-29T00:30:00Z") // 01:30 en Madrid antes del cambio
        val state = ModeState().startFocus(spring, 90)
        val end = spring.plus(Duration.ofMinutes(90))

        assertThat(state.active(spring.plus(Duration.ofMinutes(89)))!!.endsAt).isEqualTo(end)
        assertThat(state.active(end)).isNull()
        assertThat(state.endsAt).isEqualTo(end)
    }

    @Test
    fun `solo se guardan las noches de los ultimos sesenta dias`() {
        val today = LocalDate.of(2026, 12, 30)
        val state = ModeState(
            nights = listOf(
                NightRecord(today.minusDays(60), at, at),
                NightRecord(today.minusDays(59), at, at),
                NightRecord(today, at, at),
            ),
        )

        val pruned = state.pruned(at, zone)

        assertThat(pruned.nights.map { it.date }).containsExactly(today.minusDays(59), today).inOrder()
    }

    @Test
    fun `las apps ignoradas y el telefono nunca se cierran por un modo`() {
        assertThat(closedByMode("com.raul.lockin", null, setOf("com.raul.lockin"))).isFalse()
        assertThat(closedByMode("com.android.settings", null, setOf("com.android.settings"))).isFalse()
        assertThat(closedByMode("com.android.dialer", null, setOf("com.android.dialer"))).isFalse()
        assertThat(closedByMode("com.example.leisure", null, setOf("com.example.leisure"))).isTrue()
    }
}
