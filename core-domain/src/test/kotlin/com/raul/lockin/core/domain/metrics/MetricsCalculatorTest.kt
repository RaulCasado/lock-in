package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class MetricsCalculatorTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val date = LocalDate.of(2026, 11, 14)
    private val calculator = MetricsCalculator()
    private val params = MetricsParams(
        leisurePackages = setOf("com.leisure"),
        ignoredPackages = setOf("com.raul.lockin"),
    )

    @Test
    fun `screen time is the time with an app open, not the time with the screen on`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event("com.example", Type.ACTIVITY_RESUMED, 8, 10),
            event("com.example", Type.ACTIVITY_PAUSED, 8, 40),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 0),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(1_800)
    }

    @Test
    fun `app and leisure time come from foreground sessions`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 7, 0),
            event("com.leisure", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.leisure", Type.ACTIVITY_PAUSED, 10, 30),
            event(Type.SCREEN_NON_INTERACTIVE, 23, 0),
        )

        assertThat(metrics.leisureSec).isEqualTo(1_800)
        assertThat(metrics.appUsage.single().packageName).isEqualTo("com.leisure")
        assertThat(metrics.appUsage.single().seconds).isEqualTo(1_800)
    }

    @Test
    fun `first hour counts app use after the first unlock`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 7, 0),
            event(Type.KEYGUARD_SHOWN, 7, 50),
            event(Type.KEYGUARD_HIDDEN, 8, 0),
            event("com.example", Type.ACTIVITY_RESUMED, 8, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 30),
        )

        assertThat(metrics.firstHourSec).isEqualTo(3_600)
    }

    @Test
    fun `first hour is zero without an unlock`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 0),
        )

        assertThat(metrics.firstHourSec).isEqualTo(0)
    }

    @Test
    fun `pre-sleep uses the longest screen-off gap and the buffer`() {
        val previous = date.minusDays(1)
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 21, 0, date = previous),
            event("com.leisure", Type.ACTIVITY_RESUMED, 21, 30, date = previous),
            event("com.leisure", Type.ACTIVITY_PAUSED, 22, 0, date = previous),
            event(Type.SCREEN_NON_INTERACTIVE, 22, 0, date = previous),
        )

        assertThat(metrics.preSleepLeisureSec).isEqualTo(1_800)
    }

    @Test
    fun `pre-sleep is zero when there is no three-hour gap`() {
        val previous = date.minusDays(1)
        val events = mutableListOf<UsageEvent>()
        var hour = 21
        var day = previous
        while (hour < 32) {
            events += event(Type.SCREEN_INTERACTIVE, hour % 24, 0, date = day)
            events += event(Type.SCREEN_NON_INTERACTIVE, hour % 24, 30, date = day)
            hour += 2
            if (hour >= 24) {
                day = date
            }
        }

        val metrics = calculate(*events.toTypedArray())

        assertThat(metrics.preSleepLeisureSec).isEqualTo(0)
    }

    @Test
    fun `screen-free blocks count gaps of at least sixty minutes between nine and twenty-one`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 9, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 10, 0),
            event(Type.SCREEN_INTERACTIVE, 11, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 12, 0),
            event(Type.SCREEN_INTERACTIVE, 13, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 14, 0),
        )

        assertThat(metrics.screenFreeBlocks).isEqualTo(3)
    }

    @Test
    fun `blocks are clipped to the configured window`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 0),
            event(Type.SCREEN_INTERACTIVE, 21, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 22, 0),
        )

        assertThat(metrics.screenFreeBlocks).isEqualTo(1)
    }

    @Test
    fun `blocks support a window ending at midnight`() {
        val midnightParams = params.copy(screenFreeEndHour = 24)
        val metrics = calculator.calculate(
            listOf(
                event(Type.SCREEN_INTERACTIVE, 9, 0),
                event(Type.SCREEN_NON_INTERACTIVE, 10, 0),
                event(Type.SCREEN_INTERACTIVE, 23, 0),
                event(Type.SCREEN_NON_INTERACTIVE, 23, 30),
            ),
            MetricsContext(date, at(date, 23, 59), zone, midnightParams),
        )

        assertThat(metrics.screenFreeBlocks).isEqualTo(1)
    }

    @Test
    fun `blocks do not count time in the future`() {
        val metrics = calculateOn(
            date = date,
            now = at(date, 10, 30),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 9, 0),
                event(Type.SCREEN_NON_INTERACTIVE, 10, 0),
            ),
        )

        assertThat(metrics.screenFreeBlocks).isEqualTo(0)
    }

    @Test
    fun `spring DST day is twenty-three hours and accepts both sides`() {
        val dstDate = LocalDate.of(2026, 3, 29)
        val metrics = calculateOn(
            date = dstDate,
            now = at(dstDate, 23, 0),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 0, 0, date = dstDate),
                event("com.example", Type.ACTIVITY_RESUMED, 0, 0, date = dstDate),
                event(Type.SCREEN_NON_INTERACTIVE, 1, 0, date = dstDate),
                event(Type.SCREEN_INTERACTIVE, 3, 0, date = dstDate),
                event("com.example", Type.ACTIVITY_RESUMED, 3, 0, date = dstDate),
                event(Type.SCREEN_NON_INTERACTIVE, 4, 0, date = dstDate),
            ),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(7_200)
    }

    @Test
    fun `autumn DST day preserves twenty-four hours between midnight and late night`() {
        val dstDate = LocalDate.of(2026, 10, 25)
        val metrics = calculateOn(
            date = dstDate,
            now = at(dstDate, 23, 30),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 0, 0, date = dstDate),
                event("com.example", Type.ACTIVITY_RESUMED, 0, 0, date = dstDate),
                event(Type.SCREEN_NON_INTERACTIVE, 23, 0, date = dstDate),
            ),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(86_400)
    }

    @Test
    fun `midnight splits a session between two local days`() {
        val first = calculateOn(
            date = date,
            now = at(date.plusDays(1), 12, 0),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 23, 0),
                event("com.leisure", Type.ACTIVITY_RESUMED, 23, 0),
                event(Type.SCREEN_NON_INTERACTIVE, 1, 0, date = date.plusDays(1)),
                event("com.leisure", Type.ACTIVITY_PAUSED, 1, 0, date = date.plusDays(1)),
            ),
        )
        val second = calculateOn(
            date = date.plusDays(1),
            now = at(date.plusDays(1), 23, 59),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 23, 0, date = date),
                event("com.leisure", Type.ACTIVITY_RESUMED, 23, 0, date = date),
                event(Type.SCREEN_NON_INTERACTIVE, 1, 0, date = date.plusDays(1)),
                event("com.leisure", Type.ACTIVITY_PAUSED, 1, 0, date = date.plusDays(1)),
            ),
        )

        assertThat(first.screenTimeSec).isEqualTo(3_600)
        assertThat(second.screenTimeSec).isEqualTo(3_600)
        assertThat(first.leisureSec).isEqualTo(3_600)
        assertThat(second.leisureSec).isEqualTo(3_600)
    }

    @Test
    fun `missing screen events fall back to foreground sessions`() {
        val metrics = calculate(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.ACTIVITY_PAUSED, 11, 0),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(3_600)
    }

    @Test
    fun `multi-window never counts two apps at the same time`() {
        val metrics = calculate(
            event("com.a", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.b", Type.ACTIVITY_RESUMED, 10, 10),
            event("com.a", Type.ACTIVITY_PAUSED, 10, 20),
            event("com.b", Type.ACTIVITY_PAUSED, 10, 20),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(1_200)
        assertThat(metrics.appUsage.sumOf { it.seconds }).isEqualTo(1_200)
    }

    @Test
    fun `ignored packages count neither as app usage nor as screen time`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 7, 0),
            event("com.raul.lockin", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.raul.lockin", Type.ACTIVITY_PAUSED, 11, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 23, 0),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(0)
        assertThat(metrics.appUsage).isEmpty()
    }

    @Test
    fun `coverage reflects the stored event window`() {
        val metrics = calculate(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.ACTIVITY_PAUSED, 11, 0),
        )

        assertThat(metrics.coverageStart).isEqualTo(at(date, 10, 0))
        assertThat(metrics.coverageEnd).isEqualTo(at(date, 11, 0))
        assertThat(metrics.hasCoverage).isTrue()
    }

    @Test
    fun `an app left open keeps coverage and ten hours of screen time`() {
        val metrics = calculateOn(
            date = date,
            now = at(date, 20, 0),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 10, 0),
                event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            ),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(36_000)
        assertThat(metrics.coverageStart).isEqualTo(at(date, 10, 0))
        assertThat(metrics.coverageEnd).isEqualTo(at(date, 20, 0))
        assertThat(metrics.hasCoverage).isTrue()
        assertThat(metrics.hasObservedData).isTrue()
    }

    @Test
    fun `open app session keeps coverage until now`() {
        val metrics = calculateOn(
            date = date,
            now = at(date, 20, 0),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 10, 0),
                event("com.example", Type.ACTIVITY_RESUMED, 10, 5),
            ),
        )

        assertThat(metrics.coverageEnd).isEqualTo(at(date, 20, 0))
        assertThat(metrics.hasCoverage).isTrue()
    }

    @Test
    fun `closed day coverage ends at the last closure`() {
        val metrics = calculateOn(
            date = date,
            now = at(date, 20, 0),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 10, 0),
                event(Type.SCREEN_NON_INTERACTIVE, 11, 0),
            ),
        )

        assertThat(metrics.coverageEnd).isEqualTo(at(date, 11, 0))
        assertThat(metrics.hasCoverage).isTrue()
    }

    @Test
    fun `missing screen events never turn a closed app into screen time`() {
        val withoutPower = calculateOn(
            date = date,
            now = at(date, 20, 0),
            events = arrayOf(
                event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
                event("com.example", Type.ACTIVITY_PAUSED, 11, 0),
            ),
            initiallyInteractive = false,
        )
        val withPower = calculateOn(
            date = date,
            now = at(date, 20, 0),
            events = arrayOf(
                event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
                event("com.example", Type.ACTIVITY_PAUSED, 11, 0),
            ),
            initiallyInteractive = true,
        )

        assertThat(withoutPower.screenTimeSec).isEqualTo(3_600)
        assertThat(withPower.screenTimeSec).isEqualTo(3_600)
    }

    @Test
    fun `interactive fallback ignores events from previous days only`() {
        val metrics = calculateOn(
            date = date,
            now = at(date, 20, 0),
            events = arrayOf(
                event("com.example", Type.ACTIVITY_RESUMED, 10, 0, date = date.minusDays(1)),
                event("com.example", Type.ACTIVITY_PAUSED, 11, 0, date = date.minusDays(1)),
            ),
            initiallyInteractive = true,
        )

        assertThat(metrics.screenTimeSec).isEqualTo(0)
        assertThat(metrics.appUsage).isEmpty()
    }

    @Test
    fun `packages are counted normally without a pip exclusion parameter`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 10, 0),
            event("com.pip", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.pip", Type.ACTIVITY_PAUSED, 11, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 12, 0),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(3_600)
        assertThat(metrics.appUsage.single().packageName).isEqualTo("com.pip")
        assertThat(metrics.appUsage.single().seconds).isEqualTo(3_600)
    }

    @Test
    fun `blocks can be inferred from coverage without screen intervals`() {
        val metrics = calculateOn(
            date = date,
            now = at(date, 22, 0),
            events = arrayOf(event(Type.KEYGUARD_SHOWN, 9, 0)),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(0)
        assertThat(metrics.screenFreeBlocks).isEqualTo(1)
    }

    @Test
    fun `empty events produce zeros without coverage`() {
        val metrics = calculate()

        assertThat(metrics.screenTimeSec).isEqualTo(0)
        assertThat(metrics.unlocks).isEqualTo(0)
        assertThat(metrics.leisureSec).isEqualTo(0)
        assertThat(metrics.firstHourSec).isEqualTo(0)
        assertThat(metrics.preSleepLeisureSec).isEqualTo(0)
        assertThat(metrics.screenFreeBlocks).isEqualTo(0)
        assertThat(metrics.hasCoverage).isFalse()
    }

    @Test
    fun `current day power fallback fills the screen from coverage start to now`() {
        val metrics = calculateOn(
            date = date,
            now = at(date, 22, 0),
            events = arrayOf(
                event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
                event("com.example", Type.ACTIVITY_PAUSED, 11, 0),
            ),
            initiallyInteractive = true,
        )

        assertThat(metrics.screenTimeSec).isEqualTo(3_600)
        assertThat(metrics.screenFreeBlocks).isEqualTo(1)
    }

    @Test
    fun `historical day with power fallback keeps the foreground screen intervals`() {
        val metrics = calculateOn(
            date = date,
            now = at(date.plusDays(5), 20, 0),
            events = arrayOf(
                event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
                event("com.example", Type.ACTIVITY_PAUSED, 11, 0),
            ),
            initiallyInteractive = true,
        )

        assertThat(metrics.screenTimeSec).isEqualTo(3_600)
        assertThat(metrics.screenFreeBlocks).isEqualTo(2)
    }

    @Test
    fun `a three hour sleep gap counts and the first of equal gaps wins`() {
        val previous = date.minusDays(1)
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 20, 0, date = previous),
            event("com.leisure", Type.ACTIVITY_RESUMED, 21, 30, date = previous),
            event("com.leisure", Type.ACTIVITY_PAUSED, 22, 0, date = previous),
            event(Type.SCREEN_NON_INTERACTIVE, 22, 0, date = previous),
            event(Type.SCREEN_INTERACTIVE, 1, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 4, 0),
            event(Type.SCREEN_INTERACTIVE, 7, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 8, 0),
        )

        assertThat(metrics.preSleepLeisureSec).isEqualTo(1_800)
    }

    @Test
    fun `sub-second app use is not listed as a row`() {
        val start = at(date, 10, 0)
        val metrics = calculator.calculate(
            listOf(
                event(Type.SCREEN_INTERACTIVE, 10, 0),
                UsageEvent("com.quick", Type.ACTIVITY_RESUMED, start),
                UsageEvent("com.quick", Type.ACTIVITY_PAUSED, start.plusMillis(500)),
                event(Type.SCREEN_NON_INTERACTIVE, 10, 1),
            ),
            MetricsContext(date, at(date, 23, 59), zone, params),
        )

        assertThat(metrics.appUsage).isEmpty()
    }

    @Test
    fun `app usage ties break by package name`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 7, 0),
            event("com.b", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.b", Type.ACTIVITY_PAUSED, 10, 10),
            event("com.a", Type.ACTIVITY_RESUMED, 11, 0),
            event("com.a", Type.ACTIVITY_PAUSED, 11, 10),
            event(Type.SCREEN_NON_INTERACTIVE, 23, 0),
        )

        assertThat(metrics.appUsage.map { it.packageName }).containsExactly("com.a", "com.b").inOrder()
    }

    @Test
    fun `app usage sorts by time even when the slower name is alphabetically last`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 7, 0),
            event("com.zzz", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.zzz", Type.ACTIVITY_PAUSED, 11, 0),
            event("com.aaa", Type.ACTIVITY_RESUMED, 12, 0),
            event("com.aaa", Type.ACTIVITY_PAUSED, 12, 10),
            event(Type.SCREEN_NON_INTERACTIVE, 23, 0),
        )

        assertThat(metrics.appUsage.map { it.packageName }).containsExactly("com.zzz", "com.aaa").inOrder()
    }

    private fun calculate(vararg events: UsageEvent): DailyMetrics =
        calculator.calculate(events.toList(), MetricsContext(date, at(date, 23, 59), zone, params))

    private fun calculateOn(
        date: LocalDate,
        now: Instant,
        events: Array<UsageEvent>,
        initiallyInteractive: Boolean = false,
    ): DailyMetrics = calculator.calculate(
        events.toList(),
        MetricsContext(date, now, zone, params, initiallyInteractive),
    )

    private fun event(
        packageName: String,
        type: Type,
        hour: Int,
        minute: Int,
        date: LocalDate = this.date,
    ): UsageEvent = UsageEvent(packageName, type, at(date, hour, minute))

    private fun event(
        type: Type,
        hour: Int,
        minute: Int,
        date: LocalDate = this.date,
    ): UsageEvent = event("android", type, hour, minute, date)

    private fun at(date: LocalDate, hour: Int, minute: Int): Instant = date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant()
}
