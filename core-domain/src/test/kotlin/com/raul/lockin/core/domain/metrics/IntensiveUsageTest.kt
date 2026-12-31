package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class IntensiveUsageTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val date = LocalDate.of(2026, 11, 14)
    private val calculator = MetricsCalculator()
    private val params = MetricsParams()

    @Test
    fun `300 sesiones en un dia suman exactamente 10 horas y no pasan de 24`() {
        val start = at(date, 8, 0)
        val events = mutableListOf<UsageEvent>(
            UsageEvent("android", Type.SCREEN_INTERACTIVE, start),
        )
        repeat(300) { index ->
            val sessionStart = start.plusSeconds(index * 121L)
            events += UsageEvent("com.example", Type.ACTIVITY_RESUMED, sessionStart)
            events += UsageEvent("com.example", Type.ACTIVITY_PAUSED, sessionStart.plusSeconds(120))
        }
        val end = start.plusSeconds(299 * 121L + 121L)
        events += UsageEvent("android", Type.SCREEN_NON_INTERACTIVE, end)
        val now = date.plusDays(1).atStartOfDay(zone).toInstant()

        val metrics = calculator.calculate(events, MetricsContext(date, now, zone, params))

        assertThat(metrics.screenTimeSec).isEqualTo(36_000)
        assertThat(metrics.screenTimeSec).isAtMost(86_400)
        assertThat(metrics.appUsage.sumOf { it.seconds }).isEqualTo(36_000)
    }

    @Test
    fun `pantalla encendida dos horas sin app en primer plano no suma tiempo`() {
        val events = listOf(
            UsageEvent("android", Type.SCREEN_INTERACTIVE, at(date, 8, 0)),
            UsageEvent("android", Type.SCREEN_NON_INTERACTIVE, at(date, 10, 0)),
        )

        val metrics = calculator.calculate(events, MetricsContext(date, at(date, 23, 59), zone, params))

        assertThat(metrics.screenTimeSec).isEqualTo(0)
        assertThat(metrics.appUsage).isEmpty()
    }

    @Test
    fun `apagar el movil con una app abierta solo cuenta hasta el apagado`() {
        val events = listOf(
            UsageEvent("android", Type.SCREEN_INTERACTIVE, at(date, 10, 0)),
            UsageEvent("com.example", Type.ACTIVITY_RESUMED, at(date, 10, 0)),
            UsageEvent("android", Type.DEVICE_SHUTDOWN, at(date, 10, 5)),
        )

        val metrics = calculator.calculate(events, MetricsContext(date, at(date, 23, 0), zone, params))

        assertThat(metrics.screenTimeSec).isEqualTo(300)
        assertThat(metrics.appUsage.single().seconds).isEqualTo(300)
        assertThat(metrics.coverageEnd).isEqualTo(at(date, 10, 5))
    }

    private fun at(date: LocalDate, hour: Int, minute: Int): Instant = date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant()
}
