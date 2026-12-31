package com.raul.lockin.core.domain.metrics

import com.raul.lockin.core.model.usage.ScreenInterval
import java.time.Duration
import java.time.Instant

internal object IntervalMath {

    fun overlapMillis(intervals: List<ScreenInterval>, start: Instant, end: Instant): Long {
        if (!end.isAfter(start)) return 0
        var total = 0L
        for (interval in intervals) {
            val from = maxOf(interval.start, start)
            val to = minOf(interval.end, end)
            if (to.isAfter(from)) total += Duration.between(from, to).toMillis()
        }
        return total
    }

    fun unlockedIntervals(screen: List<ScreenInterval>, keyguard: List<ScreenInterval>): List<ScreenInterval> {
        val bases = merge(screen)
        val cuts = merge(keyguard)
        if (cuts.isEmpty()) return bases
        val unlocked = mutableListOf<ScreenInterval>()
        for (base in bases) {
            val overlapping = cuts.filter { it.end.isAfter(base.start) && it.start.isBefore(base.end) }
            var cursor = base.start
            for (cut in overlapping) {
                if (cut.start.isAfter(cursor)) {
                    unlocked += ScreenInterval(cursor, cut.start)
                }
                cursor = maxOf(cursor, minOf(cut.end, base.end))
            }
            if (cursor.isBefore(base.end)) unlocked += ScreenInterval(cursor, base.end)
        }
        return unlocked
    }

    fun merge(intervals: List<ScreenInterval>): List<ScreenInterval> {
        val sorted = intervals.filter { it.end.isAfter(it.start) }.sortedBy { it.start }
        if (sorted.isEmpty()) return emptyList()
        val merged = mutableListOf<ScreenInterval>()
        var current = sorted.first()
        for (next in sorted.drop(1)) {
            current = if (!next.start.isAfter(current.end)) {
                ScreenInterval(current.start, maxOf(current.end, next.end))
            } else {
                merged += current
                next
            }
        }
        merged += current
        return merged
    }

    fun complement(intervals: List<ScreenInterval>, start: Instant, end: Instant): List<ScreenInterval> {
        if (!end.isAfter(start)) return emptyList()
        val clipped = merge(intervals).mapNotNull { interval ->
            val from = maxOf(interval.start, start)
            val to = minOf(interval.end, end)
            if (to.isAfter(from)) ScreenInterval(from, to) else null
        }
        val gaps = mutableListOf<ScreenInterval>()
        var cursor = start
        for (interval in clipped) {
            if (interval.start.isAfter(cursor)) gaps += ScreenInterval(cursor, interval.start)
            if (interval.end.isAfter(cursor)) cursor = interval.end
            if (!cursor.isBefore(end)) break
        }
        if (cursor.isBefore(end)) gaps += ScreenInterval(cursor, end)
        return gaps
    }
}
