package com.raul.lockin.core.model.config

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.LocalDate
import org.junit.Test

class AppConfigTest {

    @Test
    fun `app config defaults are conservative`() {
        val config = AppConfig(packageName = "com.example.app", label = "Example")

        assertThat(config.enabled).isTrue()
        assertThat(config.pauseEnabled).isTrue()
        assertThat(config.pauseSeconds).isEqualTo(10)
        assertThat(config.dailyBudgetMinutes).isNull()
        assertThat(config.blockMode).isEqualTo(BlockMode.SURFACE)
        assertThat(config.fallbackBlockWholeApp).isFalse()
        assertThat(config.messageIds).isEmpty()
    }

    @Test
    fun `pause duration accepts three to forty five seconds`() {
        assertThat(AppConfig("a", "a", pauseSeconds = 3).pauseSeconds).isEqualTo(3)
        assertThat(AppConfig("a", "a", pauseSeconds = 45).pauseSeconds).isEqualTo(45)
        assertThrows { AppConfig("a", "a", pauseSeconds = 2) }
        assertThrows { AppConfig("a", "a", pauseSeconds = 46) }
    }

    @Test
    fun `zero budget means a total block and is valid`() {
        val config = AppConfig(
            packageName = "com.example.app",
            label = "Example",
            dailyBudgetMinutes = 0,
            blockMode = BlockMode.WHOLE_APP,
        )

        assertThat(config.dailyBudgetMinutes).isEqualTo(0)
        assertThat(config.blockMode).isEqualTo(BlockMode.WHOLE_APP)
    }

    @Test
    fun `budget accepts null and positive values but rejects negatives`() {
        assertThat(AppConfig("a", "a", dailyBudgetMinutes = null).dailyBudgetMinutes).isNull()
        assertThat(AppConfig("a", "a", dailyBudgetMinutes = 1).dailyBudgetMinutes).isEqualTo(1)
        assertThrows { AppConfig("a", "a", dailyBudgetMinutes = -1) }
    }

    @Test
    fun `block modes cover off surface and whole app`() {
        assertThat(BlockMode.entries).containsExactly(
            BlockMode.OFF,
            BlockMode.SURFACE,
            BlockMode.WHOLE_APP,
        ).inOrder()
    }

    @Test
    fun `app config preserves disabled flags and per-app lists`() {
        val config = AppConfig(
            packageName = "com.example.app",
            label = "Example",
            enabled = false,
            pauseEnabled = false,
            fallbackBlockWholeApp = true,
            messageIds = listOf("direct_1"),
            disabledSurfaces = listOf(SurfaceType.REELS),
        )

        assertThat(config.enabled).isFalse()
        assertThat(config.pauseEnabled).isFalse()
        assertThat(config.fallbackBlockWholeApp).isTrue()
        assertThat(config.messageIds).containsExactly("direct_1")
        assertThat(config.disabledSurfaces).containsExactly(SurfaceType.REELS)
    }

    @Test
    fun `settings defaults match the balanced preset`() {
        val settings = AppSettings()

        assertThat(settings.preset).isEqualTo(Preset.BALANCED)
        assertThat(settings.notificationsEnabled).isTrue()
        assertThat(settings.themeMode).isEqualTo(ThemeMode.SYSTEM)
        assertThat(settings.strictness).isEqualTo(Strictness.BALANCED)
        assertThat(settings.goals).isEqualTo(DailyGoals())
        assertThat(settings.scroll).isEqualTo(ScrollClosure())
    }

    @Test
    fun `scroll closure starts off with ten minutes sixty closed and three shifts`() {
        val scroll = ScrollClosure()

        assertThat(scroll.enabled).isFalse()
        assertThat(scroll.minutes).isEqualTo(10)
        assertThat(scroll.closedMinutes).isEqualTo(60)
        assertThat(scroll.timesPerDay).isEqualTo(3)
        assertThat(scroll.opensHour).isEqualTo(9)
        assertThat(scroll.closesHour).isEqualTo(21)
    }

    @Test
    fun `scroll closure accepts its bounds and rejects invalid values`() {
        val unlimited = ScrollClosure(timesPerDay = null, opensHour = 0, closesHour = 24)
        assertThat(unlimited.timesPerDay).isNull()
        assertThat(unlimited.opensHour).isEqualTo(0)
        assertThat(unlimited.closesHour).isEqualTo(24)
        assertThat(ScrollClosure(opensHour = 23, closesHour = 24).closesHour).isEqualTo(24)
        assertThrows { ScrollClosure(minutes = 0) }
        assertThrows { ScrollClosure(closedMinutes = 0) }
        assertThrows { ScrollClosure(timesPerDay = 0) }
        assertThrows { ScrollClosure(opensHour = -1) }
        assertThrows { ScrollClosure(opensHour = 24) }
        assertThrows { ScrollClosure(closesHour = 0) }
        assertThrows { ScrollClosure(closesHour = 25) }
        assertThrows { ScrollClosure(opensHour = 9, closesHour = 9) }
        assertThrows { ScrollClosure(opensHour = 10, closesHour = 9) }
    }

