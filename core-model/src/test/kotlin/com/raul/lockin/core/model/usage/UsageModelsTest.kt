package com.raul.lockin.core.model.usage

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.checkin.CheckIn
import com.raul.lockin.core.model.checkin.Mood
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.LeisureApps
import com.raul.lockin.core.model.metrics.AppUsage
import com.raul.lockin.core.model.metrics.DailyMetrics
import java.time.Instant
import java.time.LocalDate
import org.junit.Test

class UsageModelsTest {

    private val date = LocalDate.of(2026, 11, 14)

    @Test
    fun `event key is stable and includes the class name`() {
        val first = UsageEvent("com.example", UsageEventType.ACTIVITY_RESUMED, Instant.ofEpochMilli(10), "Activity")
        val second = UsageEvent("com.example", UsageEventType.ACTIVITY_RESUMED, Instant.ofEpochMilli(10), "Activity")

        assertThat(first.key).isEqualTo(second.key)
        assertThat(first.key.className).isEqualTo("Activity")
    }

    @Test
    fun `event type maps platform values`() {
        assertThat(UsageEventType.fromPlatformValue(1)).isEqualTo(UsageEventType.ACTIVITY_RESUMED)
        assertThat(UsageEventType.fromPlatformValue(16)).isEqualTo(UsageEventType.SCREEN_NON_INTERACTIVE)
        assertThat(UsageEventType.fromPlatformValue(26)).isEqualTo(UsageEventType.DEVICE_SHUTDOWN)
        assertThat(UsageEventType.fromPlatformValue(999)).isNull()
    }

    @Test
    fun `daily metrics validate coverage and expose app seconds`() {
        val metrics = DailyMetrics(
            date = date,
            screenTimeSec = 100,
            appUsage = listOf(AppUsage("com.example", 40)),
            coverageStart = Instant.ofEpochMilli(1),
            coverageEnd = Instant.ofEpochMilli(2),
        )

        assertThat(metrics.hasCoverage).isTrue()
        assertThat(metrics.appSeconds("com.example")).isEqualTo(40)
        assertThat(metrics.appSeconds("missing")).isEqualTo(0)
        assertThat(metrics.hasObservedData).isTrue()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `daily metrics reject a negative metric`() {
        DailyMetrics(date = date, screenTimeSec = -1)
    }

    @Test
    fun `daily metrics default to zero and are not observed`() {
        val metrics = DailyMetrics(date = date)

        assertThat(metrics.hasCoverage).isFalse()
        assertThat(metrics.hasObservedData).isFalse()
    }

    @Test
    fun `zero length coverage is not observed`() {
        val instant = Instant.ofEpochMilli(10)
        val metrics = DailyMetrics(date = date, coverageStart = instant, coverageEnd = instant)

        assertThat(metrics.hasCoverage).isFalse()
        assertThat(metrics.hasObservedData).isFalse()
    }

    @Test
    fun `coverage alone or a legacy value counts as observed`() {
        val covered = DailyMetrics(
            date = date,
            coverageStart = Instant.ofEpochMilli(1),
            coverageEnd = Instant.ofEpochMilli(2),
        )
        val legacy = DailyMetrics(date = date, screenTimeSec = 1)

        assertThat(covered.hasObservedData).isTrue()
        assertThat(legacy.hasObservedData).isTrue()
    }

    @Test
    fun `daily metrics reject coverage with only one bound`() {
        assertThrowsIllegalArgument { DailyMetrics(date = date, coverageStart = Instant.ofEpochMilli(1)) }
        assertThrowsIllegalArgument { DailyMetrics(date = date, coverageEnd = Instant.ofEpochMilli(1)) }
    }

    @Test
    fun `app usage accepts zero seconds and rejects negative`() {
        assertThat(AppUsage("com.example", 0).seconds).isEqualTo(0)
        assertThrowsIllegalArgument { AppUsage("com.example", -1) }
    }

    @Test
    fun `check-in keeps a false first hour flag`() {
        val checkIn = CheckIn(
            date = date,
            screenTimeMin = 10,
            unlocks = 2,
            leisureMin = 3,
            firstHourClean = false,
            nightClean = false,
            screenFreeBlock = true,
        )

        assertThat(checkIn.firstHourClean).isFalse()
        assertThat(checkIn.nightClean).isFalse()
        assertThat(checkIn.copy(nightClean = true).nightClean).isTrue()
    }

    private fun assertThrowsIllegalArgument(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertThat(expected).isNotNull()
        }
    }

    @Test
    fun `check-in holds the three prefilled numbers and mood`() {
        val checkIn = CheckIn(
            date = date,
            screenTimeMin = 10,
            unlocks = 2,
            leisureMin = 3,
            firstHourClean = true,
            nightClean = false,
            screenFreeBlock = true,
            mood = Mood.GOOD,
        )

        assertThat(checkIn.mood).isEqualTo(Mood.GOOD)
        assertThat(checkIn.firstHourClean).isTrue()
    }

    @Test
    fun `leisure catalogue has known labels and defaults`() {
        assertThat(LeisureApps.defaultPackages).contains("com.instagram.android")
        assertThat(LeisureApps.labelFor("com.instagram.android")).isEqualTo("Instagram")
        assertThat(LeisureApps.labelFor("com.unknown")).isNull()
    }

    @Test
    fun `a leisure change counts from its day and leaves earlier days alone`() {
        val day = LocalDate.of(2026, 12, 27)
        val settings = AppSettings(leisurePackages = listOf("com.example"))
            .withLeisure("com.added", counts = true, today = day)
            .withLeisure("com.example", counts = false, today = day.plusDays(2))

        assertThat(settings.leisurePackagesOn(day.minusDays(1))).containsExactly("com.example")
        assertThat(settings.leisurePackagesOn(day)).containsExactly("com.example", "com.added")
        assertThat(settings.leisurePackagesOn(day.plusDays(2))).containsExactly("com.added")
    }

    @Test
    fun `toggling leisure back on the same day leaves no trace and later days keep the history`() {
        val day = LocalDate.of(2026, 12, 27)
        val original = AppSettings(leisurePackages = listOf("com.example"))
        val added = original.withLeisure("com.added", counts = true, today = day)

        assertThat(added.withLeisure("com.added", counts = false, today = day)).isEqualTo(original)
        assertThat(added.withLeisure("com.added", counts = true, today = day.plusDays(1))).isEqualTo(added)

        val removed = added.withLeisure("com.added", counts = false, today = day.plusDays(3))
        assertThat(removed.leisurePackagesOn(day.plusDays(2))).contains("com.added")
        assertThat(removed.leisurePackagesOn(day.plusDays(3))).doesNotContain("com.added")
    }
}
