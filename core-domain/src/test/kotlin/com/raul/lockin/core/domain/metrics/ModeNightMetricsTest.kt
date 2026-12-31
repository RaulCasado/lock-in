package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class ModeNightMetricsTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val date = LocalDate.of(2026, 11, 14)
    private val calculator = MetricsCalculator()

    @Test
    fun `antes de dormir usa la hora de acostarse del boton`() {
        val previous = date.minusDays(1)
        val events = arrayOf(
            event(Type.SCREEN_INTERACTIVE, 20, 0, previous),
            event("com.leisure", Type.ACTIVITY_RESUMED, 21, 30, previous),
            event("com.leisure", Type.ACTIVITY_PAUSED, 22, 0, previous),
            event(Type.SCREEN_NON_INTERACTIVE, 23, 30, previous),
            event(Type.SCREEN_INTERACTIVE, 7, 0, date),
            event(Type.SCREEN_NON_INTERACTIVE, 8, 0, date),
        )
        val natural = calculate(events, params())
        val button = calculate(events, params(asleepAt = at(previous, 22, 0)))

        assertThat(natural.preSleepLeisureSec).isEqualTo(0)
        assertThat(button.preSleepLeisureSec).isEqualTo(1_800)
    }

    @Test
    fun `primera hora usa la hora de despertar del boton y si falta se calcula igual`() {
        val events = arrayOf(
            event(Type.SCREEN_INTERACTIVE, 6, 0),
            event(Type.KEYGUARD_HIDDEN, 6, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 6, 10),
            event("com.other", Type.ACTIVITY_PAUSED, 6, 20),
            event(Type.SCREEN_NON_INTERACTIVE, 6, 30),
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event(Type.KEYGUARD_HIDDEN, 8, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 10),
            event("com.other", Type.ACTIVITY_PAUSED, 8, 30),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 0),
        )
        val natural = calculate(events, params())
        val button = calculate(events, params(wokeAt = at(date, 8, 0)))

        assertThat(natural.firstHourSec).isEqualTo(600)
        assertThat(button.firstHourSec).isEqualTo(1_200)
    }

    @Test
    fun `la primera hora del boton empieza al pulsarlo aunque el movil ya este desbloqueado`() {
        val events = arrayOf(
            event(Type.SCREEN_INTERACTIVE, 7, 58),
            event(Type.KEYGUARD_HIDDEN, 7, 58),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 0),
            event("com.other", Type.ACTIVITY_PAUSED, 8, 20),
            event(Type.SCREEN_NON_INTERACTIVE, 8, 30),
            event(Type.SCREEN_INTERACTIVE, 12, 0),
            event(Type.KEYGUARD_HIDDEN, 12, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 12, 0),
            event("com.other", Type.ACTIVITY_PAUSED, 12, 50),
            event(Type.SCREEN_NON_INTERACTIVE, 13, 0),
        )

        assertThat(calculate(events, params(wokeAt = at(date, 8, 0))).firstHourSec).isEqualTo(1_200)
    }

    @Test
    fun `acostarse con el boton antes de que empiece la noche cuenta el ocio de antes`() {
        val previous = date.minusDays(1)
        val events = arrayOf(
            event(Type.SCREEN_INTERACTIVE, 19, 0, previous),
            event("com.leisure", Type.ACTIVITY_RESUMED, 19, 0, previous),
            event("com.leisure", Type.ACTIVITY_PAUSED, 19, 30, previous),
            event(Type.SCREEN_NON_INTERACTIVE, 19, 30, previous),
            event(Type.SCREEN_INTERACTIVE, 7, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 8, 0),
        )

        assertThat(calculate(events, params(asleepAt = at(previous, 19, 30))).preSleepLeisureSec).isEqualTo(1_800)
    }

    private fun params(asleepAt: Instant? = null, wokeAt: Instant? = null) = MetricsParams(
        firstHourMinutes = 60,
        preSleepBufferMinutes = 0,
        leisurePackages = setOf("com.leisure"),
        asleepAt = asleepAt,
        wokeAt = wokeAt,
    )

    private fun calculate(events: Array<UsageEvent>, params: MetricsParams) =
        calculator.calculate(events.toList(), MetricsContext(date, at(date, 23, 59), zone, params.copy(preSleepBufferMinutes = 30)))

    private fun event(
        packageName: String,
        type: Type,
        hour: Int,
        minute: Int,
        date: LocalDate = this.date,
    ): UsageEvent = UsageEvent(packageName, type, date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant())

    private fun event(
        type: Type,
        hour: Int,
        minute: Int,
        date: LocalDate = this.date,
    ): UsageEvent = event("android", type, hour, minute, date)

    private fun at(date: LocalDate, hour: Int, minute: Int): Instant = date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant()
}
