package com.raul.lockin.core.domain.metrics

import com.raul.lockin.core.model.metrics.DailyMetrics
import java.time.LocalDate

data class ProgressBaseline(val screenMinutes: Int, val leisureMinutes: Int)

fun progressBaseline(metrics: List<DailyMetrics>, today: LocalDate): ProgressBaseline? {
    val observed = metrics.filter { it.hasObservedData && it.date.isBefore(today) }.sortedBy { it.date }
    if (observed.size <= BASELINE_DAYS) return null
    val sample = observed.take(BASELINE_DAYS)
    return ProgressBaseline(
        screenMinutes = (sample.sumOf { it.screenTimeSec } / BASELINE_DAYS / 60).toInt(),
        leisureMinutes = (sample.sumOf { it.leisureSec } / BASELINE_DAYS / 60).toInt(),
    )
}

const val BASELINE_DAYS = 7
