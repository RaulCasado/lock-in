package com.raul.lockin.core.domain.time

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test

class ClockTest {

    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun `today uses the configured zone`() {
        val clock = FixedClock(Instant.parse("2026-11-20T23:30:00Z"), madrid)

        assertThat(clock.today()).isEqualTo(LocalDate.of(2026, 11, 21))
    }

    @Test
    fun `same instant can be two different days in two zones`() {
        val instant = Instant.parse("2026-11-20T23:30:00Z")

        assertThat(FixedClock(instant, madrid).today()).isEqualTo(LocalDate.of(2026, 11, 21))
        assertThat(FixedClock(instant, ZoneId.of("America/New_York")).today())
            .isEqualTo(LocalDate.of(2026, 11, 20))
    }

    @Test
    fun `dst fall back keeps the local day stable at 2359 and 0001`() {
        val before = FixedClock(Instant.parse("2026-10-25T22:59:59Z"), madrid)
        val after = FixedClock(Instant.parse("2026-10-25T23:00:01Z"), madrid)

        assertThat(before.today()).isEqualTo(LocalDate.of(2026, 10, 25))
        assertThat(after.today()).isEqualTo(LocalDate.of(2026, 10, 26))
    }

    @Test
    fun `dst spring forward keeps the local day stable at 2359 and 0001`() {
        val before = FixedClock(Instant.parse("2027-03-28T21:59:59Z"), madrid)
        val after = FixedClock(Instant.parse("2027-03-28T22:00:01Z"), madrid)

        assertThat(before.today()).isEqualTo(LocalDate.of(2027, 3, 28))
        assertThat(after.today()).isEqualTo(LocalDate.of(2027, 3, 29))
    }

    @Test
    fun `dst spring forward can be observed at 0200 local`() {
        val instant = Instant.parse("2027-03-28T01:00:00Z")
        val local = ZonedDateTime.ofInstant(instant, madrid)

        assertThat(local.hour).isEqualTo(3)
    }

    @Test
    fun `dst fall back day has twenty five hours`() {
        val day = LocalDate.of(2026, 10, 25)
        val start = day.atStartOfDay(madrid)
        val end = day.plusDays(1).atStartOfDay(madrid)

        assertThat(java.time.Duration.between(start, end).toHours()).isEqualTo(25)
    }

    private class FixedClock(private val instant: Instant, private val zone: ZoneId) : Clock {
        override fun now(): Instant = instant
        override fun zoneId(): ZoneId = zone
    }
}
