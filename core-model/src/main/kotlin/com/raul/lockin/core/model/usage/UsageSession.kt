package com.raul.lockin.core.model.usage

import java.time.Duration
import java.time.Instant

enum class SessionSource {
    USAGE_STATS,
    ACCESSIBILITY,
}

data class UsageSession(
    val packageName: String,
    val start: Instant,
    val end: Instant,
    val source: SessionSource = SessionSource.USAGE_STATS,
    val isLive: Boolean = false,
) {
    init {
        require(!end.isBefore(start)) { "session end must be >= start" }
        require(packageName.isNotBlank()) { "packageName must not be blank" }
    }

    val duration: Duration get() = Duration.between(start, end)
}

data class ScreenInterval(val start: Instant, val end: Instant) {
    init {
        require(!end.isBefore(start)) { "interval end must be >= start" }
    }

    val duration: Duration get() = Duration.between(start, end)
}

data class UsageCoverage(val start: Instant, val end: Instant) {
    init {
        require(!end.isBefore(start)) { "coverage end must be >= start" }
    }

    val hasData: Boolean get() = end.isAfter(start)
}
