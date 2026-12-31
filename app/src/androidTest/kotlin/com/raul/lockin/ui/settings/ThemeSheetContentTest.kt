package com.raul.lockin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.ThemeMode
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeSheetContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun themeSelectionEmitsTheChosenMode() {
        var chosen: ThemeMode? = null
        var dismissed = false
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ThemeSheetContent(ThemeMode.SYSTEM, { chosen = it }, { dismissed = true })
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_theme_dark)).performClick()

        composeRule.runOnIdle {
            assertThat(chosen).isEqualTo(ThemeMode.DARK)
            assertThat(dismissed).isTrue()
        }
    }
}
