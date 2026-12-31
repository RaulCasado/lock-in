package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.metrics.DailyMetrics
import java.time.LocalDate
import org.junit.Test

class ProgressBaselineTest {

    private val today = LocalDate.of(2026, 12, 20)

    @Test
    fun `la media sale de los siete primeros dias con datos sin contar hoy ni los vacios`() {
        val firstSeven = listOf(
            day(19, screenMin = 100, leisureMin = 10),
            day(17, screenMin = 110, leisureMin = 11),
            day(16, screenMin = 120, leisureMin = 12),
            day(15, screenMin = 130, leisureMin = 13),
            day(14, screenMin = 140, leisureMin = 14),
            day(13, screenMin = 150, leisureMin = 15),
            day(12, screenMin = 160, leisureMin = 16),
        )
        val metrics = listOf(
            day(0, screenMin = 999, leisureMin = 999),
            DailyMetrics(date = today.minusDays(18)),
            DailyMetrics(date = today.minusDays(11)),
            day(10, screenMin = 500, leisureMin = 500),
        ) + firstSeven.reversed()

        val baseline = progressBaseline(metrics, today)

        assertThat(baseline).isEqualTo(ProgressBaseline(screenMinutes = 130, leisureMinutes = 13))
    }

    @Test
    fun `con seis dias con datos no hay inicio`() {
        val metrics = (0..5).map { day((10 + it).toLong(), screenMin = 100, leisureMin = 20) }

        assertThat(progressBaseline(metrics, today)).isNull()
    }

    @Test
    fun `con siete dias y ninguno posterior no hay comparacion`() {
        val metrics = (1..7).map { day(it.toLong(), screenMin = 100, leisureMin = 20) } +
            day(0, screenMin = 300, leisureMin = 60)

        assertThat(progressBaseline(metrics, today)).isNull()
    }

    @Test
    fun `un dia posterior sin datos no cuenta como dia completo`() {
        val metrics = (1..7).map { day((10 + it).toLong(), screenMin = 100, leisureMin = 20) } +
            DailyMetrics(date = today.minusDays(2))

        assertThat(progressBaseline(metrics, today)).isNull()
    }

    @Test
    fun `el dia posterior puede ser cualquiera despues de los siete primeros`() {
        val metrics = (1..8).map { day((10 + it).toLong(), screenMin = 100 + it, leisureMin = 20 + it) }

        val baseline = progressBaseline(metrics, today)

        assertThat(baseline).isEqualTo(ProgressBaseline(screenMinutes = 105, leisureMinutes = 25))
    }

    private fun day(daysAgo: Long, screenMin: Int, leisureMin: Int) = DailyMetrics(
        date = today.minusDays(daysAgo),
        screenTimeSec = screenMin * 60L,
        leisureSec = leisureMin * 60L,
    )
}
