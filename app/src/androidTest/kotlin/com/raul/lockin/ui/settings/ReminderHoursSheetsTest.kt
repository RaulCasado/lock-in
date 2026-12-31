package com.raul.lockin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.ThemeMode
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderHoursSheetsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun laFilaDeAjustesDiceLasHorasYLosAvisosEncendidos() {
        var settings by mutableStateOf(AppSettings())
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                SettingsHomeContent(
                    state = SettingsUiState(
                        themeMode = ThemeMode.SYSTEM,
                        setup = null,
                        lastImportLabel = null,
                        corruption = false,
                        exportFileName = "lockin-export",
                        settings = settings,
                    ),
                    appPickerState = AppPickerState(),
                    messagesState = MessagesUiState(),
                    onOpen = {},
                    onDismissCorruption = {},
                )
            }
        }

        composeRule.onNodeWithText(text(R.string.settings_hours_value, "20:00", "8:00")).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_reminders_on)).assertIsDisplayed()

        composeRule.runOnIdle { settings = settings.copy(dailyReminderEnabled = false, weeklyReminderEnabled = false) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(text(R.string.settings_reminders_off)).assertIsDisplayed()

        composeRule.runOnIdle { settings = settings.copy(dailyReminderEnabled = true) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(text(R.string.today_checkin_action)).assertIsDisplayed()

        composeRule.runOnIdle { settings = settings.copy(dailyReminderEnabled = false, weeklyReminderEnabled = true) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(text(R.string.reminders_weekly_title)).assertIsDisplayed()
    }

    @Test
    fun cadaAvisoTieneSuInterruptorYSuHora() {
        var settings by mutableStateOf(AppSettings())
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                RemindersSheetContent(settings, { _, transform -> settings = transform(settings) }, {})
            }
        }

        composeRule.onNodeWithText(text(R.string.today_checkin_action)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.reminders_weekly_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText(text(R.string.settings_reminder_time)).assertCountEquals(2)
        composeRule.onAllNodesWithText(text(R.string.settings_reminder_day)).assertCountEquals(1)
        composeRule.onNodeWithText("22:00").assertIsDisplayed()
        composeRule.onNodeWithText("17:00").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText(text(R.string.reminders_weekly_title)).performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(settings.weeklyReminderEnabled).isFalse() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(text(R.string.settings_reminder_time)).assertCountEquals(1)
        composeRule.onNodeWithText("17:00").assertDoesNotExist()

        composeRule.onNodeWithText(text(R.string.today_checkin_action)).performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(settings.dailyReminderEnabled).isFalse() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(text(R.string.settings_reminder_time)).assertCountEquals(0)
    }

    @Test
    fun laHoraYElDiaDanLaVuelta() {
        var settings by mutableStateOf(
            AppSettings(
                dailyReminderTime = LocalTime.of(23, 0),
                weeklyReminderDay = DayOfWeek.SUNDAY,
                weeklyReminderTime = LocalTime.of(17, 0),
            ),
        )
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                RemindersSheetContent(settings, { _, transform -> settings = transform(settings) }, {})
            }
        }
        val hourIncrease = text(R.string.settings_scroll_increase, text(R.string.settings_reminder_time))
        val hourDecrease = text(R.string.settings_scroll_decrease, text(R.string.settings_reminder_time))
        val dayIncrease = text(R.string.settings_scroll_increase, text(R.string.settings_reminder_day))
        val dayDecrease = text(R.string.settings_scroll_decrease, text(R.string.settings_reminder_day))

        composeRule.onAllNodesWithContentDescription(hourIncrease)[0].performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(settings.dailyReminderTime).isEqualTo(LocalTime.of(0, 0)) }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(hourDecrease)[0].performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(settings.dailyReminderTime).isEqualTo(LocalTime.of(23, 0)) }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(hourIncrease)[1].performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(settings.weeklyReminderTime.hour).isEqualTo(18) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(dayIncrease).performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(settings.weeklyReminderDay).isEqualTo(DayOfWeek.MONDAY) }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(dayDecrease).performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(settings.weeklyReminderDay).isEqualTo(DayOfWeek.SUNDAY) }
    }

    @Test
    fun laHojaDeTusHorasMuestraLaNotaYLosCuatroValores() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                HoursSheetContent(AppSettings(), {}, {})
            }
        }

        composeRule.onNodeWithText(text(R.string.settings_hours_note)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_hours_night)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_hours_day)).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText(text(R.string.settings_hours_start)).assertCountEquals(2)
        composeRule.onAllNodesWithText(text(R.string.settings_hours_end)).assertCountEquals(2)
        composeRule.onAllNodesWithText("20:00").assertCountEquals(1)
        composeRule.onAllNodesWithText("8:00").assertCountEquals(1)
        composeRule.onAllNodesWithText("9:00").assertCountEquals(1)
        composeRule.onAllNodesWithText("21:00").assertCountEquals(1)
    }

    @Test
    fun laNocheDaLaVueltaYSaltaLaHoraIgual() {
        var settings by mutableStateOf(
            AppSettings(preSleepWindowStart = LocalTime.of(7, 0), preSleepWindowEnd = LocalTime.of(8, 0)),
        )
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                HoursSheetContent(settings, { settings = it(settings) }, {})
            }
        }
        val increase = text(R.string.settings_scroll_increase, text(R.string.settings_hours_start))
        val decrease = text(R.string.settings_scroll_decrease, text(R.string.settings_hours_start))

        composeRule.onAllNodesWithContentDescription(increase)[0].performScrollTo().performClick()
        composeRule.runOnIdle {
            assertThat(settings.preSleepWindowStart).isEqualTo(LocalTime.of(9, 0))
            assertThat(settings.preSleepWindowStart).isNotEqualTo(settings.preSleepWindowEnd)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            settings = settings.copy(preSleepWindowStart = LocalTime.of(0, 0), preSleepWindowEnd = LocalTime.of(8, 0))
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(decrease)[0].performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(settings.preSleepWindowStart).isEqualTo(LocalTime.of(23, 0)) }
    }

    @Test
    fun elDiaTerminaDespuesDeEmpezarYComoMaximoALasVeinticuatro() {
        var settings by mutableStateOf(AppSettings(screenFreeStartHour = 9, screenFreeEndHour = 21))
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                HoursSheetContent(settings, { settings = it(settings) }, {})
            }
        }
        val endIncrease = text(R.string.settings_scroll_increase, text(R.string.settings_hours_end))
        val startIncrease = text(R.string.settings_scroll_increase, text(R.string.settings_hours_start))

        repeat(3) {
            composeRule.onAllNodesWithContentDescription(endIncrease)[1].performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        composeRule.runOnIdle {
            assertThat(settings.screenFreeEndHour).isEqualTo(24)
            assertThat(settings.screenFreeStartHour).isEqualTo(9)
        }
        composeRule.onAllNodesWithContentDescription(endIncrease)[1].performScrollTo().assertIsNotEnabled()

        composeRule.runOnIdle { settings = settings.copy(screenFreeStartHour = 8, screenFreeEndHour = 9) }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(startIncrease)[1].performScrollTo().assertIsNotEnabled()
    }

    private fun text(res: Int, vararg args: Any): String = composeRule.activity.getString(res, *args)
}