    @Test
    fun `settings can hold the remaining plan fields`() {
        val settings = AppSettings(
            preset = Preset.STRICT,
            notificationsEnabled = false,
            themeMode = ThemeMode.DARK,
            strictness = Strictness.STRICT,
        )

        assertThat(settings.preset).isEqualTo(Preset.STRICT)
        assertThat(settings.notificationsEnabled).isFalse()
        assertThat(settings.strictness).isEqualTo(Strictness.STRICT)
        assertThat(settings.themeMode).isEqualTo(ThemeMode.DARK)
    }

    @Test
    fun `first hour and pre-sleep limits accept their bounds and reject outside`() {
        assertThat(AppSettings(firstHourMinutes = 1).firstHourMinutes).isEqualTo(1)
        assertThat(AppSettings(firstHourMinutes = 240).firstHourMinutes).isEqualTo(240)
        assertThrows { AppSettings(firstHourMinutes = 0) }
        assertThrows { AppSettings(firstHourMinutes = 241) }
        assertThat(AppSettings(preSleepGapMinutes = 30).preSleepGapMinutes).isEqualTo(30)
        assertThat(AppSettings(preSleepGapMinutes = 600).preSleepGapMinutes).isEqualTo(600)
        assertThrows { AppSettings(preSleepGapMinutes = 29) }
        assertThrows { AppSettings(preSleepGapMinutes = 601) }
        assertThat(AppSettings(preSleepBufferMinutes = 0).preSleepBufferMinutes).isEqualTo(0)
        assertThat(AppSettings(preSleepBufferMinutes = 240).preSleepBufferMinutes).isEqualTo(240)
        assertThrows { AppSettings(preSleepBufferMinutes = -1) }
        assertThrows { AppSettings(preSleepBufferMinutes = 241) }
    }

    @Test
    fun `screen-free window accepts its bounds and requires end after start`() {
        assertThat(AppSettings(screenFreeStartHour = 0, screenFreeEndHour = 1).screenFreeStartHour).isEqualTo(0)
        val lateWindow = AppSettings(screenFreeStartHour = 23, screenFreeEndHour = 24)
        assertThat(lateWindow.screenFreeStartHour).isEqualTo(23)
        assertThat(lateWindow.screenFreeEndHour).isEqualTo(24)
        assertThrows { AppSettings(screenFreeStartHour = -1) }
        assertThrows { AppSettings(screenFreeStartHour = 24) }
        assertThrows { AppSettings(screenFreeStartHour = 0, screenFreeEndHour = 0) }
        assertThrows { AppSettings(screenFreeEndHour = 25) }
        assertThrows { AppSettings(screenFreeStartHour = 9, screenFreeEndHour = 9) }
        assertThrows { AppSettings(screenFreeStartHour = 10, screenFreeEndHour = 9) }
        assertThat(AppSettings(screenFreeBlockMinutes = 15).screenFreeBlockMinutes).isEqualTo(15)
        assertThat(AppSettings(screenFreeBlockMinutes = 240).screenFreeBlockMinutes).isEqualTo(240)
        assertThrows { AppSettings(screenFreeBlockMinutes = 14) }
        assertThrows { AppSettings(screenFreeBlockMinutes = 241) }
    }

    @Test
    fun `leisure budget and blank packages are validated`() {
        assertThat(AppSettings(leisureBudgetMinutes = null).leisureBudgetMinutes).isNull()
        assertThat(AppSettings(leisureBudgetMinutes = 1).leisureBudgetMinutes).isEqualTo(1)
        assertThat(AppSettings(leisureBudgetMinutes = 1_440).leisureBudgetMinutes).isEqualTo(1_440)
        assertThrows { AppSettings(leisureBudgetMinutes = 0) }
        assertThrows { AppSettings(leisureBudgetMinutes = 1_441) }
        assertThrows { AppSettings(leisurePackages = listOf(" ")) }
    }

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertThat(expected).isNotNull()
        }
    }

    @Test
    fun `the first day of leisure choices covers earlier days and later choices do not`() {
        val firstDay = LocalDate.of(2026, 12, 31)
        val settings = AppSettings()
            .withLeisure("com.first", counts = true, today = firstDay)
            .withLeisure("com.same.day", counts = true, today = firstDay)
            .withLeisure("com.later", counts = true, today = firstDay.plusDays(2))

        assertThat(settings.leisurePackagesOn(firstDay.minusDays(10))).containsExactly("com.first", "com.same.day")
        assertThat(settings.leisurePackagesOn(firstDay.plusDays(1))).containsExactly("com.first", "com.same.day")
        assertThat(settings.leisurePackagesOn(firstDay.plusDays(2))).containsExactly("com.first", "com.same.day", "com.later")
    }
}
