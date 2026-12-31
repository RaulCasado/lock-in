package com.raul.lockin.ui.progress

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.BarChart
import com.raul.lockin.core.designsystem.components.BarChartBar
import com.raul.lockin.ui.common.durationLabel

@Composable
internal fun ProgressChart(state: ProgressUiState, modifier: Modifier = Modifier) {
    val days = state.days
    val noData = stringResource(R.string.progress_no_data)
    val baselineMin = state.baselineScreenMin
    val maxSeconds = maxOf(baselineMin?.times(60L) ?: 0L, days.maxOfOrNull { it.screenTimeSec } ?: 0L).coerceAtLeast(1L)
    val bars = days.map { day ->
        val valueLabel = if (day.hasData) durationLabel((day.screenTimeSec / 60).toInt()) else noData
        BarChartBar(
            label = day.weekdayLabel,
            valueLabel = valueLabel,
            fraction = if (day.hasData) (day.screenTimeSec.toFloat() / maxSeconds).coerceAtLeast(0.01f) else 0f,
            hasData = day.hasData,
            isToday = day.isToday,
            description = stringResource(R.string.progress_chart_bar_description, day.weekdayLabel, valueLabel),
            selectedLabel = stringResource(
                R.string.progress_chart_selected,
                day.weekdayLabel,
                day.dateLabel,
                valueLabel,
            ),
        )
    }
    BarChart(
        bars = bars,
        baselineFraction = baselineMin?.let { (it * 60f / maxSeconds.toFloat()).coerceIn(0f, 1f) },
        baselineLabel = baselineMin?.let { stringResource(R.string.progress_baseline_label, durationLabel(it)) },
        summary = stringResource(R.string.progress_chart_summary, bars.joinToString(", ") { it.description }),
        modifier = modifier,
    )
}
