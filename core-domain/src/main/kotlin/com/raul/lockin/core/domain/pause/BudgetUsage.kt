package com.raul.lockin.core.domain.pause

import java.time.Duration
import java.time.Instant

object BudgetUsage {

    fun reconciledSeconds(
        importedSeconds: Long,
        foregroundStartedAt: Instant?,
        lastImport: Instant?,
        now: Instant,
        dayStart: Instant,
    ): Long {
        val imported = importedSeconds.coerceAtLeast(0)
        if (foregroundStartedAt == null) return imported
        val boundary = when {
            lastImport == null -> foregroundStartedAt
            lastImport.isAfter(foregroundStartedAt) -> lastImport
            else -> foregroundStartedAt
        }
        val liveStart = maxOf(boundary, dayStart)
        val live = Duration.between(liveStart, now).seconds.coerceAtLeast(0)
        return imported + live
    }
}
