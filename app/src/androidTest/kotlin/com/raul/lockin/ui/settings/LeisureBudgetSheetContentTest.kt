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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LeisureBudgetSheetContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun leisureBudgetSheetSelectsOption() {
        var chosen: Int? = 0
        var dismissed = false
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                LeisureBudgetSheetContent(null, { chosen = it }, { dismissed = true })
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_leisure_budget_hours, 3))
            .performClick()

        composeRule.runOnIdle {
            assertThat(chosen).isEqualTo(180)
            assertThat(dismissed).isTrue()
        }
    }
}
