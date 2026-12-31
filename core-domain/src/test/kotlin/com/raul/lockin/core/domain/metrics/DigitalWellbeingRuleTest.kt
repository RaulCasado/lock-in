package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.core.model.config.ScreenTimeRules
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Test

/**
 * Regression: Today and Digital Wellbeing disagreed for the same day. Lock In added up every
 * minute with the screen on, launcher included; Digital Wellbeing adds up the time inside apps.
 *
 * Each day here is written as what the person did, with known durations, and turned into the
 * events Android would log. The expected figures come from that script, never from the calculator.
 */
class DigitalWellbeingRuleTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val date = LocalDate.of(2026, 11, 14)
    private val calculator = MetricsCalculator()
    private val params = MetricsParams(
        leisurePackages = setOf(LEISURE),
        ignoredPackages = ScreenTimeRules.excludedPackages(homePackages = setOf(LAUNCHER)),
    )

    @Test
    fun `a launcher left on screen for hours adds nothing`() {
        val day = Script(at(10, 0)).unlock()
            .on(LEISURE, 90 * 60).on(LAUNCHER, 30 * 60).on(OTHER, 20 * 60).on(LAUNCHER, 70 * 60).off(60)

        val metrics = calculate(day.events)

        assertThat(metrics.screenTimeSec).isEqualTo(110 * 60)
        assertThat(metrics.leisureSec).isEqualTo(90 * 60)
        assertThat(metrics.appUsage.map { it.packageName }).containsExactly(LEISURE, OTHER).inOrder()
    }

    /** Digital Wellbeing leaves the time inside itself out of its total. */
    @Test
    fun `Digital Wellbeing leaves its own time out`() {
        val day = Script(at(10, 0)).unlock().on(OTHER, 20 * 60).on("com.google.android.apps.wellbeing", 10 * 60).off(60)

        assertThat(calculate(day.events).screenTimeSec).isEqualTo(20 * 60)
    }

    @Test
    fun `scripted days match second by second for every app`() {
        for (seed in 0..199) {
            val day = randomDay(Random(seed))
            val metrics = calculate(day.events)

            assertWithMessage("apps, seed $seed").that(metrics.appUsage.associate { it.packageName to it.seconds })
                .isEqualTo(day.expected)
            assertWithMessage("total, seed $seed").that(metrics.screenTimeSec).isEqualTo(day.expected.values.sum())
            assertWithMessage("leisure, seed $seed").that(metrics.leisureSec).isEqualTo(day.expected[LEISURE] ?: 0L)
            assertWithMessage("unlocks, seed $seed").that(metrics.unlocks).isEqualTo(day.unlocks)
            assertWithMessage("first hour, seed $seed").that(metrics.firstHourSec).isAtMost(metrics.screenTimeSec)
        }
    }

    @Test
    fun `many short visits do not lose their fractions of a second`() {
        val start = at(10, 0)
        val events = mutableListOf(
            UsageEvent("android", Type.SCREEN_INTERACTIVE, start),
        )
        repeat(600) { visit ->
            events += UsageEvent(OTHER, Type.ACTIVITY_RESUMED, start.plusMillis(visit * 2_000L))
            events += UsageEvent(OTHER, Type.ACTIVITY_PAUSED, start.plusMillis(visit * 2_000L + 1_500L))
        }

        assertThat(calculate(events).screenTimeSec).isEqualTo(900)
    }

    @Test
    fun `first hour starts when waking up, not at an unlock after midnight`() {
        val lateNight = Script(at(0, 30)).unlock().on(LEISURE, 40 * 60).off(60)
        val morning = Script(at(8, 0)).unlock().on(LAUNCHER, 10 * 60).on(OTHER, 20 * 60).on(LEISURE, 60 * 60).off(60)

        val metrics = calculate(lateNight.events + morning.events)

        // 60 minutes from 08:00: ten on the launcher, which do not count, and fifty in apps.
        assertThat(metrics.firstHourSec).isEqualTo(50 * 60)
        assertThat(metrics.preSleepLeisureSec).isEqualTo(30 * 60)
    }

    @Test
    fun `there is no first hour while still up after midnight`() {
        val evening = Script(at(0, 0).minusSeconds(3 * 3_600)).unlock().on(OTHER, 2 * 3_600).off(60)
        val lateNight = Script(at(0, 30)).unlock().on(LEISURE, 10 * 60)

        val metrics = calculate(evening.events + lateNight.events, now = at(0, 40))

        assertThat(metrics.firstHourSec).isEqualTo(0)
        // Up to `now`: five seconds of the script went on the lock screen.
        assertThat(metrics.screenTimeSec).isEqualTo(10 * 60 - 5)
    }

    @Test
    fun `a night without sleep falls back to the first unlock of the day`() {
        val events = (0..7).flatMap { hour ->
            Script(at(hour, 0)).unlock().on(OTHER, 5 * 60).off(60).events
        }

        assertThat(calculate(events).firstHourSec).isEqualTo(5 * 60)
    }

    private fun randomDay(random: Random): Script {
        val script = Script(at(8, 0))
        repeat(random.nextInt(5, 40)) {
            script.unlock()
            repeat(random.nextInt(1, 8)) {
                script.on(listOf(LEISURE, OTHER, THIRD, LAUNCHER)[random.nextInt(4)], random.nextInt(1, 240))
            }
            if (random.nextBoolean()) script.lockScreen(random.nextInt(1, 60))
            script.off(random.nextInt(2, 300))
        }
        return script
    }

    private fun calculate(events: List<UsageEvent>, now: Instant = at(23, 59)): DailyMetrics =
        calculator.calculate(events, MetricsContext(date, now, zone, params))

    private fun at(hour: Int, minute: Int): Instant = date.atTime(hour, minute).atZone(zone).toInstant()

    /** Writes the events of a day while keeping its own count of the time in each app. */
    private class Script(private var clock: Instant) {
        val events = mutableListOf<UsageEvent>()
        val expected = mutableMapOf<String, Long>()
        var unlocks = 0
            private set
        private var foreground: String? = null

        /** Wakes the phone, looks at the lock screen for five seconds and unlocks. */
        fun unlock() = apply {
            log("android", Type.SCREEN_INTERACTIVE)
            log("android", Type.KEYGUARD_SHOWN)
            wait(5)
            log("android", Type.KEYGUARD_HIDDEN)
            unlocks++
        }

        fun on(packageName: String, seconds: Int) = apply {
            foreground?.let { log(it, Type.ACTIVITY_PAUSED) }
            log(packageName, Type.ACTIVITY_RESUMED)
            foreground = packageName
            wait(seconds)
            if (packageName != LAUNCHER) expected[packageName] = (expected[packageName] ?: 0) + seconds
        }

        /** Locked with the screen still on, as when a notification is read. */
        fun lockScreen(seconds: Int) = apply {
            log("android", Type.KEYGUARD_SHOWN)
            foreground = null
            wait(seconds)
        }

        fun off(seconds: Int) = apply {
            log("android", Type.SCREEN_NON_INTERACTIVE)
            foreground = null
            wait(seconds)
        }

        private fun wait(seconds: Int) {
            clock = clock.plusSeconds(seconds.toLong())
        }

        private fun log(packageName: String, type: Type) {
            events += UsageEvent(packageName, type, clock)
        }
    }

    private companion object {
        const val LEISURE = "com.leisure"
        const val OTHER = "com.other"
        const val THIRD = "com.third"
        const val LAUNCHER = "org.unknown.launcher"
    }
}
