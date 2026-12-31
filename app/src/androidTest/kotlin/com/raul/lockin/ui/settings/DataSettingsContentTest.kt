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
import com.raul.lockin.ui.assertPressedAreasClearTheirText
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataSettingsContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun pressedButtonsClearTheirText() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                DataSettingsContent(settingsState(), {}, {}, {}, {})
            }
        }

        composeRule.assertPressedAreasClearTheirText()
    }

    @Test
    fun exportButtonsInvokeBothFormats() {
        var csvClicked = false
        var jsonClicked = false
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                DataSettingsContent(settingsState(), {}, { csvClicked = true }, { jsonClicked = true }, {})
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_export_csv)).performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_export_json)).performClick()

        composeRule.runOnIdle {
            assertThat(csvClicked).isTrue()
            assertThat(jsonClicked).isTrue()
        }
    }

    @Test
    fun deleteNeedsConfirmation() {
        var deleted = false
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                DataSettingsContent(settingsState(), {}, {}, {}, { deleted = true })
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_delete_action)).performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_delete_confirm)).performClick()

        composeRule.runOnIdle { assertThat(deleted).isTrue() }
    }
}
