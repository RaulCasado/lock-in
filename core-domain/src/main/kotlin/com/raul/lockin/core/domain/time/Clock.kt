package com.raul.lockin.core.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

interface Clock {
    fun now(): Instant
    fun zoneId(): ZoneId
    fun isAutomatic(): Boolean = true

    fun today(): LocalDate = now().atZone(zoneId()).toLocalDate()

    fun localTime(): LocalTime = now().atZone(zoneId()).toLocalTime()
}
