package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class NightWindowMetricsTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val date = LocalDate.of(2026, 11, 14)
    private val calculator = MetricsCalculator()

    @Test
    fun `una noche normal empieza la vispera y cuenta el ocio antes de dormir`() {
        val previous = date.minusDays(1)
        val metrics = calculate(
            date = date,
            params = params(LocalTime.of(20, 0), LocalTime.of(8, 0)),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 20, 0, date = previous),
                event("com.leisure", Type.ACTIVITY_RESUMED, 21, 30, date = previous),
                event("com.leisure", Type.ACTIVITY_PAUSED, 22, 0, date = previous),
                event(Type.SCREEN_NON_INTERACTIVE, 22, 0, date = previous),
                event(Type.SCREEN_INTERACTIVE, 7, 0, date = date),
                event(Type.SCREEN_NON_INTERACTIVE, 8, 0, date = date),
            ),
        )

        assertThat(metrics.preSleepLeisureSec).isEqualTo(1_800)
    }

    @Test
    fun `una noche de dia usa el mismo dia y no una ventana de treinta y dos horas`() {
        val metrics = calculate(
            date = date,
            params = params(LocalTime.of(8, 0), LocalTime.of(16, 0)),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 8, 0, date = date),
                event("com.leisure", Type.ACTIVITY_RESUMED, 10, 30, date = date),
                event("com.leisure", Type.ACTIVITY_PAUSED, 11, 0, date = date),
                event(Type.SCREEN_NON_INTERACTIVE, 11, 0, date = date),
                event(Type.SCREEN_INTERACTIVE, 15, 0, date = date),
                event(Type.SCREEN_NON_INTERACTIVE, 16, 0, date = date),
            ),
        )

        assertThat(metrics.preSleepLeisureSec).isEqualTo(1_800)
    }

    @Test
    fun `una noche que empieza a las cero usa el mismo dia`() {
        val metrics = calculate(
            date = date,
            params = params(LocalTime.of(0, 0), LocalTime.of(8, 0)),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 0, 0, date = date),
                event("com.leisure", Type.ACTIVITY_RESUMED, 2, 30, date = date),
                event("com.leisure", Type.ACTIVITY_PAUSED, 3, 0, date = date),
                event(Type.SCREEN_NON_INTERACTIVE, 3, 0, date = date),
                event(Type.SCREEN_INTERACTIVE, 7, 0, date = date),
                event(Type.SCREEN_NON_INTERACTIVE, 8, 0, date = date),
            ),
        )

        assertThat(metrics.preSleepLeisureSec).isEqualTo(1_800)
    }

    @Test
    fun `la noche del cambio de marzo respeta la hora local`() {
        val springDay = LocalDate.of(2026, 3, 29)
        val previous = springDay.minusDays(1)
        val metrics = calculate(
            date = springDay,
            params = params(LocalTime.of(20, 0), LocalTime.of(8, 0)),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 20, 0, date = previous),
                event("com.leisure", Type.ACTIVITY_RESUMED, 21, 30, date = previous),
                event("com.leisure", Type.ACTIVITY_PAUSED, 22, 0, date = previous),
                event(Type.SCREEN_NON_INTERACTIVE, 22, 0, date = previous),
                event(Type.SCREEN_INTERACTIVE, 7, 0, date = springDay),
                event(Type.SCREEN_NON_INTERACTIVE, 8, 0, date = springDay),
            ),
        )

        assertThat(metrics.preSleepLeisureSec).isEqualTo(1_800)
    }

    @Test
    fun `la noche del cambio de octubre respeta la hora local`() {
        val autumnDay = LocalDate.of(2026, 10, 25)
        val previous = autumnDay.minusDays(1)
        val metrics = calculate(
            date = autumnDay,
            params = params(LocalTime.of(20, 0), LocalTime.of(8, 0)),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 20, 0, date = previous),
                event("com.leisure", Type.ACTIVITY_RESUMED, 21, 30, date = previous),
                event("com.leisure", Type.ACTIVITY_PAUSED, 22, 0, date = previous),
                event(Type.SCREEN_NON_INTERACTIVE, 22, 0, date = previous),
                event(Type.SCREEN_INTERACTIVE, 7, 0, date = autumnDay),
                event(Type.SCREEN_NON_INTERACTIVE, 8, 0, date = autumnDay),
            ),
        )

        assertThat(metrics.preSleepLeisureSec).isEqualTo(1_800)
    }

    private fun params(start: LocalTime, end: LocalTime) = MetricsParams(
        preSleepWindowStart = start,
        preSleepWindowEnd = end,
        leisurePackages = setOf("com.leisure"),
    )

    private fun calculate(date: LocalDate, params: MetricsParams, events: Array<UsageEvent>) =
        calculator.calculate(events.toList(), MetricsContext(date, at(date, 23, 59), zone, params))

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
