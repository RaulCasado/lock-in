package com.raul.lockin.core.domain.metrics

import com.raul.lockin.core.domain.metrics.IntervalMath.complement
import com.raul.lockin.core.domain.metrics.IntervalMath.merge
import com.raul.lockin.core.domain.metrics.IntervalMath.overlapMillis
import com.raul.lockin.core.domain.metrics.IntervalMath.unlockedIntervals
import com.raul.lockin.core.domain.mode.NightRecord
import com.raul.lockin.core.domain.usage.SessionizationResult
import com.raul.lockin.core.domain.usage.UsageSessionizer
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.metrics.AppUsage
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.usage.ScreenInterval
import com.raul.lockin.core.model.usage.UsageEvent
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class MetricsParams(
    val firstHourMinutes: Int = 60,
    val preSleepWindowStart: LocalTime = LocalTime.of(20, 0),
    val preSleepWindowEnd: LocalTime = LocalTime.of(8, 0),
    val preSleepGapMinutes: Int = 180,
    val preSleepBufferMinutes: Int = 30,
    val screenFreeStartHour: Int = 9,
    val screenFreeEndHour: Int = 21,
    val screenFreeBlockMinutes: Int = 60,
    val leisurePackages: Set<String> = emptySet(),
    val ignoredPackages: Set<String> = emptySet(),
    val asleepAt: Instant? = null,
    val wokeAt: Instant? = null,
) {
    companion object {
        fun from(
            settings: AppSettings,
            ignoredPackages: Set<String>,
            date: LocalDate,
            night: NightRecord? = null,
        ): MetricsParams = MetricsParams(
            firstHourMinutes = settings.firstHourMinutes,
            preSleepWindowStart = settings.preSleepWindowStart,
            preSleepWindowEnd = settings.preSleepWindowEnd,
            preSleepGapMinutes = settings.preSleepGapMinutes,
            preSleepBufferMinutes = settings.preSleepBufferMinutes,
            screenFreeStartHour = settings.screenFreeStartHour,
            screenFreeEndHour = settings.screenFreeEndHour,
            screenFreeBlockMinutes = settings.screenFreeBlockMinutes,
            leisurePackages = settings.leisurePackagesOn(date),
            ignoredPackages = ignoredPackages,
            asleepAt = night?.asleepAt,
            wokeAt = night?.wokeAt,
        )
    }
}

data class MetricsContext(
    val date: LocalDate,
    val now: Instant,
    val zoneId: ZoneId,
    val params: MetricsParams,
    val initiallyInteractive: Boolean = false,
)

private data class DayBounds(val start: Instant, val end: Instant)

class MetricsCalculator(private val sessionizer: UsageSessionizer = UsageSessionizer()) {

    fun calculate(events: List<UsageEvent>, context: MetricsContext): DailyMetrics {
        val bounds = dayBounds(context)
        val windowEnd = minOf(context.now, bounds.end)
        val queryStart = context.date.minusDays(1).atStartOfDay(context.zoneId).toInstant()

        val result = sessionizer.sessionize(
            events = events,
            windowStart = queryStart,
            windowEnd = windowEnd,
            now = context.now,
            ignoredPackages = context.params.ignoredPackages,
        )

        val screen = effectiveScreenIntervals(result, context, bounds)
        val unlocked = unlockedIntervals(screen, result.keyguardIntervals)
        val unlocks = result.unlockTimestamps.count { !it.isBefore(bounds.start) && it.isBefore(bounds.end) }
        val appUsage = appUsage(result, unlocked, bounds.start, bounds.end)
        val leisure = appUsage.filter { it.packageName in context.params.leisurePackages }.sumOf { it.seconds }
        val sleepGap = sleepGap(screen, context)
        val firstHour = firstHourSeconds(result, unlocked, sleepGap, context)
        val preSleep = preSleepLeisureSeconds(result, unlocked, sleepGap, context)
        val coverage = coverage(result, bounds.start, bounds.end)
        val blocks = screenFreeBlocks(screen, context, hasCoverage = coverage != null)

        return DailyMetrics(
            date = context.date,
            screenTimeSec = appUsage.sumOf { it.seconds },
            unlocks = unlocks,
            leisureSec = leisure,
            firstHourSec = firstHour,
            preSleepLeisureSec = preSleep,
            screenFreeBlocks = blocks,
            coverageStart = coverage?.start,
            coverageEnd = coverage?.end,
            appUsage = appUsage,
        )
    }

    private fun effectiveScreenIntervals(result: SessionizationResult, context: MetricsContext, bounds: DayBounds): List<ScreenInterval> {
        if (result.screenIntervals.isNotEmpty()) return merge(result.screenIntervals)
        // Some OEMs omit SCREEN_* events; PowerManager only tells the current state.
        if (context.initiallyInteractive && isCurrentDayObservation(result, context, bounds)) {
            val start = maxOf(bounds.start, result.coverage.start)
            val end = minOf(context.now, bounds.end)
            if (end.isAfter(start)) return listOf(ScreenInterval(start, end))
        }
        return merge(result.sessions.map { ScreenInterval(it.start, it.end) })
    }

