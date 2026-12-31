package com.raul.lockin.core.domain.reminder

import com.google.common.truth.Truth.assertThat
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test

class ReminderTimesTest {

    private val zone = ZoneId.of("Europe/Madrid")

    @Test
    fun `daily reminder is today when it is still in the future`() {
        val now = ZonedDateTime.of(2026, 11, 14, 21, 59, 0, 0, zone)
        val next = ReminderTimes.nextDaily(now)
        assertThat(next).isEqualTo(ZonedDateTime.of(2026, 11, 14, 22, 0, 0, 0, zone))
        assertThat(ReminderTimes.delayMillis(now, next)).isEqualTo(60_000L)
    }

    @Test
    fun `daily reminder moves to tomorrow after the target`() {
        val now = ZonedDateTime.of(2026, 11, 14, 22, 0, 0, 0, zone)
        val next = ReminderTimes.nextDaily(now)
        assertThat(next).isEqualTo(ZonedDateTime.of(2026, 11, 15, 22, 0, 0, 0, zone))
    }

    @Test
    fun `weekly reminder is next Sunday at 17`() {
        val saturday = ZonedDateTime.of(2026, 11, 14, 12, 0, 0, 0, zone)
        assertThat(ReminderTimes.nextWeekly(saturday))
            .isEqualTo(ZonedDateTime.of(2026, 11, 15, 17, 0, 0, 0, zone))
    }

    @Test
    fun `weekly reminder skips to next week after Sunday 17`() {
        val sundayEvening = ZonedDateTime.of(2026, 11, 15, 17, 1, 0, 0, zone)
        assertThat(ReminderTimes.nextWeekly(sundayEvening))
            .isEqualTo(ZonedDateTime.of(2026, 11, 22, 17, 0, 0, 0, zone))
    }

    @Test
    fun `weekly reminder on Sunday before 17 is today`() {
        val sundayMorning = ZonedDateTime.of(2026, 11, 15, 16, 59, 0, 0, zone)
        assertThat(ReminderTimes.nextWeekly(sundayMorning))
            .isEqualTo(ZonedDateTime.of(2026, 11, 15, 17, 0, 0, 0, zone))
    }

    @Test
    fun `custom time is respected`() {
        val now = ZonedDateTime.of(2026, 11, 14, 8, 0, 0, 0, zone)
        assertThat(ReminderTimes.nextDaily(now, LocalTime.of(9, 30)))
            .isEqualTo(ZonedDateTime.of(2026, 11, 14, 9, 30, 0, 0, zone))
    }

    @Test
    fun `DST spring forward keeps a valid local time`() {
        val now = ZonedDateTime.of(2027, 3, 27, 23, 0, 0, 0, zone)
        val next = ReminderTimes.nextDaily(now)
        assertThat(next.hour).isEqualTo(22)
        assertThat(next.minute).isEqualTo(0)
    }
}
