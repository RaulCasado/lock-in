package com.raul.lockin.core.domain.scroll

import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.ScrollClosure
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ScrollState(
    val day: LocalDate? = null,
    val shifts: Int = 0,
    val spent: Duration = Duration.ZERO,
    val closedUntil: Instant? = null,
)

sealed interface ScrollStatus {
    data class Open(val remaining: Duration) : ScrollStatus

    data class Closed(val until: Instant) : ScrollStatus

    data object AutomaticTimeOff : ScrollStatus
}

fun ScrollState.add(
    from: Instant,
    to: Instant,
    clock: Clock,
    closure: ScrollClosure,
): ScrollState {
    if (!closure.enabled) return this
    if (!clock.isAutomatic()) return this
    val zone = clock.zoneId()
    val day = to.atZone(zone).toLocalDate()
    val base = onDay(day, zone)
    if (!to.isAfter(from)) return base
    val start = maxOf(from, day.atStartOfDay(zone).toInstant(), base.closedUntil ?: from)
    if (!to.isAfter(start)) return base.copy(closedUntil = base.closedUntil?.takeIf { it.isAfter(to) })
    return base.copy(spent = base.spent + Duration.between(start, to), closedUntil = null).settle(to, clock, closure)
}

fun ScrollState.settle(now: Instant, clock: Clock, closure: ScrollClosure): ScrollState {
    if (!closure.enabled || !clock.isAutomatic()) return this
    val zone = clock.zoneId()
    val day = now.atZone(zone).toLocalDate()
    val current = onDay(day, zone)
    if (current.spent < Duration.ofMinutes(closure.minutes.toLong())) return this
    val shifts = current.shifts + 1
    val close = now.plus(Duration.ofMinutes(closure.closedMinutes.toLong()))
    val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant()
    val end = if (closure.timesPerDay?.let { shifts >= it } == true) maxOf(close, dayEnd) else close
    return ScrollState(day, shifts, Duration.ZERO, end)
}

fun ScrollState.status(now: Instant, clock: Clock, closure: ScrollClosure): ScrollStatus {
    if (!closure.enabled) return ScrollStatus.Open(Duration.ofMinutes(closure.minutes.toLong()))
    if (!clock.isAutomatic()) return ScrollStatus.AutomaticTimeOff
    val zone = clock.zoneId()
    val day = now.atZone(zone).toLocalDate()
    val current = settle(now, clock, closure).onDay(day, zone)
    val shift = Duration.ofMinutes(closure.minutes.toLong())
    if (closure.timesPerDay?.let { current.shifts >= it } == true) {
        return ScrollStatus.Closed(nextOpening(day.plusDays(1).atStartOfDay(zone).toInstant(), zone, closure))
    }
    val opening = nextOpening(maxOf(now, current.closedUntil ?: now), zone, closure)
    if (opening.isAfter(now)) return ScrollStatus.Closed(opening)
    val remaining = minOf(shift - current.spent, Duration.between(now, closingInstant(day, zone, closure)))
    return ScrollStatus.Open(remaining.coerceAtLeast(Duration.ZERO))
}

private fun nextOpening(at: Instant, zone: ZoneId, closure: ScrollClosure): Instant {
    val day = at.atZone(zone).toLocalDate()
    val opening = openingInstant(day, zone, closure)
    val closing = closingInstant(day, zone, closure)
    if (!at.isBefore(opening) && at.isBefore(closing)) return at
    val nextDay = if (at.isBefore(opening)) day else day.plusDays(1)
    return openingInstant(nextDay, zone, closure)
}

private fun openingInstant(day: LocalDate, zone: ZoneId, closure: ScrollClosure): Instant =
    day.atTime(closure.opensHour, 0).atZone(zone).toInstant()

private fun closingInstant(day: LocalDate, zone: ZoneId, closure: ScrollClosure): Instant = if (closure.closesHour == 24) {
    day.plusDays(1).atStartOfDay(zone).toInstant()
} else {
    day.atTime(closure.closesHour, 0).atZone(zone).toInstant()
}

private fun ScrollState.onDay(day: LocalDate, zone: ZoneId): ScrollState {
    if (this.day == day) return this
    return ScrollState(day, closedUntil = closedUntil?.takeIf { it.isAfter(day.atStartOfDay(zone).toInstant()) })
}
