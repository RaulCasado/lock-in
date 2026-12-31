package com.raul.lockin.core.model.metrics

import java.time.Instant
import java.time.LocalDate

data class AppUsage(val packageName: String, val seconds: Long) {
    init {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(seconds >= 0) { "seconds must be >= 0" }
    }
}

/** Recalculable from raw events while they exist; after 14-day retention it is the only record. */
data class DailyMetrics(
    val date: LocalDate,
    val screenTimeSec: Long = 0,
    val unlocks: Int = 0,
    val leisureSec: Long = 0,
    val firstHourSec: Long = 0,
    val preSleepLeisureSec: Long = 0,
    val screenFreeBlocks: Int = 0,
    val coverageStart: Instant? = null,
    val coverageEnd: Instant? = null,
    val appUsage: List<AppUsage> = emptyList(),
) {
    init {
        require(screenTimeSec >= 0) { "screenTimeSec must be >= 0" }
        require(unlocks >= 0) { "unlocks must be >= 0" }
        require(leisureSec >= 0) { "leisureSec must be >= 0" }
        require(firstHourSec >= 0) { "firstHourSec must be >= 0" }
        require(preSleepLeisureSec >= 0) { "preSleepLeisureSec must be >= 0" }
        require(screenFreeBlocks >= 0) { "screenFreeBlocks must be >= 0" }
        require(
            (coverageStart == null && coverageEnd == null) ||
                (coverageStart != null && coverageEnd != null),
        ) {
            "coverage start and end must be set together"
        }
        require(coverageStart == null || !coverageEnd!!.isBefore(coverageStart)) {
            "coverage end must be >= start"
        }
    }

    val hasCoverage: Boolean get() = coverageStart != null && coverageEnd!!.isAfter(coverageStart)

    /** Legacy rows can have valid data without coverage. */
    val hasObservedData: Boolean
        get() = hasCoverage ||
            screenTimeSec > 0 ||
            unlocks > 0 ||
            leisureSec > 0 ||
            firstHourSec > 0 ||
            preSleepLeisureSec > 0 ||
            screenFreeBlocks > 0 ||
            appUsage.isNotEmpty()

    fun appSeconds(packageName: String): Long = appUsage.firstOrNull { it.packageName == packageName }?.seconds ?: 0
}
