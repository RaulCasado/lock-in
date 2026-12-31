package com.raul.lockin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.ui.assertPressedAreasClearTheirText
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntensitySheetContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun pressedOptionClearsItsText() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                IntensitySheetContent(Preset.BALANCED, {}, {})
            }
        }

        composeRule.assertPressedAreasClearTheirText()
    }

    @Test
    fun intensitySheetExplainsEachLevel() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                IntensitySheetContent(Preset.BALANCED, {}, {})
            }
        }

        val activity = composeRule.activity
        val soft = activity.getString(R.string.settings_preset_behavior, 10, 60)
        val balanced = activity.getString(R.string.settings_preset_behavior, 10, 45)
        val strict = activity.getString(R.string.settings_preset_behavior, 20, 30) +
            activity.getString(R.string.settings_preset_strict_extra)
        composeRule.onNodeWithText(soft).assertIsDisplayed()
        composeRule.onNodeWithText(balanced).assertIsDisplayed()
        composeRule.onNodeWithText(strict).assertIsDisplayed()
    }
}
