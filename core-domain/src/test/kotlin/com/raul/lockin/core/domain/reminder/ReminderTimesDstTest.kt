package com.raul.lockin.core.domain.reminder

import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test

class ReminderTimesDstTest {

    private val zone = ZoneId.of("Europe/Madrid")

    @Test
    fun `daily delay is twenty three hours on spring change`() {
        val now = ZonedDateTime.of(2027, 3, 27, 22, 0, 0, 0, zone)
        val next = ReminderTimes.nextDaily(now, LocalTime.of(22, 0))

        assertThat(next).isEqualTo(ZonedDateTime.of(2027, 3, 28, 22, 0, 0, 0, zone))
        assertThat(ReminderTimes.delayMillis(now, next)).isEqualTo(23L * 60 * 60 * 1000)
    }

    @Test
    fun `daily delay is twenty five hours on autumn change`() {
        val now = ZonedDateTime.of(2026, 10, 24, 22, 0, 0, 0, zone)
        val next = ReminderTimes.nextDaily(now, LocalTime.of(22, 0))

        assertThat(next).isEqualTo(ZonedDateTime.of(2026, 10, 25, 22, 0, 0, 0, zone))
        assertThat(ReminderTimes.delayMillis(now, next)).isEqualTo(25L * 60 * 60 * 1000)
    }

    @Test
    fun `custom weekly day and time are respected`() {
        val monday = ZonedDateTime.of(2026, 11, 16, 10, 0, 0, 0, zone)

        assertThat(ReminderTimes.nextWeekly(monday, DayOfWeek.WEDNESDAY, LocalTime.of(9, 0)))
            .isEqualTo(ZonedDateTime.of(2026, 11, 18, 9, 0, 0, 0, zone))
        assertThat(ReminderTimes.nextWeekly(monday, DayOfWeek.MONDAY, LocalTime.of(10, 0)))
            .isEqualTo(ZonedDateTime.of(2026, 11, 23, 10, 0, 0, 0, zone))
    }
}
