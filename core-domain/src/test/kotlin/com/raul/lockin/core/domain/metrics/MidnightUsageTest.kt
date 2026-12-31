package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class MidnightUsageTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val day = LocalDate.of(2026, 11, 14)
    private val nextDay = LocalDate.of(2026, 11, 15)
    private val calculator = MetricsCalculator()
    private val params = MetricsParams(
        leisurePackages = setOf(LEISURE),
        ignoredPackages = setOf("com.raul.lockin"),
    )

    @Test
    fun `sesion de 23_50 a 00_20 suma 10 min al dia 1 y 20 al dia 2`() {
        val events = listOf(
            event(Type.SCREEN_INTERACTIVE, 23, 50),
            event(LEISURE, Type.ACTIVITY_RESUMED, 23, 50),
            event(LEISURE, Type.ACTIVITY_PAUSED, 0, 20, date = nextDay),
            event(Type.SCREEN_NON_INTERACTIVE, 0, 20, date = nextDay),
        )
        val now = at(nextDay, 12, 0)

        val first = calculate(day, events, now)
        val second = calculate(nextDay, events, now)

        assertThat(first.screenTimeSec).isEqualTo(600)
        assertThat(first.leisureSec).isEqualTo(600)
        assertThat(second.screenTimeSec).isEqualTo(1_200)
        assertThat(second.leisureSec).isEqualTo(1_200)
    }

    @Test
    fun `uso a la 1_15 cuenta para el dia nuevo`() {
        val events = listOf(
            event(Type.SCREEN_INTERACTIVE, 23, 58),
            event(Type.SCREEN_NON_INTERACTIVE, 23, 59),
            event(Type.SCREEN_INTERACTIVE, 1, 15, date = nextDay),
            event(Type.KEYGUARD_SHOWN, 1, 15, date = nextDay),
            event(Type.KEYGUARD_HIDDEN, 1, 15, 5, date = nextDay),
            event(OTHER, Type.ACTIVITY_RESUMED, 1, 15, 5, date = nextDay),
            event(OTHER, Type.ACTIVITY_PAUSED, 1, 25, 5, date = nextDay),
            event(Type.SCREEN_NON_INTERACTIVE, 1, 25, 5, date = nextDay),
        )
        val now = at(nextDay, 12, 0)

        val first = calculate(day, events, now)
        val second = calculate(nextDay, events, now)

        assertThat(first.screenTimeSec).isEqualTo(0)
        assertThat(first.unlocks).isEqualTo(0)
        assertThat(second.screenTimeSec).isEqualTo(600)
        assertThat(second.unlocks).isEqualTo(1)
        assertThat(second.appSeconds(OTHER)).isEqualTo(600)
    }

    @Test
    fun `dormirse a las 23_59 y mirar el movil a la 1_15 cuenta como antes de dormir y no como primera hora`() {
        val events = use(LEISURE, day.atTime(23, 40), minutes = 19) +
            use(LEISURE, nextDay.atTime(1, 15), minutes = 10) +
            use(OTHER, nextDay.atTime(8, 0), minutes = 5)

        val metrics = calculate(nextDay, events, at(nextDay, 23, 59))

        assertThat(metrics.preSleepLeisureSec).isEqualTo(600)
        assertThat(metrics.firstHourSec).isEqualTo(300)
        assertThat(metrics.leisureSec).isEqualTo(600)
        assertThat(metrics.unlocks).isEqualTo(2)
    }

    private fun use(packageName: String, start: LocalDateTime, minutes: Long): List<UsageEvent> {
        val from = start.atZone(zone).toInstant()
        val to = start.plusMinutes(minutes).atZone(zone).toInstant()
        return listOf(
            UsageEvent("android", Type.SCREEN_INTERACTIVE, from.minusSeconds(5)),
            UsageEvent("android", Type.KEYGUARD_SHOWN, from.minusSeconds(5)),
            UsageEvent("android", Type.KEYGUARD_HIDDEN, from),
            UsageEvent(packageName, Type.ACTIVITY_RESUMED, from),
            UsageEvent(packageName, Type.ACTIVITY_PAUSED, to),
            UsageEvent("android", Type.SCREEN_NON_INTERACTIVE, to),
        )
    }

    private fun calculate(date: LocalDate, events: List<UsageEvent>, now: Instant): DailyMetrics =
        calculator.calculate(events, MetricsContext(date, now, zone, params))

    private fun event(
        packageName: String,
        type: Type,
        hour: Int,
        minute: Int,
        second: Int = 0,
        date: LocalDate = day,
    ): UsageEvent = UsageEvent(packageName, type, at(date, hour, minute, second))

    private fun event(
        type: Type,
        hour: Int,
        minute: Int,
        second: Int = 0,
        date: LocalDate = day,
    ): UsageEvent = event("android", type, hour, minute, second, date)

    private fun at(
        date: LocalDate,
        hour: Int,
        minute: Int,
        second: Int = 0,
    ): Instant = date.atTime(LocalTime.of(hour, minute, second)).atZone(zone).toInstant()

    private companion object {
        const val LEISURE = "com.leisure"
        const val OTHER = "com.other"
    }
}
