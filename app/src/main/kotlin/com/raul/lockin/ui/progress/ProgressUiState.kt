package com.raul.lockin.ui.progress

import com.raul.lockin.core.platform.setup.UsageAccessStatus

data class ProgressUiState(
    val days: List<ProgressDayUi>,
    val averageScreenMin: Int,
    val baselineScreenMin: Int? = null,
    val averageLeisureMin: Int,
    val baselineLeisureMin: Int? = null,
    val daysWithData: Int,
    val access: UsageAccessStatus?,
    val latestReview: WeeklyReviewUi?,
    val reviewWeekLabel: String,
    val hasLeisure: Boolean = true,
    val importError: Boolean = false,
    val pauseOutcomes: PauseOutcomesUi = PauseOutcomesUi(),
) {
    val missingDays: Int get() = (DAYS_IN_WEEK - daysWithData).coerceAtLeast(0)

    companion object {
        const val DAYS_IN_WEEK = 7
    }
}

data class PauseOutcomesUi(
    val pauses: Int = 0,
    val closed: Int = 0,
    val left: Int = 0,
    val reopenedSoon: Int = 0,
    val apps: List<PauseAppOutcomeUi> = emptyList(),
)

data class PauseAppOutcomeUi(
    val label: String,
    val pauses: Int,
    val closed: Int,
)

data class ProgressDayUi(
    val dateLabel: String,
    val weekdayLabel: String,
    val screenTimeSec: Long,
    val hasData: Boolean,
    val isToday: Boolean = false,
)

data class WeeklyReviewUi(
    val achievement: String,
    val pattern: String,
    val experiment: String,
)

sealed interface ProgressEvent {
    data object ReviewSaved : ProgressEvent
    data object ReviewInvalid : ProgressEvent
}

internal enum class DifferenceKind { MORE, LESS, EQUAL, NO_DATA }

internal data class ProgressDifference(val kind: DifferenceKind, val minutes: Int = 0)

internal fun progressDifference(averageMin: Int, baselineMin: Int?, hasData: Boolean): ProgressDifference? = when {
    !hasData -> ProgressDifference(DifferenceKind.NO_DATA)
    baselineMin == null -> null
    averageMin > baselineMin -> ProgressDifference(DifferenceKind.MORE, averageMin - baselineMin)
    averageMin < baselineMin -> ProgressDifference(DifferenceKind.LESS, baselineMin - averageMin)
    else -> ProgressDifference(DifferenceKind.EQUAL)
}
