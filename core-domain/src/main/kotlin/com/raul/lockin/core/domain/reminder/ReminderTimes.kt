package com.raul.lockin.core.domain.reminder

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

object ReminderTimes {

    fun nextDaily(now: ZonedDateTime, time: LocalTime = LocalTime.of(22, 0)): ZonedDateTime {
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    fun nextWeekly(now: ZonedDateTime, day: DayOfWeek = DayOfWeek.SUNDAY, time: LocalTime = LocalTime.of(17, 0)): ZonedDateTime {
        val daysAhead = (day.value - now.dayOfWeek.value + 7) % 7
        val candidate = now.toLocalDate().plusDays(daysAhead.toLong()).atTime(time).atZone(now.zone)
        return if (candidate.isAfter(now)) candidate else candidate.plusWeeks(1)
    }

    fun delayMillis(now: ZonedDateTime, target: ZonedDateTime): Long = Duration.between(now, target).toMillis().coerceAtLeast(0L)
}
