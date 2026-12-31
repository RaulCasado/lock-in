package com.raul.lockin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.ScrollClosure
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScrollSheetContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun apagadoMuestraElInterruptorYNoLosDetalles() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ScrollSheetContent(ScrollSheetUi(ScrollClosure()), {}, {})
            }
        }

        composeRule.onNodeWithText(text(R.string.settings_scroll_enable)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_scroll_enable_note)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_scroll_minutes)).assertDoesNotExist()
    }

    @Test
    fun encendidoMuestraTodosLosControlesYSaltaSinCerrar() {
        var value by mutableStateOf(ScrollClosure(enabled = true))
        var dismissed = false
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ScrollSheetContent(ScrollSheetUi(value), { value = it }, { dismissed = true })
            }
        }

        composeRule.onNodeWithText(text(R.string.settings_scroll_minutes)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_scroll_closed)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_scroll_times)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_scroll_schedule)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_scroll_opens)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_scroll_closes)).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText(text(R.string.settings_minutes, 15)).performScrollTo().performClick()
        composeRule.runOnIdle {
            assertThat(value.minutes).isEqualTo(15)
            assertThat(dismissed).isFalse()
        }
        composeRule.onNodeWithText(text(R.string.settings_scroll_times_none)).performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(value.timesPerDay).isNull() }
    }

    @Test
    fun losBotonesDeHoraTienenNombreAccesibleYNoSeCruzan() {
        var value by mutableStateOf(ScrollClosure(enabled = true, opensHour = 10, closesHour = 11))
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ScrollSheetContent(ScrollSheetUi(value), { value = it }, {})
            }
        }

        composeRule.onNodeWithContentDescription(text(R.string.settings_scroll_increase, text(R.string.settings_scroll_opens)))
            .performScrollTo().assertIsDisplayed()
        for (i in 0 until 5) {
            composeRule.onNodeWithContentDescription(text(R.string.settings_scroll_increase, text(R.string.settings_scroll_opens)))
                .performScrollTo().performClick()
        }
        composeRule.runOnIdle { assertThat(value.opensHour).isEqualTo(10) }
        composeRule.onNodeWithContentDescription(text(R.string.settings_scroll_decrease, text(R.string.settings_scroll_closes)))
            .performScrollTo().performClick()
        composeRule.runOnIdle { assertThat(value.closesHour).isEqualTo(11) }
    }

    @Test
    fun elAvisoPendienteSaleEnLaHoja() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ScrollSheetContent(
                    ScrollSheetUi(ScrollClosure(enabled = true), pending = "10 min · 3 veces al día desde mañana a las 10:00"),
                    {},
                    {},
                )
            }
        }

        composeRule.onNodeWithText("10 min · 3 veces al día desde mañana a las 10:00").performScrollTo().assertIsDisplayed()
    }

    private fun text(res: Int, vararg args: Any): String = composeRule.activity.getString(res, *args)
}