    private fun isCurrentDayObservation(result: SessionizationResult, context: MetricsContext, bounds: DayBounds): Boolean =
        !context.now.isBefore(bounds.start) &&
            context.now.isBefore(bounds.end) &&
            result.coverage.hasData &&
            !result.coverage.end.isBefore(bounds.start)

    private fun appUsage(
        result: SessionizationResult,
        unlocked: List<ScreenInterval>,
        from: Instant,
        to: Instant,
    ): List<AppUsage> {
        val totals = mutableMapOf<String, Long>()
        for (session in result.sessions) {
            val millis = overlapMillis(unlocked, maxOf(session.start, from), minOf(session.end, to))
            if (millis > 0) totals[session.packageName] = (totals[session.packageName] ?: 0) + millis
        }
        return totals.map { (packageName, millis) -> AppUsage(packageName, millis / MILLIS_PER_SECOND) }
            .filter { it.seconds > 0 }
            .sortedWith(compareByDescending<AppUsage> { it.seconds }.thenBy { it.packageName })
    }

    private fun firstHourSeconds(
        result: SessionizationResult,
        unlocked: List<ScreenInterval>,
        sleepGap: ScreenInterval?,
        context: MetricsContext,
    ): Long {
        val bounds = dayBounds(context)
        val nightEnd = context.date.atTime(context.params.preSleepWindowEnd).atZone(context.zoneId).toInstant()
        val wakeUp = sleepGap?.end?.takeIf { it.isAfter(bounds.start) }
        val from = wakeUp ?: bounds.start
        val start = context.params.wokeAt
            ?: result.unlockTimestamps.firstOrNull { !it.isBefore(from) && it.isBefore(bounds.end) }
                ?.takeIf { wakeUp != null || !context.now.isBefore(nightEnd) }
            ?: return 0
        val to = minOf(start.plus(Duration.ofMinutes(context.params.firstHourMinutes.toLong())), bounds.end)
        return appUsage(result, unlocked, start, to).sumOf { it.seconds }
    }

    private fun sleepGap(screen: List<ScreenInterval>, context: MetricsContext): ScreenInterval? {
        val windowEnd = minOf(context.date.atTime(context.params.preSleepWindowEnd).atZone(context.zoneId).toInstant(), context.now)
        return complement(screen, nightStart(context), windowEnd)
            .filter { it.duration >= Duration.ofMinutes(context.params.preSleepGapMinutes.toLong()) }
            .maxByOrNull { it.duration }
    }

    private fun nightStart(context: MetricsContext): Instant {
        val start = context.params.preSleepWindowStart
        return (if (start.isBefore(context.params.preSleepWindowEnd)) context.date else context.date.minusDays(1))
            .atTime(start).atZone(context.zoneId).toInstant()
    }

    private fun preSleepLeisureSeconds(
        result: SessionizationResult,
        unlocked: List<ScreenInterval>,
        sleepGap: ScreenInterval?,
        context: MetricsContext,
    ): Long {
        val asleepAt = context.params.asleepAt ?: sleepGap?.start ?: return 0
        val bufferStart = asleepAt.minus(Duration.ofMinutes(context.params.preSleepBufferMinutes.toLong()))
        val from = if (context.params.asleepAt == null) maxOf(bufferStart, nightStart(context)) else bufferStart
        return appUsage(result, unlocked, from, asleepAt)
            .filter { it.packageName in context.params.leisurePackages }
            .sumOf { it.seconds }
    }

    private fun screenFreeBlocks(screen: List<ScreenInterval>, context: MetricsContext, hasCoverage: Boolean): Int {
        if (!hasCoverage) return 0
        val start = context.date.atTime(context.params.screenFreeStartHour, 0).atZone(context.zoneId).toInstant()
        val configuredEnd = if (context.params.screenFreeEndHour == 24) {
            context.date.plusDays(1).atStartOfDay(context.zoneId).toInstant()
        } else {
            context.date.atTime(context.params.screenFreeEndHour, 0).atZone(context.zoneId).toInstant()
        }
        val end = minOf(configuredEnd, context.now)
        if (!end.isAfter(start)) return 0
        val minimum = Duration.ofMinutes(context.params.screenFreeBlockMinutes.toLong())
        return complement(screen, start, end).count { it.duration >= minimum }
    }

    private fun coverage(result: SessionizationResult, dayStart: Instant, dayEnd: Instant): ScreenInterval? {
        if (!result.coverage.hasData) return null
        val start = maxOf(result.coverage.start, dayStart)
        val end = minOf(result.coverage.end, dayEnd)
        return if (end.isAfter(start)) ScreenInterval(start, end) else null
    }

    private fun dayBounds(context: MetricsContext): DayBounds {
        val start = context.date.atStartOfDay(context.zoneId).toInstant()
        val end = context.date.plusDays(1).atStartOfDay(context.zoneId).toInstant()
        return DayBounds(start, end)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
