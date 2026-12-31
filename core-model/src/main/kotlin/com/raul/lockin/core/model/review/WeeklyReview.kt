package com.raul.lockin.core.model.review

import java.time.Instant
import java.time.LocalDate

/** Stored locally and never scored. */
data class WeeklyReview(
    val isoWeek: String,
    val weekStart: LocalDate,
    val achievement: String,
    val pattern: String,
    val experiment: String,
    val savedAt: Instant,
) {
    init {
        require(isoWeek.isNotBlank()) { "isoWeek must not be blank" }
        require(achievement.isNotBlank()) { "achievement must not be blank" }
        require(pattern.isNotBlank()) { "pattern must not be blank" }
        require(experiment.isNotBlank()) { "experiment must not be blank" }
    }
}
