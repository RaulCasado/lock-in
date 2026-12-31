package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Test

class MetricsUnlockedTimeTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val date = LocalDate.of(2026, 11, 14)
    private val calculator = MetricsCalculator()
    private val params = MetricsParams(
        leisurePackages = setOf("com.leisure"),
        ignoredPackages = setOf("com.raul.lockin"),
    )

    @Test
    fun `keyguard at the start of a screen-on stretch is excluded from screen time`() {
        val metrics = calculate(
            event(Type.KEYGUARD_SHOWN, 7, 55),
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 0),
            event(Type.KEYGUARD_HIDDEN, 8, 15),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 0),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(2_700)
    }

    @Test
    fun `keyguard in the middle of a screen-on stretch is excluded from screen time`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 0),
            event(Type.KEYGUARD_SHOWN, 8, 20),
            event(Type.KEYGUARD_HIDDEN, 8, 40),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 40),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 0),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(2_400)
    }

    @Test
    fun `keyguard at the end of a screen-on stretch is excluded from screen time`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 0),
            event(Type.KEYGUARD_SHOWN, 8, 45),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 0),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(2_700)
    }

    @Test
    fun `keyguard outside screen-on time does not change screen time`() {
        val metrics = calculate(
            event(Type.KEYGUARD_SHOWN, 7, 0),
            event(Type.KEYGUARD_HIDDEN, 7, 30),
            event(Type.SCREEN_NON_INTERACTIVE, 7, 30),
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 0),
            event(Type.KEYGUARD_SHOWN, 9, 30),
            event(Type.KEYGUARD_HIDDEN, 10, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 10, 0),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(3_600)
    }

    @Test
    fun `waking a locked screen without a new keyguard event is not screen time`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 7, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 7, 0),
            event(Type.KEYGUARD_SHOWN, 7, 30),
            event(Type.SCREEN_NON_INTERACTIVE, 7, 35),
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 8, 5),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(1_800)
    }

    @Test
    fun `a day with only lock screen viewing reports zero screen time`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event(Type.KEYGUARD_SHOWN, 8, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 8, 5),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(0)
        assertThat(metrics.appUsage).isEmpty()
    }

    @Test
    fun `keyguard crossing midnight is split between the two days`() {
        val nextDay = date.plusDays(1)
        val events = arrayOf(
            event(Type.SCREEN_INTERACTIVE, 22, 0, date = date),
            event("com.leisure", Type.ACTIVITY_RESUMED, 22, 0, date = date),
            event(Type.KEYGUARD_SHOWN, 23, 30, date = date),
            event(Type.KEYGUARD_HIDDEN, 0, 30, date = nextDay),
            event("com.other", Type.ACTIVITY_RESUMED, 0, 30, date = nextDay),
            event(Type.SCREEN_NON_INTERACTIVE, 1, 0, date = nextDay),
        )
        val now = at(nextDay, 12, 0)

        val first = calculateOn(date, now, events)
        val second = calculateOn(nextDay, now, events)

        assertThat(first.screenTimeSec).isEqualTo(5_400)
        assertThat(first.leisureSec).isEqualTo(5_400)
        assertThat(second.screenTimeSec).isEqualTo(1_800)
        assertThat(second.leisureSec).isEqualTo(0)
    }

    @Test
    fun `first hour leaves out the lock screen like screen time`() {
        val metrics = calculate(
            event(Type.KEYGUARD_SHOWN, 7, 59),
            event(Type.SCREEN_INTERACTIVE, 8, 0),
            event(Type.KEYGUARD_HIDDEN, 8, 1),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 1),
            event(Type.KEYGUARD_SHOWN, 8, 20),
            event(Type.KEYGUARD_HIDDEN, 8, 30),
            event("com.other", Type.ACTIVITY_RESUMED, 8, 30),
            event(Type.SCREEN_NON_INTERACTIVE, 9, 30),
        )

        assertThat(metrics.firstHourSec).isEqualTo(3_000)
        assertThat(metrics.screenTimeSec).isEqualTo(4_740)
    }

    @Test
    fun `screen-free blocks ignore keyguard and use screen-on time`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 9, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 9, 0),
            event(Type.KEYGUARD_SHOWN, 9, 5),
            event(Type.KEYGUARD_HIDDEN, 10, 30),
            event("com.other", Type.ACTIVITY_RESUMED, 10, 30),
            event(Type.SCREEN_NON_INTERACTIVE, 11, 0),
        )

        assertThat(metrics.screenFreeBlocks).isEqualTo(1)
        assertThat(metrics.screenTimeSec).isEqualTo(2_100)
    }

    @Test
    fun `pre-sleep keeps using screen-on time rather than unlocked time`() {
        val previous = date.minusDays(1)
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 21, 0, date = previous),
            event("com.leisure", Type.ACTIVITY_RESUMED, 21, 30, date = previous),
            event(Type.KEYGUARD_SHOWN, 22, 0, date = previous),
            event(Type.SCREEN_NON_INTERACTIVE, 1, 0, date = date),
        )

        assertThat(metrics.preSleepLeisureSec).isEqualTo(0)
        assertThat(metrics.screenTimeSec).isEqualTo(0)
    }

    @Test
    fun `two apps at once are never counted twice`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 10, 0),
            event("com.other", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.leisure", Type.ACTIVITY_RESUMED, 10, 10),
            event("com.other", Type.ACTIVITY_PAUSED, 10, 20),
            event("com.leisure", Type.ACTIVITY_PAUSED, 10, 30),
            event(Type.KEYGUARD_SHOWN, 10, 35),
            event(Type.KEYGUARD_HIDDEN, 10, 50),
            event("com.leisure", Type.ACTIVITY_RESUMED, 10, 50),
            event("com.leisure", Type.ACTIVITY_PAUSED, 11, 0),
            event(Type.SCREEN_NON_INTERACTIVE, 11, 10),
        )

        assertUsageOrdering(metrics)
        assertThat(metrics.screenTimeSec).isEqualTo(2_400)
        assertThat(metrics.appUsage.sumOf { it.seconds }).isEqualTo(2_400)
        assertThat(metrics.leisureSec).isEqualTo(1_800)
    }

    @Test
    fun `sub-second keyguard keeps app time within split unlocked intervals`() {
        val metrics = calculate(
            event(Type.SCREEN_INTERACTIVE, 10, 0),
            event("com.leisure", Type.ACTIVITY_RESUMED, 10, 0),
            event(Type.KEYGUARD_SHOWN, 10, 0, second = 1, millis = 200),
            event(Type.KEYGUARD_HIDDEN, 10, 0, second = 2, millis = 100),
            event("com.other", Type.ACTIVITY_RESUMED, 10, 0, second = 2, millis = 100),
            event("com.other", Type.ACTIVITY_PAUSED, 10, 0, second = 10, millis = 900),
            event(Type.SCREEN_NON_INTERACTIVE, 10, 0, second = 10, millis = 900),
        )

        assertUsageOrdering(metrics)
        assertThat(metrics.screenTimeSec).isEqualTo(9)
        assertThat(metrics.appUsage.sumOf { it.seconds }).isEqualTo(9)
        assertThat(metrics.leisureSec).isEqualTo(1)
    }

    @Test
    fun `sub-second keyguard overlapping a session does not let apps exceed screen time`() {
        val metrics = calculate(
            event(Type.KEYGUARD_SHOWN, 9, 59),
            event(Type.SCREEN_INTERACTIVE, 10, 0),
            event("com.leisure", Type.ACTIVITY_RESUMED, 10, 0),
            event(Type.KEYGUARD_HIDDEN, 10, 0, millis = 950),
            event("com.leisure", Type.ACTIVITY_PAUSED, 10, 0, second = 10, millis = 900),
            event(Type.SCREEN_NON_INTERACTIVE, 10, 0, second = 10, millis = 900),
        )

        assertUsageOrdering(metrics)
        assertThat(metrics.screenTimeSec).isEqualTo(9)
    }

    @Test
    fun `switching screens of a leisure app with paused resumed stopped counts the whole stretch`() {
        val metrics = calculateOn(
            date = date,
            now = at(date, 23, 59),
            events = arrayOf(
                event(Type.SCREEN_INTERACTIVE, 15, 0),
                UsageEvent("com.leisure", Type.ACTIVITY_RESUMED, at(date, 15, 3), "MainActivity"),
                UsageEvent("com.leisure", Type.ACTIVITY_PAUSED, at(date, 15, 8), "MainActivity"),
                UsageEvent(
                    "com.leisure",
                    Type.ACTIVITY_RESUMED,
                    at(date, 15, 8).plusMillis(400),
                    "DetailActivity",
                ),
                UsageEvent(
                    "com.leisure",
                    Type.ACTIVITY_STOPPED,
                    at(date, 15, 8).plusMillis(800),
                    "MainActivity",
                ),
                UsageEvent(
                    "com.leisure",
                    Type.ACTIVITY_PAUSED,
                    at(date, 15, 12).plusMillis(400),
                    "DetailActivity",
                ),
                event(Type.SCREEN_NON_INTERACTIVE, 15, 15),
            ),
        )

        assertThat(metrics.screenTimeSec).isEqualTo(540)
        assertThat(metrics.leisureSec).isEqualTo(540)
        assertThat(metrics.appUsage.single().packageName).isEqualTo("com.leisure")
        assertThat(metrics.appUsage.single().seconds).isEqualTo(540)
    }

    @Test
    fun `pseudo-random days keep leisure within apps and apps equal to screen time`() {
        val packages = listOf("com.leisure", "com.other", "com.third")
        val now = at(date.plusDays(1), 12, 0)
        for (seed in listOf(0L, 1L, 7L, 42L, 2_026L)) {
            val metrics = calculator.calculate(
                randomEvents(Random(seed), packages),
                MetricsContext(date, now, zone, params),
            )
            val apps = metrics.appUsage.sumOf { it.seconds }

            assertWithMessage("seed $seed").that(metrics.screenTimeSec).isAtLeast(0)
            assertWithMessage("seed $seed").that(metrics.leisureSec).isAtLeast(0)
            assertWithMessage("seed $seed").that(metrics.leisureSec).isAtMost(apps)
            assertWithMessage("seed $seed").that(metrics.screenTimeSec).isEqualTo(apps)
        }
    }

    private fun randomEvents(random: Random, packages: List<String>): List<UsageEvent> {
        val forced = listOf(
            Type.SCREEN_INTERACTIVE,
            Type.ACTIVITY_RESUMED,
            Type.ACTIVITY_RESUMED,
            Type.KEYGUARD_SHOWN,
            Type.SCREEN_NON_INTERACTIVE,
            Type.SCREEN_INTERACTIVE,
            Type.ACTIVITY_RESUMED,
            Type.DEVICE_SHUTDOWN,
            Type.SCREEN_INTERACTIVE,
            Type.ACTIVITY_PAUSED,
            Type.KEYGUARD_HIDDEN,
            Type.ACTIVITY_STOPPED,
        )
        val activityTypes = setOf(Type.ACTIVITY_RESUMED, Type.ACTIVITY_PAUSED, Type.ACTIVITY_STOPPED)
        val events = mutableListOf<UsageEvent>()
        val dayStart = date.atStartOfDay(zone).toInstant()
        var cursorMillis = 8L * 60L * 60L * 1_000L
        repeat(160) { index ->
            cursorMillis += random.nextInt(1, 300_000).toLong()
            val timestamp = dayStart.plusMillis(cursorMillis)
            val type = if (index < forced.size) forced[index] else randomType(random)
            val packageName = if (type in activityTypes) packages[random.nextInt(packages.size)] else "android"
            events += UsageEvent(packageName, type, timestamp)
        }
        return events
    }

    private fun randomType(random: Random): Type = when (random.nextInt(100)) {
        in 0..17 -> Type.SCREEN_INTERACTIVE
        in 18..37 -> Type.SCREEN_NON_INTERACTIVE
        in 38..51 -> Type.KEYGUARD_SHOWN
        in 52..65 -> Type.KEYGUARD_HIDDEN
        in 66..70 -> Type.DEVICE_SHUTDOWN
        in 71..82 -> Type.ACTIVITY_RESUMED
        in 83..93 -> Type.ACTIVITY_PAUSED
        else -> Type.ACTIVITY_STOPPED
    }

    private fun assertUsageOrdering(metrics: DailyMetrics) {
        val apps = metrics.appUsage.sumOf { it.seconds }
        assertThat(metrics.leisureSec).isAtLeast(0L)
        assertThat(metrics.leisureSec).isAtMost(apps)
        assertThat(metrics.screenTimeSec).isEqualTo(apps)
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
        second: Int = 0,
        millis: Long = 0,
    ): UsageEvent = UsageEvent(
        packageName,
        type,
        at(date, hour, minute).plusSeconds(second.toLong()).plusMillis(millis),
    )

    private fun event(
        type: Type,
        hour: Int,
        minute: Int,
        date: LocalDate = this.date,
        second: Int = 0,
        millis: Long = 0,
    ): UsageEvent = event("android", type, hour, minute, date, second, millis)

    private fun at(date: LocalDate, hour: Int, minute: Int): Instant = date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant()
}
