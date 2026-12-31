package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class DstDayLengthTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val calculator = MetricsCalculator()
    private val params = MetricsParams()

    @Test
    fun `25 de octubre de 2026 dura 25 horas`() {
        val metrics = calculateWholeDayOpen(LocalDate.of(2026, 10, 25))

        assertThat(metrics.screenTimeSec).isEqualTo(90_000)
    }

    @Test
    fun `29 de marzo de 2026 dura 23 horas`() {
        val metrics = calculateWholeDayOpen(LocalDate.of(2026, 3, 29))

        assertThat(metrics.screenTimeSec).isEqualTo(82_800)
    }

    private fun calculateWholeDayOpen(date: LocalDate): DailyMetrics {
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        val events = listOf(
            UsageEvent("android", Type.SCREEN_INTERACTIVE, start),
            UsageEvent("com.example", Type.ACTIVITY_RESUMED, start),
            UsageEvent("com.example", Type.ACTIVITY_PAUSED, end),
            UsageEvent("android", Type.SCREEN_NON_INTERACTIVE, end),
        )
        return calculator.calculate(events, MetricsContext(date, end.plusSeconds(3_600), zone, params))
    }
}
