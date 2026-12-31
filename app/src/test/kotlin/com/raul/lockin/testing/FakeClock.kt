package com.raul.lockin.testing

import com.raul.lockin.core.domain.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class FakeClock(
    private var instant: Instant = Instant.parse("2026-11-14T09:00:00Z"),
    private var zone: ZoneId = ZoneId.of("Europe/Madrid"),
) : Clock {

    var automatic: Boolean = true
    override fun now(): Instant = instant
    override fun zoneId(): ZoneId = zone
    override fun isAutomatic(): Boolean = automatic

    fun set(dateTime: LocalDateTime) {
        instant = dateTime.atZone(zone).toInstant()
    }

    fun set(value: Instant) {
        instant = value
    }

    fun setZone(value: ZoneId) {
        zone = value
    }

    fun advanceBy(duration: Duration) {
        instant = instant.plus(duration)
    }
}
